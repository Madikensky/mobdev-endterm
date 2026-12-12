package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.ui.components.EmptyState
import kz.sitetracker.ui.components.IssueCard
import kz.sitetracker.ui.components.LoadingBox
import kz.sitetracker.ui.components.OfflineBanner
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.PendingIssueCard
import kz.sitetracker.ui.components.SignInRequired
import kz.sitetracker.ui.components.SiteCard
import kz.sitetracker.ui.components.StatTile
import kz.sitetracker.ui.components.StatusBar
import kz.sitetracker.ui.theme.Danger
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.DashboardContent
import kz.sitetracker.ui.viewmodel.DashboardState
import kz.sitetracker.ui.viewmodel.DashboardViewModel

@Composable
fun DashboardRoute(
    onOpenSite: (Int) -> Unit,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val s = state) {
        DashboardState.Restoring -> LoadingBox(modifier)
        DashboardState.Guest -> SignInRequired(
            message = "The dashboard shows your own sites, their status and the issues you reported. Browsing and weather stay open to everyone.",
            onSignIn = onSignIn,
            onSignUp = onSignUp,
            modifier = modifier
        )
        is DashboardState.Ready -> DashboardScreen(s.content, s.refreshing, viewModel::refresh, onOpenSite, modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    content: DashboardContent,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenSite: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content.offlineReason?.let { item(key = "offline") { OfflineBanner("$it Showing saved data.") } }
            item(key = "head") {
                Column {
                    Text("Hello, ${content.user.name}", style = MaterialTheme.typography.headlineMedium)
                    Text("Your sites and reports at a glance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "tiles") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(content.stats.totalSites.toString(), "Your sites", Modifier.weight(1f))
                    StatTile(
                        content.stats.openIssues.toString(), "Open issues on your sites", Modifier.weight(1f),
                        color = if (content.stats.openIssues > 0) Danger else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            item(key = "bar") { StatusBar(content.stats) }
            if (content.pending.isNotEmpty()) {
                item(key = "pending-head") { Text("Waiting to send", style = MaterialTheme.typography.headlineSmall) }
                items(content.pending, key = { "p${it.localId}" }) { PendingIssueCard(it) }
            }
            item(key = "tabs") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip("My sites (${content.mySites.size})", tab == 0) { tab = 0 }
                    OptionChip("My reports (${content.reportedByMe.size})", tab == 1) { tab = 1 }
                }
            }
            if (tab == 0) {
                if (content.mySites.isEmpty()) item(key = "no-sites") { EmptyState("You have not added any sites yet. Use + on the Sites tab.") }
                items(content.mySites, key = { "s${it.id}" }) { site -> SiteCard(site, onClick = { onOpenSite(site.id) }) }
            } else {
                if (content.reportedByMe.isEmpty()) item(key = "no-reports") { EmptyState("You have not reported any issues yet.") }
                items(content.reportedByMe, key = { "r${it.id}" }) { issue ->
                    IssueCard(issue, onClick = { onOpenSite(issue.siteId) })
                }
            }
        }
    }
}
