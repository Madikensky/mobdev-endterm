package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.ui.components.EmptyState
import kz.sitetracker.ui.components.ErrorState
import kz.sitetracker.ui.components.LoadingState
import kz.sitetracker.ui.components.OfflineBanner
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.SearchField
import kz.sitetracker.ui.components.SiteCard
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.SitesContent
import kz.sitetracker.ui.viewmodel.SitesViewModel
import kz.sitetracker.ui.viewmodel.UiState

@Composable
fun SitesRoute(
    onOpenSite: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SitesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back to the tab re-checks the server, but at most once a minute.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refreshIfStale() }
    SitesScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onStatusFilterChange = viewModel::onStatusFilterChange,
        onRefresh = viewModel::refreshNow,
        onOpenSite = onOpenSite,
        modifier = modifier
    )
}

@Composable
fun SitesScreen(
    state: UiState<SitesContent>,
    onQueryChange: (String) -> Unit,
    onStatusFilterChange: (SiteStatus?) -> Unit,
    onRefresh: () -> Unit,
    onOpenSite: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        UiState.Loading -> LoadingState("Loading sites…", modifier)
        is UiState.Error -> ErrorState(state.message, onRefresh, modifier)
        is UiState.Success -> SitesList(state.data, state.isRefreshing, onQueryChange, onStatusFilterChange, onRefresh, onOpenSite, modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SitesList(
    content: SitesContent,
    isRefreshing: Boolean,
    onQueryChange: (String) -> Unit,
    onStatusFilterChange: (SiteStatus?) -> Unit,
    onRefresh: () -> Unit,
    onOpenSite: (Int) -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.padding(top = 16.dp)) {
            Text("Browse sites", style = MaterialTheme.typography.headlineMedium)
            Text(
                "${content.totalSites} ${if (content.totalSites == 1) "site" else "sites"} in the register",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SearchField(
            query = content.query,
            onQueryChange = onQueryChange,
            placeholder = "Search by name, address or city",
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "all") { OptionChip("All", content.statusFilter == null) { onStatusFilterChange(null) } }
            items(SiteStatus.entries, key = { it.name }) { status ->
                OptionChip(status.title, content.statusFilter == status) { onStatusFilterChange(status) }
            }
        }
        PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content.offlineReason?.let { reason ->
                    item(key = "offline") { OfflineBanner("$reason Showing saved sites.") }
                }
                when {
                    content.totalSites == 0 -> item(key = "empty") { EmptyState("No sites yet. Create an account to add the first one.") }
                    content.sites.isEmpty() -> item(key = "nomatch") { EmptyState("No sites match your search or filter") }
                    else -> items(content.sites, key = { it.id }) { site -> SiteCard(site, onClick = { onOpenSite(site.id) }) }
                }
            }
        }
    }
}
