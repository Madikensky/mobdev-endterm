package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.data.WorkSafety
import kz.sitetracker.ui.components.EmptyState
import kz.sitetracker.ui.components.ErrorState
import kz.sitetracker.ui.components.LoadingState
import kz.sitetracker.ui.components.OfflineBanner
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.SiteConditionCard
import kz.sitetracker.ui.formatTime
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.ConditionsOverview
import kz.sitetracker.ui.viewmodel.ConditionsViewModel
import kz.sitetracker.ui.viewmodel.UiState

@Composable
fun ConditionsRoute(
    onOpenSite: (Int) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConditionsViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filter by viewModel.safetyFilter.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    // Re-check the cache every time the screen becomes visible; fresh data is not downloaded again.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refreshIfStale() }
    LaunchedEffect(message) {
        message?.let {
            onMessage(it)
            viewModel.onMessageShown()
        }
    }

    ConditionsScreen(
        state = state,
        safetyFilter = filter,
        onSafetyFilterChange = viewModel::onSafetyFilterChange,
        onRetry = viewModel::refreshNow,
        onRefresh = viewModel::refreshNow,
        onOpenSite = onOpenSite,
        modifier = modifier
    )
}

@Composable
fun ConditionsScreen(
    state: UiState<ConditionsOverview>,
    safetyFilter: WorkSafety?,
    onSafetyFilterChange: (WorkSafety?) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSite: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Field conditions", style = MaterialTheme.typography.headlineMedium)
                Text(subtitle(state), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefresh, enabled = state !is UiState.Loading) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
            }
        }

        when (state) {
            UiState.Loading -> LoadingState("Loading live weather for all sites…")
            is UiState.Error -> ErrorState(state.message, onRetry)
            is UiState.Success -> ConditionsList(
                overview = state.data,
                isRefreshing = state.isRefreshing,
                safetyFilter = safetyFilter,
                onSafetyFilterChange = onSafetyFilterChange,
                onRefresh = onRefresh,
                onOpenSite = onOpenSite
            )
        }
    }
}

private fun subtitle(state: UiState<ConditionsOverview>): String = when (state) {
    UiState.Loading -> "Contacting Open-Meteo…"
    is UiState.Error -> "Data unavailable"
    is UiState.Success -> with(state.data) {
        if (updatedAt == null) "Is it safe to work at height today?"
        else "${count(WorkSafety.SAFE)} safe · ${count(WorkSafety.CAUTION)} caution · " +
            "${count(WorkSafety.UNSAFE)} unsafe · updated ${formatTime(updatedAt)}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConditionsList(
    overview: ConditionsOverview,
    isRefreshing: Boolean,
    safetyFilter: WorkSafety?,
    onSafetyFilterChange: (WorkSafety?) -> Unit,
    onRefresh: () -> Unit,
    onOpenSite: (Int) -> Unit
) {
    if (overview.sites.isEmpty()) {
        EmptyState(
            when {
                overview.totalSites == 0 -> "No sites yet. Weather appears here once there are sites to look up."
                else -> "None of the ${overview.totalSites} sites has a city or coordinates, so there is no weather to show."
            }
        )
        return
    }
    val visible = overview.sites.filter { safetyFilter == null || it.current.safety == safetyFilter }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            overview.offlineReason?.let { reason ->
                item(key = "offline") {
                    val since = overview.updatedAt?.let { " Showing data from ${formatTime(it)}." }.orEmpty()
                    OfflineBanner("$reason$since")
                }
            }
            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "all") { OptionChip("All (${overview.sites.size})", safetyFilter == null) { onSafetyFilterChange(null) } }
                    items(WorkSafety.entries, key = { it.name }) { safety ->
                        OptionChip(
                            "${safety.name.lowercase().replaceFirstChar { it.uppercase() }} (${overview.count(safety)})",
                            safetyFilter == safety
                        ) { onSafetyFilterChange(safety) }
                    }
                }
            }
            if (visible.isEmpty()) item(key = "empty") { EmptyState("No sites with this work status right now") }
            items(visible, key = { it.site.id }) { conditions ->
                SiteConditionCard(conditions = conditions, onClick = { onOpenSite(conditions.site.id) })
            }
            if (overview.withoutLocation > 0) {
                item(key = "nolocation") {
                    Text(
                        "${overview.withoutLocation} site(s) are not shown: they have no city or coordinates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item(key = "source") {
                Text(
                    "Weather data by Open-Meteo.com",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
