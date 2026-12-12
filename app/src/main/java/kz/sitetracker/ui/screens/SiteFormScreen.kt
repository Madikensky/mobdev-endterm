package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.ui.MAX_ADDRESS
import kz.sitetracker.ui.MAX_CITY
import kz.sitetracker.ui.MAX_SITE_NAME
import kz.sitetracker.ui.components.AppTextField
import kz.sitetracker.ui.components.ErrorBanner
import kz.sitetracker.ui.components.LoadingBox
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.PrimaryButton
import kz.sitetracker.ui.components.ScreenHeader
import kz.sitetracker.ui.components.SecondaryButton
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.SiteFormState
import kz.sitetracker.ui.viewmodel.SiteFormViewModel

@Composable
fun SiteFormRoute(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SiteFormViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedMessage) {
        state.savedMessage?.let { onMessage(it); onBack() }
    }
    SiteFormScreen(
        isEdit = viewModel.isEdit,
        state = state,
        onName = viewModel::onName,
        onAddress = viewModel::onAddress,
        onCity = viewModel::onCity,
        onStatus = viewModel::onStatus,
        onSave = viewModel::save,
        onBack = onBack,
        modifier = modifier
    )
}

@Composable
fun SiteFormScreen(
    isEdit: Boolean,
    state: SiteFormState,
    onName: (String) -> Unit,
    onAddress: (String) -> Unit,
    onCity: (String) -> Unit,
    onStatus: (SiteStatus) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = if (isEdit) "Edit site" else "New site", onBack = onBack, modifier = Modifier.padding(top = 8.dp))
        if (state.loading) {
            LoadingBox()
            return
        }
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.error?.let { ErrorBanner(it) }
            AppTextField(state.name, onName, "Name *", error = state.nameError, maxLength = MAX_SITE_NAME)
            AppTextField(state.address, onAddress, "Address", error = state.addressError, maxLength = MAX_ADDRESS)
            AppTextField(state.city, onCity, "City", error = state.cityError, maxLength = MAX_CITY)
            Text(
                "The city is used to find the site on the map for live weather.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Status", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SiteStatus.entries, key = { it.name }) { status ->
                    OptionChip(status.title, state.status == status) { onStatus(status) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (isEdit) "Save changes" else "Create site", onClick = onSave, busy = state.saving)
                SecondaryButton("Cancel", onClick = onBack, enabled = !state.saving)
            }
        }
    }
}
