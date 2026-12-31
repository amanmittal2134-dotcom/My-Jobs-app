package com.example.engine

import android.content.Context
import com.example.data.CampaignFormState
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.SortOption
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class ScrapeCursorState(
    val signature: String,
    val nextPage: Int = 1,
    val nextOffset: Int = 0,
    val seenKeys: List<String> = emptyList(),
    val lastRunAtMs: Long = 0L,
    val lastBatchCount: Int = 0,
) {
    val hasProgress: Boolean
        get() = nextOffset > 0 || nextPage > 1 || seenKeys.isNotEmpty()
}

/**
 * Persists per-search Apify pagination cursors (page number, consumed item offset, and seen URL/ID
 * fingerprints) so repeating the same Location + Search + Sort + Source command automatically
 * continues from where the previous scrape ended instead of re-scraping the first page.
 */
class ScrapeCursorStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCursor(signature: String): ScrapeCursorState? {
        val raw = prefs.getString(prefKey(signature), null) ?: return null
        return decodeCursorJson(signature, raw)
    }

    fun saveCursor(state: ScrapeCursorState) {
        val cappedSeen = state.seenKeys
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(MAX_SEEN_KEYS_PER_SIGNATURE)
        val normalized = state.copy(
            nextPage = state.nextPage.coerceAtLeast(1),
            nextOffset = state.nextOffset.coerceAtLeast(0),
            seenKeys = cappedSeen,
        )
        prefs.edit()
            .putString(prefKey(state.signature), encodeCursorJson(normalized))
            .apply()
    }

    fun resetCursor(signature: String) {
        prefs.edit().remove(prefKey(signature)).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun prefKey(signature: String): String = "cursor_${signature.hashCode().toUInt().toString(16)}_${signature.take(40)}"

    companion object {
        private const val PREFS_NAME = "relaydesk_apify_cursors_v1"
        const val MAX_SEEN_KEYS_PER_SIGNATURE = 600

        /**
         * Canonical signature identifying a search command:
         * Source + Actor + Location + Job Search + Sort (+ Date Filter for LinkedIn Posts).
         */
        fun buildSignature(form: CampaignFormState, rawActorId: String): String {
            val normActor = ApifyNormalizer.normalizeActorId(rawActorId).lowercase(Locale.US)
            val normLoc = normalizeToken(form.location.ifBlank { "india" })
            val normRole = normalizeToken(form.jobTitles.ifBlank { "jobs" })
            val normExp = normalizeToken(form.experienceLevel)
            val sortKey = form.sortBy.name
            val dateKey = if (form.source == JobSourcePlatform.LINKEDIN_POSTS) form.postDateFilter.name else "ANY"
            return listOf(form.source.name, normActor, normLoc, normRole, normExp, sortKey, dateKey).joinToString("|")
        }

        private fun normalizeToken(raw: String): String =
            raw.trim()
                .lowercase(Locale.US)
                .replace(Regex("""\s+"""), " ")

        /**
         * Computes a stable deduplication fingerprint for a raw Apify JSON item or saved [JobLead].
         */
        fun extractItemFingerprint(item: JSONObject): String {
            fun safeStr(key: String): String {
                if (!item.has(key) || item.isNull(key)) return ""
                val v = item.optString(key, "").trim()
                return if (v.equals("null", ignoreCase = true) || v.equals("undefined", ignoreCase = true)) "" else v
            }
            val urlOrId = listOf(
                safeStr("post_url"),
                safeStr("postUrl"),
                safeStr("jobUrl"),
                safeStr("url"),
                safeStr("linkedinUrl"),
                safeStr("shareUrl"),
                safeStr("applyUrl"),
                safeStr("urn"),
                safeStr("activityUrn"),
                safeStr("id"),
            ).firstOrNull { it.isNotBlank() }?.let { normalizeUrlOrId(it) }.orEmpty()
            if (urlOrId.isNotBlank()) return urlOrId

            val title = safeStr("title").ifBlank { safeStr("jobTitle") }.ifBlank { safeStr("positionName") }
            val company = safeStr("companyName").ifBlank { safeStr("company") }
            val body = safeStr("text").ifBlank { safeStr("description") }.ifBlank { safeStr("commentary") }
            return buildTextFingerprint(title, company, body)
        }

        fun extractLeadFingerprint(lead: JobLead): String {
            val urlKey = listOf(lead.jobUrl, lead.applicationLink, lead.careerUrl)
                .firstOrNull { it.isNotBlank() }
                ?.let { normalizeUrlOrId(it) }
                .orEmpty()
            if (urlKey.isNotBlank()) return urlKey
            return buildTextFingerprint(lead.jobTitle, lead.companyName, lead.jobDescription)
        }

        fun normalizeUrlOrId(raw: String): String {
            val clean = raw.trim().lowercase(Locale.US)
                .substringBefore('#')
            if (clean.isBlank()) return ""
            // Strip tracking query params (trk, trackingId, eBP, etc.) while keeping essential ID params (jk, vjk, id, currentJobId)
            val base = clean.substringBefore('?')
            val query = clean.substringAfter('?', "")
            if (query.isBlank()) return base.trimEnd('/')
            val keptParams = query.split('&')
                .map { it.trim() }
                .filter { p ->
                    val k = p.substringBefore('=')
                    k in setOf("jk", "vjk", "currentjobid", "id", "jobid", "postid")
                }
            return if (keptParams.isNotEmpty()) {
                "${base.trimEnd('/')}?${keptParams.sorted().joinToString("&")}"
            } else {
                base.trimEnd('/')
            }
        }

        private fun buildTextFingerprint(title: String, company: String, body: String): String {
            val normTitle = title.lowercase(Locale.US).replace(Regex("""[^a-z0-9]+"""), " ").trim().take(60)
            val normComp = company.lowercase(Locale.US).replace(Regex("""[^a-z0-9]+"""), " ").trim().take(40)
            val normBody = body.lowercase(Locale.US).replace(Regex("""[^a-z0-9]+"""), " ").trim().take(100)
            return listOf(normTitle, normComp, normBody).filter { it.isNotBlank() }.joinToString("|")
        }

        /**
         * Pure advance helper used after a successful scrape batch to compute the next cursor state.
         */
        fun advanceCursor(
            previous: ScrapeCursorState?,
            signature: String,
            newFingerprints: List<String>,
            requestedBatchSize: Int,
            freshReturnedCount: Int,
            nowMs: Long = System.currentTimeMillis(),
        ): ScrapeCursorState {
            val prevOffset = previous?.nextOffset ?: 0
            val prevPage = previous?.nextPage ?: 1
            val batchAdvance = freshReturnedCount.coerceAtLeast(1)
            val pagesUsed = ((batchAdvance + requestedBatchSize.coerceAtLeast(1) - 1) / requestedBatchSize.coerceAtLeast(1)).coerceAtLeast(1)
            val mergedSeen = ((previous?.seenKeys.orEmpty()) + newFingerprints)
                .filter { it.isNotBlank() }
                .distinct()
                .takeLast(MAX_SEEN_KEYS_PER_SIGNATURE)
            return ScrapeCursorState(
                signature = signature,
                nextPage = prevPage + pagesUsed,
                nextOffset = prevOffset + freshReturnedCount,
                seenKeys = mergedSeen,
                lastRunAtMs = nowMs,
                lastBatchCount = freshReturnedCount,
            )
        }

        fun encodeCursorJson(state: ScrapeCursorState): String {
            return JSONObject().apply {
                put("signature", state.signature)
                put("nextPage", state.nextPage)
                put("nextOffset", state.nextOffset)
                put("lastRunAtMs", state.lastRunAtMs)
                put("lastBatchCount", state.lastBatchCount)
                put("seenKeys", JSONArray(state.seenKeys))
            }.toString()
        }

        fun decodeCursorJson(signature: String, raw: String): ScrapeCursorState? {
            return try {
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("seenKeys")
                val keys = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val v = arr.optString(i).trim()
                            if (v.isNotBlank()) add(v)
                        }
                    }
                }
                ScrapeCursorState(
                    signature = obj.optString("signature").ifBlank { signature },
                    nextPage = obj.optInt("nextPage", 1).coerceAtLeast(1),
                    nextOffset = obj.optInt("nextOffset", 0).coerceAtLeast(0),
                    seenKeys = keys,
                    lastRunAtMs = obj.optLong("lastRunAtMs", 0L),
                    lastBatchCount = obj.optInt("lastBatchCount", 0).coerceAtLeast(0),
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
