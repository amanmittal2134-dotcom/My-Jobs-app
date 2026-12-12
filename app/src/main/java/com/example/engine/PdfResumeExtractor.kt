package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater

data class LoadedPdfResume(
    val fileName: String,
    val bytes: ByteArray,
    val extractedText: String,
    val base64ForCloud: String,
)

/**
 * Zero-permission SAF PDF reader and lightweight text extractor for Resume Vault.
 */
object PdfResumeExtractor {

    private const val MAX_CLOUD_PDF_BYTES = 500_000 // ~666KB Base64 stays safely under Firestore 1MB doc limit
    private const val MAX_PDF_BYTES = 15_000_000

    suspend fun readFromUri(context: Context, uri: Uri): Result<LoadedPdfResume> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveDisplayName(context, uri) ?: "Resume_${System.currentTimeMillis()}.pdf"
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, MAX_PDF_BYTES)
            } ?: return@withContext Result.failure(Exception("Could not open selected PDF file."))
            if (bytes.isEmpty()) {
                return@withContext Result.failure(Exception("Selected PDF file is empty."))
            }
            if (!isPdfHeader(bytes)) {
                return@withContext Result.failure(Exception("Selected file is not a valid PDF document."))
            }

            // Persist local copy for reliable attachment even when PDF is >500KB
            saveLocalResumeCopy(context, fileName, bytes)

            val text = extractReadableTextFromPdf(bytes)
            val b64 = if (bytes.size <= MAX_CLOUD_PDF_BYTES) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else ""

            Result.success(
                LoadedPdfResume(
                    fileName = fileName,
                    bytes = bytes,
                    extractedText = text,
                    base64ForCloud = b64,
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("Failed to read PDF: ${e.localizedMessage ?: "unknown error"}"))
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
        return bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[4] == '-'.code.toByte()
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

    fun writeExportableFile(context: Context, fileName: String, bytes: ByteArray): File {
        val out = safeResumeFile(context, fileName)
            ?: throw SecurityException("Invalid resume file path.")
        out.writeBytes(bytes)
        return out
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
     * Extracts readable text runs from uncompressed and FlateDecode PDF streams without heavy native libraries.
     */
    fun extractReadableTextFromPdf(bytes: ByteArray): String {
        val rawLatin = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()

        // 1. Decompress FlateDecode streams if present
        val streamRegex = Regex("""stream\r?\n(.*?)\r?\nendstream""", setOf(RegexOption.DOT_MATCHES_ALL))
        for (match in streamRegex.findAll(rawLatin)) {
            val streamBytes = match.groupValues[1].toByteArray(Charsets.ISO_8859_1)
            val inflated = tryInflate(streamBytes)
            val content = if (inflated != null) String(inflated, Charsets.ISO_8859_1) else match.groupValues[1]
            extractPdfTextOperators(content, out)
            if (out.length > 20_000) break
        }

        // 2. Fallback: scan top-level literal strings if streams were sparse
        if (out.length < 100) {
            extractPdfTextOperators(rawLatin, out)
        }

        return out.toString()
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(20_000)
    }

    private fun extractPdfTextOperators(content: String, target: StringBuilder) {
        val tjRegex = Regex("""\(([^()\\]*(?:\\.[^()\\]*)*)\)""")
        for (m in tjRegex.findAll(content)) {
            val token = m.groupValues[1]
                .replace("\\(", "(")
                .replace("\\)", ")")
                .replace("\\n", " ")
                .replace("\\r", " ")
                .replace("\\\\", "\\")
            if (token.any { it.isLetterOrDigit() } && token.all { it.code in 32..126 || it == '\n' || it == '\t' }) {
                target.append(token).append(' ')
            }
        }
    }

    private fun tryInflate(input: ByteArray): ByteArray? {
        return try {
            val inflater = Inflater()
            inflater.setInput(input)
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    baos.write(buf, 0, count)
                    if (baos.size() > 250_000) break
                }
            }
            inflater.end()
            baos.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
