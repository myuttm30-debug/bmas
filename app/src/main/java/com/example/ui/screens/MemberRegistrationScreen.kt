package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NoAccounts
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Member
import com.example.data.MemberApplication
import com.example.data.MemberGateDiagnostic
import com.example.data.MemberGateFailureReason
import com.example.data.SocietySettings
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

@Composable
fun MemberProfileMissingScreen(
    settings: SocietySettings,
    email: String = "",
    diagnostic: MemberGateDiagnostic? = null,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onApplyAsMember: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val activeEmail = diagnostic?.signedInEmail?.ifBlank { email } ?: email
    val reason = diagnostic?.reason ?: MemberGateFailureReason.NOT_FOUND
    val (headline, description, icon, iconTint) = when (reason) {
        MemberGateFailureReason.DUPLICATE_EMAIL -> listOf(
            "একাধিক প্রোফাইলে একই Gmail পাওয়া গেছে",
            diagnostic?.detailMessage?.ifBlank {
                "একই Google ইমেইল একাধিক সদস্য প্রোফাইলে (${diagnostic.matchingCodes.joinToString(", ")}) সংরক্ষিত আছে। অনুগ্রহ করে অ্যাডমিনকে ডুপ্লিকেট ইমেইল ঠিক করতে বলুন (${settings.contactPhone})।"
            } ?: "একই Google ইমেইল একাধিক সদস্য প্রোফাইলে সংরক্ষিত আছে।",
            Icons.Rounded.WarningAmber,
            SomitiRedError
        )
        MemberGateFailureReason.EMAIL_NOT_VERIFIED -> listOf(
            "Google ইমেইল যাচাইকৃত নয়",
            diagnostic?.detailMessage?.ifBlank {
                "এই Google অ্যাকাউন্টের ইমেইল যাচাইকৃত (Verified) নয়। অনুগ্রহ করে যাচাইকৃত Gmail অ্যাকাউন্ট দিয়ে প্রবেশ করুন।"
            } ?: "এই Google অ্যাকাউন্টের ইমেইল যাচাইকৃত নয়।",
            Icons.Rounded.MarkEmailRead,
            SomitiAmberPrimary
        )
        MemberGateFailureReason.ALREADY_LINKED_OTHER_UID -> listOf(
            "অ্যাকাউন্ট অন্য Google সেশনের সাথে যুক্ত",
            diagnostic?.detailMessage?.ifBlank {
                val codeInfo = diagnostic.linkedMemberCode.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                "এই সদস্য অ্যাকাউন্টটি$codeInfo আগে থেকেই অন্য একটি Google অ্যাকাউন্টের সাথে যুক্ত। অ্যাডমিন প্রোফাইল থেকে \"Google সংযোগ রিসেট\" করলে আপনি নতুন করে লগইন করতে পারবেন (${settings.contactPhone})।"
            } ?: "সদস্য প্রোফাইলটি অন্য Google অ্যাকাউন্টের সাথে যুক্ত।",
            Icons.Rounded.GppMaybe,
            SomitiRedError
        )
        MemberGateFailureReason.PERMISSION_DENIED -> listOf(
            "অনুমতি সমস্যা (Permission Denied)",
            diagnostic?.detailMessage?.ifBlank {
                "Firebase থেকে আপনার সদস্য প্রোফাইল যাচাই করার অনুমতি পাওয়া যায়নি। পুনরায় যাচাই করুন অথবা অ্যাডমিনের সাথে যোগাযোগ করুন (${settings.contactPhone})।"
            } ?: "Firebase অনুমতি সমস্যা হয়েছে।",
            Icons.Rounded.GppMaybe,
            SomitiRedError
        )
        MemberGateFailureReason.NETWORK_ERROR -> listOf(
            "নেটওয়ার্ক সংযোগ সমস্যা",
            diagnostic?.detailMessage?.ifBlank {
                "ইন্টারনেট সংযোগ দুর্বল বা বিচ্ছিন্ন থাকায় আপনার সদস্য প্রোফাইল যাচাই করা যায়নি। ইন্টারনেট চালু করে পুনরায় যাচাই করুন।"
            } ?: "ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।",
            Icons.Rounded.WifiOff,
            SomitiAmberPrimary
        )
        MemberGateFailureReason.NOT_FOUND, MemberGateFailureReason.NONE -> listOf(
            "এই Gmail প্রোফাইলে সংরক্ষিত নয়",
            diagnostic?.detailMessage?.ifBlank {
                "আপনার এই Gmail ঠিকানাটি এখনো কোনো সদস্য প্রোফাইলে সংরক্ষণ করা হয়নি এবং স্বয়ংক্রিয়ভাবে কোনো নতুন সদস্য অ্যাকাউন্ট তৈরি করা হয় না। অনুগ্রহ করে অ্যাডমিনকে আপনার সঠিক Gmail প্রোফাইলে সেভ করতে বলুন (${settings.contactPhone}) অথবা আপনার নিবন্ধিত Gmail দিয়ে আবার প্রবেশ করুন।"
            } ?: "আপনার এই Gmail ঠিকানাটি এখনো কোনো সদস্য প্রোফাইলে সংরক্ষণ করা হয়নি (${settings.contactPhone})।",
            Icons.Rounded.NoAccounts,
            SomitiAmberPrimary
        )
    }

    @Suppress("UNCHECKED_CAST")
    val headerText = headline as String
    val bodyText = description as String
    val badgeIcon = icon as androidx.compose.ui.graphics.vector.ImageVector
    val badgeColor = iconTint as androidx.compose.ui.graphics.Color

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .testTag("member_profile_missing_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = headerText,
                        tint = badgeColor,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        text = settings.societyNameBn,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("missing_profile_reason_${reason.name.lowercase()}")
                    )
                    if (activeEmail.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "নির্বাচিত Google অ্যাকাউন্ট",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = activeEmail,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("missing_profile_signed_in_email")
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    val canApply = activeEmail.isNotBlank() &&
                        (reason == MemberGateFailureReason.NOT_FOUND || reason == MemberGateFailureReason.NONE)
                    if (canApply) {
                        Button(
                            onClick = onApplyAsMember,
                            colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("missing_profile_apply_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.HowToReg, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Google দিয়ে আবেদন করুন")
                        }
                    }
                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("missing_profile_refresh_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                        }
                        Spacer(Modifier.size(8.dp))
                        Text(if (isRefreshing) "যাচাই হচ্ছে..." else "পুনরায় যাচাই করুন")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().testTag("missing_profile_signout_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("অন্য Google অ্যাকাউন্ট দিয়ে প্রবেশ করুন")
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleMemberApplicationFormScreen(
    settings: SocietySettings,
    email: String,
    displayName: String,
    isSubmitting: Boolean,
    onSubmit: (
        fullName: String,
        phone: String,
        address: String,
        occupation: String,
        notes: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onCancel: () -> Unit,
    onSignOut: () -> Unit
) {
    var fullName by remember(displayName) { mutableStateOf(displayName) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var occupation by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("google_member_apply_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HowToReg,
                            contentDescription = null,
                            tint = SomitiGreenPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column {
                            Text(
                                text = settings.societyNameBn,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "নতুন সদস্য আবেদন ফরম",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "আপনার ভেরিফায়েড Google ইমেইল দিয়ে আবেদন জমা দিন। অ্যাডমিন অনুমোদন করলেই সদস্য অ্যাকাউন্ট সক্রিয় হবে। আগে থেকেই প্রোফাইলে এই Gmail থাকলে স্বয়ংক্রিয়ভাবে যুক্ত হয়ে যাবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SomitiGreenPrimary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MarkEmailRead,
                                contentDescription = null,
                                tint = SomitiGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "যাচাইকৃত Google ইমেইল",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = email.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("apply_google_email")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it; errorMessage = null },
                        label = { Text("পূর্ণ নাম *") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("apply_fullname_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; errorMessage = null },
                        label = { Text("মোবাইল নম্বর (১১ ডিজিট) *") },
                        placeholder = { Text("017XXXXXXXX") },
                        leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("apply_phone_input")
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it; errorMessage = null },
                        label = { Text("বর্তমান ঠিকানা *") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth().testTag("apply_address_input")
                    )

                    OutlinedTextField(
                        value = occupation,
                        onValueChange = { occupation = it; errorMessage = null },
                        label = { Text("পেশা (ঐচ্ছিক)") },
                        leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("apply_occupation_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it; errorMessage = null },
                        label = { Text("অতিরিক্ত মন্তব্য (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("apply_notes_input")
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth().testTag("apply_error_banner")
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isSubmitting) return@Button
                            val cleanName = fullName.trim()
                            val normPhone = PhoneAndInputValidator.normalizeBangladeshPhone(phone.trim())
                            val cleanAddress = address.trim()
                            when {
                                cleanName.length < 2 -> errorMessage = "পূর্ণ নাম কমপক্ষে ২ অক্ষরের লিখুন।"
                                normPhone.isEmpty() -> errorMessage = "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।"
                                cleanAddress.length < 3 -> errorMessage = "সঠিক বর্তমান ঠিকানা লিখুন।"
                                else -> {
                                    errorMessage = null
                                    onSubmit(cleanName, normPhone, cleanAddress, occupation.trim(), notes.trim()) { ok, err ->
                                        if (!ok) {
                                            errorMessage = err ?: "আবেদন জমা দেওয়া যায়নি।"
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("apply_submit_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("আবেদন জমা হচ্ছে...")
                        } else {
                            Text("আবেদন জমা দিন", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onCancel, enabled = !isSubmitting) {
                            Text("ফিরে যান")
                        }
                        TextButton(onClick = onSignOut, enabled = !isSubmitting) {
                            Text("লগআউট করুন")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemberStatusNoticeScreen(
    member: Member?,
    isPending: Boolean,
    settings: SocietySettings,
    onSignOut: () -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    application: MemberApplication? = null,
    isRejected: Boolean = false,
    onReapply: (() -> Unit)? = null
) {
    val personName = member?.name?.takeIf { it.isNotBlank() }
        ?: application?.fullName?.takeIf { it.isNotBlank() }
        ?: "সদস্য"
    val refCode = member?.memberCode?.takeIf { it.isNotBlank() }
        ?: application?.applicationCode?.takeIf { it.isNotBlank() }
        ?: ""
    val rejectionReasonText = member?.rejectionReason?.takeIf { it.isNotBlank() }
        ?: application?.rejectionReason?.takeIf { it.isNotBlank() }
        ?: ""

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isPending -> Icons.Rounded.HourglassTop
                            isRejected -> Icons.Rounded.Cancel
                            else -> Icons.Rounded.NoAccounts
                        },
                        contentDescription = null,
                        tint = if (isPending) SomitiAmberPrimary else SomitiRedError,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = when {
                            isPending -> "অনুমোদনের অপেক্ষায় রয়েছে"
                            isRejected -> "আবেদন প্রত্যাখ্যাত হয়েছে"
                            else -> "অ্যাকাউন্ট সক্রিয় নয়"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = when {
                            isPending -> {
                                val codeLabel = if (refCode.isNotBlank()) " ($refCode)" else ""
                                "প্রিয় $personName, আপনার সদস্যপদের আবেদন$codeLabel সফলভাবে জমা হয়েছে। সুপার এডমিন অনুমোদন করলেই আপনি আপনার সঞ্চয় ও ঋণের তথ্য দেখতে পারবেন।"
                            }
                            isRejected -> {
                                "প্রিয় $personName, আপনার সদস্যপদের আবেদনটি অ্যাডমিন কর্তৃক প্রত্যাখ্যাত হয়েছে। প্রয়োজনে তথ্য সংশোধন করে পুনরায় আবেদন করতে পারেন অথবা প্রশাসনের সাথে যোগাযোগ করুন (${settings.contactPhone})।"
                            }
                            else -> {
                                "আপনার অ্যাকাউন্টের বর্তমান অবস্থা: ${BengaliFormatters.memberStatusLabel(member?.status ?: "INACTIVE")}। অনুগ্রহ করে ${settings.societyNameBn}-এর প্রশাসনের সাথে যোগাযোগ করুন (${settings.contactPhone})।"
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (isRejected) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth().testTag("status_rejection_reason")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "প্রত্যাখ্যানের কারণ",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = rejectionReasonText.ifBlank { "অ্যাডমিন নির্দিষ্ট কোনো কারণ উল্লেখ করেননি।" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        if (onReapply != null && member == null) {
                            Button(
                                onClick = onReapply,
                                colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("status_reapply_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.HowToReg, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("আবার আবেদন করুন")
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("status_refresh_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                        }
                        Spacer(Modifier.size(8.dp))
                        Text(if (isRefreshing) "যাচাই হচ্ছে..." else "সর্বশেষ অবস্থা রিফ্রেশ করুন")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().testTag("status_signout_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("লগআউট করুন")
                    }
                }
            }
        }
    }
}

/**
 * Shown to authenticated active members when Super Admin has NOT yet activated the Member Homepage
 * (society_settings/general.memberHomepageEnabled == false).
 * Updates in real time: as soon as Admin activates the homepage, the member enters the dashboard
 * automatically without needing to restart or log out.
 */
@Composable
fun WaitingForActivationScreen(
    member: Member?,
    settings: SocietySettings,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .testTag("waiting_homepage_activation_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockClock,
                        contentDescription = null,
                        tint = SomitiAmberPrimary,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = settings.societyNameBn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "হোমপেজ চালুর অপেক্ষায় রয়েছে",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SomitiAmberPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "আপনার অ্যাকাউন্ট তৈরি হয়েছে। সমিতির অ্যাডমিন এখনো সদস্যদের হোমপেজ চালু করেননি। অনুগ্রহ করে অপেক্ষা করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    // Member Identity & Status Summary
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WaitingInfoRow("সদস্যের নাম", member?.name?.ifBlank { "সদস্য" } ?: "সদস্য")
                            WaitingInfoRow("সদস্য আইডি", member?.memberCode?.ifBlank { "—" } ?: "—")
                            WaitingInfoRow(
                                "অ্যাকাউন্ট স্ট্যাটাস",
                                BengaliFormatters.memberStatusLabel(member?.status ?: "ACTIVE")
                            )
                            HorizontalDivider()
                            WaitingInfoRow("অপেক্ষার অবস্থা", "অ্যাডমিন হোমপেজ চালু করলে স্বয়ংক্রিয়ভাবে প্রবেশ করবেন")
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("waiting_activation_refresh_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                        }
                        Spacer(Modifier.size(8.dp))
                        Text(if (isRefreshing) "যাচাই হচ্ছে..." else "সর্বশেষ অবস্থা রিফ্রেশ করুন")
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("waiting_activation_signout_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("লগআউট করুন")
                    }
                }
            }
        }
    }
}

@Composable
private fun WaitingInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
        )
    }
}

