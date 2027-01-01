package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.*
import com.example.payment.GatewayAvailability
import com.example.payment.PaymentInitResult
import com.example.payment.PaymentVerifyResult
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters

@Composable
fun OnlinePaymentDepositScreen(
    settings: SocietySettings,
    member: Member,
    payableBreakdown: MemberPayableBreakdown,
    payments: List<PaymentTransactionRecord>,
    gatewayAvailability: GatewayAvailability,
    isBackendConfigured: Boolean = true,
    isOnline: Boolean,
    isSubmitting: Boolean,
    lastInitResult: PaymentInitResult?,
    lastVerifyResult: PaymentVerifyResult?,
    onLoadGatewayStatus: () -> Unit,
    onRetryGatewayStatus: () -> Unit = onLoadGatewayStatus,
    onInitiatePayment: (
        amount: Double,
        provider: String,
        flowType: String,
        senderAccount: String,
        receiverAccount: String,
        bankName: String,
        transactionId: String,
        proofUri: Uri?
    ) -> Unit,
    onVerifyPayment: (paymentId: String, valId: String) -> Unit,
    onClearLastResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onLoadGatewayStatus()
    }

    var selectedMainTab by remember { mutableIntStateOf(0) } // 0 = Mobile Banking, 1 = Bank Account
    var selectedMfsProvider by remember { mutableStateOf("BKASH") }
    var selectedBankIndex by remember { mutableIntStateOf(0) }

    var senderAccount by remember { mutableStateOf(member.phone) }
    var manualTxId by remember { mutableStateOf("") }
    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }

    val proofPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedProofUri = uri
    }

    val receivingNumber = settings.adminMobileBankingNumber.ifBlank { "01791052364" }
    val activeBanks = remember(settings.bankDepositAccounts) {
        settings.bankDepositAccounts.filter { it.active }
    }

    val providerEnabled = when (selectedMfsProvider) {
        "BKASH" -> settings.bkashEnabled
        "NAGAD" -> settings.nagadEnabled
        "ROCKET" -> settings.rocketEnabled
        else -> false
    }
    val isAutoGatewayAvailable = selectedMainTab == 0 &&
        selectedMfsProvider in gatewayAvailability.autoGatewayProviders
    val validityEval = remember(member) {
        com.example.util.MembershipValidityCalculator.evaluate(member)
    }
    val isMembershipExpired = validityEval.isExpired

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = "অনলাইন সঞ্চয় জমা",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "অনলাইন সঞ্চয় জমা",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "মোট সঞ্চয়: ${BengaliFormatters.formatTaka(member.totalSavings, settings.currencySymbol)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                        Text(
                            text = "পেমেন্ট সফল হলে নির্ধারিত সঞ্চয়, ঋণের কিস্তি ও জরিমানার হিসাবে স্বয়ংক্রিয়ভাবে সমন্বয় হবে এবং ডিজিটাল ই-রসিদ তৈরি হবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // Strict Read-Only Auto-Calculated Payable Breakdown Card
        item {
            val cur = settings.currencySymbol
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (payableBreakdown.hasPayableDue) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("readonly_payable_breakdown_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "নির্ধারিত প্রদেয় হিসাব",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "স্বয়ংক্রিয় প্রদেয় হিসাব (নির্ধারিত)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (payableBreakdown.specialPayableEnabled) {
                            StatusPill(text = "বিশেষ বিল", statusKey = "PENDING")
                        }
                    }

                    PayableBreakdownRow(
                        label = "মাসিক / নির্ধারিত সঞ্চয় বিল",
                        value = BengaliFormatters.formatTaka(payableBreakdown.savingsDue, cur)
                    )
                    PayableBreakdownRow(
                        label = if (payableBreakdown.targetLoanCode.isNotBlank()) {
                            "ঋণের কিস্তি (${payableBreakdown.targetLoanCode})"
                        } else {
                            "ঋণের কিস্তি"
                        },
                        value = BengaliFormatters.formatTaka(payableBreakdown.loanDue, cur)
                    )
                    PayableBreakdownRow(
                        label = if (payableBreakdown.fineReason.isNotBlank() && payableBreakdown.fineDue > 0.0) {
                            "জরিমানা (${payableBreakdown.fineReason})"
                        } else {
                            "জরিমানা"
                        },
                        value = BengaliFormatters.formatTaka(payableBreakdown.fineDue, cur)
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "মোট প্রদেয় টাকা (অপরিবর্তনযোগ্য)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (payableBreakdown.hasPayableDue) {
                                BengaliFormatters.formatTaka(payableBreakdown.totalPayable, cur)
                            } else {
                                "$cur ০"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (payableBreakdown.hasPayableDue) MaterialTheme.colorScheme.primary else SomitiGreenPrimary,
                            modifier = Modifier.testTag("readonly_total_payable_text")
                        )
                    }

                    if (!payableBreakdown.hasPayableDue) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SomitiGreenPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SomitiGreenPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "বর্তমানে আপনার কোনো প্রদেয় টাকা নেই",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SomitiGreenPrimary,
                                    modifier = Modifier.testTag("no_payable_due_banner")
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "এই পরিমাণটি অ্যাডমিন ও সিস্টেম কর্তৃক স্বয়ংক্রিয়ভাবে নির্ধারিত—সদস্য তা পরিবর্তন করতে পারবেন না।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!isBackendConfigured) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SomitiAmberPrimary.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth().testTag("backend_unconfigured_banner")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "সার্ভার কনফিগার নেই",
                                tint = SomitiAmberPrimary
                            )
                            Text(
                                text = "অনলাইন পেমেন্ট সার্ভার (AUTH_BACKEND_URL) কনফিগার করা হয়নি",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "সরাসরি bKash, Nagad বা Rocket মার্চেন্ট গেটওয়ে ও অটো-ভেরিফিকেশন চালু করতে Cloud Functions (authApi) ডিপ্লয় করে AI Studio-এর Secrets প্যানেলে AUTH_BACKEND_URL সেট করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onRetryGatewayStatus,
                            enabled = isOnline && !isSubmitting,
                            modifier = Modifier.testTag("retry_gateway_status_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("পুনরায় পরীক্ষা করুন (Retry)")
                        }
                    }
                }
            }
        }

        if (isMembershipExpired) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().testTag("membership_expired_payment_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventBusy,
                            contentDescription = "সদস্যপদের মেয়াদ শেষ",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "আপনার সদস্যপদের মেয়াদ শেষ হয়ে গেছে (${validityEval.remainingDaysLabelBn})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "নতুন অনলাইন পেমেন্ট জমা করতে অনুগ্রহ করে অ্যাডমিনের মাধ্যমে সদস্যপদের মেয়াদ নবায়ন করুন। আপনার পূর্বের সঞ্চয় ও হিসাব সম্পূর্ণ সুরক্ষিত আছে।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        if (!isOnline) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "অনলাইন পেমেন্ট করতে ইন্টারনেট সংযোগ প্রয়োজন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item {
            TabRow(
                selectedTabIndex = selectedMainTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = selectedMainTab == 0,
                    onClick = { selectedMainTab = 0 },
                    text = { Text("মোবাইল ব্যাংকিং", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                    modifier = Modifier.testTag("tab_mobile_banking")
                )
                Tab(
                    selected = selectedMainTab == 1,
                    onClick = { selectedMainTab = 1 },
                    text = { Text("ব্যাংক অ্যাকাউন্ট", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null) },
                    modifier = Modifier.testTag("tab_bank_deposit")
                )
            }
        }

        if (selectedMainTab == 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "পেমেন্ট মাধ্যম নির্বাচন করুন",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MfsProviderBadgeCard(
                            code = "BKASH",
                            labelBn = "বিকাশ",
                            brandColor = Color(0xFFE2136E),
                            enabled = settings.bkashEnabled,
                            selected = selectedMfsProvider == "BKASH",
                            onClick = { selectedMfsProvider = "BKASH" },
                            modifier = Modifier.weight(1f).testTag("provider_bkash")
                        )
                        MfsProviderBadgeCard(
                            code = "NAGAD",
                            labelBn = "নগদ",
                            brandColor = Color(0xFFF26522),
                            enabled = settings.nagadEnabled,
                            selected = selectedMfsProvider == "NAGAD",
                            onClick = { selectedMfsProvider = "NAGAD" },
                            modifier = Modifier.weight(1f).testTag("provider_nagad")
                        )
                        MfsProviderBadgeCard(
                            code = "ROCKET",
                            labelBn = "রকেট",
                            brandColor = Color(0xFF8C3494),
                            enabled = settings.rocketEnabled,
                            selected = selectedMfsProvider == "ROCKET",
                            onClick = { selectedMfsProvider = "ROCKET" },
                            modifier = Modifier.weight(1f).testTag("provider_rocket")
                        )
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${BengaliFormatters.paymentMethodLabel(selectedMfsProvider)} গ্রহণ নম্বর (সমিতি)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = receivingNumber,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (!providerEnabled) {
                                    "এই পেমেন্ট মাধ্যমটি বর্তমানে অ্যাডমিন বন্ধ রেখেছেন।"
                                } else if (!isBackendConfigured) {
                                    "সার্ভার (AUTH_BACKEND_URL) কনফিগার করা হলে সরাসরি পেমেন্ট ও যাচাই সক্রিয় হবে।"
                                } else if (isAutoGatewayAvailable) {
                                    "স্বয়ংক্রিয় গেটওয়ে সক্রিয় — চেকআউট সম্পন্ন হলে সাথে সাথে সঞ্চয়/কিস্তি/জরিমানায় যোগ হবে।"
                                } else {
                                    "মার্চেন্ট গেটওয়ে কি-সমূহ কনফিগার না থাকায় ম্যানুয়াল যাচাই সক্রিয় রয়েছে। উপরের নম্বরে টাকা পাঠিয়ে Transaction ID ও প্রমাণ জমা দিন।"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                if (!settings.bankDepositEnabled || activeBanks.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalance,
                        title = "অ্যাডমিন এখনও ব্যাংক অ্যাকাউন্ট যুক্ত করেননি",
                        subtitle = "সমিতির অ্যাডমিন ব্যাংক অ্যাকাউন্ট যোগ করে চালু করলে এখান থেকে ব্যাংক জমার তথ্য দেখতে পারবেন।"
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "সমিতির নির্ধারিত ব্যাংক অ্যাকাউন্ট",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        activeBanks.forEachIndexed { idx, bank ->
                            val isSel = selectedBankIndex == idx
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { selectedBankIndex = idx }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(bank.bankName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("অ্যাকাউন্ট নাম: ${bank.accountHolderName}", style = MaterialTheme.typography.bodySmall)
                                    Text("অ্যাকাউন্ট নম্বর: ${bank.accountNumber}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    if (bank.branchName.isNotBlank()) {
                                        Text("শাখা: ${bank.branchName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (bank.routingNumber.isNotBlank()) {
                                        Text("রাউটিং নম্বর: ${bank.routingNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val formVisible = (selectedMainTab == 0 && providerEnabled) || (selectedMainTab == 1 && settings.bankDepositEnabled && activeBanks.isNotEmpty())
        if (formVisible) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "পেমেন্ট তথ্য পূরণ করুন",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "পরিশোধযোগ্য পরিমাণ (লক করা)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (payableBreakdown.hasPayableDue) {
                                            BengaliFormatters.formatTaka(payableBreakdown.totalPayable, settings.currencySymbol)
                                        } else {
                                            "${settings.currencySymbol} ০ (কোনো বকেয়া নেই)"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "নির্ধারিত পরিমাণ",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        OutlinedTextField(
                            value = senderAccount,
                            onValueChange = { senderAccount = it },
                            label = {
                                Text(
                                    if (selectedMainTab == 0) "প্রেরক মোবাইল নম্বর *"
                                    else "প্রেরক ব্যাংক অ্যাকাউন্ট / রেফারেন্স *"
                                )
                            },
                            singleLine = true,
                            enabled = payableBreakdown.hasPayableDue && isBackendConfigured,
                            modifier = Modifier.fillMaxWidth().testTag("payment_sender_input")
                        )
                        if (!isAutoGatewayAvailable) {
                            OutlinedTextField(
                                value = manualTxId,
                                onValueChange = { manualTxId = it },
                                label = { Text("Transaction ID / রেফারেন্স নম্বর *") },
                                singleLine = true,
                                enabled = payableBreakdown.hasPayableDue && isBackendConfigured,
                                modifier = Modifier.fillMaxWidth().testTag("payment_txid_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        proofPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = payableBreakdown.hasPayableDue && isBackendConfigured,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("payment_proof_picker_btn")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (selectedProofUri == null) "প্রমাণ ছবি যোগ করুন (ঐচ্ছিক)" else "ছবি পরিবর্তন")
                                }
                                if (selectedProofUri != null) {
                                    AsyncImage(
                                        model = selectedProofUri,
                                        contentDescription = "নির্বাচিত পেমেন্ট প্রমাণ",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                }
                            }
                        }

                        val canSubmit = isOnline &&
                            isBackendConfigured &&
                            !isMembershipExpired &&
                            !isSubmitting &&
                            payableBreakdown.hasPayableDue &&
                            senderAccount.trim().length >= 4 &&
                            (isAutoGatewayAvailable || manualTxId.trim().isNotBlank())

                        Button(
                            onClick = {
                                val amt = payableBreakdown.totalPayable
                                if (selectedMainTab == 0) {
                                    onInitiatePayment(
                                        amt,
                                        selectedMfsProvider,
                                        if (isAutoGatewayAvailable) "GATEWAY" else "MANUAL",
                                        senderAccount,
                                        receivingNumber,
                                        "",
                                        manualTxId,
                                        selectedProofUri
                                    )
                                } else {
                                    val chosenBank = activeBanks.getOrNull(selectedBankIndex)
                                    onInitiatePayment(
                                        amt,
                                        "BANK",
                                        "BANK_TRANSFER",
                                        senderAccount,
                                        chosenBank?.accountNumber.orEmpty(),
                                        chosenBank?.bankName.orEmpty(),
                                        manualTxId,
                                        selectedProofUri
                                    )
                                }
                            },
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_deposit_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                val ctaLabel = when {
                                    !payableBreakdown.hasPayableDue -> "কোনো প্রদেয় টাকা নেই"
                                    !isBackendConfigured -> "সার্ভার কনফিগার প্রয়োজন"
                                    isAutoGatewayAvailable -> "${BengaliFormatters.paymentMethodLabel(selectedMfsProvider)} চেকআউট শুরু করুন"
                                    else -> "যাচাইয়ের জন্য জমা দিন"
                                }
                                Text(ctaLabel, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        lastVerifyResult?.takeIf { it.ok }?.let { vr ->
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "পেমেন্ট সফল ও হিসাব সমন্বয় সম্পন্ন!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(onClick = onClearLastResults) {
                                Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন")
                            }
                        }
                        Text("মোট পরিমাণ: ${BengaliFormatters.formatTaka(vr.amount, settings.currencySymbol)}")
                        val splits = buildList {
                            if (vr.savingsAmount > 0.0) add("সঞ্চয় ${BengaliFormatters.formatTaka(vr.savingsAmount, settings.currencySymbol)}")
                            if (vr.loanRepaymentAmount > 0.0) add("কিস্তি ${BengaliFormatters.formatTaka(vr.loanRepaymentAmount, settings.currencySymbol)}")
                            if (vr.fineAmount > 0.0) add("জরিমানা ${BengaliFormatters.formatTaka(vr.fineAmount, settings.currencySymbol)}")
                        }
                        if (splits.isNotEmpty()) {
                            Text("বিভাজন: ${splits.joinToString(" • ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (vr.receiptNumber.isNotBlank()) Text("ই-রসিদ নম্বর: ${vr.receiptNumber}")
                        if (vr.savingsTransactionId.isNotBlank()) Text("সঞ্চয় লেনদেন আইডি: ${vr.savingsTransactionId}")
                        if (vr.loanRepaymentId.isNotBlank()) Text("কিস্তি পরিশোধ আইডি: ${vr.loanRepaymentId}")
                        if (vr.fineTransactionId.isNotBlank()) Text("জরিমানা পরিশোধ আইডি: ${vr.fineTransactionId}")
                    }
                }
            }
        }

        item {
            SectionHeader(title = "আমার অনলাইন পেমেন্ট ইতিহাস (${BengaliFormatters.formatCount(payments.size)})")
        }

        if (payments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Payments,
                    title = "কোনো অনলাইন পেমেন্ট পাওয়া যায়নি",
                    subtitle = "উপরে মোবাইল ব্যাংকিং বা ব্যাংক অ্যাকাউন্টের মাধ্যমে পেমেন্ট করলে এখানে তালিকা দেখতে পাবেন।"
                )
            }
        } else {
            items(payments, key = { it.paymentId.ifBlank { it.id } }) { pay ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${BengaliFormatters.paymentMethodLabel(pay.provider)} • ${BengaliFormatters.formatTaka(pay.amount, settings.currencySymbol)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = BengaliFormatters.paymentStatusLabel(pay.status),
                                statusKey = pay.status
                            )
                        }
                        val paySplits = buildList {
                            if (pay.savingsAmount > 0.0) add("সঞ্চয় ${BengaliFormatters.formatTaka(pay.savingsAmount, settings.currencySymbol)}")
                            if (pay.loanRepaymentAmount > 0.0) add("কিস্তি ${BengaliFormatters.formatTaka(pay.loanRepaymentAmount, settings.currencySymbol)}")
                            if (pay.fineAmount > 0.0) add("জরিমানা ${BengaliFormatters.formatTaka(pay.fineAmount, settings.currencySymbol)}")
                        }
                        if (paySplits.isNotEmpty()) {
                            Text(
                                text = paySplits.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "TX ID: ${pay.transactionId.ifBlank { pay.paymentId }} • প্রেরক: ${pay.senderAccount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pay.receiptNumber.isNotBlank()) {
                            Text(
                                text = "ই-রসিদ: ${pay.receiptNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (pay.failureOrRejectReason.isNotBlank()) {
                            Text(
                                text = "মন্তব্য: ${pay.failureOrRejectReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (lastInitResult != null && lastInitResult.checkoutUrl.isNotBlank()) {
        PaymentGatewayWebViewDialog(
            checkoutUrl = lastInitResult.checkoutUrl,
            paymentId = lastInitResult.paymentId,
            onVerifyNow = { valId -> onVerifyPayment(lastInitResult.paymentId, valId) },
            onDismiss = onClearLastResults
        )
    }
}

@Composable
private fun PayableBreakdownRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun MfsProviderBadgeCard(
    code: String,
    labelBn: String,
    brandColor: Color,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) brandColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) brandColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(modifier = Modifier.size(34.dp)) {
                drawCircle(color = brandColor.copy(alpha = if (enabled) 1f else 0.35f))
                val path = Path().apply {
                    moveTo(size.width * 0.30f, size.height * 0.50f)
                    lineTo(size.width * 0.52f, size.height * 0.28f)
                    lineTo(size.width * 0.72f, size.height * 0.50f)
                    lineTo(size.width * 0.52f, size.height * 0.72f)
                    close()
                }
                drawPath(path = path, color = Color.White)
                drawCircle(color = brandColor, radius = size.minDimension * 0.08f, center = Offset(size.width * 0.52f, size.height * 0.50f))
            }
            Text(
                text = labelBn,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (enabled) code else "বন্ধ",
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) brandColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PaymentGatewayWebViewDialog(
    checkoutUrl: String,
    paymentId: String,
    onVerifyNow: (valId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var callbackHandled by remember(paymentId) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("নিরাপদ পেমেন্ট চেকআউট", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onVerifyNow("") }, modifier = Modifier.testTag("gateway_verify_btn")) {
                            Text("যাচাই করুন")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন")
                        }
                    }
                }
                HorizontalDivider()
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                private fun maybeHandleCallbackUrl(url: String): Boolean {
                                    val isCallback = url.contains("/payments/webhook/") ||
                                        url.contains("/payments/callback") ||
                                        url.contains("paymentId=$paymentId")
                                    if (!isCallback) return false
                                    if (!callbackHandled) {
                                        callbackHandled = true
                                        val valId = runCatching { Uri.parse(url).getQueryParameter("val_id").orEmpty() }
                                            .getOrDefault("")
                                        onVerifyNow(valId)
                                    }
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    return maybeHandleCallbackUrl(url)
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    if (!url.isNullOrBlank()) {
                                        maybeHandleCallbackUrl(url)
                                    }
                                }
                            }
                            loadUrl(checkoutUrl)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}
