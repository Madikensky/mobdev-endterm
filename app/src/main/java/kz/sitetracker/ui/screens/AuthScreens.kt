package kz.sitetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.ui.components.AppTextField
import kz.sitetracker.ui.components.ErrorBanner
import kz.sitetracker.ui.components.PrimaryButton
import kz.sitetracker.ui.components.ScreenHeader
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.LoginViewModel
import kz.sitetracker.ui.viewmodel.SignupViewModel

@Composable
fun LoginRoute(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    onGoToSignUp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onSignedIn() }

    Column(modifier.fillMaxSize()) {
        ScreenHeader(title = "Log in", onBack = onBack, modifier = Modifier.padding(top = 8.dp))
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Log in to add sites, report issues and get alerts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            s.error?.let { ErrorBanner(it) }
            AppTextField(s.email, viewModel::onEmail, "Email", error = s.emailError, keyboardType = KeyboardType.Email, enabled = !s.busy)
            AppTextField(s.password, viewModel::onPassword, "Password", error = s.passwordError, password = true, enabled = !s.busy)
            PrimaryButton("Log in", onClick = viewModel::submit, busy = s.busy)
            TextButton(onClick = onGoToSignUp) { Text("No account yet? Create one") }
        }
    }
}

@Composable
fun SignupRoute(
    onBack: () -> Unit,
    onSignedUp: () -> Unit,
    onGoToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SignupViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onSignedUp() }

    Column(modifier.fillMaxSize()) {
        ScreenHeader(title = "Create account", onBack = onBack, modifier = Modifier.padding(top = 8.dp))
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Join Site Tracker", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Add your own sites, report issues on any site and follow progress.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            s.error?.let { ErrorBanner(it) }
            AppTextField(s.name, viewModel::onName, "Your name", error = s.nameError, enabled = !s.busy)
            AppTextField(s.email, viewModel::onEmail, "Email", error = s.emailError, keyboardType = KeyboardType.Email, enabled = !s.busy)
            AppTextField(s.password, viewModel::onPassword, "Password (8+ characters)", error = s.passwordError, password = true, enabled = !s.busy)
            AppTextField(s.confirmation, viewModel::onConfirmation, "Repeat password", error = s.confirmationError, password = true, enabled = !s.busy)
            PrimaryButton("Create account", onClick = viewModel::submit, busy = s.busy)
            TextButton(onClick = onGoToLogin) { Text("Already have an account? Log in") }
        }
    }
}
