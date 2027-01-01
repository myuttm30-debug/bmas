package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Expense
import com.example.data.FdrAccount
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.Member
import com.example.data.SavingsTransaction
import com.example.data.SocietySettings
import com.example.ui.components.ChartBarItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.FinancialDonutChart
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ReportPeriod(val labelBn: String) {
    DAILY("দৈনিক"),
    WEEKLY("সাপ্তাহিক"),
    MONTHLY("মাসিক"),
    YEARLY("বাৎসরিক"),
    ALL("সর্বমোট")
}

private enum class ReportCategory(val labelBn: String) {
    SUMMARY("সারসংক্ষেপ"),
    SAVINGS("সঞ্চয়"),
    LOANS("ঋণ"),
    FDR("এফডিআর"),
    EXPENSES("খরচ"),
    MEMBERS("সদস্যভিত্তিক")
}

@Composable
fun ReportsScreen(
    settings: SocietySettings,
    members: List<Member>,
    savings: List<SavingsTransaction>,
    loans: List<LoanRecord>,
    repayments: List<LoanRepayment>,
    expenses: List<Expense>,
    onExportFeedback: (String) -> Unit,
    fdrAccounts: List<FdrAccount> = emptyList()
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol
    var period by remember { mutableStateOf(ReportPeriod.MONTHLY) }
    var category by remember { mutableStateOf(ReportCategory.SUMMARY) }

    val dateCutoff = remember(period) {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        when (period) {
            ReportPeriod.DAILY -> sdf.format(Date())
            ReportPeriod.WEEKLY -> {
                cal.add(Calendar.DAY_OF_YEAR, -7)
                sdf.format(cal.time)
            }
            ReportPeriod.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                sdf.format(cal.time)
            }
            ReportPeriod.YEARLY -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                sdf.format(cal.time)
            }
            ReportPeriod.ALL -> "0000-00-00"
        }
    }

    val filteredSavings = remember(savings, dateCutoff) {
        savings.filter { it.depositDate >= dateCutoff }
    }
    val filteredLoans = remember(loans, dateCutoff) {
        loans.filter { it.applicationDate >= dateCutoff }
    }
    val filteredRepayments = remember(repayments, dateCutoff) {
        repayments.filter { it.paymentDate >= dateCutoff }
    }
    val filteredExpenses = remember(expenses, dateCutoff) {
        expenses.filter { it.expenseDate >= dateCutoff }
    }
    val filteredFdrs = remember(fdrAccounts, dateCutoff) {
        fdrAccounts.filter { it.openingDate >= dateCutoff }
    }

    val depositsSum = filteredSavings.filter { it.type == "DEPOSIT" }.sumOf { it.amount }
    val withdrawalsSum = filteredSavings.filter { it.type == "WITHDRAWAL" }.sumOf { it.amount }
    val netSavingsSum = (depositsSum - withdrawalsSum).coerceAtLeast(0.0)
    val loansDistributedSum = filteredLoans
        .filter { it.status in listOf("APPROVED", "ACTIVE", "COMPLETED") }
        .sumOf { it.principalAmount }
    val repaymentsSum = filteredRepayments.sumOf { it.amount }
    val expensesSum = filteredExpenses.sumOf { it.amount }
    val netFlow = depositsSum + repaymentsSum - withdrawalsSum - loansDistributedSum - expensesSum

    val barItems = listOf(
        ChartBarItem("সঞ্চয় জমা", depositsSum, SomitiGreenPrimary),
        ChartBarItem("ঋণ বিতরণ", loansDistributedSum, SomitiBlueBright),
        ChartBarItem("কিস্তি আদায়", repaymentsSum, SomitiBluePrimary),
        ChartBarItem("মোট খরচ", expensesSum, SomitiRedError)
    )

    val donutItems = listOf(
        ChartBarItem("সঞ্চয় জমা", depositsSum, SomitiGreenPrimary),
        ChartBarItem("সঞ্চয় উত্তোলন", withdrawalsSum, SomitiAmberPrimary),
        ChartBarItem("ঋণ বিতরণ", loansDistributedSum, SomitiBluePrimary),
        ChartBarItem("খরচ", expensesSum, SomitiRedError)
    )

    fun buildExportTable(): ReportExporter.ReportTable {
        val periodTitle = "${category.labelBn} রিপোর্ট (${period.labelBn})"
        val subtitle = "সময়কাল: ${if (period == ReportPeriod.ALL) "সর্বমোট" else "${BengaliFormatters.formatIsoDateBn(dateCutoff)} থেকে আজ"}"
        val summary = listOf(
            "মোট সঞ্চয় জমা" to BengaliFormatters.formatTaka(depositsSum, currency),
            "মোট উত্তোলন" to BengaliFormatters.formatTaka(withdrawalsSum, currency),
            "মোট ঋণ বিতরণ" to BengaliFormatters.formatTaka(loansDistributedSum, currency),
            "মোট কিস্তি আদায়" to BengaliFormatters.formatTaka(repaymentsSum, currency),
            "মোট খরচ" to BengaliFormatters.formatTaka(expensesSum, currency),
            "নিট আর্থিক প্রবাহ" to BengaliFormatters.formatTaka(netFlow, currency)
        )
        return when (category) {
            ReportCategory.SAVINGS -> ReportExporter.ReportTable(
                titleBn = periodTitle,
                subtitle = subtitle,
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                summaryLines = summary,
                headers = listOf("কোড", "সদস্য", "ধরন", "মাধ্যম", "তারিখ", "টাকা"),
                rows = filteredSavings.map {
                    listOf(
                        it.transactionCode,
                        it.memberName,
                        BengaliFormatters.txTypeLabel(it.type),
                        BengaliFormatters.paymentMethodLabel(it.paymentMethod),
                        it.depositDate,
                        BengaliFormatters.formatTaka(it.amount, currency)
                    )
                }
            )
            ReportCategory.LOANS -> ReportExporter.ReportTable(
                titleBn = periodTitle,
                subtitle = subtitle,
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                summaryLines = summary,
                headers = listOf("কোড", "সদস্য", "মূল ঋণ", "পরিশোধ", "বকেয়া", "অবস্থা"),
                rows = filteredLoans.map {
                    listOf(
                        it.loanCode,
                        it.memberName,
                        BengaliFormatters.formatTaka(it.principalAmount, currency),
                        BengaliFormatters.formatTaka(it.paidAmount, currency),
                        BengaliFormatters.formatTaka(it.remainingBalance, currency),
                        BengaliFormatters.loanStatusLabel(it.status)
                    )
                }
            )
            ReportCategory.FDR -> {
                val today = BengaliFormatters.todayIsoDate()
                val validFdr = filteredFdrs.filter { it.effectiveStatus(today) != "CANCELLED" }
                ReportExporter.ReportTable(
                    titleBn = periodTitle,
                    subtitle = subtitle,
                    societyNameBn = settings.societyNameBn,
                    societyNameEn = settings.societyNameEn,
                    summaryLines = listOf(
                        "মোট এফডিআর অ্যাকাউন্ট" to "${BengaliFormatters.formatCount(filteredFdrs.size)}টি",
                        "চলমান এফডিআর" to "${BengaliFormatters.formatCount(filteredFdrs.count { it.effectiveStatus(today) == "ACTIVE" })}টি",
                        "মেয়াদোত্তীর্ণ এফডিআর" to "${BengaliFormatters.formatCount(filteredFdrs.count { it.effectiveStatus(today) == "MATURED" })}টি",
                        "মোট এফডিআর জমা" to BengaliFormatters.formatTaka(validFdr.sumOf { it.depositAmount }, currency),
                        "মোট প্রত্যাশিত মুনাফা" to BengaliFormatters.formatTaka(validFdr.sumOf { it.expectedProfit }, currency),
                        "মোট মেয়াদপূর্তি প্রাপ্য" to BengaliFormatters.formatTaka(validFdr.sumOf { it.maturityAmount }, currency)
                    ),
                    headers = listOf("এফডিআর নং", "সদস্য", "জমা", "মুনাফা", "মেয়াদপূর্তি", "অবস্থা"),
                    rows = filteredFdrs.map { fdr ->
                        listOf(
                            fdr.fdrAccountNumber,
                            fdr.memberName,
                            BengaliFormatters.formatTaka(fdr.depositAmount, currency),
                            BengaliFormatters.formatTaka(fdr.expectedProfit, currency),
                            fdr.maturityDate,
                            BengaliFormatters.fdrStatusLabel(fdr.effectiveStatus(today))
                        )
                    }
                )
            }
            ReportCategory.EXPENSES -> ReportExporter.ReportTable(
                titleBn = periodTitle,
                subtitle = subtitle,
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                summaryLines = summary,
                headers = listOf("কোড", "খাত", "তারিখ", "বিবরণ", "পরিমাণ"),
                rows = filteredExpenses.map {
                    listOf(
                        it.expenseCode,
                        BengaliFormatters.expenseCategoryLabel(it.category),
                        it.expenseDate,
                        it.description,
                        BengaliFormatters.formatTaka(it.amount, currency)
                    )
                }
            )
            ReportCategory.MEMBERS -> ReportExporter.ReportTable(
                titleBn = periodTitle,
                subtitle = subtitle,
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                summaryLines = summary,
                headers = listOf("আইডি", "নাম", "অবস্থা", "সঞ্চয়", "ঋণ গ্রহণ", "বকেয়া ঋণ"),
                rows = members.map {
                    listOf(
                        it.memberCode,
                        it.name,
                        BengaliFormatters.memberStatusLabel(it.status),
                        BengaliFormatters.formatTaka(it.totalSavings, currency),
                        BengaliFormatters.formatTaka(it.totalLoanTaken, currency),
                        BengaliFormatters.formatTaka(it.outstandingLoan, currency)
                    )
                }
            )
            ReportCategory.SUMMARY -> ReportExporter.ReportTable(
                titleBn = periodTitle,
                subtitle = subtitle,
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                summaryLines = summary,
                headers = listOf("খাত", "পরিমাণ"),
                rows = summary.map { listOf(it.first, it.second) }
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "আর্থিক রিপোর্ট ও বিশ্লেষণ",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                // Period Filter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = { period = p },
                            label = { Text(p.labelBn) }
                        )
                    }
                }

                // Category Filter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportCategory.entries.forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c.labelBn) }
                        )
                    }
                }

                // Export Buttons (PDF & Excel)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val res = ReportExporter.exportPdfAndShare(context, "somiti_report_${period.name.lowercase()}", buildExportTable())
                            onExportFeedback(if (res.isSuccess) "PDF রিপোর্ট এক্সপোর্ট হয়েছে!" else "PDF তৈরি ব্যর্থ হয়েছে।")
                        },
                        modifier = Modifier.weight(1f).testTag("report_export_pdf"),
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF ডাউনলোড")
                    }
                    OutlinedButton(
                        onClick = {
                            val res = ReportExporter.exportExcelCsvAndShare(context, "somiti_report_${period.name.lowercase()}", buildExportTable())
                            onExportFeedback(if (res.isSuccess) "Excel (.csv) রিপোর্ট এক্সপোর্ট হয়েছে!" else "Excel তৈরি ব্যর্থ হয়েছে।")
                        },
                        modifier = Modifier.weight(1f).testTag("report_export_excel")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Excel ডাউনলোড")
                    }
                }
            }
        }

        // Visual Charts Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "${period.labelBn} আর্থিক তুলনামূলক চার্ট",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FinancialBarChart(items = barItems, currencySymbol = currency)
                    HorizontalDivider()
                    FinancialDonutChart(
                        items = donutItems,
                        centerLabel = "নিট প্রবাহ",
                        centerValue = BengaliFormatters.formatTaka(netFlow, currency)
                    )
                }
            }
        }

        // Tab-Specific Detail Rows
        when (category) {
            ReportCategory.SUMMARY -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("সারসংক্ষেপ বিবরণী (${period.labelBn})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            ReportSummaryLine("মোট সঞ্চয় জমা", BengaliFormatters.formatTaka(depositsSum, currency), SomitiGreenPrimary)
                            ReportSummaryLine("মোট সঞ্চয় উত্তোলন", BengaliFormatters.formatTaka(withdrawalsSum, currency), SomitiAmberPrimary)
                            ReportSummaryLine("নিট সঞ্চয়", BengaliFormatters.formatTaka(netSavingsSum, currency), SomitiBluePrimary)
                            ReportSummaryLine("মোট ঋণ বিতরণ", BengaliFormatters.formatTaka(loansDistributedSum, currency), SomitiBlueBright)
                            ReportSummaryLine("মোট কিস্তি আদায়", BengaliFormatters.formatTaka(repaymentsSum, currency), SomitiGreenPrimary)
                            ReportSummaryLine("মোট খরচ", BengaliFormatters.formatTaka(expensesSum, currency), SomitiRedError)
                            HorizontalDivider()
                            ReportSummaryLine("সর্বমোট নিট প্রবাহ", BengaliFormatters.formatTaka(netFlow, currency), MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            ReportCategory.SAVINGS -> {
                if (filteredSavings.isEmpty()) {
                    item { EmptyStateCard(Icons.Rounded.Assessment, "এই সময়কালে কোনো সঞ্চয় লেনদেন নেই", "অন্য সময়কাল নির্বাচন করে দেখুন।") }
                } else {
                    items(filteredSavings, key = { it.id }) { tx ->
                        ReportRowCard(
                            title = "${tx.memberName} (${tx.transactionCode})",
                            subtitle = "${BengaliFormatters.txTypeLabel(tx.type)} • ${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)} • ${BengaliFormatters.formatIsoDateBn(tx.depositDate)}",
                            amount = BengaliFormatters.formatTaka(tx.amount, currency),
                            isPositive = tx.type == "DEPOSIT"
                        )
                    }
                }
            }

            ReportCategory.LOANS -> {
                if (filteredLoans.isEmpty()) {
                    item { EmptyStateCard(Icons.Rounded.Assessment, "এই সময়কালে কোনো ঋণ রেকর্ড নেই", "অন্য সময়কাল নির্বাচন করে দেখুন।") }
                } else {
                    items(filteredLoans, key = { it.id }) { loan ->
                        ReportRowCard(
                            title = "${loan.memberName} (${loan.loanCode})",
                            subtitle = "${BengaliFormatters.loanStatusLabel(loan.status)} • পরিশোধ: ${BengaliFormatters.formatTaka(loan.paidAmount, currency)} • বকেয়া: ${BengaliFormatters.formatTaka(loan.remainingBalance, currency)}",
                            amount = BengaliFormatters.formatTaka(loan.principalAmount, currency),
                            isPositive = loan.status == "COMPLETED"
                        )
                    }
                }
            }

            ReportCategory.FDR -> {
                if (filteredFdrs.isEmpty()) {
                    item { EmptyStateCard(Icons.Rounded.Assessment, "এই সময়কালে কোনো এফডিআর রেকর্ড নেই", "অন্য সময়কাল নির্বাচন করে দেখুন।") }
                } else {
                    val today = BengaliFormatters.todayIsoDate()
                    items(filteredFdrs, key = { it.id }) { fdr ->
                        val effStatus = fdr.effectiveStatus(today)
                        ReportRowCard(
                            title = "${fdr.memberName} (${fdr.fdrAccountNumber})",
                            subtitle = "${BengaliFormatters.fdrStatusLabel(effStatus)} • হার: ${BengaliFormatters.formatPercentBn(fdr.annualInterestRate)} • মেয়াদপূর্তি: ${BengaliFormatters.formatIsoDateBn(fdr.maturityDate)}",
                            amount = BengaliFormatters.formatTaka(fdr.maturityAmount, currency),
                            isPositive = effStatus != "CANCELLED"
                        )
                    }
                }
            }

            ReportCategory.EXPENSES -> {
                if (filteredExpenses.isEmpty()) {
                    item { EmptyStateCard(Icons.Rounded.Assessment, "এই সময়কালে কোনো খরচের রেকর্ড নেই", "অন্য সময়কাল নির্বাচন করে দেখুন।") }
                } else {
                    items(filteredExpenses, key = { it.id }) { exp ->
                        ReportRowCard(
                            title = "${BengaliFormatters.expenseCategoryLabel(exp.category)} (${exp.expenseCode})",
                            subtitle = "${exp.description} • ${BengaliFormatters.formatIsoDateBn(exp.expenseDate)}",
                            amount = BengaliFormatters.formatTaka(exp.amount, currency),
                            isPositive = false
                        )
                    }
                }
            }

            ReportCategory.MEMBERS -> {
                if (members.isEmpty()) {
                    item { EmptyStateCard(Icons.Rounded.Assessment, "কোনো সদস্য নেই", "সদস্য যোগ করলে এখানে সদস্যভিত্তিক রিপোর্ট দেখা যাবে।") }
                } else {
                    items(members, key = { it.id }) { m ->
                        ReportRowCard(
                            title = "${m.name} (${m.memberCode})",
                            subtitle = "ঋণ গ্রহণ: ${BengaliFormatters.formatTaka(m.totalLoanTaken, currency)} • বকেয়া: ${BengaliFormatters.formatTaka(m.outstandingLoan, currency)}",
                            amount = "সঞ্চয়: ${BengaliFormatters.formatTaka(m.totalSavings, currency)}",
                            isPositive = true
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ReportSummaryLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun ReportRowCard(
    title: String,
    subtitle: String,
    amount: String,
    isPositive: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isPositive) SomitiGreenPrimary else SomitiRedError
            )
        }
    }
}
