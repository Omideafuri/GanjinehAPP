package ir.ganjineh.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import ir.ganjineh.app.core.designsystem.theme.GanjinehTheme
import ir.ganjineh.app.core.notifications.GanjinehNotificationHelper
import ir.ganjineh.app.ui.GanjinehApp

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var deepLinkNonce by mutableStateOf(0)
    private var deepLinkNotificationId by mutableStateOf<String?>(null)
    private var deepLinkPropertyId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractNotificationDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            GanjinehTheme {
                GanjinehApp(
                    deepLinkNonce = deepLinkNonce,
                    deepLinkPropertyId = deepLinkPropertyId,
                    deepLinkNotificationId = deepLinkNotificationId,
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
        val propertyId = intent?.getStringExtra(GanjinehNotificationHelper.EXTRA_PROPERTY_ID)
        val notificationId = intent?.getStringExtra(GanjinehNotificationHelper.EXTRA_NOTIFICATION_ID)
        if (!propertyId.isNullOrBlank() || !notificationId.isNullOrBlank()) {
            deepLinkPropertyId = propertyId
            deepLinkNotificationId = notificationId
            deepLinkNonce += 1
        }
    }
}
