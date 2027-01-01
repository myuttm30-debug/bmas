package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiGreenPrimary

fun isAppNotificationPermissionGranted(context: Context): Boolean {
    val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

fun openAndroidAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    runCatching { context.startActivity(intent) }
}

/**
 * Automatic First-Open Notification Permission Popup.
 * Shown once on first app open when notification permission is not yet granted.
 * Does not repeatedly nag if the user chooses "এখন নয়".
 */
@Composable
fun FirstOpenNotificationPermissionDialog(
    onPermissionResult: (granted: Boolean) -> Unit,
    onDismissNotNow: () -> Unit
) {
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionResult(granted || isAppNotificationPermissionGranted(context))
    }

    AlertDialog(
        onDismissRequest = onDismissNotNow,
        icon = {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = "নোটিফিকেশন চালু করুন 🔔",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "সমিতির গুরুত্বপূর্ণ ঘোষণা, নতুন আপডেট এবং জরুরি খবর পেতে নোটিফিকেশন চালু করুন।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                        openAndroidAppNotificationSettings(context)
                        onPermissionResult(false)
                    } else {
                        onPermissionResult(true)
                    }
                },
                modifier = Modifier.testTag("first_open_notif_allow_btn")
            ) {
                Text("নোটিফিকেশন চালু করুন")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissNotNow,
                modifier = Modifier.testTag("first_open_notif_later_btn")
            ) {
                Text("এখন নয়")
            }
        }
    )
}

/**
 * Reusable Notification Settings Card for both Admin Settings and Member Profile.
 * Displays real-time Android OS notification status and lets users enable notifications
 * anytime later (via Android 13+ runtime prompt or direct OS Notification Settings).
 */
@Composable
fun NotificationSettingsCard(
    fcmRegistered: Boolean,
    onNotificationEnabled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isGranted by remember { mutableStateOf(isAppNotificationPermissionGranted(context)) }
    var alreadyRequestedOnce by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = isAppNotificationPermissionGranted(context)
                if (nowGranted && !isGranted) {
                    onNotificationEnabled()
                }
                isGranted = nowGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        alreadyRequestedOnce = true
        isGranted = granted || isAppNotificationPermissionGranted(context)
        if (isGranted) {
            onNotificationEnabled()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isGranted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = if (isGranted) SomitiGreenPrimary else SomitiAmberPrimary
                    )
                    Text(
                        text = "নোটিফিকেশন সেটিংস",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = (if (isGranted) SomitiGreenPrimary else SomitiAmberPrimary).copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (isGranted) "চালু আছে" else "বন্ধ আছে",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isGranted) SomitiGreenPrimary else SomitiAmberPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = if (isGranted) {
                    if (fcmRegistered) {
                        "পুশ নোটিফিকেশন সক্রিয় আছে এবং এই ডিভাইসটি সমিতির ঘোষণার সাথে সংযুক্ত।"
                    } else {
                        "ডিভাইসের নোটিফিকেশন অনুমতি চালু আছে। সমিতির ঘোষণা ও আপডেট সাথে সাথে পাবেন।"
                    }
                } else {
                    "সমিতির গুরুত্বপূর্ণ ঘোষণা, নতুন আপডেট, কিস্তি ও জরুরি বার্তা পেতে নোটিফিকেশন চালু করুন।"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isGranted) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !alreadyRequestedOnce) {
                                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAndroidAppNotificationSettings(context)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SomitiGreenPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f).testTag("notif_settings_enable_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("নোটিফিকেশন চালু করুন")
                    }
                }
                OutlinedButton(
                    onClick = { openAndroidAppNotificationSettings(context) },
                    modifier = Modifier
                        .let { if (isGranted) it.fillMaxWidth() else it }
                        .testTag("notif_settings_open_os_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isGranted) "ফোনের নোটিফিকেশন সেটিংস" else "সেটিংস")
                }
            }
        }
    }
}
