package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    data class ReportTable(
        val titleBn: String,
        val subtitle: String,
        val societyNameBn: String,
        val societyNameEn: String,
        val summaryLines: List<Pair<String, String>>,
        val headers: List<String>,
        val rows: List<List<String>>
    )

    fun exportPdfAndShare(context: Context, fileNamePrefix: String, table: ReportTable): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = "${fileNamePrefix}_${System.currentTimeMillis()}.pdf"
            val pdfFile = File(reportsDir, safeName)

            val pdfDoc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 36f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 148, 104)
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(66, 94, 83)
                textSize = 11f
            }
            val headerBgPaint = Paint().apply { color = Color.rgb(13, 148, 104) }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(12, 34, 24)
                textSize = 9.5f
            }
            val zebraPaint = Paint().apply { color = Color.rgb(236, 253, 245) }
            val linePaint = Paint().apply {
                color = Color.rgb(183, 222, 201)
                strokeWidth = 1f
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDoc.startPage(pageInfo)
            var canvas = page.canvas
            var y = 46f

            // Society Banner
            canvas.drawText(table.societyNameBn, margin, y, titlePaint)
            y += 18f
            canvas.drawText(table.societyNameEn, margin, y, subPaint)
            y += 18f
            canvas.drawText("${table.titleBn} • ${table.subtitle}", margin, y, bodyPaint)
            y += 12f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 18f

            // Summary block
            for ((label, value) in table.summaryLines) {
                canvas.drawText("$label: $value", margin, y, bodyPaint)
                y += 15f
            }
            y += 10f

            val usableWidth = pageWidth - (margin * 2)
            val colCount = table.headers.size.coerceAtLeast(1)
            val colWidth = usableWidth / colCount

            fun drawHeaderRow() {
                canvas.drawRect(margin, y - 13f, pageWidth - margin, y + 7f, headerBgPaint)
                table.headers.forEachIndexed { idx, header ->
                    canvas.drawText(header.take(18), margin + idx * colWidth + 4f, y, headerTextPaint)
                }
                y += 20f
            }

            drawHeaderRow()

            table.rows.forEachIndexed { rowIdx, row ->
                if (y > pageHeight - 54f) {
                    pdfDoc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDoc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 48f
                    drawHeaderRow()
                }
                if (rowIdx % 2 == 1) {
                    canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 6f, zebraPaint)
                }
                row.forEachIndexed { idx, cell ->
                    canvas.drawText(cell.take(20), margin + idx * colWidth + 4f, y, bodyPaint)
                }
                y += 18f
            }

            pdfDoc.finishPage(page)
            FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            shareFile(context, pdfFile, "application/pdf", table.titleBn)
            Result.success(pdfFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Generates a UTF-8 BOM CSV file that opens cleanly in Microsoft Excel & Google Sheets with Bengali text.
     */
    fun exportExcelCsvAndShare(context: Context, fileNamePrefix: String, table: ReportTable): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = "${fileNamePrefix}_${System.currentTimeMillis()}.csv"
            val csvFile = File(reportsDir, safeName)

            val sb = StringBuilder()
            sb.append('\uFEFF') // UTF-8 BOM for Excel Bengali compatibility
            sb.appendLine(csvEscape(table.societyNameBn) + "," + csvEscape(table.societyNameEn))
            sb.appendLine(csvEscape(table.titleBn) + "," + csvEscape(table.subtitle))
            sb.appendLine()
            for ((label, value) in table.summaryLines) {
                sb.appendLine("${csvEscape(label)},${csvEscape(value)}")
            }
            sb.appendLine()
            sb.appendLine(table.headers.joinToString(",") { csvEscape(it) })
            for (row in table.rows) {
                sb.appendLine(row.joinToString(",") { csvEscape(it) })
            }

            csvFile.writeText(sb.toString(), Charsets.UTF_8)
            shareFile(context, csvFile, "text/csv", table.titleBn)
            Result.success(csvFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "$title শেয়ার / সংরক্ষণ করুন").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun exportMemberProfilePdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        member: com.example.data.Member,
        savings: List<com.example.data.SavingsTransaction>,
        loans: List<com.example.data.LoanRecord>,
        repayments: List<com.example.data.LoanRepayment>,
        fdrAccounts: List<com.example.data.FdrAccount>,
        adjustments: List<com.example.data.FinancialAdjustmentRecord>
    ): Result<File> {
        val summaryLines = mutableListOf(
            "সদস্য নাম" to "${member.name}${if (member.nameEn.isNotBlank()) " (${member.nameEn})" else ""}",
            "সদস্য কোড / অ্যাকাউন্ট" to "${member.memberCode} / ${member.accountNumber.ifBlank { "-" }}",
            "মোবাইল ও ইমেইল" to "${member.phone.ifBlank { "-" }} | ${member.email.ifBlank { "-" }}",
            "এলাকা ও স্ট্যাটাস" to "${member.areaName.ifBlank { "-" }} | ${BengaliFormatters.memberStatusLabel(member.status)}",
            "পিতা / মাতা" to "${member.fatherName.ifBlank { "-" }} / ${member.motherName.ifBlank { "-" }}",
            "জন্ম তারিখ / লিঙ্গ / রক্ত" to "${member.dateOfBirth.ifBlank { "-" }} | ${member.gender.ifBlank { "-" }} | ${member.bloodGroup.ifBlank { "-" }}",
            "পেশা ও NID" to "${member.occupation.ifBlank { "-" }} | NID: ${member.nidNumber.ifBlank { "-" }}",
            "বর্তমান ঠিকানা" to member.presentAddress.ifBlank { member.address.ifBlank { "-" } },
            "স্থায়ী ঠিকানা" to member.permanentAddress.ifBlank { "-" },
            "ভর্তি তারিখ" to BengaliFormatters.formatIsoDateBn(member.joiningDate),
            "মোট সঞ্চয়" to BengaliFormatters.formatTaka(member.totalSavings),
            "মোট গৃহীত ঋণ / পরিশোধ / বকেয়া" to "${BengaliFormatters.formatTaka(member.totalLoanTaken)} / ${BengaliFormatters.formatTaka(member.totalLoanRepaid)} / ${BengaliFormatters.formatTaka(member.outstandingLoan)}",
            "এফডিআর (FDR) সংখ্যা" to "${BengaliFormatters.formatCount(fdrAccounts.size)}টি"
        )

        val rows = mutableListOf<List<String>>()
        savings.forEach { s ->
            rows += listOf(
                s.depositDate,
                "সঞ্চয় (${BengaliFormatters.txTypeLabel(s.type)})",
                BengaliFormatters.formatTaka(s.amount),
                s.transactionCode
            )
        }
        loans.forEach { l ->
            rows += listOf(
                l.applicationDate,
                "ঋণ (${BengaliFormatters.loanStatusLabel(l.status)})",
                BengaliFormatters.formatTaka(l.principalAmount),
                l.loanCode
            )
        }
        repayments.forEach { r ->
            rows += listOf(
                r.paymentDate,
                "ঋণ কিস্তি",
                BengaliFormatters.formatTaka(r.amount),
                r.repaymentCode
            )
        }
        adjustments.forEach { a ->
            val dir = if (a.direction == "DECREASE") "-" else "+"
            rows += listOf(
                a.adjustedDate,
                "সমন্বয় (${BengaliFormatters.adjustmentBucketLabel(a.targetBucket)})",
                "$dir${BengaliFormatters.formatTaka(a.amount)}",
                a.adjustmentCode
            )
        }
        if (rows.isEmpty()) {
            rows += listOf("-", "কোনো লেনদেন পাওয়া যায়নি", "৳০", "-")
        }

        val table = ReportTable(
            titleBn = "সদস্য প্রোফাইল ও পূর্ণাঙ্গ হিসাব বিবরণী",
            subtitle = "সদস্য আইডি: ${member.memberCode} • তারিখ: ${BengaliFormatters.todayIsoDate()}",
            societyNameBn = settings.societyNameBn,
            societyNameEn = settings.societyNameEn,
            summaryLines = summaryLines,
            headers = listOf("তারিখ", "বিবরণ", "পরিমাণ", "রেফারেন্স"),
            rows = rows.sortedByDescending { it.firstOrNull().orEmpty() }
        )
        return exportPdfAndShare(context, "member_${member.memberCode}", table)
    }

    fun exportEReceiptPdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        receipt: com.example.data.EReceiptRecord
    ): Result<File> {
        val currency = settings.currencySymbol.ifBlank { "৳" }
        val summaryLines = listOf(
            "রসিদ নম্বর (Receipt No)" to receipt.receiptNumber,
            "সদস্যের নাম" to receipt.memberName,
            "সদস্য আইডি (Member ID)" to receipt.memberCode,
            "জমার ধরন" to BengaliFormatters.receiptCategoryLabel(receipt.category),
            "জমার মাধ্যম" to BengaliFormatters.paymentMethodLabel(receipt.paymentMethod),
            "জমার পরিমাণ" to BengaliFormatters.formatTaka(receipt.amount, currency),
            "লেনদেন আইডি (Transaction ID)" to receipt.transactionId,
            "তারিখ ও সময়" to receipt.issuedAtText.ifBlank { BengaliFormatters.formatTimestampBn(receipt.createdAt) },
            "অনুমোদনকারী এডমিন" to receipt.approvedByAdminName.ifBlank { "সুপার এডমিন" },
            "রসিদের অবস্থা" to receipt.status,
            "মন্তব্য" to receipt.notes.ifBlank { "ডিজিটাল ই-রসিদ যাচাইকৃত" }
        )
        val table = ReportTable(
            titleBn = "অফিসিয়াল ডিজিটাল ই-রসিদ (E-Receipt)",
            subtitle = "রসিদ: ${receipt.receiptNumber} • ${settings.contactPhone}",
            societyNameBn = settings.societyNameBn,
            societyNameEn = settings.societyNameEn,
            summaryLines = summaryLines,
            headers = listOf("বিবরণ", "মাধ্যম", "পরিমাণ", "স্ট্যাটাস"),
            rows = listOf(
                listOf(
                    BengaliFormatters.receiptCategoryLabel(receipt.category),
                    BengaliFormatters.paymentMethodLabel(receipt.paymentMethod),
                    BengaliFormatters.formatTaka(receipt.amount, currency),
                    receipt.status
                )
            )
        )
        return exportPdfAndShare(context, "ereceipt_${receipt.receiptNumber}", table)
    }

    fun exportPolicyStatementPdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        member: com.example.data.Member,
        loans: List<com.example.data.LoanRecord>,
        nominees: List<com.example.data.NomineeRecord>,
        receipts: List<com.example.data.EReceiptRecord>
    ): Result<File> {
        val currency = settings.currencySymbol.ifBlank { "৳" }
        val policyNo = member.policyNumber.ifBlank { "অনির্ধারিত" }
        val summaryLines = mutableListOf(
            "পলিসি নম্বর (Policy Number)" to policyNo,
            "পলিসি স্ট্যাটাস" to BengaliFormatters.memberStatusLabel(member.policyStatus.ifBlank { member.status }),
            "পলিসি শুরুর তারিখ" to BengaliFormatters.formatIsoDateBn(member.policyStartDate.ifBlank { member.joiningDate }),
            "পলিসি শেষ তারিখ" to BengaliFormatters.formatIsoDateBn(member.policyEndDate),
            "সদস্যের নাম ও আইডি" to "${member.name} (${member.memberCode})",
            "মোবাইল ও ঠিকানা" to "${member.phone.ifBlank { "-" }} • ${member.address.ifBlank { "-" }}",
            "মোট সঞ্চয় জমা" to BengaliFormatters.formatTaka(member.totalSavings, currency),
            "মোট গৃহীত ঋণ / পরিশোধ / বকেয়া" to "${BengaliFormatters.formatTaka(member.totalLoanTaken, currency)} / ${BengaliFormatters.formatTaka(member.totalLoanRepaid, currency)} / ${BengaliFormatters.formatTaka(member.outstandingLoan, currency)}",
            "নমিনি সংখ্যা" to "${BengaliFormatters.formatCount(nominees.size)} জন"
        )
        val rows = mutableListOf<List<String>>()
        loans.forEach { l ->
            rows += listOf(
                l.policyNumber.ifBlank { l.loanCode },
                "ঋণ (${BengaliFormatters.loanStatusLabel(l.status)})",
                BengaliFormatters.formatTaka(l.principalAmount, currency),
                "বকেয়া: ${BengaliFormatters.formatTaka(l.remainingBalance, currency)}"
            )
        }
        nominees.forEach { n ->
            rows += listOf(
                n.nomineeCode,
                "নমিনি: ${n.fullName} (${n.relation})",
                BengaliFormatters.formatPercentBn(n.sharePercentage),
                n.phone
            )
        }
        receipts.take(15).forEach { r ->
            rows += listOf(
                r.receiptNumber,
                BengaliFormatters.receiptCategoryLabel(r.category),
                BengaliFormatters.formatTaka(r.amount, currency),
                r.issuedAtText.ifBlank { "-" }
            )
        }
        if (rows.isEmpty()) {
            rows += listOf(policyNo, "সদস্য পলিসি সক্রিয়", BengaliFormatters.formatTaka(member.totalSavings, currency), "-")
        }
        val table = ReportTable(
            titleBn = "পলিসি স্টেটমেন্ট (Policy Statement)",
            subtitle = "পলিসি: $policyNo • তারিখ: ${BengaliFormatters.todayIsoDate()}",
            societyNameBn = settings.societyNameBn,
            societyNameEn = settings.societyNameEn,
            summaryLines = summaryLines,
            headers = listOf("রেফারেন্স / কোড", "বিবরণ", "পরিমাণ / অংশ", "তথ্য"),
            rows = rows
        )
        return exportPdfAndShare(context, "policy_${member.memberCode}", table)
    }

    fun exportMemberMoneyLedgerPdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        member: com.example.data.Member,
        report: MoneyLedgerReport,
        periodLabel: String,
        numberMode: LedgerNumberMode
    ): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeCode = member.memberCode.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "member" }
            val pdfFile = File(reportsDir, "khata_${safeCode}_${System.currentTimeMillis()}.pdf")
            val currency = settings.currencySymbol.ifBlank { "৳" }

            val pdfDoc = PdfDocument()
            // Landscape A4 (842 x 595) so full member name, wrapped description, and all 5 money columns fit cleanly without clipping
            val pageWidth = 842
            val pageHeight = 595
            val margin = 32f
            val usableWidth = pageWidth - margin * 2f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 148, 104)
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(55, 75, 68)
                textSize = 10.5f
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9.5f
            }
            val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 148, 104)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val debitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(211, 47, 47)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerBgPaint = Paint().apply { color = Color.rgb(22, 78, 99) }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val zebraPaint = Paint().apply { color = Color.rgb(245, 249, 252) }
            val linePaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.9f
            }

            // Column X coordinates & widths (Total = 778f)
            val dateW = 106f
            val descW = 330f
            val creditW = 114f
            val debitW = 114f
            val balW = usableWidth - dateW - descW - creditW - debitW // 114f

            val colXDate = margin + 4f
            val colXDesc = margin + dateW + 6f
            val colXCredit = margin + dateW + descW + 6f
            val colXDebit = margin + dateW + descW + creditW + 6f
            val colXBal = margin + dateW + descW + creditW + debitW + 6f

            fun wrapTextLines(text: String, paint: Paint, maxWidth: Float): List<String> {
                val clean = text.trim().ifBlank { "—" }
                val lines = mutableListOf<String>()
                var remaining = clean
                while (remaining.isNotEmpty()) {
                    val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                    if (count >= remaining.length) {
                        lines += remaining
                        break
                    }
                    val slice = remaining.substring(0, count)
                    val lastSpace = slice.lastIndexOf(' ')
                    val breakIdx = if (lastSpace > count / 2) lastSpace else count
                    lines += remaining.substring(0, breakIdx).trimEnd()
                    remaining = remaining.substring(breakIdx).trimStart()
                }
                return lines
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDoc.startPage(pageInfo)
            var canvas = page.canvas
            var y = 38f

            // Header Banner
            canvas.drawText(settings.societyNameBn, margin, y, titlePaint)
            y += 16f
            canvas.drawText("ডিজিটাল টাকা হিসাব খাতা • সময়কাল: $periodLabel", margin, y, boldPaint)
            y += 14f
            val memberNameLines = wrapTextLines(
                "সদস্যের নাম: ${member.name}${if (member.nameEn.isNotBlank()) " (${member.nameEn})" else ""}  |  আইডি: ${member.memberCode}  |  মোবাইল: ${member.phone.ifBlank { "-" }}",
                subPaint,
                usableWidth
            )
            memberNameLines.forEach { line ->
                canvas.drawText(line, margin, y, subPaint)
                y += 13f
            }
            val summaryText = "মোট জমা: ${MoneyLedgerCalculator.formatAmount(report.totalCredit, currency, numberMode)}   •   " +
                "মোট উত্তোলন: ${MoneyLedgerCalculator.formatAmount(report.totalDebit, currency, numberMode)}   •   " +
                "বর্তমান ব্যালেন্স: ${MoneyLedgerCalculator.formatAmount(report.closingBalance, currency, numberMode)}"
            canvas.drawText(summaryText, margin, y + 2f, boldPaint)
            y += 12f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 16f

            fun drawTableHeader() {
                canvas.drawRect(margin, y - 13f, pageWidth - margin, y + 7f, headerBgPaint)
                canvas.drawText("তারিখ", colXDate, y, headerTextPaint)
                canvas.drawText("বিবরণ", colXDesc, y, headerTextPaint)
                canvas.drawText("জমা ($currency)", colXCredit, y, headerTextPaint)
                canvas.drawText("উত্তোলন ($currency)", colXDebit, y, headerTextPaint)
                canvas.drawText("ব্যালেন্স ($currency)", colXBal, y, headerTextPaint)
                y += 18f
            }

            drawTableHeader()

            val orderedForPdf = report.rows.sortedWith(
                compareBy<MoneyLedgerRow> { it.dateIso.ifBlank { "9999-99-99" } }
                    .thenBy { it.sortEpochMillis }
                    .thenBy { it.rowKey }
            )

            orderedForPdf.forEachIndexed { idx, row ->
                val descFull = buildString {
                    append(row.description)
                    if (row.referenceCode.isNotBlank()) {
                        append(" [")
                        append(row.referenceCode)
                        append("]")
                    }
                }
                val descLines = wrapTextLines(descFull, bodyPaint, descW - 10f)
                val dateText = MoneyLedgerCalculator.formatCompactDate(row.dateIso, numberMode)
                val creditText = if (row.creditAmount > 0.004) MoneyLedgerCalculator.formatAmount(row.creditAmount, currency, numberMode) else "—"
                val debitText = if (row.debitAmount > 0.004) MoneyLedgerCalculator.formatAmount(row.debitAmount, currency, numberMode) else "—"
                val balText = MoneyLedgerCalculator.formatAmount(row.runningBalance, currency, numberMode)
                val rowHeight = (descLines.size * 13f).coerceAtLeast(16f) + 6f

                if (y + rowHeight > pageHeight - 36f) {
                    pdfDoc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDoc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 40f
                    drawTableHeader()
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y - 12f, pageWidth - margin, y - 12f + rowHeight, zebraPaint)
                }
                canvas.drawText(dateText, colXDate, y, bodyPaint)
                descLines.forEachIndexed { lineIdx, lineStr ->
                    canvas.drawText(lineStr, colXDesc, y + lineIdx * 13f, bodyPaint)
                }
                canvas.drawText(creditText, colXCredit, y, if (row.creditAmount > 0.004) creditPaint else bodyPaint)
                canvas.drawText(debitText, colXDebit, y, if (row.debitAmount > 0.004) debitPaint else bodyPaint)
                canvas.drawText(balText, colXBal, y, boldPaint)

                val bottomY = y - 12f + rowHeight
                canvas.drawLine(margin, bottomY, pageWidth - margin, bottomY, linePaint)
                y = bottomY + 13f
            }

            pdfDoc.finishPage(page)
            FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            shareFile(context, pdfFile, "application/pdf", "ডিজিটাল টাকা হিসাব খাতা")
            Result.success(pdfFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun sharePlainText(context: Context, title: String, text: String): Result<Unit> {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, "$title শেয়ার করুন").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportSavingsProfitCalculatorPdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        result: SavingsProfitCalculationResult
    ): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val pdfFile = File(reportsDir, "savings_profit_calc_${System.currentTimeMillis()}.pdf")
            val currency = settings.currencySymbol.ifBlank { "৳" }

            val pdfDoc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 36f
            val usableWidth = pageWidth - margin * 2f

            val deepBlue = Color.rgb(15, 41, 107)
            val royalBlue = Color.rgb(29, 78, 216)
            val skyBlue = Color.rgb(2, 132, 199)
            val softBlueBg = Color.rgb(239, 246, 255)
            val softCyanBg = Color.rgb(224, 242, 254)
            val darkSlate = Color.rgb(15, 23, 42)
            val mutedSlate = Color.rgb(71, 85, 105)
            val borderBlue = Color.rgb(191, 219, 254)

            val headerBgPaint = Paint().apply { color = deepBlue }
            val accentStripePaint = Paint().apply { color = royalBlue }
            val titleWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(219, 234, 254)
                textSize = 10.5f
            }
            val sectionHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepBlue
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedSlate
                textSize = 10.5f
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkSlate
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val blueBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = royalBlue
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val skyBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = skyBlue
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cardFill1 = Paint().apply { color = softBlueBg }
            val cardFill2 = Paint().apply { color = softCyanBg }
            val cardStroke = Paint().apply {
                color = borderBlue
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val dividerPaint = Paint().apply {
                color = borderBlue
                strokeWidth = 0.9f
            }
            val disclaimerBgPaint = Paint().apply { color = Color.rgb(248, 250, 252) }
            val disclaimerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedSlate
                textSize = 9.8f
            }

            fun wrapLines(text: String, paint: Paint, maxWidth: Float): List<String> {
                val clean = text.trim().ifBlank { "—" }
                val lines = mutableListOf<String>()
                var remaining = clean
                while (remaining.isNotEmpty()) {
                    val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                    if (count >= remaining.length) {
                        lines += remaining
                        break
                    }
                    val slice = remaining.substring(0, count)
                    val lastSpace = slice.lastIndexOf(' ')
                    val breakIdx = if (lastSpace > count / 2) lastSpace else count
                    lines += remaining.substring(0, breakIdx).trimEnd()
                    remaining = remaining.substring(breakIdx).trimStart()
                }
                return lines
            }

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            // Blue Header Banner
            canvas.drawRoundRect(margin, 32f, pageWidth - margin, 118f, 12f, 12f, headerBgPaint)
            canvas.drawRect(margin, 110f, pageWidth - margin, 118f, accentStripePaint)
            canvas.drawText(settings.societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" }, margin + 16f, 60f, titleWhitePaint)
            if (settings.societyNameEn.isNotBlank()) {
                canvas.drawText(settings.societyNameEn, margin + 16f, 77f, subWhitePaint)
            }
            canvas.drawText(
                "সঞ্চয় ও মুনাফার হিসাব রিপোর্ট • তারিখ: ${BengaliFormatters.formatIsoDateBn(BengaliFormatters.todayIsoDate())}",
                margin + 16f,
                98f,
                subWhitePaint
            )

            var y = 148f
            val p1Rate = SavingsProfitCalculator.formatPercentBn(result.planPrimary.ratePercent)
            val p2Rate = SavingsProfitCalculator.formatPercentBn(result.planSecondary.ratePercent)

            // Two Distinct Blue Result Cards Side-by-Side
            val gap = 12f
            val boxW = (usableWidth - gap) / 2f
            val boxTop = y
            val boxBottom = y + 108f

            // Primary Rate Card
            canvas.drawRoundRect(margin, boxTop, margin + boxW, boxBottom, 10f, 10f, cardFill1)
            canvas.drawRoundRect(margin, boxTop, margin + boxW, boxBottom, 10f, 10f, cardStroke)
            canvas.drawText("$p1Rate লাভের হিসাব", margin + 14f, boxTop + 24f, sectionHeaderPaint)
            canvas.drawText(
                "মোট লাভ: ${BengaliFormatters.formatTaka(result.planPrimary.profitAmount, currency)}",
                margin + 14f,
                boxTop + 48f,
                valuePaint
            )
            canvas.drawText("আসলসহ সর্বমোট:", margin + 14f, boxTop + 70f, labelPaint)
            canvas.drawText(
                BengaliFormatters.formatTaka(result.planPrimary.totalMaturityAmount, currency),
                margin + 14f,
                boxTop + 92f,
                blueBigPaint
            )

            // Secondary Rate Card
            val box2Left = margin + boxW + gap
            canvas.drawRoundRect(box2Left, boxTop, box2Left + boxW, boxBottom, 10f, 10f, cardFill2)
            canvas.drawRoundRect(box2Left, boxTop, box2Left + boxW, boxBottom, 10f, 10f, cardStroke)
            canvas.drawText("$p2Rate লাভের হিসাব", box2Left + 14f, boxTop + 24f, sectionHeaderPaint)
            canvas.drawText(
                "মোট লাভ: ${BengaliFormatters.formatTaka(result.planSecondary.profitAmount, currency)}",
                box2Left + 14f,
                boxTop + 48f,
                valuePaint
            )
            canvas.drawText("আসলসহ সর্বমোট:", box2Left + 14f, boxTop + 70f, labelPaint)
            canvas.drawText(
                BengaliFormatters.formatTaka(result.planSecondary.totalMaturityAmount, currency),
                box2Left + 14f,
                boxTop + 92f,
                skyBigPaint
            )

            y = boxBottom + 18f

            result.planCustom?.let { custom ->
                val pCustomRate = SavingsProfitCalculator.formatPercentBn(custom.ratePercent)
                val customTop = y
                val customBottom = y + 66f
                canvas.drawRoundRect(margin, customTop, pageWidth - margin, customBottom, 10f, 10f, cardFill1)
                canvas.drawRoundRect(margin, customTop, pageWidth - margin, customBottom, 10f, 10f, cardStroke)
                canvas.drawText("নিজের নির্ধারিত $pCustomRate লাভের হিসাব", margin + 14f, customTop + 22f, sectionHeaderPaint)
                canvas.drawText(
                    "মোট লাভ: ${BengaliFormatters.formatTaka(custom.profitAmount, currency)}",
                    margin + 14f,
                    customTop + 44f,
                    valuePaint
                )
                val customMaturity = "আসলসহ সর্বমোট: ${BengaliFormatters.formatTaka(custom.totalMaturityAmount, currency)}"
                val cmWidth = blueBigPaint.measureText(customMaturity)
                canvas.drawText(
                    customMaturity,
                    pageWidth - margin - 14f - cmWidth,
                    customTop + 46f,
                    blueBigPaint
                )
                y = customBottom + 20f
            } ?: run {
                y += 10f
            }

            // Detailed Report Breakdown
            canvas.drawText("বিস্তারিত হিসাব বিবরণী", margin, y, sectionHeaderPaint)
            y += 12f
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 20f

            val reportRows = buildList {
                add("মাসিক সঞ্চয়ের পরিমাণ" to BengaliFormatters.formatTaka(result.monthlySavings, currency))
                add("নির্বাচিত মেয়াদ" to result.durationDisplayBn)
                add("মোট কিস্তি বা মাসের সংখ্যা" to "${BengaliFormatters.formatCount(result.totalMonths)}টি মাস")
                add("মোট আসল জমা" to BengaliFormatters.formatTaka(result.totalPrincipal, currency))
                add("$p1Rate হিসাবে মোট লাভ" to BengaliFormatters.formatTaka(result.planPrimary.profitAmount, currency))
                add("$p1Rate হিসাবে আসলসহ মোট টাকা" to BengaliFormatters.formatTaka(result.planPrimary.totalMaturityAmount, currency))
                add("$p2Rate হিসাবে মোট লাভ" to BengaliFormatters.formatTaka(result.planSecondary.profitAmount, currency))
                add("$p2Rate হিসাবে আসলসহ মোট টাকা" to BengaliFormatters.formatTaka(result.planSecondary.totalMaturityAmount, currency))
                result.planCustom?.let { custom ->
                    val pCustomRate = SavingsProfitCalculator.formatPercentBn(custom.ratePercent)
                    add("নিজের নির্ধারিত $pCustomRate হিসাবে মোট লাভ" to BengaliFormatters.formatTaka(custom.profitAmount, currency))
                    add("নিজের নির্ধারিত $pCustomRate হিসাবে আসলসহ মোট" to BengaliFormatters.formatTaka(custom.totalMaturityAmount, currency))
                }
            }

            val rowStep = if (result.planCustom != null) 23f else 28f
            reportRows.forEachIndexed { idx, (label, value) ->
                if (idx % 2 == 0) {
                    canvas.drawRect(margin, y - 15f, pageWidth - margin, y + 8f, cardFill1)
                }
                canvas.drawText(label, margin + 10f, y, labelPaint)
                val valW = valuePaint.measureText(value)
                canvas.drawText(value, pageWidth - margin - 10f - valW, y, valuePaint)
                y += rowStep
            }

            y += 16f

            // Mandatory Disclaimer Box
            val noteLines = wrapLines(result.disclaimerNoteBn, disclaimerTextPaint, usableWidth - 24f)
            val noteBoxHeight = (noteLines.size * 15f) + 24f
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + noteBoxHeight, 8f, 8f, disclaimerBgPaint)
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + noteBoxHeight, 8f, 8f, cardStroke)
            var noteY = y + 19f
            noteLines.forEach { line ->
                canvas.drawText(line, margin + 12f, noteY, disclaimerTextPaint)
                noteY += 15f
            }

            pdfDoc.finishPage(page)
            FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            shareFile(context, pdfFile, "application/pdf", "সঞ্চয় ও মুনাফার হিসাব রিপোর্ট")
            Result.success(pdfFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportSavingsProfitPlanPdfAndShare(
        context: Context,
        settings: com.example.data.SocietySettings,
        plan: com.example.data.SavingsProfitPlan
    ): Result<File> {
        return try {
            val currency = settings.currencySymbol.ifBlank { "৳" }
            val tiers = SavingsProfitCalculator.buildPlanRateTiers(plan)
            val durationDisplay = SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)
            val totalMonths = plan.totalMonths.takeIf { it > 0 }
                ?: if (plan.durationUnit.equals("YEARS", true)) plan.durationValue * 12 else plan.durationValue
            val audienceSummary = com.example.data.SavingsPlanAudienceHelper.audienceSummaryBn(plan)

            val fileName = "somiti_dps_plan_${plan.planCode.ifBlank { "plan" }}_${System.currentTimeMillis()}.pdf"
            val pdfFile = File(context.cacheDir, fileName)
            val pdfDoc = PdfDocument()

            val pageWidth = 595
            val pageHeight = 842
            val margin = 34f
            val usableWidth = pageWidth - margin * 2f

            val deepBlue = Color.rgb(15, 41, 107)
            val royalBlue = Color.rgb(29, 78, 216)
            val softBlueBg = Color.rgb(239, 246, 255)
            val darkSlate = Color.rgb(15, 23, 42)
            val mutedSlate = Color.rgb(71, 85, 105)
            val borderBlue = Color.rgb(191, 219, 254)

            val headerBgPaint = Paint().apply { color = deepBlue }
            val accentStripePaint = Paint().apply { color = royalBlue }
            val tableHeaderPaint = Paint().apply { color = deepBlue }
            val rowAltPaint = Paint().apply { color = softBlueBg }
            val cellBorderPaint = Paint().apply {
                color = borderBlue
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val titleWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(219, 234, 254)
                textSize = 10.5f
            }
            val tableHeaderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sectionHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepBlue
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedSlate
                textSize = 10f
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkSlate
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = royalBlue
                textSize = 10.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            fun wrapLines(text: String, paint: Paint, maxWidth: Float): List<String> {
                val clean = text.trim().ifBlank { "—" }
                val lines = mutableListOf<String>()
                var remaining = clean
                while (remaining.isNotEmpty()) {
                    val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                    if (count >= remaining.length) {
                        lines += remaining
                        break
                    }
                    val slice = remaining.substring(0, count)
                    val lastSpace = slice.lastIndexOf(' ')
                    val breakIdx = if (lastSpace > count / 2) lastSpace else count
                    lines += remaining.substring(0, breakIdx).trimEnd()
                    remaining = remaining.substring(breakIdx).trimStart()
                }
                return lines
            }

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            // Somiti Branded Header Banner
            canvas.drawRoundRect(margin, 32f, pageWidth - margin, 126f, 12f, 12f, headerBgPaint)
            canvas.drawRect(margin, 118f, pageWidth - margin, 126f, accentStripePaint)
            canvas.drawText(settings.societyNameBn.ifBlank { "বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি" }, margin + 16f, 58f, titleWhitePaint)
            canvas.drawText("সঞ্চয় ও মুনাফার পরিকল্পনা (DPS তুলনামূলক বিবরণী)", margin + 16f, 78f, subWhitePaint)
            canvas.drawText(
                "পরিকল্পনা: ${plan.planName} • কোড: ${plan.planCode.ifBlank { plan.id }} • তারিখ: ${BengaliFormatters.formatIsoDateBn(BengaliFormatters.todayIsoDate())}",
                margin + 16f,
                98f,
                subWhitePaint
            )
            canvas.drawText("প্রাপক: $audienceSummary", margin + 16f, 112f, subWhitePaint)

            var y = 148f

            // Summary Key Metrics Card
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 76f, 10f, 10f, rowAltPaint)
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 76f, 10f, 10f, cellBorderPaint)
            val colW = usableWidth / 2f
            canvas.drawText("মাসিক সঞ্চয়ের পরিমাণ", margin + 12f, y + 20f, labelPaint)
            canvas.drawText(BengaliFormatters.formatTaka(plan.monthlySavings, currency), margin + 12f, y + 36f, valuePaint)
            canvas.drawText("মেয়াদ ও মোট কিস্তি", margin + colW + 12f, y + 20f, labelPaint)
            canvas.drawText("$durationDisplay (${BengaliFormatters.formatCount(totalMonths)} মাস)", margin + colW + 12f, y + 36f, valuePaint)
            canvas.drawText("মোট জমাকৃত আসল", margin + 12f, y + 54f, labelPaint)
            canvas.drawText(BengaliFormatters.formatTaka(plan.totalPrincipal, currency), margin + 12f, y + 69f, highlightPaint)
            canvas.drawText("অবস্থা", margin + colW + 12f, y + 54f, labelPaint)
            canvas.drawText(if (plan.published) "Published (প্রকাশিত)" else "Unpublished (খসড়া)", margin + colW + 12f, y + 69f, valuePaint)

            y += 96f

            // DPS Comparison Table
            canvas.drawText("মুনাফার হার অনুযায়ী তুলনামূলক সারণি (DPS Table)", margin, y, sectionHeaderPaint)
            y += 12f

            val colWidths = floatArrayOf(0.18f, 0.22f, 0.20f, 0.18f, 0.22f).map { it * usableWidth }
            val tableHeaders = listOf("লাভের হার", "মাসিক জমা", "মোট আসল", "মোট লাভ", "মেয়াদান্তে মোট")
            val headerH = 28f
            canvas.drawRect(margin, y, pageWidth - margin, y + headerH, tableHeaderPaint)
            var cx = margin
            tableHeaders.forEachIndexed { idx, h ->
                canvas.drawText(h, cx + 8f, y + 18f, tableHeaderTextPaint)
                cx += colWidths[idx]
            }
            y += headerH

            val rowH = 26f
            tiers.forEachIndexed { rIdx, tier ->
                if (rIdx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowH, rowAltPaint)
                }
                canvas.drawRect(margin, y, pageWidth - margin, y + rowH, cellBorderPaint)
                val rowVals = listOf(
                    SavingsProfitCalculator.formatPercentBn(tier.ratePercent),
                    BengaliFormatters.formatTaka(plan.monthlySavings, currency),
                    BengaliFormatters.formatTaka(plan.totalPrincipal, currency),
                    BengaliFormatters.formatTaka(tier.profitAmount, currency),
                    BengaliFormatters.formatTaka(tier.totalMaturityAmount, currency)
                )
                var rx = margin
                rowVals.forEachIndexed { idx, cellText ->
                    val p = if (idx == 4 || idx == 0) highlightPaint else valuePaint
                    canvas.drawText(cellText, rx + 8f, y + 17f, p)
                    rx += colWidths[idx]
                }
                y += rowH
            }

            y += 20f
            val noteText = buildString {
                if (plan.notes.isNotBlank()) {
                    append("বিশেষ নোট: ${plan.notes}\n")
                }
                append("বিশেষ নির্দেশনা: এটি সমিতির এডমিন কর্তৃক প্রকাশিত সঞ্চয় ও মুনাফার পরিকল্পনা। এই পরিকল্পনা দেখার ফলে সদস্যের ব্যক্তিগত সঞ্চয় ব্যালেন্সে কোনো পরিবর্তন হয় না।")
            }
            val noteLines = wrapLines(noteText, labelPaint, usableWidth - 24f)
            val noteBoxH = (noteLines.size * 15f) + 22f
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + noteBoxH, 8f, 8f, rowAltPaint)
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + noteBoxH, 8f, 8f, cellBorderPaint)
            var ny = y + 18f
            noteLines.forEach { line ->
                canvas.drawText(line, margin + 12f, ny, labelPaint)
                ny += 15f
            }

            pdfDoc.finishPage(page)
            FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            shareFile(context, pdfFile, "application/pdf", "সঞ্চয় ও মুনাফার পরিকল্পনা")
            Result.success(pdfFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

