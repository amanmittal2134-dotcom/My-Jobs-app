package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

data class LoadedPdfResume(
    val fileName: String,
    val mimeType: String,
    val isPdf: Boolean,
    val bytes: ByteArray,
    val extractedText: String,
    val base64ForCloud: String,
)

/**
 * Zero-permission SAF document & PDF extractor for Resume Vault and AI Trainer.
 * Supports:
 * - PDFs with FlateDecode / raw deflate / ASCII85 streams, ToUnicode CMaps (bfchar & bfrange),
 *   BT..ET text blocks, Tj / TJ / ' / " operators, literal & hex strings, plus Android PdfRenderer bitmaps.
 * - Plain text / Markdown / JSON / CSV / XML / code files with automatic UTF-8 / UTF-16LE / UTF-16BE /
 *   BOM / Windows-1252 charset detection.
 * - DOCX / ODT XML documents via bounded ZipInputStream extraction.
 * - RTF & HTML documents via clean tag/control stripping.
 */
object PdfResumeExtractor {

    private const val MAX_CLOUD_PDF_BYTES = 500_000 // ~666KB Base64 stays safely under Firestore 1MB doc limit
    private const val MAX_PDF_BYTES = 15_000_000
    private const val MAX_ZIP_ENTRY_BYTES = 4_000_000

    suspend fun readFromUri(context: Context, uri: Uri): Result<LoadedPdfResume> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveDisplayName(context, uri) ?: "Resume_${System.currentTimeMillis()}.pdf"
            val mime = context.contentResolver.getType(uri).orEmpty()
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, MAX_PDF_BYTES)
            } ?: return@withContext Result.failure(Exception("Could not open selected document."))
            if (bytes.isEmpty()) {
                return@withContext Result.failure(Exception("Selected file is empty."))
            }

            val isPdf = isPdfHeader(bytes) ||
                mime.contains("pdf", ignoreCase = true) ||
                fileName.endsWith(".pdf", ignoreCase = true)

            if (isPdf && !isPdfHeader(bytes)) {
                return@withContext Result.failure(Exception("Selected PDF file appears damaged or encrypted."))
            }

            // Persist local copy for reliable email attachment & AI re-reading even when PDF is >500KB
            if (isPdf) {
                saveLocalResumeCopy(context, fileName, bytes)
            }

            val text = extractDocumentText(bytes = bytes, fileName = fileName, mimeType = mime)
            val b64 = if (isPdf && bytes.size <= MAX_CLOUD_PDF_BYTES) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else ""

            Result.success(
                LoadedPdfResume(
                    fileName = fileName,
                    mimeType = mime.ifBlank { if (isPdf) "application/pdf" else "text/plain" },
                    isPdf = isPdf,
                    bytes = bytes,
                    extractedText = text,
                    base64ForCloud = b64,
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("Failed to read file: ${e.localizedMessage ?: "unknown error"}"))
        }
    }

    fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("File exceeds the ${maxBytes / 1_000_000} MB limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    fun isPdfHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        // Allow small leading whitespace/junk before %PDF- (some generators prepend a BOM/newline)
        val searchLimit = minOf(bytes.size - 5, 64)
        for (i in 0..searchLimit) {
            if (bytes[i] == '%'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'D'.code.toByte() &&
                bytes[i + 3] == 'F'.code.toByte() &&
                bytes[i + 4] == '-'.code.toByte()
            ) {
                return true
            }
        }
        return false
    }

    fun isZipHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte()) &&
            (bytes[3] == 0x04.toByte() || bytes[3] == 0x06.toByte())

    /**
     * Renders up to [maxPages] pages of a PDF to crisp white-background Bitmaps using Android's
     * built-in PdfRenderer so vision-capable AI models can read scanned or custom-font PDFs.
     */
    suspend fun renderPdfPagesToBitmaps(
        context: Context,
        pdfBytes: ByteArray,
        maxPages: Int = 3,
        targetWidthPx: Int = 1240,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (!isPdfHeader(pdfBytes)) return@withContext emptyList()
        val tempFile = File.createTempFile("rd_pdf_render_", ".pdf", context.cacheDir)
        try {
            tempFile.writeBytes(pdfBytes)
            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages.coerceIn(1, 5))
                    buildList {
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val srcW = page.width.coerceAtLeast(1)
                                val srcH = page.height.coerceAtLeast(1)
                                val scale = (targetWidthPx.toFloat() / srcW.toFloat()).coerceIn(0.8f, 2.5f)
                                val bmpW = (srcW * scale).toInt().coerceIn(320, 1600)
                                val bmpH = (srcH * scale).toInt().coerceIn(320, 2400)
                                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                Canvas(bitmap).drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                add(bitmap)
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun bitmapToJpegBase64(bitmap: Bitmap, quality: Int = 82): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Unified document text extractor supporting PDF, DOCX, ODT, RTF, HTML, and any TXT/MD/JSON/CSV file
     * (including UTF-16LE/BE Windows Notepad files and BOM-prefixed files).
     */
    fun extractDocumentText(
        bytes: ByteArray,
        fileName: String = "",
        mimeType: String = "",
    ): String {
        if (bytes.isEmpty()) return ""
        val lowerName = fileName.lowercase()
        val lowerMime = mimeType.lowercase()

        // 1. PDF
        if (isPdfHeader(bytes) || lowerName.endsWith(".pdf") || lowerMime.contains("pdf")) {
            return extractReadableTextFromPdf(bytes)
        }

        // 2. DOCX / ODT (OpenXML ZIP containers)
        if (isZipHeader(bytes) && (
                lowerName.endsWith(".docx") ||
                    lowerName.endsWith(".odt") ||
                    lowerMime.contains("wordprocessingml") ||
                    lowerMime.contains("opendocument.text")
                )
        ) {
            val xmlExtracted = extractTextFromZipDocument(bytes)
            if (xmlExtracted.isNotBlank()) return xmlExtracted.take(24_000)
        }

        // 3. Plain / structured text decoding with automatic UTF-8 / UTF-16 / BOM detection
        val decoded = decodeTextBytes(bytes)

        // 4. RTF
        if (lowerName.endsWith(".rtf") || lowerMime.contains("rtf") || decoded.trimStart().startsWith("{\\rtf")) {
            return stripRtfToPlainText(decoded).take(24_000)
        }

        // 5. HTML / HTM
        if (lowerName.endsWith(".html") || lowerName.endsWith(".htm") || lowerMime.contains("text/html")) {
            return stripHtmlToPlainText(decoded).take(24_000)
        }

        return decoded
            .replace("\uFEFF", "")
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
            .take(24_000)
    }

    /**
     * Smart charset decoder that accurately handles UTF-8 (with or without BOM),
     * UTF-16LE / UTF-16BE (with or without BOM — common on Windows Notepad .txt files),
     * and falls back cleanly to Windows-1252 / ISO-8859-1.
     */
    fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""

        // BOM checks
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }

        // Heuristic BOM-less UTF-16 detection (e.g. "A\0m\0a\0n\0")
        val sampleLen = minOf(bytes.size, 256)
        if (sampleLen >= 8) {
            var evenZeros = 0
            var oddZeros = 0
            for (i in 0 until sampleLen) {
                if (bytes[i] == 0.toByte()) {
                    if (i % 2 == 0) evenZeros++ else oddZeros++
                }
            }
            val half = sampleLen / 2
            if (oddZeros > half * 0.45 && evenZeros < half * 0.15) {
                return String(bytes, Charsets.UTF_16LE)
            }
            if (evenZeros > half * 0.45 && oddZeros < half * 0.15) {
                return String(bytes, Charsets.UTF_16BE)
            }
        }

        // Strict UTF-8 check first, then Windows-1252 / ISO-8859-1 fallback
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            val fallbackCharset = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
            String(bytes, fallbackCharset)
        }
    }

    private fun extractTextFromZipDocument(bytes: ByteArray): String {
        val sb = StringBuilder()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase()
                    val isTargetXml = !entry.isDirectory && (
                        name == "word/document.xml" ||
                            name.startsWith("word/header") ||
                            name.startsWith("word/footer") ||
                            name == "content.xml"
                        )
                    if (isTargetXml) {
                        val xmlBytes = readBoundedBytes(zis, MAX_ZIP_ENTRY_BYTES)
                        val xml = decodeTextBytes(xmlBytes)
                        val plain = xml
                            .replace(Regex("""<w:tab\b[^>]*/?>"""), "\t")
                            .replace(Regex("""<w:br\b[^>]*/?>"""), "\n")
                            .replace(Regex("""</w:p>|</w:tr>|</text:p>|</text:h>"""), "\n")
                            .replace(Regex("""</w:tc>"""), "  ")
                            .replace(Regex("""<[^>]+>"""), "")
                        sb.append(decodeXmlEntities(plain)).append('\n')
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            // Best-effort extraction
        }
        return sb.toString()
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun stripRtfToPlainText(rtf: String): String {
        val cleaned = rtf
            .replace(Regex("""\\'(?:[0-9a-fA-F]{2})""")) { m ->
                val code = m.value.drop(2).toIntOrNull(16)
                if (code != null && code in 32..255) code.toChar().toString() else " "
            }
            .replace(Regex("""\\(?:par|line)\b\s?"""), "\n")
            .replace(Regex("""\\tab\b\s?"""), "\t")
            .replace(Regex("""\{\\\*[^{}]*\}"""), " ")
            .replace(Regex("""\\[a-zA-Z]+-?\d*\s?"""), " ")
            .replace("{", "")
            .replace("}", "")
        return cleaned
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun stripHtmlToPlainText(html: String): String {
        val noScripts = html
            .replace(Regex("""<(script|style)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<br\s*/?>|</p>|</div>|</li>|</tr>|</h[1-6]>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), " ")
        return decodeXmlEntities(noScripts)
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun decodeXmlEntities(text: String): String {
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace(Regex("""&#(\d+);""")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
            }
            .replace(Regex("""&#x([0-9a-fA-F]+);""")) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: ""
            }
    }

    fun getResumeBytes(context: Context, fileName: String, cloudBase64: String): ByteArray? {
        val localFile = safeResumeFile(context, fileName) ?: return null
        if (localFile.exists() && localFile.length() in 1..MAX_PDF_BYTES) {
            return localFile.readBytes()
        }
        if (cloudBase64.isNotBlank()) {
            return try {
                val decoded = Base64.decode(cloudBase64, Base64.NO_WRAP)
                if (decoded.size <= MAX_PDF_BYTES && isPdfHeader(decoded)) {
                    saveLocalResumeCopy(context, fileName, decoded)
                    decoded
                } else null
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun saveLocalResumeCopy(context: Context, fileName: String, bytes: ByteArray) {
        try {
            val f = safeResumeFile(context, fileName) ?: return
            f.writeBytes(bytes)
        } catch (_: Exception) {
            // Non-fatal
        }
    }

    private fun safeResumeFile(context: Context, fileName: String): File? {
        val baseDir = resumeDir(context)
        val candidate = File(baseDir, sanitizeFileName(fileName))
        val baseCanonical = baseDir.canonicalPath
        val targetCanonical = candidate.canonicalPath
        return if (targetCanonical.startsWith(baseCanonical + File.separator)) candidate else null
    }

    private fun resumeDir(context: Context): File =
        File(context.filesDir, "resumes").apply { if (!exists()) mkdirs() }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("""[^a-zA-Z0-9._\-]"""), "_")
            .replace("..", "_")
            .take(120)
            .ifBlank { "resume.pdf" }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Extracts clean readable text from uncompressed, FlateDecode, and ASCII85Decode PDF streams.
     * Supports ToUnicode CMaps (`beginbfchar` / `beginbfrange`), `BT .. ET` blocks,
     * literal `(...)` strings with octal/backslash escapes, hex `<...>` CID/UTF-16 strings,
     * and `TJ` kerning word breaks.
     *
     * Returns `""` if the PDF uses unmapped custom font encodings or scanned images so callers
     * can automatically route the raw PDF / rendered pages to multimodal AI instead of sending gibberish.
     */
    fun extractReadableTextFromPdf(bytes: ByteArray): String {
        if (!isPdfHeader(bytes)) return ""
        val rawLatin = String(bytes, Charsets.ISO_8859_1)

        // 1. Decompress all PDF streams once so we can gather ToUnicode CMaps first, then text streams
        val decodedStreams = ArrayList<String>()
        val cmap = PdfToUnicodeCMap()

        var searchIdx = 0
        while (searchIdx < rawLatin.length) {
            val streamPos = rawLatin.indexOf("stream", searchIdx)
            if (streamPos < 0) break
            // Verify token boundary before "stream" (avoid matching "endstream")
            if (streamPos > 0 && rawLatin[streamPos - 1].isLetter()) {
                searchIdx = streamPos + 6
                continue
            }
            var dataStart = streamPos + 6
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\r') dataStart++
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\n') {
                dataStart++
            } else {
                searchIdx = streamPos + 6
                continue
            }
            val endPos = rawLatin.indexOf("endstream", dataStart)
            if (endPos < 0) break

            var dataEnd = endPos
            while (dataEnd > dataStart && (rawLatin[dataEnd - 1] == '\n' || rawLatin[dataEnd - 1] == '\r')) {
                dataEnd--
            }
            searchIdx = endPos + 9

            if (dataEnd <= dataStart) continue
            val sliceLen = dataEnd - dataStart
            if (sliceLen > 2_000_000) continue

            // Check preceding dictionary snippet for ASCII85Decode
            val dictSnippet = rawLatin.substring((streamPos - 260).coerceAtLeast(0), streamPos)
            val streamBytes = bytes.copyOfRange(dataStart, dataEnd)
            val preDecoded = if (dictSnippet.contains("ASCII85Decode")) {
                decodeAscii85(streamBytes) ?: streamBytes
            } else {
                streamBytes
            }
            val inflated = tryInflate(preDecoded)
            val content = if (inflated != null) {
                String(inflated, Charsets.ISO_8859_1)
            } else {
                String(preDecoded, Charsets.ISO_8859_1)
            }

            if (content.contains("beginbfchar") || content.contains("beginbfrange")) {
                cmap.parseFrom(content)
            }
            if (content.contains("BT") && (content.contains("Tj") || content.contains("TJ") || content.contains("'") || content.contains("\""))) {
                decodedStreams.add(content)
            }
            if (decodedStreams.size >= 80) break
        }

        // Also check uncompressed top-level CMaps or BT..ET blocks if streams were sparse
        if (rawLatin.contains("beginbfchar") || rawLatin.contains("beginbfrange")) {
            cmap.parseFrom(rawLatin)
        }

        val out = StringBuilder()
        for (streamText in decodedStreams) {
            extractBtEtBlocks(streamText, cmap, out)
            if (out.length > 24_000) break
        }

        if (out.length < 40 && rawLatin.contains("BT")) {
            extractBtEtBlocks(rawLatin, cmap, out)
        }

        val cleaned = normalizeExtractedPdfText(out.toString())
        return if (isReadableExtractedText(cleaned)) cleaned.take(24_000) else ""
    }

    /**
     * Heuristic readability guard that rejects binary/corrupted glyph streams (e.g. Canva/Figma
     * subsetted CID fonts lacking ToUnicode tables) so callers never feed gibberish to the AI.
     */
    fun isReadableExtractedText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 24) return false

        var lettersOrDigits = 0
        var weirdChars = 0
        var totalNonSpace = 0
        for (ch in trimmed) {
            if (ch.isWhitespace()) continue
            totalNonSpace++
            when {
                ch.isLetterOrDigit() -> lettersOrDigits++
                ch in ".,;:!?@#%&*()-_+=/\\'\"[]{}|•·–—$€£₹°" -> Unit
                else -> weirdChars++
            }
        }
        if (totalNonSpace < 18) return false

        val weirdRatio = weirdChars.toDouble() / totalNonSpace.toDouble()
        val alnumRatio = lettersOrDigits.toDouble() / totalNonSpace.toDouble()
        if (weirdRatio > 0.16 || alnumRatio < 0.48) return false

        // Ensure there are genuine multi-letter words (not isolated random characters)
        val words = trimmed.split(Regex("""\s+"""))
        val realWords = words.count { w ->
            val alphaOnly = w.filter { it.isLetter() }
            alphaOnly.length >= 3 && alphaOnly.any { it.lowercaseChar() in "aeiouy" }
        }
        if (realWords < 3) return false
        if (words.size >= 15 && realWords.toDouble() / words.size.toDouble() < 0.22) return false
        return true
    }

    private fun normalizeExtractedPdfText(raw: String): String {
        return raw
            .replace("\u0000", "")
            .replace(Regex("""[ \t]+"""), " ")
            .replace(Regex(""" *\n *"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private class PdfToUnicodeCMap {
        private val map1Byte = HashMap<Int, String>()
        private val map2Byte = HashMap<Int, String>()

        val isEmpty: Boolean get() = map1Byte.isEmpty() && map2Byte.isEmpty()

        fun parseFrom(content: String) {
            // beginbfchar ... endbfchar
            val bfCharBlockRegex = Regex("""beginbfchar(.*?)endbfchar""", setOf(RegexOption.DOT_MATCHES_ALL))
            val pairRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
            for (block in bfCharBlockRegex.findAll(content)) {
                for (m in pairRegex.findAll(block.groupValues[1])) {
                    val srcHex = m.groupValues[1]
                    val dstHex = m.groupValues[2]
                    val srcCode = srcHex.toIntOrNull(16) ?: continue
                    val decoded = decodeUtf16BeHex(dstHex)
                    if (decoded.isEmpty()) continue
                    if (srcHex.length <= 2) map1Byte[srcCode] = decoded else map2Byte[srcCode] = decoded
                }
            }

            // beginbfrange ... endbfrange
            val bfRangeBlockRegex = Regex("""beginbfrange(.*?)endbfrange""", setOf(RegexOption.DOT_MATCHES_ALL))
            val rangeLineRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>\s*(?:<([0-9A-Fa-f]+)>|\[([^\]]+)])""")
            for (block in bfRangeBlockRegex.findAll(content)) {
                for (m in rangeLineRegex.findAll(block.groupValues[1])) {
                    val startHex = m.groupValues[1]
                    val endHex = m.groupValues[2]
                    val startCode = startHex.toIntOrNull(16) ?: continue
                    val endCode = endHex.toIntOrNull(16) ?: continue
                    if (endCode < startCode || endCode - startCode > 512) continue
                    val targetMap = if (startHex.length <= 2) map1Byte else map2Byte

                    val singleDst = m.groupValues[3]
                    val arrayDst = m.groupValues[4]
                    if (singleDst.isNotBlank()) {
                        val baseUnicode = singleDst.toIntOrNull(16) ?: continue
                        for (offset in 0..(endCode - startCode)) {
                            val cp = baseUnicode + offset
                            if (Character.isValidCodePoint(cp)) {
                                targetMap[startCode + offset] = String(Character.toChars(cp))
                            }
                        }
                    } else if (arrayDst.isNotBlank()) {
                        val entries = Regex("""<([0-9A-Fa-f]+)>""").findAll(arrayDst).toList()
                        for ((offset, entry) in entries.withIndex()) {
                            val code = startCode + offset
                            if (code > endCode) break
                            val decoded = decodeUtf16BeHex(entry.groupValues[1])
                            if (decoded.isNotEmpty()) targetMap[code] = decoded
                        }
                    }
                }
            }
        }

        fun decodeHexString(hexRaw: String): String {
            val clean = hexRaw.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            if (clean.isEmpty()) return ""
            val padded = if (clean.length % 2 == 1) "${clean}0" else clean

            // 1. Direct UTF-16BE BOM inside hex string
            if (padded.length >= 4 && padded.startsWith("FEFF", ignoreCase = true)) {
                return decodeUtf16BeHex(padded.drop(4))
            }

            // 2. Try 2-byte ToUnicode CMap lookup (standard for Identity-H / Google Docs / Word / Canva)
            if (map2Byte.isNotEmpty() && padded.length % 4 == 0) {
                val sb = StringBuilder()
                var matched = 0
                val units = padded.length / 4
                var i = 0
                while (i < padded.length) {
                    val code = padded.substring(i, i + 4).toIntOrNull(16) ?: 0
                    val mapped = map2Byte[code]
                    if (mapped != null) {
                        sb.append(mapped)
                        matched++
                    } else if (code in 0x20..0x7E) {
                        sb.append(code.toChar())
                    }
                    i += 4
                }
                if (matched > 0 && matched * 2 >= units) return sb.toString()
            }

            // 3. Try 1-byte ToUnicode CMap lookup
            if (map1Byte.isNotEmpty()) {
                val sb = StringBuilder()
                var matched = 0
                val units = padded.length / 2
                var i = 0
                while (i < padded.length) {
                    val code = padded.substring(i, i + 2).toIntOrNull(16) ?: 0
                    val mapped = map1Byte[code]
                    if (mapped != null) {
                        sb.append(mapped)
                        matched++
                    } else if (code in 0x20..0x7E) {
                        sb.append(code.toChar())
                    }
                    i += 2
                }
                if (matched > 0 && matched * 2 >= units) return sb.toString()
            }

            // 4. Heuristic UTF-16BE (e.g. 0041 006D 0061 006E -> "Aman")
            if (padded.length >= 4 && padded.length % 4 == 0) {
                var zeroHighBytes = 0
                val pairs = padded.length / 4
                for (idx in 0 until pairs) {
                    if (padded[idx * 4] == '0' && padded[idx * 4 + 1] == '0') zeroHighBytes++
                }
                if (zeroHighBytes * 2 >= pairs) {
                    return decodeUtf16BeHex(padded)
                }
            }

            // 5. Fallback 1-byte ASCII/WinAnsi
            val sb = StringBuilder()
            var i = 0
            while (i < padded.length) {
                val b = padded.substring(i, i + 2).toIntOrNull(16) ?: 0
                if (b in 0x20..0x7E || b == 0x09 || b == 0x0A) sb.append(b.toChar())
                i += 2
            }
            return sb.toString()
        }

        fun decodeLiteralBytes(rawBytes: ByteArray): String {
            if (rawBytes.isEmpty()) return ""
            // Check UTF-16BE BOM
            if (rawBytes.size >= 2 && rawBytes[0] == 0xFE.toByte() && rawBytes[1] == 0xFF.toByte()) {
                return String(rawBytes, 2, rawBytes.size - 2, Charsets.UTF_16BE)
            }
            // If 1-byte CMap exists and maps characters, apply it when raw bytes look non-ASCII or mapped
            if (map1Byte.isNotEmpty()) {
                val sb = StringBuilder()
                var mappedCount = 0
                for (b in rawBytes) {
                    val code = b.toInt() and 0xFF
                    val mapped = map1Byte[code]
                    if (mapped != null) {
                        sb.append(mapped)
                        mappedCount++
                    } else if (code in 0x20..0x7E || code == 0x09 || code == 0x0A) {
                        sb.append(code.toChar())
                    }
                }
                if (mappedCount * 2 >= rawBytes.size) return sb.toString()
            }
            val sb = StringBuilder()
            for (b in rawBytes) {
                val code = b.toInt() and 0xFF
                if (code in 0x20..0x7E || code == 0x09 || code == 0x0A || code in 0xA0..0xFF) {
                    sb.append(code.toChar())
                }
            }
            return sb.toString()
        }

        private fun decodeUtf16BeHex(hex: String): String {
            if (hex.length < 2) return ""
            val padded = if (hex.length % 2 == 1) "${hex}0" else hex
            return if (padded.length == 2) {
                val c = padded.toIntOrNull(16) ?: return ""
                if (c >= 0x20 || c == 0x09 || c == 0x0A) c.toChar().toString() else ""
            } else {
                val out = ByteArray(padded.length / 2)
                for (i in out.indices) {
                    out[i] = (padded.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: 0).toByte()
                }
                String(out, Charsets.UTF_16BE)
            }
        }
    }

    private fun extractBtEtBlocks(content: String, cmap: PdfToUnicodeCMap, target: StringBuilder) {
        var pos = 0
        val len = content.length
        while (pos < len) {
            val btIdx = findPdfToken(content, "BT", pos)
            if (btIdx < 0) break
            val etIdx = findPdfToken(content, "ET", btIdx + 2)
            val blockEnd = if (etIdx > btIdx) etIdx else minOf(btIdx + 40_000, len)
            parseTextObjectBlock(content, btIdx + 2, blockEnd, cmap, target)
            if (target.isNotEmpty() && !target.endsWith('\n')) {
                target.append('\n')
            }
            pos = if (etIdx > btIdx) etIdx + 2 else blockEnd
            if (target.length > 26_000) break
        }
    }

    private fun findPdfToken(s: String, token: String, fromIndex: Int): Int {
        var idx = s.indexOf(token, fromIndex)
        while (idx >= 0) {
            val beforeOk = idx == 0 || !s[idx - 1].isLetterOrDigit()
            val afterPos = idx + token.length
            val afterOk = afterPos >= s.length || !s[afterPos].isLetterOrDigit()
            if (beforeOk && afterOk) return idx
            idx = s.indexOf(token, idx + token.length)
        }
        return -1
    }

    private fun parseTextObjectBlock(
        s: String,
        start: Int,
        end: Int,
        cmap: PdfToUnicodeCMap,
        target: StringBuilder,
    ) {
        var i = start
        var lastLiteralOrHex: String? = null
        var lastArrayPieces: List<String>? = null

        while (i < end) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c == '%' -> {
                    while (i < end && s[i] != '\n' && s[i] != '\r') i++
                }
                c == '(' -> {
                    val (rawBytes, nextIdx) = readPdfLiteralString(s, i, end)
                    lastLiteralOrHex = cmap.decodeLiteralBytes(rawBytes)
                    lastArrayPieces = null
                    i = nextIdx
                }
                c == '<' -> {
                    if (i + 1 < end && s[i + 1] == '<') {
                        // Dictionary << ... >> inside BT block — skip delimiter
                        i += 2
                    } else {
                        val closeIdx = s.indexOf('>', i + 1)
                        if (closeIdx < 0 || closeIdx > end) {
                            i++
                        } else {
                            val hex = s.substring(i + 1, closeIdx)
                            lastLiteralOrHex = cmap.decodeHexString(hex)
                            lastArrayPieces = null
                            i = closeIdx + 1
                        }
                    }
                }
                c == '[' -> {
                    val (pieces, nextIdx) = readPdfTextArray(s, i, end, cmap)
                    lastArrayPieces = pieces
                    lastLiteralOrHex = null
                    i = nextIdx
                }
                else -> {
                    val tokenStart = i
                    while (i < end && !s[i].isWhitespace() && s[i] !in "()<>[]{}/%") i++
                    if (i == tokenStart) {
                        i++
                        continue
                    }
                    val op = s.substring(tokenStart, i)
                    when (op) {
                        "Tj" -> {
                            val txt = lastLiteralOrHex
                            if (!txt.isNullOrEmpty()) target.append(txt)
                            lastLiteralOrHex = null
                        }
                        "'", "\"" -> {
                            if (target.isNotEmpty() && !target.endsWith('\n')) target.append('\n')
                            val txt = lastLiteralOrHex
                            if (!txt.isNullOrEmpty()) target.append(txt)
                            lastLiteralOrHex = null
                        }
                        "TJ" -> {
                            val pieces = lastArrayPieces
                            if (!pieces.isNullOrEmpty()) {
                                for (p in pieces) target.append(p)
                            }
                            lastArrayPieces = null
                        }
                        "T*", "TD", "Td" -> {
                            if (target.isNotEmpty() && !target.endsWith('\n') && !target.endsWith(' ')) {
                                target.append('\n')
                            }
                        }
                        "Tm" -> {
                            if (target.isNotEmpty() && !target.endsWith('\n') && !target.endsWith(' ')) {
                                target.append(' ')
                            }
                        }
                    }
                }
            }
        }
    }

    private fun readPdfLiteralString(s: String, start: Int, end: Int): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        var i = start + 1 // skip '('
        var depth = 1
        while (i < end && depth > 0) {
            val ch = s[i++]
            when (ch) {
                '(' -> {
                    depth++
                    out.write('('.code)
                }
                ')' -> {
                    depth--
                    if (depth > 0) out.write(')'.code)
                }
                '\\' -> {
                    if (i >= end) break
                    val esc = s[i++]
                    when (esc) {
                        'n' -> out.write('\n'.code)
                        'r' -> out.write('\r'.code)
                        't' -> out.write('\t'.code)
                        'b' -> out.write('\b'.code)
                        'f' -> out.write(0x0C)
                        '(', ')', '\\' -> out.write(esc.code)
                        '\r' -> if (i < end && s[i] == '\n') i++ // line continuation
                        '\n' -> Unit // line continuation
                        in '0'..'7' -> {
                            var oct = esc - '0'
                            var digits = 1
                            while (digits < 3 && i < end && s[i] in '0'..'7') {
                                oct = (oct * 8) + (s[i++] - '0')
                                digits++
                            }
                            out.write(oct and 0xFF)
                        }
                        else -> out.write(esc.code)
                    }
                }
                else -> out.write(ch.code and 0xFF)
            }
        }
        return out.toByteArray() to i
    }

    private fun readPdfTextArray(
        s: String,
        start: Int,
        end: Int,
        cmap: PdfToUnicodeCMap,
    ): Pair<List<String>, Int> {
        val pieces = ArrayList<String>()
        var i = start + 1 // skip '['
        while (i < end) {
            val ch = s[i]
            when {
                ch == ']' -> {
                    i++
                    break
                }
                ch.isWhitespace() -> i++
                ch == '(' -> {
                    val (rawBytes, nextIdx) = readPdfLiteralString(s, i, end)
                    val decoded = cmap.decodeLiteralBytes(rawBytes)
                    if (decoded.isNotEmpty()) pieces.add(decoded)
                    i = nextIdx
                }
                ch == '<' -> {
                    val closeIdx = s.indexOf('>', i + 1)
                    if (closeIdx < 0 || closeIdx > end) {
                        i++
                    } else {
                        val decoded = cmap.decodeHexString(s.substring(i + 1, closeIdx))
                        if (decoded.isNotEmpty()) pieces.add(decoded)
                        i = closeIdx + 1
                    }
                }
                ch == '-' || ch == '+' || ch == '.' || ch.isDigit() -> {
                    val numStart = i
                    while (i < end && (s[i].isDigit() || s[i] == '-' || s[i] == '+' || s[i] == '.')) i++
                    val num = s.substring(numStart, i).toDoubleOrNull()
                    // In PDF TJ arrays, large negative horizontal displacement inserts a word space
                    if (num != null && num <= -120.0 && pieces.isNotEmpty() && !pieces.last().endsWith(' ')) {
                        pieces.add(" ")
                    }
                }
                else -> i++
            }
        }
        return pieces to i
    }

    private fun decodeAscii85(input: ByteArray): ByteArray? {
        return try {
            val out = ByteArrayOutputStream()
            val tuple = IntArray(5)
            var count = 0
            var i = 0
            while (i < input.size) {
                val b = input[i++].toInt() and 0xFF
                if (b == '~'.code) break
                if (b <= 32) continue
                if (b == 'z'.code && count == 0) {
                    out.write(0); out.write(0); out.write(0); out.write(0)
                    continue
                }
                if (b < 33 || b > 117) return null
                tuple[count++] = b - 33
                if (count == 5) {
                    var value = 0L
                    for (k in 0 until 5) value = value * 85L + tuple[k]
                    out.write(((value shr 24) and 0xFF).toInt())
                    out.write(((value shr 16) and 0xFF).toInt())
                    out.write(((value shr 8) and 0xFF).toInt())
                    out.write((value and 0xFF).toInt())
                    count = 0
                }
            }
            if (count > 1) {
                for (k in count until 5) tuple[k] = 84
                var value = 0L
                for (k in 0 until 5) value = value * 85L + tuple[k]
                for (k in 0 until (count - 1)) {
                    out.write(((value shr (24 - k * 8)) and 0xFF).toInt())
                }
            }
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun tryInflate(input: ByteArray): ByteArray? {
        return tryInflateInternal(input, nowrap = false) ?: tryInflateInternal(input, nowrap = true)
    }

    private fun tryInflateInternal(input: ByteArray, nowrap: Boolean): ByteArray? {
        val inflater = Inflater(nowrap)
        return try {
            inflater.setInput(input)
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    baos.write(buf, 0, count)
                    if (baos.size() > 500_000) break
                }
            }
            baos.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }
}
