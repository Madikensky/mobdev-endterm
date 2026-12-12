package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.ui.components.CurrentConditionsCard
import kz.sitetracker.ui.components.DayForecastCard
import kz.sitetracker.ui.components.ErrorState
import kz.sitetracker.ui.components.LoadingState
import kz.sitetracker.ui.components.OfflineBanner
import kz.sitetracker.ui.components.ScreenHeader
import kz.sitetracker.ui.components.locationText
import kz.sitetracker.ui.formatTime
import kz.sitetracker.ui.toLocalTime
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.ForecastContent
import kz.sitetracker.ui.viewmodel.SiteForecastViewModel
import kz.sitetracker.ui.viewmodel.UiState

@Composable
fun SiteForecastRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SiteForecastViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refreshIfStale() }
    SiteForecastScreen(state = state, onBack = onBack, onRetry = viewModel::refreshNow, modifier = modifier)
}

@Composable
fun SiteForecastScreen(
    state: UiState<ForecastContent>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = (state as? UiState.Success)?.data?.conditions?.site?.name ?: "Site forecast"
    val busy = state is UiState.Loading || (state as? UiState.Success)?.isRefreshing == true
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = title, onBack = onBack, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onRetry, enabled = !busy) { Icon(Icons.Default.Refresh, contentDescription = "Reload") }
        }
        when (state) {
            UiState.Loading -> LoadingState("Loading the 7-day forecast…")
            is UiState.Error -> ErrorState(state.message, onRetry)
            is UiState.Success -> ForecastGrid(state.data.conditions, state.data.offlineReason)
        }
    }
}

@Composable
private fun ForecastGrid(conditions: SiteConditions, offlineReason: String?) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (offlineReason != null) {
            item(key = "offline", span = { GridItemSpan(maxLineSpan) }) {
                OfflineBanner("$offlineReason Showing data from ${formatTime(conditions.fetchedAt.toLocalTime())}.")
            }
        }
        item(key = "location", span = { GridItemSpan(maxLineSpan) }) {
            Text(conditions.site.locationText(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item(key = "current", span = { GridItemSpan(maxLineSpan) }) { CurrentConditionsCard(conditions) }
        item(key = "forecast_title", span = { GridItemSpan(maxLineSpan) }) {
            Text("7-day forecast", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        }
        items(conditions.forecast, key = { it.date.toString() }) { day -> DayForecastCard(day) }
    }
}
