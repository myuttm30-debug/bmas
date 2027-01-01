package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Unpublished
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AreaRecord
import com.example.data.FdrOffer
import com.example.data.FdrOfferAudienceHelper
import com.example.data.FdrOfferInterest
import com.example.data.Member
import com.example.data.SocietyConstants
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiOnBlueContainer
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.ui.theme.SomitiSkyContainer
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator

@Composable
fun OfferAudienceBadge(
    offer: FdrOffer,
    modifier: Modifier = Modifier
) {
    val label = remember(offer) { FdrOfferAudienceHelper.audienceSummaryBn(offer) }
    val normalized = remember(offer.audienceType) { FdrOfferAudienceHelper.normalizeAudienceType(offer.audienceType) }
    val icon = when (normalized) {
        "SINGLE_MEMBER" -> Icons.Rounded.Person
        "SELECTED_MEMBERS" -> Icons.Rounded.Group
        "GROUP" -> Icons.Rounded.LocationOn
        else -> Icons.Rounded.Groups
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = SomitiSkyContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, SomitiBlueBright.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "লক্ষ্য দর্শক",
                tint = SomitiBluePrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "প্রাপক: $label",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = SomitiBlueDeep,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FdrOfferCard(
    offer: FdrOffer,
    currencySymbol: String,
    isAdmin: Boolean,
    memberInterest: FdrOfferInterest? = null,
    pendingInterestCount: Int = 0,
    onOpenDetails: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onTogglePublish: (() -> Unit)? = null,
    onCancelOffer: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lifecycle = remember(offer.published, offer.status, offer.startDate, offer.endDate) {
        FdrCalculator.evaluateOfferLifecycle(
            published = offer.published,
            status = offer.status,
            startDate = offer.startDate,
            endDate = offer.endDate
        )
    }
    val durationLabel = remember(offer.durationValue, offer.durationUnit, offer.durationMonths) {
        FdrCalculator.formatOfferDurationBn(offer.durationValue, offer.durationUnit, offer.durationMonths)
    }
    val rateLabel = remember(offer.profitRateType, offer.profitRatePercent, offer.profitRateMin, offer.profitRateMax) {
        FdrOfferAudienceHelper.rateSummaryBn(offer)
    }
    val depositLimitLabel = remember(offer.minDepositAmount, offer.maxDepositAmount, currencySymbol) {
        if (offer.maxDepositAmount > 0.0) {
            "${BengaliFormatters.formatTaka(offer.minDepositAmount, currencySymbol)} – ${BengaliFormatters.formatTaka(offer.maxDepositAmount, currencySymbol)}"
        } else {
            "সর্বনিম্ন ${BengaliFormatters.formatTaka(offer.minDepositAmount, currencySymbol)}"
        }
    }
    val sampleEstimate = remember(offer) {
        FdrCalculator.calculateOfferEstimate(
            principal = offer.minDepositAmount,
            durationMonths = offer.durationMonths,
            profitRateType = offer.profitRateType,
            profitRatePercent = offer.profitRatePercent,
            profitRateMin = offer.profitRateMin,
            profitRateMax = offer.profitRateMax,
            method = offer.profitCalculationMethod
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fdr_offer_card_${offer.offerCode.ifBlank { offer.id }}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (lifecycle.canAcceptInterest) SomitiBluePrimary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Optional Banner Image
            if (offer.bannerUrl.isNotBlank()) {
                MediaThumbnailImage(
                    url = offer.bannerUrl,
                    contentDescription = offer.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Brush.horizontalGradient(listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)))
                )
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = offer.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SomitiBlueDeep
                        )
                        Text(
                            text = "${offer.offerCode} • ${BengaliFormatters.fdrProfitMethodLabel(offer.profitCalculationMethod)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        text = lifecycle.labelBn,
                        statusKey = when (lifecycle.statusKey) {
                            "ACTIVE" -> "ACTIVE"
                            "UPCOMING" -> "PENDING"
                            "EXPIRED", "CANCELLED" -> "CANCELLED"
                            else -> "DRAFT"
                        }
                    )
                }

                if (isAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OfferAudienceBadge(offer = offer, modifier = Modifier.weight(1f, fill = false))
                        if (pendingInterestCount > 0) {
                            StatusPill(
                                text = "নতুন আগ্রহ: ${BengaliFormatters.formatCount(pendingInterestCount)}টি",
                                color = SomitiAmberPrimary
                            )
                        }
                    }
                }

                if (offer.description.isNotBlank()) {
                    Text(
                        text = offer.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Key Metrics Grid
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiBlueContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text("জমার সীমা", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = depositLimitLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("মেয়াদ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = durationLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBlueDeep
                            )
                        }
                        Column(modifier = Modifier.weight(0.9f), horizontalAlignment = Alignment.End) {
                            Text("সম্ভাব্য হার", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = rateLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = SomitiBluePrimary
                            )
                        }
                    }
                }

                // Estimated Profit Highlight Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiSkyContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, SomitiSkyBlue.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "সম্ভাব্য রিটার্ন (উদাহরণ: ${BengaliFormatters.formatTaka(sampleEstimate.samplePrincipal, currencySymbol)} জমার ভিত্তিতে)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SomitiOnBlueContainer
                        )
                        val profitRangeStr = if (sampleEstimate.isRange) {
                            "${BengaliFormatters.formatTaka(sampleEstimate.minEstimatedProfit, currencySymbol)} – ${BengaliFormatters.formatTaka(sampleEstimate.maxEstimatedProfit, currencySymbol)}"
                        } else {
                            BengaliFormatters.formatTaka(sampleEstimate.minEstimatedProfit, currencySymbol)
                        }
                        val maturityRangeStr = if (sampleEstimate.isRange) {
                            "${BengaliFormatters.formatTaka(sampleEstimate.minEstimatedMaturity, currencySymbol)} – ${BengaliFormatters.formatTaka(sampleEstimate.maxEstimatedMaturity, currencySymbol)}"
                        } else {
                            BengaliFormatters.formatTaka(sampleEstimate.minEstimatedMaturity, currencySymbol)
                        }
                        Text(
                            text = "সম্ভাব্য মুনাফা: +$profitRangeStr • মেয়াদ শেষে প্রাপ্য: $maturityRangeStr",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = SomitiBlueDeep
                        )
                    }
                }

                if (offer.startDate.isNotBlank() || offer.endDate.isNotBlank()) {
                    val validityStr = buildString {
                        if (offer.startDate.isNotBlank()) append("শুরু: ${BengaliFormatters.formatIsoDateBn(offer.startDate)}")
                        if (offer.startDate.isNotBlank() && offer.endDate.isNotBlank()) append(" • ")
                        if (offer.endDate.isNotBlank()) append("শেষ: ${BengaliFormatters.formatIsoDateBn(offer.endDate)}")
                    }
                    Text(
                        text = validityStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (offer.status == "CANCELLED" && offer.cancelReason.isNotBlank()) {
                    Text(
                        text = "বাতিলের কারণ: ${offer.cancelReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SomitiRedError
                    )
                }

                if (!isAdmin && memberInterest != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "আপনার আগ্রহের অবস্থা: ${BengaliFormatters.fdrOfferInterestStatusLabel(memberInterest.status)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiBlueDeep
                                )
                                if (memberInterest.openedFdrAccountNumber.isNotBlank()) {
                                    Text(
                                        text = "খোলা FDR অ্যাকাউন্ট: ${memberInterest.openedFdrAccountNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SomitiGreenPrimary
                                    )
                                }
                            }
                            StatusPill(
                                text = BengaliFormatters.fdrOfferInterestStatusLabel(memberInterest.status),
                                statusKey = when (memberInterest.status.uppercase()) {
                                    "CONVERTED", "APPROVED" -> "ACTIVE"
                                    "REJECTED" -> "REJECTED"
                                    "CONTACTED" -> "CLOSED"
                                    else -> "PENDING"
                                }
                            )
                        }
                    }
                }

                // Bottom Action Row
                if (!isAdmin) {
                    Button(
                        onClick = onOpenDetails,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (lifecycle.canAcceptInterest) SomitiBluePrimary else MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("fdr_offer_open_btn_${offer.offerCode}")
                    ) {
                        Text(
                            text = if (lifecycle.canAcceptInterest && memberInterest == null) {
                                "বিস্তারিত দেখুন ও আগ্রহ জানান"
                            } else {
                                "অফারের বিস্তারিত দেখুন"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenDetails,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("বিস্তারিত")
                        }
                        if (onEdit != null) {
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("সম্পাদনা")
                            }
                        }
                        if (onTogglePublish != null && offer.status != "CANCELLED") {
                            OutlinedButton(
                                onClick = onTogglePublish,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = if (offer.published) Icons.Rounded.Unpublished else Icons.Rounded.Publish,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (offer.published) "অপ্রকাশিত" else "প্রকাশ করুন")
                            }
                        }
                        if (onCancelOffer != null && offer.status != "CANCELLED") {
                            OutlinedButton(
                                onClick = onCancelOffer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = SomitiAmberPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("বাতিল", color = SomitiAmberPrimary)
                            }
                        }
                        if (onDelete != null) {
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Rounded.Delete, contentDescription = "অফার মুছুন", tint = SomitiRedError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FdrOfferDetailDialog(
    offer: FdrOffer,
    currencySymbol: String,
    isAdmin: Boolean,
    isBusy: Boolean,
    existingInterest: FdrOfferInterest? = null,
    onDismiss: () -> Unit,
    onSubmitInterest: ((intendedDepositAmount: Double, memberNote: String) -> Unit)? = null
) {
    val lifecycle = remember(offer.published, offer.status, offer.startDate, offer.endDate) {
        FdrCalculator.evaluateOfferLifecycle(
            published = offer.published,
            status = offer.status,
            startDate = offer.startDate,
            endDate = offer.endDate
        )
    }
    var sampleDepositText by remember(offer.id, offer.minDepositAmount) {
        mutableStateOf(
            if (offer.minDepositAmount == offer.minDepositAmount.toLong().toDouble()) {
                offer.minDepositAmount.toLong().toString()
            } else {
                offer.minDepositAmount.toString()
            }
        )
    }
    var memberNote by remember(offer.id) { mutableStateOf("") }
    var validationError by remember(offer.id) { mutableStateOf<String?>(null) }

    val parsedDeposit = sampleDepositText.toDoubleOrNull() ?: 0.0
    val estimate = remember(parsedDeposit, offer) {
        FdrCalculator.calculateOfferEstimate(
            principal = if (parsedDeposit > 0.0) parsedDeposit else offer.minDepositAmount,
            durationMonths = offer.durationMonths,
            profitRateType = offer.profitRateType,
            profitRatePercent = offer.profitRatePercent,
            profitRateMin = offer.profitRateMin,
            profitRateMax = offer.profitRateMax,
            method = offer.profitCalculationMethod
        )
    }
    val durationLabel = remember(offer) {
        FdrCalculator.formatOfferDurationBn(offer.durationValue, offer.durationUnit, offer.durationMonths)
    }
    val rateLabel = remember(offer) { FdrOfferAudienceHelper.rateSummaryBn(offer) }
    val canResubmitAfterReject = existingInterest == null || existingInterest.status.equals("REJECTED", ignoreCase = true)

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(offer.title, fontWeight = FontWeight.Bold, color = SomitiBlueDeep)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = offer.offerCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusPill(
                        text = lifecycle.labelBn,
                        statusKey = when (lifecycle.statusKey) {
                            "ACTIVE" -> "ACTIVE"
                            "UPCOMING" -> "PENDING"
                            "EXPIRED", "CANCELLED" -> "CANCELLED"
                            else -> "DRAFT"
                        }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (offer.bannerUrl.isNotBlank()) {
                    MediaThumbnailImage(
                        url = offer.bannerUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                if (isAdmin) {
                    OfferAudienceBadge(offer = offer)
                }

                if (offer.description.isNotBlank()) {
                    Text(
                        text = offer.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Offer Details Summary Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiBlueContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        OfferSummaryRow(
                            label = "জমার সীমা",
                            value = if (offer.maxDepositAmount > 0.0) {
                                "${BengaliFormatters.formatTaka(offer.minDepositAmount, currencySymbol)} – ${BengaliFormatters.formatTaka(offer.maxDepositAmount, currencySymbol)}"
                            } else {
                                "সর্বনিম্ন ${BengaliFormatters.formatTaka(offer.minDepositAmount, currencySymbol)} (সর্বোচ্চ সীমাহীন)"
                            }
                        )
                        OfferSummaryRow("মেয়াদ", durationLabel)
                        OfferSummaryRow("সম্ভাব্য মুনাফার হার", rateLabel)
                        OfferSummaryRow("গণনা পদ্ধতি", BengaliFormatters.fdrProfitMethodLabel(offer.profitCalculationMethod))
                        if (offer.startDate.isNotBlank()) {
                            OfferSummaryRow("অফার শুরু", BengaliFormatters.formatIsoDateBn(offer.startDate))
                        }
                        if (offer.endDate.isNotBlank()) {
                            OfferSummaryRow("অফার শেষ", BengaliFormatters.formatIsoDateBn(offer.endDate))
                        }
                    }
                }

                // Live Estimated Profit Calculator
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SomitiSkyContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "সম্ভাব্য মুনাফা হিসাব (Estimated Calculator)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SomitiBlueDeep
                        )
                        OutlinedTextField(
                            value = sampleDepositText,
                            onValueChange = {
                                sampleDepositText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                validationError = null
                            },
                            label = { Text("জমার পরিমাণ যাচাই করুন ($currencySymbol)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("fdr_offer_calc_amount_input")
                        )
                        OfferSummaryRow(
                            label = "সম্ভাব্য মুনাফা",
                            value = if (estimate.isRange) {
                                "+${BengaliFormatters.formatTaka(estimate.minEstimatedProfit, currencySymbol)} – +${BengaliFormatters.formatTaka(estimate.maxEstimatedProfit, currencySymbol)}"
                            } else {
                                "+${BengaliFormatters.formatTaka(estimate.minEstimatedProfit, currencySymbol)}"
                            },
                            valueColor = SomitiGreenPrimary
                        )
                        OfferSummaryRow(
                            label = "সম্ভাব্য মেয়াদান্তে মোট প্রাপ্য",
                            value = if (estimate.isRange) {
                                "${BengaliFormatters.formatTaka(estimate.minEstimatedMaturity, currencySymbol)} – ${BengaliFormatters.formatTaka(estimate.maxEstimatedMaturity, currencySymbol)}"
                            } else {
                                BengaliFormatters.formatTaka(estimate.minEstimatedMaturity, currencySymbol)
                            },
                            valueColor = SomitiBluePrimary,
                            bold = true
                        )
                        Text(
                            text = "বি.দ্র.: এটি একটি সম্ভাব্য (Estimated) হিসাব মাত্র; চূড়ান্ত মুনাফা ও শর্তাবলি এডমিন অনুমোদিত FDR অ্যাকাউন্ট অনুযায়ী নির্ধারিত হবে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (offer.termsAndConditions.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "শর্তাবলি ও নিয়ম",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = offer.termsAndConditions,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Existing member interest status
                if (!isAdmin && existingInterest != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "আপনার পূর্বের আগ্রহ অনুরোধ (${existingInterest.interestCode})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "অবস্থা: ${BengaliFormatters.fdrOfferInterestStatusLabel(existingInterest.status)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SomitiBlueDeep
                            )
                            if (existingInterest.intendedDepositAmount > 0.0) {
                                Text(
                                    text = "প্রস্তাবিত জমা: ${BengaliFormatters.formatTaka(existingInterest.intendedDepositAmount, currencySymbol)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (existingInterest.adminNote.isNotBlank()) {
                                Text(
                                    text = "এডমিনের মন্তব্য: ${existingInterest.adminNote}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (existingInterest.openedFdrAccountNumber.isNotBlank()) {
                                Text(
                                    text = "চালুকৃত FDR অ্যাকাউন্ট: ${existingInterest.openedFdrAccountNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiGreenPrimary
                                )
                            }
                        }
                    }
                }

                // Member Interest Form
                if (!isAdmin && onSubmitInterest != null) {
                    if (!lifecycle.canAcceptInterest) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "এই অফারটি বর্তমানে '${lifecycle.labelBn}' অবস্থায় থাকায় নতুন আগ্রহ অনুরোধ গ্রহণ করা হচ্ছে না।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else if (canResubmitAfterReject) {
                        HorizontalDivider()
                        Text(
                            text = "FDR নিতে আগ্রহ প্রকাশ করুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SomitiBlueDeep
                        )
                        OutlinedTextField(
                            value = memberNote,
                            onValueChange = { memberNote = it.take(400); validationError = null },
                            label = { Text("মন্তব্য বা যোগাযোগের সময় (ঐচ্ছিক)") },
                            placeholder = { Text("যেমন: আমি এই সপ্তাহে অফিসে জমা দিতে চাই...") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("fdr_offer_interest_note_input")
                        )
                        Text(
                            text = "নোট: বাটনে ক্লিক করলে কেবল আপনার আগ্রহের অনুরোধ এডমিনের কাছে যাবে; প্রকৃত জমা ও অনুমোদনের আগে কোনো FDR অ্যাকাউন্ট খোলা হবে না।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            enabled = !isBusy,
                            onClick = {
                                val entered = sampleDepositText.trim()
                                val depositAmt = if (entered.isBlank()) 0.0 else entered.toDoubleOrNull()
                                when {
                                    depositAmt == null -> {
                                        validationError = "সঠিক জমার পরিমাণ লিখুন অথবা খালি রাখুন।"
                                    }
                                    depositAmt > 0.0 && depositAmt < offer.minDepositAmount -> {
                                        validationError = "জমার পরিমাণ কমপক্ষে ${BengaliFormatters.formatTaka(offer.minDepositAmount, currencySymbol)} হতে হবে।"
                                    }
                                    depositAmt > 0.0 && offer.maxDepositAmount > 0.0 && depositAmt > offer.maxDepositAmount -> {
                                        validationError = "জমার পরিমাণ সর্বোচ্চ ${BengaliFormatters.formatTaka(offer.maxDepositAmount, currencySymbol)}-এর মধ্যে হতে হবে।"
                                    }
                                    else -> {
                                        onSubmitInterest(depositAmt, memberNote.trim())
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("fdr_offer_interest_submit_btn")
                        ) {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("আমি এই FDR নিতে আগ্রহী", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("বন্ধ করুন")
            }
        }
    )
}

@Composable
private fun OfferSummaryRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.95f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
fun FdrOfferEditorDialog(
    existingOffer: FdrOffer?,
    currencySymbol: String,
    members: List<Member>,
    areas: List<AreaRecord>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        minDeposit: Double,
        maxDeposit: Double,
        durationValue: Int,
        durationUnit: String,
        profitRateType: String,
        profitRatePercent: Double,
        profitRateMin: Double,
        profitRateMax: Double,
        profitMethod: String,
        startDate: String,
        endDate: String,
        terms: String,
        newBannerUri: Uri?,
        removeExistingBanner: Boolean,
        publishImmediately: Boolean,
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String
    ) -> Unit
) {
    var title by remember { mutableStateOf(existingOffer?.title ?: "") }
    var description by remember { mutableStateOf(existingOffer?.description ?: "") }
    var minDepositText by remember {
        mutableStateOf(
            existingOffer?.minDepositAmount?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: "10000"
        )
    }
    var maxDepositText by remember {
        mutableStateOf(
            existingOffer?.maxDepositAmount?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var durationValueText by remember { mutableStateOf((existingOffer?.durationValue ?: 1).toString()) }
    var durationUnit by remember { mutableStateOf(existingOffer?.durationUnit ?: "YEARS") }
    var profitRateType by remember { mutableStateOf(existingOffer?.profitRateType ?: "FIXED") }
    var fixedRateText by remember { mutableStateOf((existingOffer?.profitRatePercent ?: 12.0).let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }) }
    var minRateText by remember { mutableStateOf((existingOffer?.profitRateMin ?: 10.0).let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }) }
    var maxRateText by remember { mutableStateOf((existingOffer?.profitRateMax ?: 12.0).let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }) }
    var profitMethod by remember { mutableStateOf(existingOffer?.profitCalculationMethod ?: "SIMPLE") }
    var methodMenuExpanded by remember { mutableStateOf(false) }

    var startDate by remember { mutableStateOf(existingOffer?.startDate ?: BengaliFormatters.todayIsoDate()) }
    var endDate by remember { mutableStateOf(existingOffer?.endDate ?: "") }
    var terms by remember { mutableStateOf(existingOffer?.termsAndConditions ?: "") }

    var newBannerUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingBanner by remember { mutableStateOf(false) }

    var audienceType by remember { mutableStateOf(FdrOfferAudienceHelper.normalizeAudienceType(existingOffer?.audienceType ?: "ALL")) }
    var selectedMemberIds by remember { mutableStateOf(existingOffer?.targetMemberIds ?: emptyList()) }
    var targetGroupId by remember { mutableStateOf(existingOffer?.targetGroupId ?: "") }
    var targetGroupName by remember { mutableStateOf(existingOffer?.targetGroupName ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            newBannerUri = uri
            removeExistingBanner = false
        }
    }

    val previewMinDeposit = minDepositText.toDoubleOrNull() ?: 0.0
    val previewDurVal = durationValueText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val previewMonths = FdrCalculator.resolveDurationMonths(previewDurVal, durationUnit)
    val previewEstimate = remember(
        previewMinDeposit,
        previewMonths,
        profitRateType,
        fixedRateText,
        minRateText,
        maxRateText,
        profitMethod
    ) {
        FdrCalculator.calculateOfferEstimate(
            principal = previewMinDeposit,
            durationMonths = previewMonths,
            profitRateType = profitRateType,
            profitRatePercent = fixedRateText.toDoubleOrNull() ?: 0.0,
            profitRateMin = minRateText.toDoubleOrNull() ?: 0.0,
            profitRateMax = maxRateText.toDoubleOrNull() ?: 0.0,
            method = profitMethod
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SomitiBluePrimary,
        focusedLabelColor = SomitiBluePrimary,
        cursorColor = SomitiBluePrimary
    )

    fun validateAndSubmit(publishImmediately: Boolean) {
        val cleanTitle = title.trim()
        val minDep = minDepositText.toDoubleOrNull()
        val maxDep = if (maxDepositText.isBlank()) 0.0 else maxDepositText.toDoubleOrNull()
        val durVal = durationValueText.toIntOrNull()
        val fixedRate = fixedRateText.toDoubleOrNull()
        val minRate = minRateText.toDoubleOrNull()
        val maxRate = maxRateText.toDoubleOrNull()

        when {
            cleanTitle.length < 2 -> errorMsg = "অফারের শিরোনাম কমপক্ষে ২ অক্ষরের দিন।"
            minDep == null || minDep <= 0.0 -> errorMsg = "সঠিক ন্যূনতম জমার পরিমাণ লিখুন।"
            maxDep == null || (maxDep != 0.0 && maxDep < minDep) ->
                errorMsg = "সর্বোচ্চ জমা ন্যূনতম জমার সমান বা বেশি দিন (সীমা না থাকলে খালি রাখুন)।"
            durVal == null || (durationUnit == "YEARS" && durVal !in 1..20) || (durationUnit == "MONTHS" && durVal !in 1..240) ->
                errorMsg = if (durationUnit == "YEARS") "মেয়াদ ১ থেকে ২০ বছরের মধ্যে হতে হবে।" else "মেয়াদ ১ থেকে ২৪০ মাসের মধ্যে হতে হবে।"
            profitRateType == "FIXED" && (fixedRate == null || fixedRate <= 0.0 || fixedRate > 100.0) ->
                errorMsg = "মুনাফার হার ০.০১% থেকে ১০০%-এর মধ্যে লিখুন।"
            profitRateType == "RANGE" && (minRate == null || maxRate == null || minRate <= 0.0 || maxRate < minRate || maxRate > 100.0) ->
                errorMsg = "সর্বনিম্ন ও সর্বোচ্চ মুনাফার হার সঠিকভাবে লিখুন।"
            startDate.isNotBlank() && !FdrCalculator.isValidIsoDate(startDate) ->
                errorMsg = "শুরুর তারিখ YYYY-MM-DD ফরম্যাটে দিন।"
            endDate.isNotBlank() && !FdrCalculator.isValidIsoDate(endDate) ->
                errorMsg = "শেষের তারিখ YYYY-MM-DD ফরম্যাটে দিন।"
            startDate.isNotBlank() && endDate.isNotBlank() && endDate < startDate ->
                errorMsg = "শেষের তারিখ শুরুর তারিখের সমান বা পরের হতে হবে।"
            (audienceType == "SINGLE_MEMBER" || audienceType == "SELECTED_MEMBERS") && selectedMemberIds.isEmpty() ->
                errorMsg = "অন্তত একজন সদস্য নির্বাচন করুন।"
            audienceType == "GROUP" && targetGroupId.isBlank() && targetGroupName.isBlank() ->
                errorMsg = "একটি গ্রুপ/এলাকা নির্বাচন করুন।"
            else -> onSave(
                cleanTitle,
                description.trim(),
                minDep,
                maxDep,
                durVal,
                durationUnit,
                profitRateType,
                fixedRate ?: (minRate ?: 10.0),
                minRate ?: (fixedRate ?: 10.0),
                maxRate ?: (fixedRate ?: 10.0),
                profitMethod,
                startDate.trim(),
                endDate.trim(),
                terms.trim(),
                newBannerUri,
                removeExistingBanner,
                publishImmediately,
                audienceType,
                selectedMemberIds,
                targetGroupId,
                targetGroupName
            )
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Column {
                Text(
                    text = if (existingOffer == null) "নতুন FDR অফার তৈরি করুন" else "FDR অফার সম্পাদনা",
                    fontWeight = FontWeight.Bold,
                    color = SomitiBlueDeep
                )
                Text(
                    text = "বন্ধু মহল আস্থা সমিতি • প্রচারমূলক FDR অফার",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120); errorMsg = null },
                    label = { Text("অফারের নাম / শিরোনাম *") },
                    placeholder = { Text("যেমন: বিশেষ বার্ষিক FDR অফার ২০২৬") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_offer_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(800) },
                    label = { Text("সংক্ষিপ্ত বিবরণ") },
                    minLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_offer_desc_input")
                )

                // Min & Max Deposit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = minDepositText,
                        onValueChange = { minDepositText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                        label = { Text("সর্বনিম্ন জমা ($currencySymbol) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f).testTag("fdr_offer_min_deposit_input")
                    )
                    OutlinedTextField(
                        value = maxDepositText,
                        onValueChange = { maxDepositText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                        label = { Text("সর্বোচ্চ জমা ($currencySymbol)") },
                        placeholder = { Text("সীমা নেই") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f).testTag("fdr_offer_max_deposit_input")
                    )
                }

                // Duration + Unit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = durationValueText,
                        onValueChange = { durationValueText = it.filter { ch -> ch.isDigit() }.take(3); errorMsg = null },
                        label = { Text("মেয়াদ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f).testTag("fdr_offer_duration_input")
                    )
                    FilterChip(
                        selected = durationUnit == "MONTHS",
                        onClick = { durationUnit = "MONTHS" },
                        label = { Text("মাস") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SomitiBluePrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = durationUnit == "YEARS",
                        onClick = { durationUnit = "YEARS" },
                        label = { Text("বছর") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SomitiBluePrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }

                // Profit Rate Type: FIXED or RANGE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = profitRateType == "FIXED",
                        onClick = { profitRateType = "FIXED" },
                        label = { Text("নির্দিষ্ট হার (%)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SomitiBluePrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("fdr_offer_rate_fixed_chip")
                    )
                    FilterChip(
                        selected = profitRateType == "RANGE",
                        onClick = { profitRateType = "RANGE" },
                        label = { Text("হার পরিসীমা (% – %)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SomitiBluePrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("fdr_offer_rate_range_chip")
                    )
                }

                if (profitRateType == "FIXED") {
                    OutlinedTextField(
                        value = fixedRateText,
                        onValueChange = { fixedRateText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                        label = { Text("বার্ষিক সম্ভাব্য মুনাফার হার (%) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("fdr_offer_fixed_rate_input")
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = minRateText,
                            onValueChange = { minRateText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                            label = { Text("সর্বনিম্ন হার (%) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("fdr_offer_min_rate_input")
                        )
                        OutlinedTextField(
                            value = maxRateText,
                            onValueChange = { maxRateText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                            label = { Text("সর্বোচ্চ হার (%) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("fdr_offer_max_rate_input")
                        )
                    }
                }

                // Profit Calculation Method
                Box {
                    OutlinedTextField(
                        value = BengaliFormatters.fdrProfitMethodLabel(profitMethod),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("মুনাফা গণনা পদ্ধতি") },
                        trailingIcon = {
                            IconButton(onClick = { methodMenuExpanded = true }) {
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "পদ্ধতি")
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = methodMenuExpanded,
                        onDismissRequest = { methodMenuExpanded = false }
                    ) {
                        SocietyConstants.FDR_PROFIT_METHODS.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(BengaliFormatters.fdrProfitMethodLabel(m)) },
                                onClick = { profitMethod = m; methodMenuExpanded = false }
                            )
                        }
                    }
                }

                // Live Estimated Preview
                if (previewMinDeposit > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SomitiSkyContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "স্বয়ংক্রিয় সম্ভাব্য রিটার্ন প্রিভিউ (${BengaliFormatters.formatTaka(previewMinDeposit, currencySymbol)} জমার জন্য)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBlueDeep
                            )
                            val pStr = if (previewEstimate.isRange) {
                                "${BengaliFormatters.formatTaka(previewEstimate.minEstimatedProfit, currencySymbol)} – ${BengaliFormatters.formatTaka(previewEstimate.maxEstimatedProfit, currencySymbol)}"
                            } else {
                                BengaliFormatters.formatTaka(previewEstimate.minEstimatedProfit, currencySymbol)
                            }
                            val mStr = if (previewEstimate.isRange) {
                                "${BengaliFormatters.formatTaka(previewEstimate.minEstimatedMaturity, currencySymbol)} – ${BengaliFormatters.formatTaka(previewEstimate.maxEstimatedMaturity, currencySymbol)}"
                            } else {
                                BengaliFormatters.formatTaka(previewEstimate.minEstimatedMaturity, currencySymbol)
                            }
                            Text(
                                text = "সম্ভাব্য মুনাফা: +$pStr • মেয়াদান্তে প্রাপ্য: $mStr",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBluePrimary
                            )
                        }
                    }
                }

                // Start / End Dates (optional)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it.trim(); errorMsg = null },
                        label = { Text("শুরুর তারিখ") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it.trim(); errorMsg = null },
                        label = { Text("শেষের তারিখ") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = terms,
                    onValueChange = { terms = it.take(1000) },
                    label = { Text("শর্তাবলি ও নিয়ম (ঐচ্ছিক)") },
                    minLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Zero-permission Photo Picker for optional banner
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("fdr_offer_banner_picker_btn")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (newBannerUri != null || (!existingOffer?.bannerUrl.isNullOrBlank() && !removeExistingBanner)) {
                            "অফার ব্যানার পরিবর্তন করুন"
                        } else {
                            "অফার ব্যানার ছবি যুক্ত করুন (ঐচ্ছিক)"
                        }
                    )
                }

                when {
                    newBannerUri != null -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = newBannerUri,
                                contentDescription = "নতুন ব্যানার",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            IconButton(
                                onClick = { newBannerUri = null },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "ব্যানার সরান", tint = SomitiRedError)
                            }
                        }
                    }
                    !existingOffer?.bannerUrl.isNullOrBlank() && !removeExistingBanner -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            MediaThumbnailImage(
                                url = existingOffer.bannerUrl,
                                contentDescription = "বর্তমান ব্যানার",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            IconButton(
                                onClick = { removeExistingBanner = true },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "ব্যানার সরান", tint = SomitiRedError)
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 4-Mode Audience Selector (ALL, SELECTED_MEMBERS, SINGLE_MEMBER, GROUP)
                SavingsPlanAudienceSelector(
                    audienceType = audienceType,
                    selectedMemberIds = selectedMemberIds,
                    selectedGroupId = targetGroupId,
                    selectedGroupName = targetGroupName,
                    members = members,
                    areas = areas,
                    onAudienceTypeChange = { next ->
                        audienceType = next
                        if (next == "SINGLE_MEMBER" && selectedMemberIds.size > 1) {
                            selectedMemberIds = selectedMemberIds.take(1)
                        }
                    },
                    onSelectedMemberIdsChange = { selectedMemberIds = it },
                    onGroupChange = { gId, gName ->
                        targetGroupId = gId
                        targetGroupName = gName
                    }
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { validateAndSubmit(publishImmediately = false) },
                    modifier = Modifier.testTag("fdr_offer_save_draft_btn")
                ) {
                    Text("খসড়া রাখুন")
                }
                Button(
                    enabled = !isBusy,
                    onClick = { validateAndSubmit(publishImmediately = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                    modifier = Modifier.testTag("fdr_offer_publish_btn")
                ) {
                    Text("প্রকাশ করুন")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun FdrOfferInterestCard(
    interest: FdrOfferInterest,
    currencySymbol: String,
    isBusy: Boolean,
    onMarkContacted: () -> Unit,
    onReject: () -> Unit,
    onApproveAndOpenFdr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isConverted = interest.status.equals("CONVERTED", ignoreCase = true)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fdr_offer_interest_card_${interest.interestCode.ifBlank { interest.id }}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = interest.offerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SomitiBlueDeep
                    )
                    Text(
                        text = "${interest.interestCode} • হার: ${interest.offerRateSummary.ifBlank { "-" }} • মেয়াদ: ${BengaliFormatters.formatCount(interest.offerDurationMonths)} মাস",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = BengaliFormatters.fdrOfferInterestStatusLabel(interest.status),
                    statusKey = when (interest.status.uppercase()) {
                        "CONVERTED", "APPROVED" -> "ACTIVE"
                        "REJECTED" -> "REJECTED"
                        "CONTACTED" -> "CLOSED"
                        else -> "PENDING"
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SomitiBlueContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${interest.memberName} (${interest.memberCode})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (interest.memberPhone.isNotBlank()) {
                            Text(
                                text = "ফোন: ${interest.memberPhone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (interest.memberPhone.isNotBlank()) {
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(interest.memberPhone))
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "নম্বর কপি করুন", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${interest.memberPhone}"))
                                    runCatching { context.startActivity(dial) }
                                }
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "কল করুন", tint = SomitiBluePrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (interest.intendedDepositAmount > 0.0) {
                Text(
                    text = "প্রস্তাবিত জমার পরিমাণ: ${BengaliFormatters.formatTaka(interest.intendedDepositAmount, currencySymbol)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBluePrimary
                )
            }

            if (interest.memberNote.isNotBlank()) {
                Text(
                    text = "সদস্যের নোট: \"${interest.memberNote}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (interest.adminNote.isNotBlank()) {
                Text(
                    text = "এডমিনের মন্তব্য: ${interest.adminNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (interest.openedFdrAccountNumber.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SomitiGreenPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SomitiGreenPrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "চালুকৃত FDR অ্যাকাউন্ট: ${interest.openedFdrAccountNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                    }
                }
            }

            Text(
                text = "আবেদন সময়: ${BengaliFormatters.formatTimestampBn(interest.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isConverted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isBusy,
                        onClick = onApproveAndOpenFdr,
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("fdr_interest_approve_btn_${interest.interestCode}")
                    ) {
                        Text("অনুমোদন ও FDR খুলুন", fontWeight = FontWeight.SemiBold)
                    }
                    if (interest.status.equals("PENDING", ignoreCase = true)) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = onMarkContacted,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("যোগাযোগ হয়েছে")
                        }
                    }
                    if (!interest.status.equals("REJECTED", ignoreCase = true)) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = onReject,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("প্রত্যাখ্যান", color = SomitiRedError)
                        }
                    }
                }
            }
        }
    }
}
