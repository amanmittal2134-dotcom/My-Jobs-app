package com.example.security

import java.net.InetAddress
import java.net.URI

/**
 * Centralized network, URL, protocol, and secret-redaction safeguards for RelayDesk.
 * Blocks cleartext endpoints, internal/loopback/metadata targets, unsafe Android intent schemes,
 * CRLF protocol injection, path traversal in model identifiers, and credential leakage in logs.
 */
object NetworkSecurityValidator {

    private val SAFE_MODEL_REGEX = Regex("""^[a-zA-Z0-9._:/\-]{1,128}$""")
    private val SAFE_HOST_REGEX = Regex("""^[a-zA-Z0-9.\-]{1,253}$""")

    private val BLOCKED_HOSTNAMES = setOf(
        "localhost",
        "localhost.localdomain",
        "ip6-localhost",
        "ip6-loopback",
        "metadata.google.internal",
        "metadata",
    )

    private val BLOCKED_HOST_SUFFIXES = listOf(
        ".localhost",
        ".local",
        ".internal",
        ".home.arpa",
    )

    private val SECRET_REDACTION_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)(Bearer\s+)[A-Za-z0-9._\-~+/=]{6,}""") to "$1[REDACTED]",
        Regex("""(?i)(Zoho-oauthtoken\s+)[A-Za-z0-9._\-~+/=]{6,}""") to "$1[REDACTED]",
        Regex("""(?i)((?:[?&]|\b)(?:api_?key|key|token|access_token|refresh_token|client_secret)=)[^&\s]+""") to "$1[REDACTED]",
        Regex("""apify_api_[A-Za-z0-9]{8,}""") to "apify_api_[REDACTED]",
        Regex("""AIza[0-9A-Za-z\-_]{12,}""") to "AIza[REDACTED]",
        Regex("""sk-[A-Za-z0-9\-_]{16,}""") to "sk-[REDACTED]",
    )

    /**
     * Validates an outbound HTTPS URL for API providers and webhooks.
     * Blocks non-HTTPS schemes, embedded credentials, loopback/private/link-local/metadata IPs,
     * and DNS names that resolve to non-public addresses.
     */
    fun validatePublicHttpsUrl(rawUrl: String, resolveDns: Boolean = true): Result<URI> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Endpoint URL cannot be blank."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS URL."))
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only secure https:// endpoints are allowed."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URLs with embedded credentials are not allowed."))
        }
        val host = uri.host?.trim()?.lowercase().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("Endpoint URL is missing a valid hostname."))
        }
        validatePublicHost(host, resolveDns = resolveDns).onFailure {
            return Result.failure(it)
        }
        return Result.success(uri)
    }

    /**
     * Validates an external hostname (e.g., SMTP/IMAP host or HTTPS endpoint host)
     * to block loopback, private LAN, link-local, and cloud metadata targets.
     */
    fun validatePublicHost(rawHost: String, resolveDns: Boolean = true): Result<String> {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (host.isBlank() || host.any { it.isISOControl() || it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Host contains invalid characters."))
        }
        if (host in BLOCKED_HOSTNAMES || BLOCKED_HOST_SUFFIXES.any { host.endsWith(it) }) {
            return Result.failure(IllegalArgumentException("Local or private network hosts are blocked for security."))
        }
        if (isBlockedIpLiteral(host)) {
            return Result.failure(IllegalArgumentException("Loopback, private, or link-local IP addresses are blocked for security."))
        }
        if (!SAFE_HOST_REGEX.matches(host) && !host.contains(':')) {
            return Result.failure(IllegalArgumentException("Host format is invalid."))
        }
        if (resolveDns) {
            val addresses = try {
                InetAddress.getAllByName(host)
            } catch (_: Exception) {
                return Result.failure(IllegalArgumentException("Unable to resolve host: $host"))
            }
            if (addresses.isEmpty() || addresses.any { isNonPublicAddress(it) }) {
                return Result.failure(IllegalArgumentException("Host resolves to a restricted local or private IP address."))
            }
        }
        return Result.success(host)
    }

    /**
     * Validates an http:// or https:// URL strictly on a public non-private host for safe manual redirect following.
     */
    fun validatePublicUrlAnyHttpScheme(rawUrl: String, resolveDns: Boolean = true): Result<URI> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Endpoint URL cannot be blank."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Malformed URL format."))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("Only http:// or https:// URLs are allowed."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URLs with embedded credentials are not allowed."))
        }
        val host = uri.host?.trim()?.lowercase().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("URL is missing a valid hostname."))
        }
        return validatePublicHost(host, resolveDns = resolveDns).map { uri }
    }

    /**
     * Checks that a scraped or external URL is safe to open in a browser via Intent.ACTION_VIEW.
     * Strictly allows http:// and https:// with a public host; blocks intent://, file://,
     * content://, tel:, sms:, javascript:, data:, and local/private targets.
     */
    fun isSafeBrowserUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        if (!uri.userInfo.isNullOrBlank()) return false
        val host = uri.host?.trim()?.lowercase() ?: return false
        if (host.isBlank()) return false
        return validatePublicHost(host, resolveDns = false).isSuccess
    }

    /**
     * Normalizes user-typed AI model inputs (e.g. `"Gemini 3.5 Flash Lite"` or `"models/gemini-2.5-flash"`)
     * into canonical API model IDs (`"gemini-3.5-flash-lite"` / `"gemini-2.5-flash"`).
     */
    fun normalizeModelIdentifier(rawModel: String, providerType: String = ""): String {
        var clean = rawModel.trim().trim('"', '\'', '`')
        if (clean.isBlank()) return ""

        if (providerType.equals("GEMINI_API", ignoreCase = true) ||
            clean.startsWith("models/", ignoreCase = true)
        ) {
            clean = clean.removePrefix("models/").removePrefix("MODELS/").trim()
        }

        // Convert human display names with spaces (e.g. "Gemini 3.5 Flash Lite") to kebab-case API IDs
        if (clean.any { it.isWhitespace() }) {
            clean = clean.replace(Regex("""\s+"""), "-").lowercase()
        }
        return clean
    }

    /**
     * Validates an AI model name interpolated into an HTTPS endpoint path.
     */
    fun validateModelIdentifier(rawModel: String): Result<String> {
        val clean = normalizeModelIdentifier(rawModel)
        if (clean.isBlank() || clean.contains("..") || !SAFE_MODEL_REGEX.matches(clean)) {
            return Result.failure(IllegalArgumentException("Invalid AI model name. Use an ID like gemini-2.5-flash (no spaces)."))
        }
        return Result.success(clean)
    }

    /**
     * Strips CR, LF, NUL, and other control characters to prevent SMTP/IMAP command and header injection.
     */
    fun sanitizeHeaderOrProtocolValue(raw: String): String =
        raw.replace("\r", "")
            .replace("\n", "")
            .filterNot { it.isISOControl() }
            .trim()

    /**
     * Redacts API keys, bearer tokens, OAuth tokens, and secret query parameters from text before logging/UI display.
     */
    fun redactSecrets(text: String): String {
        var result = text
        for ((regex, replacement) in SECRET_REDACTION_RULES) {
            result = regex.replace(result, replacement)
        }
        return result
    }

    private fun isBlockedIpLiteral(host: String): Boolean {
        // IPv4 literal check
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return isRestrictedIpv4(a, b)
        }
        // Decimal/octal/hex single-integer IPv4 obfuscation (e.g. 2130706433 or 0x7f000001)
        if (host.startsWith("0x") || host.all { it.isDigit() }) {
            return true
        }
        // IPv6 literal check
        if (':' in host) {
            val lower = host.lowercase()
            if (lower == "::1" || lower == "::" || lower == "0:0:0:0:0:0:0:1" || lower == "0:0:0:0:0:0:0:0") return true
            if (lower.startsWith("fc") || lower.startsWith("fd")) return true // Unique local IPv6
            if (lower.startsWith("fe8") || lower.startsWith("fe9") || lower.startsWith("fea") || lower.startsWith("feb")) return true // Link-local IPv6
            if (lower.startsWith("ff")) return true // Multicast IPv6
            if (lower.startsWith("::ffff:")) {
                val mapped = lower.removePrefix("::ffff:")
                return isBlockedIpLiteral(mapped)
            }
            return try {
                val addr = InetAddress.getByName(host)
                isNonPublicAddress(addr)
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    private fun isNonPublicAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xFF
            val b = bytes[1].toInt() and 0xFF
            return isRestrictedIpv4(a, b)
        }
        if (bytes.size == 16) {
            val first = bytes[0].toInt() and 0xFF
            if ((first and 0xFE) == 0xFC) return true // fc00::/7 Unique local
        }
        return false
    }

    private fun isRestrictedIpv4(a: Int, b: Int): Boolean = when {
        a == 0 -> true // 0.0.0.0/8
        a == 10 -> true // 10.0.0.0/8 RFC1918
        a == 100 && b in 64..127 -> true // 100.64.0.0/10 CGNAT
        a == 127 -> true // 127.0.0.0/8 loopback
        a == 169 && b == 254 -> true // 169.254.0.0/16 link-local & cloud metadata
        a == 172 && b in 16..31 -> true // 172.16.0.0/12 RFC1918
        a == 192 && b == 168 -> true // 192.168.0.0/16 RFC1918
        a == 192 && b == 0 -> true // 192.0.0.0/16 IETF protocol/TEST-NET
        a >= 224 -> true // Multicast / reserved
        else -> false
    }
}
