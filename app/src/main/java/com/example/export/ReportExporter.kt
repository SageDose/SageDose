package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationWithSchedules
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter

enum class ReportRange(val label: String, val days: Int?) {
    LAST_30_DAYS("Last 30 Days", 30),
    LAST_90_DAYS("Last 90 Days", 90),
    ALL_TIME("All Time", null)
}

enum class ReportFormat(val label: String, val mimeType: String, val extension: String) {
    PDF("Clinical PDF Summary", "application/pdf", "pdf"),
    CSV("CSV Spreadsheet", "text/csv", "csv")
}

data class ClinicalReportData(
    val range: ReportRange,
    val generatedAtMillis: Long,
    val medications: List<MedicationWithSchedules>,
    val logs: List<IntakeLogEntity>,
    val dosageAdjustments: List<DosageAdjustmentEntity>,
    val adherencePercent: Int,
    val takenCount: Int,
    val skippedCount: Int,
    val missedCount: Int,
    val conditionFilterName: String? = null,
    val conditionProfiles: List<ConditionProfileEntity> = emptyList()
)

object ReportExporter {

    fun suggestedFileName(
        range: ReportRange,
        format: ReportFormat,
        conditionFilterName: String? = null
    ): String {
        val dateStamp = DateTimeFormatters.todayIsoDate().replace("-", "")
        val rangeTag = when (range) {
            ReportRange.LAST_30_DAYS -> "30d"
            ReportRange.LAST_90_DAYS -> "90d"
            ReportRange.ALL_TIME -> "all"
        }
        val conditionSlug = conditionFilterName
            ?.trim()
            ?.replace(Regex("[^A-Za-z0-9]+"), "_")
            ?.trim('_')
            ?.take(20)
            ?.takeIf { it.isNotEmpty() }
        val prefix = if (conditionSlug != null) "SageDose_${conditionSlug}_Report" else "SageDose_Doctor_Report"
        return "${prefix}_${rangeTag}_$dateStamp.${format.extension}"
    }

    fun writeCsvReport(outputStream: OutputStream, data: ClinicalReportData) {
        val medLookup = data.medications.associateBy { it.medication.id }
        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
            writer.appendLine("Date,Scheduled Time,Actual Time,Medication,Conditions,Role,Form,Dosage,Supply Used,Status,Check-In Tags,Triggers,Notes")
            for (log in data.logs) {
                val med = medLookup[log.medicationId]?.medication
                val medName = med?.name ?: "Medication #${log.medicationId}"
                val conditionsStr = med?.let {
                    ConditionTagResolver.resolveConditionNames(it, data.conditionProfiles).joinToString("; ")
                }.orEmpty()
                val roleStr = med?.medicationRole?.badgeLabel.orEmpty()
                val form = med?.form?.displayName ?: "Other"
                val scheduledTime = if (log.scheduleId == null) {
                    "Extra / PRN"
                } else {
                    DateTimeFormatters.formatTime12h(log.scheduledHour, log.scheduledMinute)
                }
                val actualTime = DateTimeFormatters.formatTimestampTime(log.actualTimestampMillis)
                val dosage = DateTimeFormatters.formatDose(log.doseAmountSnapshot, log.doseUnitSnapshot)
                val supplyUsed = if (log.status == IntakeStatus.TAKEN) {
                    "${DateTimeFormatters.formatAmount(log.supplyDeductedSnapshot)} ${med?.supplyUnitLabel ?: "units"}"
                } else {
                    "0"
                }
                val tagsFormatted = DoseCheckInTags.parse(log.feelTagsCsv).joinToString("; ")
                val triggersFormatted = DoseCheckInTags.parse(log.triggerTagsCsv).joinToString("; ")
                writer.appendLine(
                    listOf(
                        csvEscape(log.scheduledDate),
                        csvEscape(scheduledTime),
                        csvEscape(actualTime),
                        csvEscape(medName),
                        csvEscape(conditionsStr),
                        csvEscape(roleStr),
                        csvEscape(form),
                        csvEscape(dosage),
                        csvEscape(supplyUsed),
                        csvEscape(log.status.label),
                        csvEscape(tagsFormatted),
                        csvEscape(triggersFormatted),
                        csvEscape(log.note)
                    ).joinToString(",")
                )
            }
        }
    }

    fun writeClinicalPdf(outputStream: OutputStream, data: ClinicalReportData) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val contentWidth = pageWidth - margin * 2

        val document = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var y = margin

        val sageColor = Color.rgb(62, 107, 83)
        val inkColor = Color.rgb(31, 36, 33)
        val mutedColor = Color.rgb(88, 98, 92)
        val linenBg = Color.rgb(244, 241, 234)
        val borderColor = Color.rgb(215, 212, 202)
        val clayColor = Color.rgb(196, 107, 78)

        val headerBgPaint = Paint().apply { color = sageColor }
        val cardBgPaint = Paint().apply { color = linenBg }
        val linePaint = Paint().apply {
            color = borderColor
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(230, 240, 234)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sageColor
            textSize = 13f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sageColor
            textSize = 16f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val clayValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = clayColor
            textSize = 16f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }

        fun drawFooter() {
            val footerY = pageHeight - 24f
            canvas.drawLine(margin, footerY - 12f, pageWidth - margin, footerY - 12f, linePaint)
            canvas.drawText(
                "SageDose • Personal Medication & Adherence Summary",
                margin,
                footerY,
                mutedPaint
            )
            val pageStr = "Page $pageNumber"
            canvas.drawText(pageStr, pageWidth - margin - mutedPaint.measureText(pageStr), footerY, mutedPaint)
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > pageHeight - 48f) {
                drawFooter()
                document.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                y = margin
            }
        }

        // Top Banner
        canvas.drawRoundRect(
            RectF(margin, y, pageWidth - margin, y + 66f),
            12f,
            12f,
            headerBgPaint
        )
        val bannerTitle = if (data.conditionFilterName != null) {
            "SageDose • ${data.conditionFilterName} Visit Report"
        } else {
            "SageDose • Doctor Visit Report"
        }
        canvas.drawText(bannerTitle, margin + 18f, y + 29f, titlePaint)
        val scopePart = data.conditionFilterName?.let { "Condition: $it   |   " } ?: "All Conditions   |   "
        canvas.drawText(
            "${scopePart}Range: ${data.range.label}   |   ${DateTimeFormatters.formatTimestampDateTime(data.generatedAtMillis)}",
            margin + 18f,
            y + 49f,
            subtitlePaint
        )
        y += 84f

        // KPI Summary Strip
        val boxGap = 10f
        val boxWidth = (contentWidth - boxGap * 3) / 4f
        val kpis = listOf(
            Triple("Adherence", "${data.adherencePercent}%", false),
            Triple("Doses Taken", "${data.takenCount}", false),
            Triple("Skipped / Missed", "${data.skippedCount + data.missedCount}", (data.skippedCount + data.missedCount) > 0),
            Triple("Active Meds", "${data.medications.count { it.medication.isActive }}", false)
        )
        kpis.forEachIndexed { idx, (label, value, isAlert) ->
            val left = margin + idx * (boxWidth + boxGap)
            canvas.drawRoundRect(RectF(left, y, left + boxWidth, y + 52f), 8f, 8f, cardBgPaint)
            canvas.drawText(value, left + 12f, y + 25f, if (isAlert) clayValuePaint else kpiValuePaint)
            canvas.drawText(label, left + 12f, y + 41f, mutedPaint)
        }
        y += 72f

        // Section 1: Active Medications
        ensureSpace(48f)
        canvas.drawText("1. Current Medications & Schedules", margin, y, sectionPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        if (data.medications.isEmpty()) {
            canvas.drawText("No medications recorded.", margin, y, mutedPaint)
            y += 20f
        } else {
            for (item in data.medications) {
                ensureSpace(34f)
                val med = item.medication
                val times = item.schedules.sortedWith(compareBy({ it.hour }, { it.minute }))
                    .joinToString(", ") { DateTimeFormatters.formatTime12h(it.hour, it.minute) }
                    .ifBlank { "No scheduled times" }
                val doseStr = DateTimeFormatters.formatDoseRange(
                    med.doseAmount,
                    med.maxDoseAmount,
                    med.doseUnit,
                    med.isAsNeeded
                )
                val supplyStr = "${DateTimeFormatters.formatAmount(med.remainingSupply)} ${med.supplyUnitLabel} left"
                val medForecast = DoseSupplyCalculator.computeRefillForecast(
                    medication = med,
                    enabledScheduleCount = item.schedules.count { it.isEnabled }.coerceAtLeast(1),
                    medicationLogs = data.logs.filter { it.medicationId == med.id },
                    nowMillis = data.generatedAtMillis
                )
                val burnStr = "${DateTimeFormatters.formatAmount(medForecast.typicalDailyBurn)} ${med.supplyUnitLabel}/day avg"
                val condNames = ConditionTagResolver.resolveConditionNames(med, data.conditionProfiles)
                val rolePart = if (med.medicationRole != MedicationRole.STANDARD) " • ${med.medicationRole.badgeLabel}" else ""
                val condSuffix = if (condNames.isNotEmpty()) " [${condNames.joinToString(", ")}$rolePart]" else if (rolePart.isNotEmpty()) " [${med.medicationRole.badgeLabel}]" else ""
                canvas.drawText("${med.name} (${med.form.displayName})$condSuffix — $doseStr".take(92), margin, y, bodyBoldPaint)
                y += 13f
                canvas.drawText(
                    "Schedule: $times (±${med.jitterMinutes}m)  •  Supply: $supplyStr ($burnStr)",
                    margin + 8f,
                    y,
                    mutedPaint
                )
                if (med.instructions.isNotBlank()) {
                    y += 12f
                    canvas.drawText("Notes: ${med.instructions.take(90)}", margin + 8f, y, mutedPaint)
                }
                y += 15f
            }
        }
        y += 8f

        // Section 1b: Check-In Responses & Reported Triggers Summary (if logged)
        val tagCounts = data.logs
            .flatMap { DoseCheckInTags.parse(it.feelTagsCsv) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
        val triggerCounts = data.logs
            .flatMap { DoseCheckInTags.parse(it.triggerTagsCsv) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
        if (tagCounts.isNotEmpty() || triggerCounts.isNotEmpty()) {
            ensureSpace(58f)
            canvas.drawText("Check-In Responses & Reported Triggers", margin, y, sectionPaint)
            y += 14f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 15f
            if (tagCounts.isNotEmpty()) {
                val summaryLine = "Responses: " + tagCounts.take(8).joinToString("  •  ") { "${it.key}: ${it.value}x" }
                canvas.drawText(summaryLine.take(98), margin, y, bodyPaint)
                if (summaryLine.length > 98) {
                    y += 13f
                    canvas.drawText(summaryLine.drop(98).take(98), margin, y, bodyPaint)
                }
                y += 15f
            }
            if (triggerCounts.isNotEmpty()) {
                val triggerLine = "Triggers: " + triggerCounts.take(8).joinToString("  •  ") { "${it.key}: ${it.value}x" }
                canvas.drawText(triggerLine.take(98), margin, y, bodyPaint)
                if (triggerLine.length > 98) {
                    y += 13f
                    canvas.drawText(triggerLine.drop(98).take(98), margin, y, bodyPaint)
                }
                y += 15f
            }
            y += 4f
        }

        // Section 2: Dosage Adjustments
        ensureSpace(48f)
        canvas.drawText("2. Dosage Adjustment History", margin, y, sectionPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        val medLookup = data.medications.associateBy { it.medication.id }
        if (data.dosageAdjustments.isEmpty()) {
            canvas.drawText("No dosage adjustments recorded during this period.", margin, y, mutedPaint)
            y += 20f
        } else {
            for (adj in data.dosageAdjustments) {
                ensureSpace(28f)
                val medName = medLookup[adj.medicationId]?.medication?.name ?: "Medication #${adj.medicationId}"
                val prev = DateTimeFormatters.formatDoseRange(adj.previousDoseAmount, adj.previousMaxDoseAmount, adj.previousDoseUnit)
                val next = DateTimeFormatters.formatDoseRange(adj.newDoseAmount, adj.newMaxDoseAmount, adj.newDoseUnit)
                val date = DateTimeFormatters.formatTimestampDate(adj.adjustedAtMillis)
                canvas.drawText("$date • $medName: $prev -> $next", margin, y, bodyBoldPaint)
                y += 13f
                if (adj.reason.isNotBlank()) {
                    canvas.drawText("Reason: ${adj.reason.take(95)}", margin + 8f, y, mutedPaint)
                    y += 13f
                } else {
                    y += 4f
                }
            }
        }
        y += 8f

        // Section 3: Chronological Intake Log
        ensureSpace(50f)
        canvas.drawText("3. Daily Intake Log (${data.logs.size} entries)", margin, y, sectionPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        // Table Header
        canvas.drawText("Date", margin, y, bodyBoldPaint)
        canvas.drawText("Medication", margin + 78f, y, bodyBoldPaint)
        canvas.drawText("Dosage", margin + 235f, y, bodyBoldPaint)
        canvas.drawText("Sched / Taken", margin + 325f, y, bodyBoldPaint)
        canvas.drawText("Status", margin + 455f, y, bodyBoldPaint)
        y += 6f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 14f

        if (data.logs.isEmpty()) {
            canvas.drawText("No intake records logged in this timeframe.", margin, y, mutedPaint)
            y += 18f
        } else {
            for (log in data.logs.take(250)) {
                val parsedTags = DoseCheckInTags.parse(log.feelTagsCsv)
                val parsedTriggers = DoseCheckInTags.parse(log.triggerTagsCsv)
                val extraLines = (if (parsedTags.isNotEmpty()) 1 else 0) + (if (parsedTriggers.isNotEmpty()) 1 else 0)
                ensureSpace(18f + extraLines * 12f)
                val medName = (medLookup[log.medicationId]?.medication?.name ?: "Med #${log.medicationId}").take(24)
                val doseStr = DateTimeFormatters.formatDose(log.doseAmountSnapshot, log.doseUnitSnapshot).take(14)
                val schedStr = if (log.scheduleId == null) {
                    "Extra"
                } else {
                    DateTimeFormatters.formatTime12h(log.scheduledHour, log.scheduledMinute)
                }
                val actualStr = if (log.status == IntakeStatus.TAKEN) {
                    DateTimeFormatters.formatTimestampTime(log.actualTimestampMillis)
                } else {
                    "—"
                }
                canvas.drawText(log.scheduledDate, margin, y, bodyPaint)
                canvas.drawText(medName, margin + 78f, y, bodyPaint)
                canvas.drawText(doseStr, margin + 235f, y, bodyPaint)
                canvas.drawText("$schedStr / $actualStr", margin + 325f, y, mutedPaint)
                val statusPaint = if (log.status == IntakeStatus.TAKEN) bodyBoldPaint else mutedPaint
                canvas.drawText(log.status.label, margin + 455f, y, statusPaint)
                y += 14f
                if (parsedTags.isNotEmpty()) {
                    canvas.drawText(
                        "Check-in: ${parsedTags.joinToString(", ").take(88)}",
                        margin + 78f,
                        y,
                        mutedPaint
                    )
                    y += 12f
                }
                if (parsedTriggers.isNotEmpty()) {
                    canvas.drawText(
                        "Triggers: ${parsedTriggers.joinToString(", ").take(88)}",
                        margin + 78f,
                        y,
                        mutedPaint
                    )
                    y += 12f
                }
            }
        }

        drawFooter()
        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }

    fun pruneStaleCachedReports(
        context: Context,
        maxAgeMillis: Long = 24L * 60L * 60L * 1000L,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val reportsDir = File(context.cacheDir, "reports")
        if (!reportsDir.exists() || !reportsDir.isDirectory) return
        reportsDir.listFiles()?.forEach { file ->
            if (file.isFile && (nowMillis - file.lastModified()) > maxAgeMillis) {
                runCatching { file.delete() }
            }
        }
    }

    fun buildShareIntent(
        context: Context,
        fileName: String,
        mimeType: String,
        writeBlock: (OutputStream) -> Unit
    ): Intent {
        pruneStaleCachedReports(context)
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, fileName)
        FileOutputStream(file).use(writeBlock)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "SageDose Doctor Visit Report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun csvEscape(raw: String): String {
        return if (raw.contains(',') || raw.contains('"') || raw.contains('\n')) {
            "\"${raw.replace("\"", "\"\"")}\""
        } else {
            raw
        }
    }
}
