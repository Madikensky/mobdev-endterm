package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueItem
import kz.sitetracker.data.IssueStatus
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.canManage
import kz.sitetracker.ui.components.ConfirmDeleteDialog
import kz.sitetracker.ui.components.EmptyState
import kz.sitetracker.ui.components.ErrorState
import kz.sitetracker.ui.components.IssueCard
import kz.sitetracker.ui.components.LoadingState
import kz.sitetracker.ui.components.OfflineBanner
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.PendingIssueCard
import kz.sitetracker.ui.components.PrimaryButton
import kz.sitetracker.ui.components.SafetyChip
import kz.sitetracker.ui.components.ScreenHeader
import kz.sitetracker.ui.components.SecondaryButton
import kz.sitetracker.ui.components.DangerButton
import kz.sitetracker.ui.components.StatusMark
import kz.sitetracker.ui.components.StripeCard
import kz.sitetracker.ui.components.locationText
import kz.sitetracker.ui.components.siteStatusColor
import kz.sitetracker.ui.formatDate
import kz.sitetracker.ui.formatTemp
import kz.sitetracker.ui.formatWind
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.SiteDetailContent
import kz.sitetracker.ui.viewmodel.SiteDetailViewModel
import kz.sitetracker.ui.viewmodel.UiState

@Composable
fun SiteDetailRoute(
    onBack: () -> Unit,
    onEditSite: (Int) -> Unit,
    onReportIssue: (Int) -> Unit,
    onOpenForecast: (Int) -> Unit,
    onSignIn: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SiteDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()

    LaunchedEffect(message) {
        message?.let { onMessage(it); viewModel.onMessageShown() }
    }
    LaunchedEffect(deleted) { if (deleted) onBack() }

    SiteDetailScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onEditSite = onEditSite,
        onDeleteSite = viewModel::deleteSite,
        onReportIssue = onReportIssue,
        onOpenForecast = onOpenForecast,
        onSignIn = onSignIn,
        onSetStatus = viewModel::setIssueStatus,
        onDeleteIssue = viewModel::deleteIssue,
        onRetryPending = viewModel::retryPending,
        onDiscardPending = viewModel::discardPending,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteDetailScreen(
    state: UiState<SiteDetailContent>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEditSite: (Int) -> Unit,
    onDeleteSite: () -> Unit,
    onReportIssue: (Int) -> Unit,
    onOpenForecast: (Int) -> Unit,
    onSignIn: () -> Unit,
    onSetStatus: (Issue, IssueStatus) -> Unit,
    onDeleteIssue: (Issue) -> Unit,
    onRetryPending: (Long) -> Unit,
    onDiscardPending: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDeleteSite by rememberSaveable { mutableStateOf(false) }
    var issueToDelete by remember { mutableStateOf<Issue?>(null) }

    if (state !is UiState.Success) {
        SiteDetailPlaceholder(state, onBack, onRefresh, modifier)
        return
    }
    val content = state.data
    val canManageSite = content.user.canManage(content.site)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = content.site.name, onBack = onBack, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
            if (canManageSite) {
                IconButton(onClick = { onEditSite(content.site.id) }) { Icon(Icons.Default.Edit, contentDescription = "Edit site") }
                IconButton(onClick = { confirmDeleteSite = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete site", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content.offlineReason?.let { item(key = "offline") { OfflineBanner("$it Showing saved data.") } }
                item(key = "info") { SiteInfo(content.site) }
                item(key = "weather") { WeatherSummary(content.site, content.weather, onOpenForecast) }
                item(key = "issues-head") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Issues", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
                        if (content.user != null) {
                            PrimaryButton("Report an issue", onClick = { onReportIssue(content.site.id) })
                        } else {
                            SecondaryButton("Log in to report an issue", onClick = onSignIn)
                        }
                    }
                }
                if (content.issues.isEmpty()) item(key = "no-issues") { EmptyState("No issues reported for this site.") }
                items(content.issues, key = { item ->
                    when (item) {
                        is IssueItem.Synced -> "i${item.issue.id}"
                        is IssueItem.Queued -> "q${item.pending.localId}"
                    }
                }) { item ->
                    when (item) {
                        is IssueItem.Synced -> {
                            val issue = item.issue
                            IssueCard(issue) {
                                if (content.user.canManage(issue)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        IssueStatus.entries.forEach { status ->
                                            OptionChip(status.title, issue.status == status) {
                                                if (issue.status != status) onSetStatus(issue, status)
                                            }
                                        }
                                        IconButton(onClick = { issueToDelete = issue }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete issue", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        is IssueItem.Queued -> PendingIssueCard(item.pending) {
                            if (item.pending.error != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SecondaryButton("Retry", onClick = { onRetryPending(item.pending.localId) })
                                    DangerButton("Discard", onClick = { onDiscardPending(item.pending.localId) })
                                }
                            } else {
                                DangerButton("Discard", onClick = { onDiscardPending(item.pending.localId) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteSite) {
        ConfirmDeleteDialog(
            title = "Delete site?",
            message = "\"${content.site.name}\" and all of its issues will be deleted for everyone.",
            onConfirm = { confirmDeleteSite = false; onDeleteSite() },
            onDismiss = { confirmDeleteSite = false }
        )
    }
    issueToDelete?.let { issue ->
        ConfirmDeleteDialog(
            title = "Delete issue?",
            message = "\"${issue.title}\" will be deleted.",
            onConfirm = { issueToDelete = null; onDeleteIssue(issue) },
            onDismiss = { issueToDelete = null }
        )
    }
}

/** Loading / error shell shown instead of the detail while there is no site to show. */
@Composable
private fun SiteDetailPlaceholder(
    state: UiState<SiteDetailContent>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Site", onBack = onBack, modifier = Modifier.padding(top = 8.dp))
        when (state) {
            is UiState.Error -> ErrorState(state.message, onRefresh)
            else -> LoadingState("Loading site…")
        }
    }
}

@Composable
private fun SiteInfo(site: Site) {
    StripeCard(stripe = siteStatusColor(site.status)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusMark(site.status.title, siteStatusColor(site.status))
            Text(site.locationText(), style = MaterialTheme.typography.bodyLarge)
            Text(
                "Owner: ${site.ownerName.ifEmpty { "unknown" }} · added ${formatDate(site.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeatherSummary(site: Site, weather: SiteConditions?, onOpenForecast: (Int) -> Unit) {
    when {
        weather != null -> StripeCard(stripe = MaterialTheme.colorScheme.primary, onClick = { onOpenForecast(site.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(weather.current.kind.emoji, style = MaterialTheme.typography.headlineMedium)
                Column(Modifier.weight(1f)) {
                    Text("${formatTemp(weather.current.temperature)} · ${weather.current.kind.title}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Wind ${formatWind(weather.current.windSpeed)}, gusts ${formatWind(weather.current.windGusts)}. Tap for the 7-day forecast.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SafetyChip(weather.current.safety)
            }
        }
        !site.hasLocation -> EmptyState("No weather: this site has no city or coordinates. Edit the site to add a city.")
        else -> EmptyState("Weather for this site is not available yet.")
    }
}
