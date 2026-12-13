package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.JobLead
import com.example.data.KanbanStage
import com.example.data.LeadStatus
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object KanbanCsvExporter {

    private val CSV_HEADERS = listOf(
        "Lead ID",
        "Kanban Stage",
        "Status",
        "Job Title",
        "Company",
        "Location",
        "Experience",
        "Platform",
        "AI Match %",
        "Contact Email",
        "Contact Phone",
        "Application / Job URL",
        "Pipeline Notes",
        "Created At",
        "Last Updated",
        "Status History",
    )

    fun formatHistoryEntry(
        stage: KanbanStage,
        status: LeadStatus,
        detail: String = "",
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val safeDetail = detail
            .replace("|", "/")
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(160)
        return "$timestampMs|${stage.title}|${status.name}|$safeDetail"
    }

    fun appendHistory(
        existing: List<String>,
        stage: KanbanStage,
        status: LeadStatus,
        detail: String = "",
        timestampMs: Long = System.currentTimeMillis(),
    ): List<String> {
        val entry = formatHistoryEntry(stage, status, detail, timestampMs)
        return (existing + entry).takeLast(50)
    }

    fun formatHumanHistory(
        lead: JobLead,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        if (lead.stageHistory.isEmpty()) {
            val createdMs = lead.createdAt?.toDate()?.time ?: 0L
            val updatedMs = lead.updatedAt?.toDate()?.time ?: createdMs
            val parts = mutableListOf<String>()
            if (createdMs > 0L) {
                parts += "${formatTimestamp(createdMs, timeZone)} | Captured via ${lead.platformEnum.label}"
            } else {
                parts += "Captured via ${lead.platformEnum.label}"
            }
            val latestTime = if (updatedMs > 0L) "${formatTimestamp(updatedMs, timeZone)} | " else ""
            val noteSuffix = if (lead.stageNotes.isNotBlank()) " — ${lead.stageNotes.trim()}" else ""
            parts += "$latestTime${lead.kanbanStage.title} (${lead.statusEnum.label})$noteSuffix"
            return parts.joinToString(" ; ")
        }

        return lead.stageHistory.joinToString(" ; ") { raw ->
            val segments = raw.split("|", limit = 4)
            if (segments.size >= 3) {
                val ts = segments[0].toLongOrNull() ?: 0L
                val stageTitle = segments[1].ifBlank { "Stage" }
                val statusLabel = LeadStatus.fromRaw(segments[2]).label
                val detail = segments.getOrNull(3).orEmpty().trim()
                val tsLabel = if (ts > 0L) "${formatTimestamp(ts, timeZone)} | " else ""
                val detailSuffix = if (detail.isNotBlank()) " — $detail" else ""
                "$tsLabel$stageTitle ($statusLabel)$detailSuffix"
            } else {
                raw
            }
        }
    }

    fun buildCsvReport(
        leads: List<JobLead>,
        includeClosed: Boolean = true,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val filtered = if (includeClosed) {
            leads
        } else {
            leads.filter { it.kanbanStage != KanbanStage.CLOSED }
        }
        val sorted = filtered.sortedWith(
            compareBy<JobLead> { it.kanbanStage.ordinal }
                .thenByDescending { it.aiMatchScore }
                .thenByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
        )

        val sb = StringBuilder()
        sb.appendLine(CSV_HEADERS.joinToString(",") { escapeCsvField(it) })

        sorted.forEach { lead ->
            val createdMs = lead.createdAt?.toDate()?.time ?: 0L
            val updatedMs = lead.updatedAt?.toDate()?.time ?: createdMs
            val row = listOf(
                lead.id,
                lead.kanbanStage.title,
                lead.statusEnum.label,
                lead.jobTitle.ifBlank { "Untitled Role" },
                lead.companyName,
                lead.location,
                lead.experience,
                lead.platformEnum.label,
                if (lead.aiMatchScore > 0) "${lead.aiMatchScore}%" else "",
                lead.contactEmail,
                lead.contactPhone,
                lead.bestExternalLink,
                lead.stageNotes,
                if (createdMs > 0L) formatTimestamp(createdMs, timeZone) else "",
                if (updatedMs > 0L) formatTimestamp(updatedMs, timeZone) else "",
                formatHumanHistory(lead, timeZone),
            )
            sb.appendLine(row.joinToString(",") { escapeCsvField(it) })
        }

        return sb.toString()
    }

    fun suggestedFileName(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).apply {
            this.timeZone = timeZone
        }
        return "RelayDesk_Kanban_Report_${fmt.format(Date(nowMs))}.csv"
    }

    fun writeCsvToUri(context: Context, uri: Uri, csvContent: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            // UTF-8 BOM ensures Excel & Google Sheets preserve Unicode cleanly
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(csvContent.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        } ?: error("Could not open destination file for writing.")
    }

    fun createShareableCsvUri(context: Context, fileName: String, csvContent: String): Result<Uri> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Keep cache tidy by removing stale CSV exports
        exportDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".csv")) old.delete()
        }
        val safeName = fileName.replace(Regex("""[^a-zA-Z0-9._\-]"""), "_").ifBlank { "kanban_report.csv" }
        val outFile = File(exportDir, safeName)
        outFile.outputStream().use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(csvContent.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    internal fun escapeCsvField(raw: String): String {
        val normalized = raw
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace('\r', ' ')
        // Guard spreadsheet formula injection (=, @, tab) while preserving phone numbers like +91...
        val safe = if (normalized.startsWith("=") || normalized.startsWith("@") || normalized.startsWith("\t")) {
            "'$normalized"
        } else {
            normalized
        }
        val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            safe.startsWith(" ") || safe.endsWith(" ")
        return if (needsQuotes) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    private fun formatTimestamp(ms: Long, timeZone: TimeZone): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(ms))
    }
}
