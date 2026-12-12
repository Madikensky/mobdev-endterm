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
import kz.sitetracker.data.Severity
import kz.sitetracker.ui.MAX_ISSUE_DESCRIPTION
import kz.sitetracker.ui.MAX_ISSUE_TITLE
import kz.sitetracker.ui.components.AppTextField
import kz.sitetracker.ui.components.ErrorBanner
import kz.sitetracker.ui.components.OptionChip
import kz.sitetracker.ui.components.PrimaryButton
import kz.sitetracker.ui.components.ScreenHeader
import kz.sitetracker.ui.components.SecondaryButton
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.IssueFormState
import kz.sitetracker.ui.viewmodel.IssueFormViewModel

@Composable
fun IssueFormRoute(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IssueFormViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedMessage) {
        state.savedMessage?.let { onMessage(it); onBack() }
    }
    IssueFormScreen(
        state = state,
        onTitle = viewModel::onTitle,
        onDescription = viewModel::onDescription,
        onSeverity = viewModel::onSeverity,
        onSubmit = viewModel::submit,
        onBack = onBack,
        modifier = modifier
    )
}

@Composable
fun IssueFormScreen(
    state: IssueFormState,
    onTitle: (String) -> Unit,
    onDescription: (String) -> Unit,
    onSeverity: (Severity) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Report an issue", onBack = onBack, modifier = Modifier.padding(top = 8.dp))
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.siteName.isNotEmpty()) {
                Text("Site: ${state.siteName}", style = MaterialTheme.typography.titleMedium)
            }
            state.error?.let { ErrorBanner(it) }
            AppTextField(state.title, onTitle, "Title *", error = state.titleError, maxLength = MAX_ISSUE_TITLE)
            AppTextField(
                state.description, onDescription, "Description",
                error = state.descriptionError, maxLength = MAX_ISSUE_DESCRIPTION, singleLine = false, minLines = 4
            )
            Text("Severity", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Severity.entries, key = { it.name }) { severity ->
                    OptionChip(severity.title, state.severity == severity) { onSeverity(severity) }
                }
            }
            Text(
                "No connection? The report is saved on your phone and sent automatically when you are back online.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Send report", onClick = onSubmit, busy = state.saving)
                SecondaryButton("Cancel", onClick = onBack, enabled = !state.saving)
            }
        }
    }
}
