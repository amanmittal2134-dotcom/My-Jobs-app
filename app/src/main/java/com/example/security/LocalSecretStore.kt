package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.AiProviderProfile
import com.example.data.ApifyAccount
import com.example.data.ExtraApiKeys
import com.example.data.ZohoCredentials
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.encryptedSecretsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "relaydesk_keystore_vault"
)

data class LocalSecretBundle(
    val apifyAccounts: List<ApifyAccount> = emptyList(),
    val zohoCredentials: ZohoCredentials = ZohoCredentials(),
    val extraApiKeys: ExtraApiKeys = ExtraApiKeys(),
    val aiProviders: List<AiProviderProfile> = emptyList(),
    val aiTaskRouting: Map<String, String> = emptyMap(),
)

/**
 * Encrypts all API tokens, AI provider keys, and Zoho Mail credentials locally at rest
 * using Android Keystore AES-256-GCM. Persists across app restarts automatically.
 */
class LocalSecretStore(private val context: Context) {

    private val bundleKey = stringPreferencesKey("encrypted_secret_bundle_v1")
    private val writeMutex = Mutex()

    fun observeBundle(): Flow<LocalSecretBundle> =
        context.encryptedSecretsDataStore.data.map { prefs ->
            val raw = prefs[bundleKey] ?: return@map LocalSecretBundle()
            decryptBundle(raw)
        }

    suspend fun getBundle(): LocalSecretBundle = observeBundle().first()

    suspend fun saveBundle(bundle: LocalSecretBundle) {
        writeMutex.withLock {
            writeBundleLocked(bundle)
        }
    }

    /**
     * Atomically reads, transforms, encrypts, and persists the secret bundle under a Mutex
     * so concurrent saves (e.g., Zoho + Apify + AI keys) can never overwrite each other.
     */
    suspend fun updateBundle(transform: (LocalSecretBundle) -> LocalSecretBundle): LocalSecretBundle {
        return writeMutex.withLock {
            val current = getBundle()
            val updated = transform(current)
            writeBundleLocked(updated)
            updated
        }
    }

    suspend fun purgeZohoCredentials() {
        updateBundle { it.copy(zohoCredentials = ZohoCredentials()) }
    }

    suspend fun clearAllLocalSecrets() {
        writeMutex.withLock {
            context.encryptedSecretsDataStore.edit { it.clear() }
        }
    }

    private suspend fun writeBundleLocked(bundle: LocalSecretBundle) {
        val json = serializeBundle(bundle)
        val encrypted = encryptString(json)
        context.encryptedSecretsDataStore.edit { prefs ->
            prefs[bundleKey] = encrypted
        }
    }

    fun exportPlaintextJson(bundle: LocalSecretBundle): String = serializeBundle(bundle)

    fun importPlaintextJson(json: String): LocalSecretBundle = deserializeBundle(json)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(encrypted, Base64.NO_WRAP)}"
    }

    private fun decryptBundle(encoded: String): LocalSecretBundle {
        return try {
            val parts = encoded.split(":")
            if (parts.size != 2) return LocalSecretBundle()
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            deserializeBundle(plaintext)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to decrypt local secret bundle", e)
            } else {
                Log.e(TAG, "Failed to decrypt local secret bundle")
            }
            LocalSecretBundle()
        }
    }

    private fun serializeBundle(bundle: LocalSecretBundle): String {
        val root = JSONObject()
        val apifyArr = JSONArray()
        bundle.apifyAccounts.forEach { acc ->
            apifyArr.put(JSONObject().apply {
                put("id", acc.id)
                put("label", acc.label)
                put("token", acc.token)
                put("active", acc.active)
                put("outOfCredits", acc.outOfCredits)
                put("verifiedUsername", acc.verifiedUsername)
                put("planName", acc.planName)
                put("remainingCreditsText", acc.remainingCreditsText)
            })
        }
        root.put("apifyAccounts", apifyArr)

        val z = bundle.zohoCredentials
        root.put("zoho", JSONObject().apply {
            put("region", z.region)
            put("authMode", z.authMode)
            put("clientId", z.clientId)
            put("clientSecret", z.clientSecret)
            put("redirectUri", z.redirectUri)
            put("accessToken", z.accessToken)
            put("refreshToken", z.refreshToken)
            put("tokenExpiresAtEpochMs", z.tokenExpiresAtEpochMs)
            put("zohoAccountId", z.zohoAccountId)
            put("accountEmail", z.accountEmail)
            put("smtpHost", z.smtpHost)
            put("smtpPort", z.smtpPort)
            put("imapHost", z.imapHost)
            put("imapPort", z.imapPort)
            put("appPassword", z.appPassword)
            put("connected", z.connected)
        })

        val extra = bundle.extraApiKeys
        root.put("extraApiKeys", JSONObject().apply {
            put("serperApiKey", extra.serperApiKey)
            put("googleCseApiKey", extra.googleCseApiKey)
            put("googleCseCx", extra.googleCseCx)
            put("hunterApiKey", extra.hunterApiKey)
            put("webhookUrl", extra.webhookUrl)
            put("webhookSecret", extra.webhookSecret)
        })

        val aiArr = JSONArray()
        bundle.aiProviders.forEach { p ->
            aiArr.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("providerType", p.providerType)
                put("apiKey", p.apiKey)
                put("modelName", p.modelName)
                put("baseUrl", p.baseUrl)
                put("systemPersona", p.systemPersona)
                put("enabled", p.enabled)
                put("lastVerifiedText", p.lastVerifiedText)
                put("lastLatencyMs", p.lastLatencyMs)
            })
        }
        root.put("aiProviders", aiArr)

        val routingObj = JSONObject()
        bundle.aiTaskRouting.forEach { (taskKey, providerId) ->
            routingObj.put(taskKey, providerId)
        }
        root.put("aiTaskRouting", routingObj)

        return root.toString()
    }

    private fun deserializeBundle(jsonStr: String): LocalSecretBundle {
        val root = JSONObject(jsonStr)
        val accounts = mutableListOf<ApifyAccount>()
        val arr = root.optJSONArray("apifyAccounts")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                accounts.add(
                    ApifyAccount(
                        id = obj.optString("id"),
                        label = obj.optString("label"),
                        token = obj.optString("token"),
                        active = obj.optBoolean("active", false),
                        outOfCredits = obj.optBoolean("outOfCredits", false),
                        verifiedUsername = obj.optString("verifiedUsername"),
                        planName = obj.optString("planName"),
                        remainingCreditsText = obj.optString("remainingCreditsText"),
                    )
                )
            }
        }
        val zObj = root.optJSONObject("zoho")
        val zoho = if (zObj != null) {
            ZohoCredentials(
                region = zObj.optString("region", "in"),
                authMode = zObj.optString("authMode", "OAUTH"),
                clientId = zObj.optString("clientId"),
                clientSecret = zObj.optString("clientSecret"),
                redirectUri = if (zObj.has("redirectUri")) {
                    zObj.optString("redirectUri")
                } else {
                    "https://localhost/zoho-callback"
                },
                accessToken = zObj.optString("accessToken"),
                refreshToken = zObj.optString("refreshToken"),
                tokenExpiresAtEpochMs = zObj.optLong("tokenExpiresAtEpochMs", 0L),
                zohoAccountId = zObj.optString("zohoAccountId"),
                accountEmail = zObj.optString("accountEmail"),
                smtpHost = zObj.optString("smtpHost"),
                smtpPort = zObj.optInt("smtpPort", 465),
                imapHost = zObj.optString("imapHost"),
                imapPort = zObj.optInt("imapPort", 993),
                appPassword = zObj.optString("appPassword"),
                connected = zObj.optBoolean("connected", false),
            )
        } else {
            ZohoCredentials()
        }
        val extraObj = root.optJSONObject("extraApiKeys")
        val extraApiKeys = if (extraObj != null) {
            ExtraApiKeys(
                serperApiKey = extraObj.optString("serperApiKey"),
                googleCseApiKey = extraObj.optString("googleCseApiKey"),
                googleCseCx = extraObj.optString("googleCseCx"),
                hunterApiKey = extraObj.optString("hunterApiKey"),
                webhookUrl = extraObj.optString("webhookUrl"),
                webhookSecret = extraObj.optString("webhookSecret"),
            )
        } else {
            ExtraApiKeys()
        }

        val providers = mutableListOf<AiProviderProfile>()
        val aiArr = root.optJSONArray("aiProviders")
        if (aiArr != null) {
            for (i in 0 until aiArr.length()) {
                val obj = aiArr.optJSONObject(i) ?: continue
                providers.add(
                    AiProviderProfile(
                        id = obj.optString("id"),
                        label = obj.optString("label"),
                        providerType = obj.optString("providerType"),
                        apiKey = obj.optString("apiKey"),
                        modelName = obj.optString("modelName"),
                        baseUrl = obj.optString("baseUrl"),
                        systemPersona = obj.optString("systemPersona"),
                        enabled = obj.optBoolean("enabled", true),
                        lastVerifiedText = obj.optString("lastVerifiedText"),
                        lastLatencyMs = obj.optLong("lastLatencyMs", 0L),
                    )
                )
            }
        }

        val routing = mutableMapOf<String, String>()
        val routingObj = root.optJSONObject("aiTaskRouting")
        if (routingObj != null) {
            val keys = routingObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = routingObj.optString(k)
                if (v.isNotBlank()) routing[k] = v
            }
        }

        return LocalSecretBundle(
            apifyAccounts = accounts,
            zohoCredentials = zoho,
            extraApiKeys = extraApiKeys,
            aiProviders = providers,
            aiTaskRouting = routing,
        )
    }

    private companion object {
        const val TAG = "LocalSecretStore"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "relaydesk_local_aes256_master"
    }
}
