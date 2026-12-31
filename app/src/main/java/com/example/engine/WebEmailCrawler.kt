package com.example.engine

import com.example.security.NetworkSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class WebsiteDiscoveryResult(
    val bestCandidate: RankedEmailCandidate? = null,
    val discoveredCareersUrl: String = "",
    val discoveredWebsiteUrl: String = "",
    val pagesChecked: Int = 0,
    val failureReason: String = "",
)

/**
 * Safe public webpage inspector for Step 3 (external job page), Step 4/5 (company website & careers pages),
 * and Step 6 (DNS-over-HTTPS MX validation).
 *
 * Security guarantees:
 * - Blocks private, loopback, link-local, metadata, and non-public DNS hosts on EVERY redirect hop.
 * - Honors `robots.txt` per host (cached in memory per session).
 * - Rate-limits requests per host (minimum 450ms spacing) and caps HTML read size at 280 KB.
 * - Uses strict connect/read timeouts and cooperative coroutine cancellation.
 */
class WebEmailCrawler {

    private val robotsCache = ConcurrentHashMap<String, String>()
    private val lastHostRequestMs = ConcurrentHashMap<String, Long>()
    private val hostRateMutex = Mutex()

    suspend fun inspectExternalJobPage(
        jobUrl: String,
        companyName: String,
        verifiedDomain: String = "",
    ): WebsiteDiscoveryResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val safeUrl = normalizeToSafeHttpsOrHttp(jobUrl) ?: return@withContext WebsiteDiscoveryResult(
            failureReason = "Skipped unsafe or non-public application URL."
        )
        // Skip heavy SPA job boards where raw HTML rarely exposes recruitment emails
        val hostLower = runCatching { URI(safeUrl).host.orEmpty().lowercase() }.getOrDefault("")
        if (listOf("linkedin.com", "indeed.com", "naukri.com", "glassdoor.com").any { hostLower.endsWith(it) }) {
            return@withContext WebsiteDiscoveryResult(failureReason = "Skipped authenticated job board HTML.")
        }

        val pageFetch = fetchPublicHtmlWithSafeRedirects(safeUrl).getOrElse { err ->
            return@withContext WebsiteDiscoveryResult(
                failureReason = NetworkSecurityValidator.redactSecrets(err.localizedMessage ?: "Failed to read job page.")
            )
        }
        val effectiveUrl = pageFetch.first
        val html = pageFetch.second

        val candidates = EmailExtractorAndRanker.extractAllValidEmails(html).map { email ->
            EmailExtractorAndRanker.scoreCandidate(
                email = email,
                sourceType = "EXTERNAL_JOB_PAGE",
                sourceField = "externalJobPage",
                sourceUrl = effectiveUrl,
                companyName = companyName,
                verifiedDomain = verifiedDomain,
            )
        }
        val best = EmailExtractorAndRanker.pickBestCandidate(candidates)
        val sameDomainLinks = EmailExtractorAndRanker.extractSameDomainCareersLinks(html, effectiveUrl, maxLinks = 2)
        WebsiteDiscoveryResult(
            bestCandidate = best,
            discoveredCareersUrl = sameDomainLinks.firstOrNull().orEmpty(),
            discoveredWebsiteUrl = EmailExtractorAndRanker.extractOfficialDomain(effectiveUrl).takeIf { it.isNotBlank() }?.let { "https://$it" }.orEmpty(),
            pagesChecked = 1,
        )
    }

    /**
     * Checks an official verified company website and its recruitment/careers/contact paths.
     * Respects `robots.txt` and caps total requests per company to avoid slow crawls or rate limits.
     */
    suspend fun inspectCompanyCareersPages(
        companyWebsiteUrl: String,
        companyName: String,
        maxPagesToCheck: Int = 5,
    ): WebsiteDiscoveryResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val domainMatch = EmailExtractorAndRanker.verifyDomainMatchesCompany(companyWebsiteUrl, companyName)
        if (!domainMatch.matchedCompany) {
            return@withContext WebsiteDiscoveryResult(
                discoveredWebsiteUrl = domainMatch.websiteUrl,
                failureReason = domainMatch.reason,
            )
        }
        val baseUrl = normalizeToSafeHttpsOrHttp(domainMatch.websiteUrl)
            ?: return@withContext WebsiteDiscoveryResult(failureReason = "Blocked non-public website URL.")
        val baseOrigin = runCatching {
            val u = URI(baseUrl)
            "${u.scheme}://${u.host}"
        }.getOrElse { return@withContext WebsiteDiscoveryResult(failureReason = "Invalid company website URL.") }

        val robotsTxt = loadRobotsTxt(baseOrigin)
        val visited = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        val discoveredCareersLinks = mutableListOf<String>()
        val allCandidates = mutableListOf<RankedEmailCandidate>()
        var pagesChecked = 0
        var lastError = ""

        // Queue high-signal paths first, then homepage for discovering custom careers routes
        EmailExtractorAndRanker.DEFAULT_CAREERS_PATHS.forEach { path ->
            queue.add("$baseOrigin$path")
        }
        queue.add("$baseOrigin/")

        while (queue.isNotEmpty() && pagesChecked < maxPagesToCheck) {
            currentCoroutineContext().ensureActive()
            val targetUrl = queue.removeFirst()
            val canonical = targetUrl.trimEnd('/')
            if (!visited.add(canonical)) continue

            val path = runCatching { URI(targetUrl).path.ifBlank { "/" } }.getOrDefault("/")
            if (!EmailExtractorAndRanker.isPathAllowedByRobots(robotsTxt, path)) {
                continue
            }

            val fetched = fetchPublicHtmlWithSafeRedirects(targetUrl)
            pagesChecked++
            val (finalUrl, html) = fetched.getOrElse { err ->
                lastError = NetworkSecurityValidator.redactSecrets(err.localizedMessage ?: "Page unreachable")
                continue
            }

            val isCareersPath = listOf("career", "job", "join", "work-with-us", "hiring", "openings", "talent")
                .any { it in finalUrl.lowercase() }
            if (isCareersPath) {
                discoveredCareersLinks.add(finalUrl)
            }

            val sourceType = if (isCareersPath) "CAREERS_PAGE" else "WEBSITE"
            EmailExtractorAndRanker.extractAllValidEmails(html).forEach { email ->
                allCandidates.add(
                    EmailExtractorAndRanker.scoreCandidate(
                        email = email,
                        sourceType = sourceType,
                        sourceField = path,
                        sourceUrl = finalUrl,
                        companyName = companyName,
                        verifiedDomain = domainMatch.domain,
                    )
                )
            }

            // Stop early as soon as we find a high-confidence recruitment email on a careers page
            val currentBest = EmailExtractorAndRanker.pickBestCandidate(allCandidates)
            if (currentBest != null && currentBest.score >= 88 && currentBest.isExplicitRecruitment) {
                return@withContext WebsiteDiscoveryResult(
                    bestCandidate = currentBest,
                    discoveredCareersUrl = discoveredCareersLinks.firstOrNull().orEmpty().ifBlank { currentBest.sourceUrl },
                    discoveredWebsiteUrl = baseOrigin,
                    pagesChecked = pagesChecked,
                )
            }

            // Follow relevant same-domain careers links found on homepage/nav
            val extraLinks = EmailExtractorAndRanker.extractSameDomainCareersLinks(html, finalUrl, maxLinks = 4)
            extraLinks.forEach { link ->
                if (link.trimEnd('/') !in visited && queue.size < 16) {
                    queue.addFirst(link)
                }
            }
        }

        val best = EmailExtractorAndRanker.pickBestCandidate(allCandidates)
        WebsiteDiscoveryResult(
            bestCandidate = best,
            discoveredCareersUrl = discoveredCareersLinks.firstOrNull().orEmpty(),
            discoveredWebsiteUrl = baseOrigin,
            pagesChecked = pagesChecked,
            failureReason = if (best == null) lastError.ifBlank { "No public recruitment email listed on checked pages." } else "",
        )
    }

    /**
     * Checks domain MX records using Google Public DNS-over-HTTPS (safe on all Android API levels 24+).
     * Returns `true` if MX exists, `false` if definitively absent, or `null` if network check failed.
     */
    suspend fun checkMxRecordViaDoH(domain: String): Boolean? = withContext(Dispatchers.IO) {
        val clean = domain.trim().lowercase().removePrefix("www.")
        if (clean.isBlank() || '.' !in clean || !Regex("""^[a-z0-9.\-]+$""").matches(clean)) return@withContext false
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val endpoint = "https://dns.google/resolve?name=$encoded&type=MX"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/dns-json")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream?.bufferedReader()?.readText().orEmpty()
            val root = JSONObject(body)
            val status = root.optInt("Status", -1)
            val answers = root.optJSONArray("Answer")
            when {
                answers != null && answers.length() > 0 -> true
                status == 3 -> false // NXDOMAIN
                status == 0 -> false // NOERROR with zero MX answers
                else -> null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun loadRobotsTxt(origin: String): String {
        robotsCache[origin]?.let { return it }
        val text = fetchPublicHtmlWithSafeRedirects("$origin/robots.txt", maxBytes = 32_768)
            .map { it.second }
            .getOrDefault("")
        robotsCache[origin] = text
        return text
    }

    /**
     * Fetches a public URL with manual redirect validation (blocking private/loopback/metadata hosts at EVERY hop).
     */
    private suspend fun fetchPublicHtmlWithSafeRedirects(
        startUrl: String,
        maxRedirects: Int = 3,
        maxBytes: Int = 280_000,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects <= maxRedirects) {
            currentCoroutineContext().ensureActive()
            val validatedUri = NetworkSecurityValidator.validatePublicUrlAnyHttpScheme(currentUrl)
                .getOrElse { err -> return@withContext Result.failure(err) }
            val host = validatedUri.host.orEmpty().lowercase()
            applyHostRateLimit(host)

            var conn: HttpURLConnection? = null
            try {
                conn = (validatedUri.toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 7_500
                    readTimeout = 8_500
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "RelayDeskBot/1.0 (+https://relaydesk.app; recruitment contact lookup)")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                }
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location").orEmpty().trim()
                    if (location.isBlank()) {
                        return@withContext Result.failure(Exception("Redirect missing Location header."))
                    }
                    val resolved = validatedUri.resolve(location).toString()
                    currentUrl = resolved
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(Exception("HTTP $code"))
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (contentType.isNotBlank() &&
                    "text/" !in contentType &&
                    "html" !in contentType &&
                    "xml" !in contentType &&
                    "json" !in contentType
                ) {
                    return@withContext Result.failure(Exception("Skipped non-text content ($contentType)."))
                }
                val body = readLimitedUtf8(conn, maxBytes)
                return@withContext Result.success(currentUrl to body)
            } catch (e: Exception) {
                return@withContext Result.failure(
                    Exception(NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Fetch failed"))
                )
            } finally {
                conn?.disconnect()
            }
        }
        Result.failure(Exception("Too many redirects."))
    }

    private suspend fun applyHostRateLimit(host: String) {
        val waitMs = hostRateMutex.withLock {
            val now = System.currentTimeMillis()
            val prev = lastHostRequestMs[host] ?: 0L
            val minSpacing = 450L
            val remaining = (prev + minSpacing - now).coerceAtLeast(0L)
            lastHostRequestMs[host] = now + remaining
            remaining
        }
        if (waitMs > 0L) delay(waitMs)
    }

    private fun readLimitedUtf8(conn: HttpURLConnection, maxBytes: Int): String {
        val input = conn.inputStream ?: return ""
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        input.use { stream ->
            while (total < maxBytes) {
                val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                if (read <= 0) break
                out.write(buffer, 0, read)
                total += read
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun normalizeToSafeHttpsOrHttp(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        val withScheme = when {
            trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true) -> trimmed
            else -> "https://$trimmed"
        }
        return NetworkSecurityValidator.validatePublicUrlAnyHttpScheme(withScheme)
            .map { it.toString() }
            .getOrNull()
    }
}
