package com.example.engine

/**
 * Pure-Kotlin email HTML, CSS, entity, and address sanitizer.
 * Fixes raw `<style>` / `div.zm_*` CSS leaks, collapses excessive HTML table/spacer blank lines,
 * strips Zoho `"Not Provided"` placeholders, and decodes HTML entities (`&lt;`, `&gt;`, `&#39;`, etc.).
 */
object EmailContentSanitizer {

    private val NAMED_ENTITIES = mapOf(
        "lt" to "<",
        "gt" to ">",
        "amp" to "&",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "ensp" to " ",
        "emsp" to " ",
        "thinsp" to " ",
        "rsquo" to "\u2019",
        "lsquo" to "\u2018",
        "rdquo" to "\u201D",
        "ldquo" to "\u201C",
        "ndash" to "\u2013",
        "mdash" to "\u2014",
        "hellip" to "\u2026",
        "bull" to "\u2022",
        "middot" to "\u00B7",
        "copy" to "\u00A9",
        "reg" to "\u00AE",
        "trade" to "\u2122",
        "euro" to "\u20AC",
        "pound" to "\u00A3",
        "yen" to "\u00A5",
        "inr" to "\u20B9",
        "zwnj" to "",
        "zwj" to "",
        "shy" to "",
    )

    private val ENTITY_REGEX = Regex("""&(?:#(\d{1,7})|#x([0-9a-fA-F]{1,6})|([a-zA-Z]{2,12}));""")
    private val HTML_TAG_DETECT_REGEX = Regex("""</?[a-zA-Z!][^>]{0,400}>""")

    // Complete or truncated invisible blocks
    private val COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val TRAILING_COMMENT_REGEX = Regex("""<!--[\s\S]*$""")
    private val HEAD_TAG_REGEX = Regex("""<head\b[^>]*>[\s\S]*?</head>""", RegexOption.IGNORE_CASE)
    private val STYLE_TAG_REGEX = Regex("""<style\b[^>]*>[\s\S]*?</style>""", RegexOption.IGNORE_CASE)
    private val SCRIPT_TAG_REGEX = Regex("""<script\b[^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE)
    private val TITLE_TAG_REGEX = Regex("""<title\b[^>]*>[\s\S]*?</title>""", RegexOption.IGNORE_CASE)
    private val XML_TAG_REGEX = Regex("""<xml\b[^>]*>[\s\S]*?</xml>""", RegexOption.IGNORE_CASE)
    private val NOSCRIPT_TAG_REGEX = Regex("""<noscript\b[^>]*>[\s\S]*?</noscript>""", RegexOption.IGNORE_CASE)
    private val TRUNCATED_HIDDEN_TAG_REGEX = Regex("""<(?:style|head|script|xml|title)\b[^>]*>[\s\S]*$""", RegexOption.IGNORE_CASE)

    private val BR_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HR_REGEX = Regex("""<hr\s*/?>""", RegexOption.IGNORE_CASE)
    private val LI_OPEN_REGEX = Regex("""<li\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val BLOCK_OPEN_REGEX = Regex("""<(?:p|h[1-6]|blockquote)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val BLOCK_CLOSE_PARAGRAPH_REGEX = Regex("""</(?:p|h[1-6]|blockquote|section|article|table|ul|ol)>""", RegexOption.IGNORE_CASE)
    private val BLOCK_CLOSE_LINE_REGEX = Regex("""</(?:div|tr|li|header|footer)>""", RegexOption.IGNORE_CASE)
    private val CELL_CLOSE_REGEX = Regex("""</(?:td|th)>""", RegexOption.IGNORE_CASE)
    private val ANY_TAG_REGEX = Regex("""<[^>]*>""")
    private val TRAILING_TRUNCATED_TAG_REGEX = Regex("""<[a-zA-Z!/][^>]*$""")

    private val ZERO_WIDTH_REGEX = Regex("""[\u200B\u200C\u200D\uFEFF\u034F\u00AD]""")

    // Leaked Zoho CSS parser rules (`div.zm_12345_parse_67890 table { ... }` or `@media ... { ... }`)
    private val CSS_RULE_BLOCK_REGEX = Regex(
        """(?m)(?:^|\n)\s*(?:@(?:media|font-face|supports|keyframes|import)\b[^{]*|div\.zm_[\w-]+[^\{]*|[.#]?[a-zA-Z0-9_\-*\[\]="':, >+~().]{1,140})\s*\{[^{}]*?(?:margin|padding|border|width|height|font-size|font-family|font-weight|color|background|display|line-height|text-decoration|text-align|outline|border-collapse|vertical-align|mso-|!important)[^{}]*\}""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_ZM_CSS_REGEX = Regex("""(?is)(?:^|\n)\s*(?:div\.zm_[\w-]+|@(?:media|font-face)\b)[^\n]*\{[\s\S]*$""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")

    fun decodeHtmlEntities(raw: String): String {
        if (raw.isBlank() || '&' !in raw) return raw
        var current = raw
        // Run up to 2 passes for double-encoded API strings (e.g. `&amp;lt;`)
        repeat(2) {
            val decoded = ENTITY_REGEX.replace(current) { match ->
                val dec = match.groupValues[1]
                val hex = match.groupValues[2]
                val named = match.groupValues[3]
                when {
                    dec.isNotEmpty() -> {
                        val cp = dec.toIntOrNull()
                        if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else match.value
                    }
                    hex.isNotEmpty() -> {
                        val cp = hex.toIntOrNull(16)
                        if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else match.value
                    }
                    named.isNotEmpty() -> NAMED_ENTITIES[named.lowercase()] ?: match.value
                    else -> match.value
                }
            }
            if (decoded == current) return decoded
            current = decoded
        }
        return current
    }

    fun cleanAddressField(raw: String): String {
        val decoded = decodeHtmlEntities(raw)
            .replace(ZERO_WIDTH_REGEX, "")
            .replace('\u00A0', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (decoded.isBlank() || isPlaceholderAddress(decoded)) return ""

        val cleanedParts = decoded.split(",")
            .mapNotNull { part ->
                val p = part.trim()
                if (p.isBlank() || isPlaceholderAddress(p)) return@mapNotNull null
                if (p.startsWith("<") && p.endsWith(">")) {
                    p.removePrefix("<").removeSuffix(">").trim()
                } else {
                    p
                }
            }
        return cleanedParts.joinToString(", ")
    }

    fun extractRawEmail(rawAddress: String): String {
        val clean = cleanAddressField(rawAddress)
        if (clean.isBlank()) return ""
        val inAngles = if ('<' in clean && '>' in clean) {
            clean.substringAfter('<').substringBefore('>').trim()
        } else {
            clean
        }
        return EMAIL_REGEX.find(inAngles)?.value ?: EMAIL_REGEX.find(clean)?.value ?: inAngles
    }

    fun senderDisplayName(rawAddress: String): String {
        val clean = cleanAddressField(rawAddress)
        if (clean.isBlank()) return "Unknown Sender"
        val beforeAngle = clean.substringBefore('<').trim().trim('"', '\'')
        if (beforeAngle.isNotBlank() && '@' !in beforeAngle) {
            return beforeAngle
        }
        val email = extractRawEmail(clean)
        val local = email.substringBefore('@').trim('<', '>', '"', '\'')
        return local.replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { c -> c.uppercase() } }
            .ifBlank { email.ifBlank { "Unknown Sender" } }
    }

    fun senderInitials(rawAddress: String): String {
        val name = senderDisplayName(rawAddress)
        val words = name.split(' ')
            .map { word -> word.filter { it.isLetterOrDigit() } }
            .filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "?"
        }
    }

    fun cleanHtmlToReadableText(raw: String): String {
        if (raw.isBlank()) return ""

        var text = raw.replace("\r\n", "\n").replace('\r', '\n')

        // Remove invisible comments and head/style/script/xml blocks (plus truncated versions)
        text = COMMENT_REGEX.replace(text, " ")
        text = TRAILING_COMMENT_REGEX.replace(text, " ")
        text = HEAD_TAG_REGEX.replace(text, " ")
        text = STYLE_TAG_REGEX.replace(text, " ")
        text = SCRIPT_TAG_REGEX.replace(text, " ")
        text = TITLE_TAG_REGEX.replace(text, " ")
        text = XML_TAG_REGEX.replace(text, " ")
        text = NOSCRIPT_TAG_REGEX.replace(text, " ")
        text = TRUNCATED_HIDDEN_TAG_REGEX.replace(text, " ")

        val containsHtml = HTML_TAG_DETECT_REGEX.containsMatchIn(text) || text.trimStart().startsWith("<")
        if (containsHtml) {
            // Collapse HTML source newlines/tabs/indentation first (just like HTML rendering),
            // so `<table>\n  <tr>\n    <td>...` does not emit 8-12 blank lines!
            text = text.replace(Regex("""[\n\t ]+"""), " ")
            text = BR_REGEX.replace(text, "\n")
            text = HR_REGEX.replace(text, "\n\n")
            text = LI_OPEN_REGEX.replace(text, "\n• ")
            text = BLOCK_OPEN_REGEX.replace(text, "\n\n")
            text = BLOCK_CLOSE_PARAGRAPH_REGEX.replace(text, "\n\n")
            text = BLOCK_CLOSE_LINE_REGEX.replace(text, "\n")
            text = CELL_CLOSE_REGEX.replace(text, " ")
            text = ANY_TAG_REGEX.replace(text, " ")
            text = TRAILING_TRUNCATED_TAG_REGEX.replace(text, "")
        }

        text = decodeHtmlEntities(text)
            .replace('\u00A0', ' ')
            .replace(ZERO_WIDTH_REGEX, "")

        // Remove any residual CSS blocks (e.g., Zoho `div.zm_*` or truncated summary CSS)
        repeat(2) {
            text = CSS_RULE_BLOCK_REGEX.replace(text, "\n")
        }
        text = TRAILING_ZM_CSS_REGEX.replace(text, "")

        // Trim every line and collapse multiple blank lines to at most 1 blank line (\n\n)
        val normalizedLines = text.lineSequence()
            .map { line -> line.replace(Regex("""[ \t]+"""), " ").trim() }
            .toList()

        val result = StringBuilder()
        var pendingBlank = false
        for (line in normalizedLines) {
            if (line.isEmpty()) {
                if (result.isNotEmpty()) pendingBlank = true
            } else {
                if (result.isNotEmpty()) {
                    result.append(if (pendingBlank) "\n\n" else "\n")
                }
                result.append(line)
                pendingBlank = false
            }
        }
        return result.toString().trim()
    }

    private fun isPlaceholderAddress(value: String): Boolean {
        val lower = value.trim().trim('"', '\'', '<', '>').lowercase()
        return lower in setOf("not provided", "null", "none", "n/a", "-", "unknown")
    }
}
