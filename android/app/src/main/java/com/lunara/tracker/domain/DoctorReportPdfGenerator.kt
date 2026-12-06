package com.lunara.tracker.domain

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Generates a crisp, 1-page Doctor Visit Summary PDF 100% on-device using native PdfDocument.
 * Written only to cacheDir/reports/ and shared via FileProvider — never uploaded to cloud.
 */
object DoctorReportPdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points (72 DPI)
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points
    private const val MARGIN_X = 42f
    private val DateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun generateOnePagePdf(
        context: Context,
        report: CycleInsightsReport,
        irregularMode: Boolean
    ): File {
        val reportsDir = File(context.cacheDir, "reports").apply {
            if (!exists()) mkdirs()
        }
        // Clean previous temporary reports to keep cache tidy.
        reportsDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".pdf")) {
                old.delete()
            }
        }
        val outFile = File(reportsDir, "lunara-doctor-summary-${report.generatedOn}.pdf")

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val indigoDeep = Color.parseColor("#14153D")
        val indigoMid = Color.parseColor("#333880")
        val rose = Color.parseColor("#C84B6B")
        val inkPrimary = Color.parseColor("#181933")
        val inkSecondary = Color.parseColor("#5A5D7A")
        val lineGray = Color.parseColor("#D8D6E8")
        val cardBg = Color.parseColor("#F6F5FB")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = indigoDeep
            textSize = 20f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = indigoMid
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rose
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineGray
            strokeWidth = 1f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardBg
            style = Paint.Style.FILL
        }

        var y = 46f

        // Header
        canvas.drawText("Lunara — Doctor Visit Summary", MARGIN_X, y, titlePaint)
        y += 16f
        val rangeStart = report.generatedOn.minusMonths(report.windowMonths.toLong()).format(DateFmt)
        val rangeEnd = report.generatedOn.format(DateFmt)
        canvas.drawText(
            "Period covered: $rangeStart to $rangeEnd (last ${report.windowMonths} months)  •  Generated on-device",
            MARGIN_X,
            y,
            subtitlePaint
        )
        if (irregularMode) {
            y += 14f
            canvas.drawText(
                "Note: Irregular / PCOS tracking mode is enabled by the patient.",
                MARGIN_X,
                y,
                badgePaint
            )
        }
        y += 10f
        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, rulePaint)
        y += 20f

        // Section 1: Cycle Overview Card
        canvas.drawText("1. CYCLE OVERVIEW", MARGIN_X, y, sectionPaint)
        y += 8f
        canvas.drawRoundRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 66f, 8f, 8f, fillPaint)

        val col1 = MARGIN_X + 12f
        val col2 = MARGIN_X + 185f
        val col3 = MARGIN_X + 355f
        val row1Y = y + 20f
        val row2Y = y + 48f

        val avgCycleStr = report.averageCycleLengthDays?.let { String.format(Locale.US, "%.1f days", it) } ?: "—"
        val medCycleStr = report.medianCycleLengthDays?.let { "$it days" } ?: "—"
        val rangeStr = if (report.shortestCycleLengthDays != null && report.longestCycleLengthDays != null) {
            "${report.shortestCycleLengthDays}–${report.longestCycleLengthDays} days"
        } else {
            "—"
        }
        val avgDurStr = report.averagePeriodDurationDays?.let { String.format(Locale.US, "%.1f days", it) } ?: "—"
        val avgPainStr = report.averagePainOnPainDays?.let { String.format(Locale.US, "%.1f / 4 (%d days)", it, report.painDaysCount) } ?: "None logged"

        drawStatCell(canvas, col1, row1Y, "Average Cycle Length", avgCycleStr, mutedPaint, boldBodyPaint)
        drawStatCell(canvas, col2, row1Y, "Median Cycle Length", medCycleStr, mutedPaint, boldBodyPaint)
        drawStatCell(canvas, col3, row1Y, "Cycle Range (Min–Max)", rangeStr, mutedPaint, boldBodyPaint)

        drawStatCell(canvas, col1, row2Y, "Avg Period Duration", avgDurStr, mutedPaint, boldBodyPaint)
        drawStatCell(canvas, col2, row2Y, "Bleeding / Spotting Days", "${report.bleedingDaysInWindow} bleeding / ${report.spottingDaysInWindow} spotting", mutedPaint, boldBodyPaint)
        drawStatCell(canvas, col3, row2Y, "Avg Pain Intensity", avgPainStr, mutedPaint, boldBodyPaint)

        y += 86f

        // Section 2: Recent Cycles Table
        canvas.drawText("2. RECENT LOGGED PERIODS (UP TO 10)", MARGIN_X, y, sectionPaint)
        y += 14f

        val tCol1 = MARGIN_X + 4f
        val tCol2 = MARGIN_X + 140f
        val tCol3 = MARGIN_X + 275f
        val tCol4 = MARGIN_X + 390f

        canvas.drawText("Start Date", tCol1, y, boldBodyPaint)
        canvas.drawText("End Date", tCol2, y, boldBodyPaint)
        canvas.drawText("Duration", tCol3, y, boldBodyPaint)
        canvas.drawText("Cycle Length", tCol4, y, boldBodyPaint)
        y += 6f
        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, rulePaint)
        y += 14f

        val cyclesToShow = report.recentCycles.take(10)
        if (cyclesToShow.isEmpty()) {
            canvas.drawText("No confirmed periods recorded in the selected window.", tCol1, y, mutedPaint)
            y += 18f
        } else {
            cyclesToShow.forEach { row ->
                canvas.drawText(row.startDate.format(DateFmt), tCol1, y, bodyPaint)
                canvas.drawText(row.endDate?.format(DateFmt) ?: "Ongoing / not set", tCol2, y, bodyPaint)
                canvas.drawText(row.durationDays?.let { "$it days" } ?: "—", tCol3, y, bodyPaint)
                canvas.drawText(row.cycleLengthDays?.let { "$it days" } ?: "—", tCol4, y, bodyPaint)
                y += 16f
            }
        }

        y += 10f
        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, rulePaint)
        y += 20f

        // Section 3: Top Symptoms & Moods
        canvas.drawText("3. MOST FREQUENT SYMPTOMS & MOODS (${report.totalDailyLogsInWindow} DAILY CHECK-INS)", MARGIN_X, y, sectionPaint)
        y += 16f

        val topSymptomsText = if (report.topSymptoms.isEmpty()) {
            "None logged"
        } else {
            report.topSymptoms.take(6).joinToString("  •  ") { "${it.symptom.label} (${it.count}d)" }
        }
        canvas.drawText("Top Symptoms:", MARGIN_X, y, boldBodyPaint)
        y += 14f
        y = drawWrappedText(canvas, topSymptomsText, MARGIN_X, y, PAGE_WIDTH - MARGIN_X * 2, bodyPaint, 14f)
        y += 6f

        val topMoodsText = if (report.topMoods.isEmpty()) {
            "None logged"
        } else {
            report.topMoods.take(6).joinToString("  •  ") { "${it.mood.label} (${it.count}d)" }
        }
        canvas.drawText("Top Moods:", MARGIN_X, y, boldBodyPaint)
        y += 14f
        y = drawWrappedText(canvas, topMoodsText, MARGIN_X, y, PAGE_WIDTH - MARGIN_X * 2, bodyPaint, 14f)
        y += 12f

        // Section 4: Symptom Patterns by Cycle Phase
        canvas.drawText("4. SYMPTOM PATTERNS BY CYCLE PHASE", MARGIN_X, y, sectionPaint)
        y += 16f

        if (report.phasePatterns.isEmpty()) {
            canvas.drawText(
                "Log daily check-ins across a full cycle to see phase-level symptom patterns.",
                MARGIN_X,
                y,
                mutedPaint
            )
        } else {
            report.phasePatterns.forEach { pattern ->
                if (y > PAGE_HEIGHT - 85f) return@forEach
                val symSummary = if (pattern.topSymptoms.isEmpty()) {
                    "No symptoms logged"
                } else {
                    pattern.topSymptoms.take(3).joinToString(", ") { "${it.symptom.label} (${it.count})" }
                }
                val painPart = pattern.averagePain?.let {
                    String.format(Locale.US, " | Avg pain %.1f/4", it)
                }.orEmpty()
                val line = "${pattern.phase.displayName} (${pattern.loggedDays}d): $symSummary$painPart"
                y = drawWrappedText(canvas, line, MARGIN_X, y, PAGE_WIDTH - MARGIN_X * 2, bodyPaint, 14f)
                y += 4f
            }
        }

        // Footer disclaimer
        val footerY = PAGE_HEIGHT - 44f
        canvas.drawLine(MARGIN_X, footerY - 12f, PAGE_WIDTH - MARGIN_X, footerY - 12f, rulePaint)
        canvas.drawText(
            "Informational summary generated locally on device by Lunara. Not a medical diagnosis or clinical advice.",
            MARGIN_X,
            footerY,
            mutedPaint
        )
        canvas.drawText(
            "Please review with a qualified healthcare professional. Private daily notes are omitted from this summary.",
            MARGIN_X,
            footerY + 12f,
            mutedPaint
        )

        document.finishPage(page)
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }

    fun createShareIntent(context: Context, pdfFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Lunara Doctor Visit Summary")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun drawStatCell(
        canvas: android.graphics.Canvas,
        x: Float,
        y: Float,
        label: String,
        value: String,
        labelPaint: Paint,
        valuePaint: Paint
    ) {
        canvas.drawText(label, x, y, labelPaint)
        canvas.drawText(value, x, y + 13f, valuePaint)
    }

    private fun drawWrappedText(
        canvas: android.graphics.Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float
    ): Float {
        val words = text.split(" ")
        var line = StringBuilder()
        var y = startY
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineHeight
                line = StringBuilder(word)
            } else {
                line = StringBuilder(candidate)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
        }
        return y
    }
}
