package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.messaging.SomitiNotificationHelper
import com.example.ui.AppNavigation
import com.example.ui.theme.SomitiTheme
import com.example.util.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class PendingNotificationDeepLink(
    val notificationId: String = "",
    val targetType: String = "",
    val targetId: String = ""
)

class MainActivity : ComponentActivity() {

    private val pendingOpenNotificationId = MutableStateFlow<String?>(null)
    private val pendingDeepLink = MutableStateFlow<PendingNotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SomitiNotificationHelper.ensureNotificationChannel(applicationContext)
        extractNotificationDeepLink(intent)

        setContent {
            val prefs = remember { ThemePreferences(applicationContext) }
            val isDarkMode by prefs.isDarkMode.collectAsStateWithLifecycle(initialValue = false)
            val notificationPromptHandled by prefs.notificationPromptHandled.collectAsStateWithLifecycle(initialValue = true)
            val openNotifId by pendingOpenNotificationId.collectAsStateWithLifecycle()
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            SomitiTheme(darkTheme = isDarkMode) {
                AppNavigation(
                    isDarkMode = isDarkMode,
                    onSetDarkMode = { enabled ->
                        scope.launch { prefs.setDarkMode(enabled) }
                    },
                    notificationPromptHandled = notificationPromptHandled,
                    onMarkNotificationPromptHandled = {
                        scope.launch { prefs.setNotificationPromptHandled(true) }
                    },
                    pendingOpenNotificationId = openNotifId,
                    onConsumePendingNotification = {
                        pendingOpenNotificationId.value = null
                    },
                    pendingDeepLink = deepLink,
                    onConsumePendingDeepLink = {
                        pendingDeepLink.value = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationDeepLink(intent)
    }

    private fun extractNotificationDeepLink(intent: Intent?) {
        val notifId = intent?.getStringExtra(SomitiNotificationHelper.EXTRA_OPEN_NOTIFICATION_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra(SomitiNotificationHelper.EXTRA_OPEN_MESSAGE_ID)
                ?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra("notificationCode")?.takeIf { it.isNotBlank() }
        val targetType = intent?.getStringExtra(SomitiNotificationHelper.EXTRA_OPEN_TARGET_TYPE)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra("targetType")?.takeIf { it.isNotBlank() }
            ?: ""
        val targetId = intent?.getStringExtra(SomitiNotificationHelper.EXTRA_OPEN_TARGET_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra("targetId")?.takeIf { it.isNotBlank() }
            ?: ""

        if (targetType.isNotBlank()) {
            pendingDeepLink.value = PendingNotificationDeepLink(
                notificationId = notifId.orEmpty(),
                targetType = targetType,
                targetId = targetId
            )
        } else if (!notifId.isNullOrBlank()) {
            pendingOpenNotificationId.value = notifId
        }
    }
}
