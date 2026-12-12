package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.example.security.NetworkSecurityValidator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val safeError = NetworkSecurityValidator.redactSecrets(rootError.message ?: rootError.javaClass.simpleName)

    if (!BuildConfig.DEBUG) {
        Log.e("FirestoreError", "Firestore ${operationType.value} failed on ${path ?: "unknown"}: $safeError")
        return safeError
    }

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", safeError)
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun Throwable.toFriendlyMessage(fallback: String = "Something went wrong. Please try again."): String {
    val msg = localizedMessage ?: message ?: return fallback
    val lower = msg.lowercase()
    return when {
        "permission_denied" in lower || "insufficient permissions" in lower ->
            "Access denied by security rules. Ensure you are signed in with the verified owner account."
        "quota" in lower || "resource_exhausted" in lower ->
            "Service quota reached. Please wait a bit or switch backup account."
        "timeout" in lower || "timed out" in lower ->
            "Request timed out. Check your internet connection and try again."
        "unable to resolve host" in lower || "failed to connect" in lower || "network" in lower ->
            "Network unavailable. Check your connection and retry."
        msg.trimStart().startsWith("<") || msg.trimStart().startsWith("{") ->
            fallback
        else -> msg.take(220)
    }
}
