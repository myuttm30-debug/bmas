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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Expense
import com.example.data.SocietyConstants
import com.example.ui.components.ChartBarItem
import com.example.ui.components.ChartPalette
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FinancialDonutChart
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun ExpensesScreen(
    expenses: List<Expense>,
    currencySymbol: String,
    openAddImmediately: Boolean = false,
    onConsumeOpenAdd: () -> Unit = {},
    onAddExpense: (category: String, amount: Double, date: String, description: String) -> Unit = { _, _, _, _ -> },
    onAddIncomeOrExpense: (
        entryType: String,
        category: String,
        source: String,
        amount: Double,
        date: String,
        description: String
    ) -> Unit = { _, cat, _, amt, date, desc -> onAddExpense(cat, amt, date, desc) },
    onDeleteExpense: (Expense) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var entryTypeFilter by remember { mutableStateOf("ALL") } // ALL | INCOME | EXPENSE
    var categoryFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var deletingExpense by remember { mutableStateOf<Expense?>(null) }

    LaunchedEffect(openAddImmediately) {
        if (openAddImmediately) {
            showAddDialog = true
            onConsumeOpenAdd()
        }
    }

    val totalIncome = remember(expenses) { expenses.filter { it.entryType == "INCOME" }.sumOf { it.amount } }
    val totalExpenses = remember(expenses) { expenses.filter { it.entryType != "INCOME" }.sumOf { it.amount } }
    val netDiff = totalIncome - totalExpenses

    val categoryChartData = remember(expenses, entryTypeFilter) {
        val pool = when (entryTypeFilter) {
            "INCOME" -> expenses.filter { it.entryType == "INCOME" }
            else -> expenses.filter { it.entryType != "INCOME" }
        }
        pool.groupBy { it.category }
            .entries
            .mapIndexed { idx, (cat, list) ->
                ChartBarItem(
                    label = BengaliFormatters.expenseCategoryLabel(cat),
                    value = list.sumOf { it.amount },
                    color = ChartPalette[idx % ChartPalette.size]
                )
            }
            .sortedByDescending { it.value }
            .take(5)
    }

    val activeCategories = remember(entryTypeFilter) {
        when (entryTypeFilter) {
            "INCOME" -> SocietyConstants.INCOME_CATEGORIES
            "EXPENSE" -> SocietyConstants.EXPENSE_CATEGORIES
            else -> SocietyConstants.ALL_FINANCE_CATEGORIES
        }
    }

    val filtered = remember(expenses, searchQuery, entryTypeFilter, categoryFilter) {
        expenses.filter { exp ->
            val expType = if (exp.entryType == "INCOME") "INCOME" else "EXPENSE"
            val matchesType = entryTypeFilter == "ALL" || expType == entryTypeFilter
            val matchesCat = categoryFilter == "ALL" || exp.category == categoryFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                exp.description.lowercase().contains(q) ||
                exp.source.lowercase().contains(q) ||
                exp.expenseCode.lowercase().contains(q) ||
                BengaliFormatters.expenseCategoryLabel(exp.category).lowercase().contains(q)
            matchesType && matchesCat && matchesQuery
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_add_expense")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "নতুন আয় বা ব্যয় যোগ করুন")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "আয়-ব্যয় ব্যবস্থাপনা",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SomitiGreenPrimary.copy(alpha = 0.12f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("মোট আয়", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    BengaliFormatters.formatTaka(totalIncome, currencySymbol),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiGreenPrimary
                                )
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SomitiRedError.copy(alpha = 0.12f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("মোট ব্যয়", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    BengaliFormatters.formatTaka(totalExpenses, currencySymbol),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiRedError
                                )
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SomitiBluePrimary.copy(alpha = 0.1f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("নিট উদ্বৃত্ত", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    BengaliFormatters.formatTaka(netDiff, currencySymbol),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (netDiff >= 0) SomitiGreenPrimary else SomitiRedError
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = entryTypeFilter == "ALL",
                            onClick = { entryTypeFilter = "ALL"; categoryFilter = "ALL" },
                            label = { Text("সকল (${BengaliFormatters.formatCount(expenses.size)})") }
                        )
                        FilterChip(
                            selected = entryTypeFilter == "INCOME",
                            onClick = { entryTypeFilter = "INCOME"; categoryFilter = "ALL" },
                            label = { Text("আয় (Income)") }
                        )
                        FilterChip(
                            selected = entryTypeFilter == "EXPENSE",
                            onClick = { entryTypeFilter = "EXPENSE"; categoryFilter = "ALL" },
                            label = { Text("ব্যয় (Expense)") }
                        )
                    }

                    if (categoryChartData.isNotEmpty()) {
                        val isIncomeChart = entryTypeFilter == "INCOME"
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    if (isIncomeChart) "খাতভিত্তিক আয় বিশ্লেষণ" else "খাতভিত্তিক ব্যয় বিশ্লেষণ",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                FinancialDonutChart(
                                    items = categoryChartData,
                                    centerLabel = if (isIncomeChart) "মোট আয়" else "মোট ব্যয়",
                                    centerValue = BengaliFormatters.formatTaka(
                                        if (isIncomeChart) totalIncome else totalExpenses,
                                        currencySymbol
                                    )
                                )
                            }
                        }
                    }

                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "বিবরণ, উৎস বা কোড দিয়ে খুঁজুন...",
                        tag = "expense_search_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = categoryFilter == "ALL",
                            onClick = { categoryFilter = "ALL" },
                            label = { Text("সকল খাত") }
                        )
                        activeCategories.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(BengaliFormatters.expenseCategoryLabel(cat)) }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "কোনো আয়-ব্যয়ের রেকর্ড নেই",
                        subtitle = "নতুন আয় বা খরচ যোগ করতে নিচের '+' বাটনে ট্যাপ করুন।"
                    )
                }
            } else {
                items(filtered, key = { it.id }) { exp ->
                    val isIncome = exp.entryType == "INCOME"
                    val tint = if (isIncome) SomitiGreenPrimary else SomitiRedError
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        text = "${if (isIncome) "আয়" else "ব্যয়"} • ${BengaliFormatters.expenseCategoryLabel(exp.category)}",
                                        color = tint
                                    )
                                    Text(
                                        text = exp.expenseCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = exp.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (exp.source.isNotBlank()) {
                                    Text(
                                        text = "উৎস/প্রাপক: ${exp.source}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "${BengaliFormatters.formatIsoDateBn(exp.expenseDate)} • ${exp.recordedByName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (isIncome) "+" else "-"}${BengaliFormatters.formatTaka(exp.amount, currencySymbol)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tint
                                )
                                IconButton(onClick = { deletingExpense = exp }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "রেকর্ড মুছুন", tint = SomitiRedError)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        AddExpenseDialog(
            currencySymbol = currencySymbol,
            onDismiss = { showAddDialog = false },
            onSave = { entryType, cat, source, amt, date, desc ->
                onAddIncomeOrExpense(entryType, cat, source, amt, date, desc)
                showAddDialog = false
            }
        )
    }

    deletingExpense?.let { exp ->
        ConfirmationDialog(
            title = "রেকর্ড মুছে ফেলবেন?",
            message = "${exp.expenseCode} (${BengaliFormatters.formatTaka(exp.amount, currencySymbol)}) রেকর্ডটি মুছে ফেলতে চান?",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeleteExpense(exp)
                deletingExpense = null
            },
            onDismiss = { deletingExpense = null }
        )
    }
}

@Composable
private fun AddExpenseDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (entryType: String, category: String, source: String, amount: Double, date: String, description: String) -> Unit
) {
    var entryType by remember { mutableStateOf("EXPENSE") }
    var category by remember { mutableStateOf("OFFICE_RENT") }
    var source by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var expenseDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var description by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val cats = if (entryType == "INCOME") SocietyConstants.INCOME_CATEGORIES else SocietyConstants.EXPENSE_CATEGORIES

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন আয় বা ব্যয় যোগ করুন", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = entryType == "EXPENSE",
                        onClick = {
                            entryType = "EXPENSE"
                            category = SocietyConstants.EXPENSE_CATEGORIES.first()
                        },
                        label = { Text("ব্যয় / খরচ (Expense)") }
                    )
                    FilterChip(
                        selected = entryType == "INCOME",
                        onClick = {
                            entryType = "INCOME"
                            category = SocietyConstants.INCOME_CATEGORIES.first()
                        },
                        label = { Text("আয় / প্রাপ্তি (Income)") }
                    )
                }
                Text(if (entryType == "INCOME") "আয়ের খাত" else "ব্যয়ের খাত", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cats.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(BengaliFormatters.expenseCategoryLabel(cat)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("টাকার পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text(if (entryType == "INCOME") "আয়ের উৎস / প্রদানকারীর নাম (ঐচ্ছিক)" else "খরচের প্রাপক (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = expenseDate,
                    onValueChange = { expenseDate = it },
                    label = { Text("তারিখ (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text("বিবরণ *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("expense_desc_input")
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    when {
                        amt == null || amt <= 0 -> error = "সঠিক টাকার পরিমাণ লিখুন।"
                        description.trim().length < 2 -> error = "বিবরণ লিখুন।"
                        else -> onSave(entryType, category, source.trim(), amt, expenseDate.trim(), description.trim())
                    }
                },
                modifier = Modifier.testTag("expense_save_button")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
