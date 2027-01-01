package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Diversity3
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.ui.components.FullCompanyNameText
import com.example.ui.components.SocietyLogoAvatar
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary

@Composable
fun AppBrandingScreen(
    settings: SocietySettings,
    isBusy: Boolean,
    onSaveBranding: (
        societyNameBn: String,
        societyNameEn: String,
        appTaglineBn: String,
        logoUriToKeep: String,
        newLogoUri: Uri?,
        iconPreset: String
    ) -> Unit
) {
    var nameBn by remember { mutableStateOf(settings.societyNameBn) }
    var nameEn by remember { mutableStateOf(settings.societyNameEn) }
    var taglineBn by remember { mutableStateOf(settings.appTaglineBn) }
    var selectedLogoUrl by remember { mutableStateOf(settings.logoUri) }
    var pickedLogoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPreset by remember { mutableStateOf(settings.iconPreset.ifBlank { "DEFAULT" }) }

    LaunchedEffect(settings) {
        nameBn = settings.societyNameBn
        nameEn = settings.societyNameEn
        taglineBn = settings.appTaglineBn
        selectedLogoUrl = settings.logoUri
        selectedPreset = settings.iconPreset.ifBlank { "DEFAULT" }
        pickedLogoUri = null
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedLogoUri = uri
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "অ্যাপ ব্র্যান্ডিং ও লোগো স্টুডিও",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "সমিতির নাম, ট্যাগলাইন ও লোগো পরিবর্তন করলে সকল সদস্যের অ্যাপে তাৎক্ষণিক আপডেট হবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live Header Preview Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiGreenPrimary)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "লাইভ প্রিভিউ (অ্যাপ হেডার ও রিপোর্ট)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (pickedLogoUri != null) {
                                AsyncImage(
                                    model = pickedLogoUri,
                                    contentDescription = "নির্বাচিত নতুন লোগো",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                                )
                            } else {
                                SocietyLogoAvatar(
                                    logoUri = selectedLogoUrl,
                                    iconPreset = selectedPreset,
                                    size = 58.dp
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                FullCompanyNameText(
                                    name = nameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                if (nameEn.isNotBlank()) {
                                    Text(
                                        text = nameEn,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.9f),
                                        softWrap = true
                                    )
                                }
                                if (taglineBn.isNotBlank()) {
                                    Text(
                                        text = taglineBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f),
                                        softWrap = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Logo Picker & Preset Icons
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("লোগো ও প্রতীক নির্বাচন", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("branding_pick_logo_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("নতুন লোগো আপলোড")
                        }
                        if (pickedLogoUri != null || selectedLogoUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    pickedLogoUri = null
                                    selectedLogoUrl = ""
                                }
                            ) {
                                Text("প্রিসেট ব্যবহার")
                            }
                        }
                    }

                    Text("আইকন প্রিসেট (লোগো না থাকলে ব্যবহৃত হবে):", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SocietyConstants.LOGO_ICON_PRESETS.forEach { preset ->
                            val (label, icon) = when (preset) {
                                "SHIELD_HANDS" -> "সুরক্ষা ঢাল" to Icons.Rounded.Security
                                "CRESCENT_STAR" -> "তারকা" to Icons.Rounded.Star
                                "BANK_VAULT" -> "সমিতি ভবন" to Icons.Rounded.AccountBalance
                                "COMMUNITY_TREE" -> "সমাজ ঐক্য" to Icons.Rounded.Diversity3
                                else -> "ডিফল্ট লোগো" to Icons.Rounded.CheckCircle
                            }
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (settings.logoHistory.isNotEmpty()) {
                        Text(
                            text = "পূর্ববর্তী ব্যবহৃত লোগো ইতিহাস (${settings.logoHistory.size}টি) — ট্যাপ করে পুনরায় ব্যবহার করুন:",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            settings.logoHistory.forEach { oldUrl ->
                                val isSelected = pickedLogoUri == null && selectedLogoUrl == oldUrl
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) SomitiGreenPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            pickedLogoUri = null
                                            selectedLogoUrl = oldUrl
                                        }
                                ) {
                                    AsyncImage(
                                        model = oldUrl,
                                        contentDescription = "পূর্ববর্তী লোগো",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Names & Tagline Form
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("সমিতির নাম ও পরিচিতি", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = nameBn,
                        onValueChange = { nameBn = it },
                        label = { Text("সমিতির পূর্ণ নাম (বাংলা) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branding_name_bn_input")
                    )
                    OutlinedTextField(
                        value = nameEn,
                        onValueChange = { nameEn = it },
                        label = { Text("Society Name (English)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branding_name_en_input")
                    )
                    OutlinedTextField(
                        value = taglineBn,
                        onValueChange = { taglineBn = it },
                        label = { Text("স্লোগান / ট্যাগলাইন (বাংলা)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("branding_tagline_input")
                    )
                }
            }
        }

        // Honest Android Launcher Icon Limitation Notice
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(
                        text = "গুরুত্বপূর্ণ তথ্য: এখান থেকে সংরক্ষিত লোগো ও নাম অ্যাপের ভেতরের সকল ড্যাশবোর্ড, স্প্ল্যাশ স্ক্রিন, হেডার এবং PDF রিপোর্টে তাৎক্ষণিকভাবে সকল সদস্যের জন্য পরিবর্তন হবে। তবে অ্যান্ড্রয়েড অপারেটিং সিস্টেমের নিয়ম অনুযায়ী ফোনের হোম-স্ক্রিন লঞ্চার আইকন ইন্টারনেট থেকে রানটাইমে বদলানো যায় না — লঞ্চার আইকন পরিবর্তনের জন্য নতুন APK বিল্ড প্রয়োজন হয়।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Save Action
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = {
                        nameBn = "বন্ধু মহল আস্থা সমিতি"
                        nameEn = "Bondhu Mohol Astha Somiti"
                        taglineBn = "একতা, সঞ্চয় ও পারস্পরিক আস্থার নির্ভরযোগ্য প্রতীক"
                        selectedLogoUrl = ""
                        pickedLogoUri = null
                        selectedPreset = "DEFAULT"
                    },
                    enabled = !isBusy
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ডিফল্ট রিসেট")
                }
                Button(
                    onClick = {
                        onSaveBranding(
                            nameBn,
                            nameEn,
                            taglineBn,
                            selectedLogoUrl,
                            pickedLogoUri,
                            selectedPreset
                        )
                    },
                    enabled = !isBusy && nameBn.trim().length >= 2,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("branding_save_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("ব্র্যান্ডিং সংরক্ষণ ও সিঙ্ক করুন")
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
