package kz.sitetracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kz.sitetracker.sync.AppNotifier
import kz.sitetracker.ui.SiteTrackerApp
import kz.sitetracker.ui.theme.SiteTrackerTheme

class MainActivity : ComponentActivity() {

    /** Site opened from a notification; consumed once the UI has navigated to it. */
    private var pendingSiteId by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingSiteId = savedInstanceState?.let { null } ?: siteIdFrom(intent)
        setContent {
            SiteTrackerTheme {
                SiteTrackerApp(initialSiteId = pendingSiteId, onInitialSiteHandled = { pendingSiteId = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        siteIdFrom(intent)?.let { pendingSiteId = it }
    }

    private fun siteIdFrom(intent: Intent?): Int? =
        intent?.getIntExtra(AppNotifier.EXTRA_SITE_ID, -1)?.takeIf { it > 0 }
}
