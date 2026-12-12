package kz.sitetracker.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.sitetracker.SiteTrackerApplication
import kz.sitetracker.data.Session
import kz.sitetracker.data.User
import kz.sitetracker.ui.components.AppTextField
import kz.sitetracker.ui.components.DangerButton
import kz.sitetracker.ui.components.ErrorBanner
import kz.sitetracker.ui.components.LoadingBox
import kz.sitetracker.ui.components.PendingIssueCard
import kz.sitetracker.ui.components.PrimaryButton
import kz.sitetracker.ui.components.SecondaryButton
import kz.sitetracker.ui.components.SignInRequired
import kz.sitetracker.ui.components.StripeCard
import kz.sitetracker.ui.formatDate
import kz.sitetracker.ui.viewmodel.AppViewModelProvider
import kz.sitetracker.ui.viewmodel.ProfileViewModel

@Composable
fun ProfileRoute(
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) { message?.let { onMessage(it); viewModel.onMessageShown() } }

    when (val s = session) {
        null -> LoadingBox(modifier)
        Session.Guest -> SignInRequired(
            message = "Your account unlocks adding sites, reporting issues, the dashboard, sync and alerts.",
            onSignIn = onSignIn,
            onSignUp = onSignUp,
            modifier = modifier
        )
        is Session.Authenticated -> ProfileContent(s.user, viewModel, pending, syncing, modifier)
    }
}

@Composable
private fun ProfileContent(
    user: User,
    viewModel: ProfileViewModel,
    pending: List<kz.sitetracker.data.PendingIssue>,
    syncing: Boolean,
    modifier: Modifier
) {
    var dialog by rememberSaveable { mutableStateOf<ProfileDialog?>(null) }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Profile", style = MaterialTheme.typography.headlineMedium)

        StripeCard(stripe = MaterialTheme.colorScheme.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(user.name, style = MaterialTheme.typography.headlineSmall)
                Text(user.email, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${user.role.name.lowercase().replaceFirstChar { it.uppercase() }} · member since ${formatDate(user.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Edit name", onClick = { dialog = ProfileDialog.Name })
            SecondaryButton("Change password", onClick = { dialog = ProfileDialog.Password })
        }

        NotificationsSection()

        Text("Sync", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Reports you write offline are sent automatically. The app also syncs in the background about once an hour when you are online.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrimaryButton("Sync now", onClick = viewModel::syncNow, busy = syncing)
        pending.forEach { item ->
            PendingIssueCard(item) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.error != null) SecondaryButton("Retry", onClick = { viewModel.retryPending(item.localId) })
                    DangerButton("Discard", onClick = { viewModel.discardPending(item.localId) })
                }
            }
        }

        SecondaryButton("Log out", onClick = viewModel::signOut)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Danger zone", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            DangerButton("Delete my account", onClick = { dialog = ProfileDialog.Delete })
        }
    }

    when (dialog) {
        ProfileDialog.Name -> EditNameDialog(user.name, viewModel) { dialog = null }
        ProfileDialog.Password -> ChangePasswordDialog(viewModel) { dialog = null }
        ProfileDialog.Delete -> DeleteAccountDialog(viewModel) { dialog = null }
        null -> Unit
    }
}

private enum class ProfileDialog { Name, Password, Delete }

/** Shows whether alerts are on and lets the user turn them on (permission on Android 13+, settings otherwise). */
@Composable
private fun NotificationsSection() {
    val context = LocalContext.current
    val notifier = remember { (context.applicationContext as SiteTrackerApplication).container.notifier }
    var enabled by remember { mutableStateOf(notifier.canPost()) }
    var asked by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { enabled = notifier.canPost() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = notifier.canPost()
        asked = true
    }

    Text("Notifications", style = MaterialTheme.typography.headlineSmall)
    if (enabled) {
        Text(
            "On. You will be told about new issues on your sites, unsafe weather at your sites and offline reports that were sent.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            "Off. Turn them on to get alerts about new issues on your sites and unsafe weather.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SecondaryButton("Turn on notifications", onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // Already asked (or older Android): only the system settings can change it now.
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        })
    }
}

@Composable
private fun EditNameDialog(current: String, viewModel: ProfileViewModel, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit name") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                error?.let { ErrorBanner(it) }
                AppTextField(name, { name = it; error = null }, "Your name", maxLength = 100)
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.updateName(name) { result -> if (result == null) onDismiss() else error = result } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ChangePasswordDialog(viewModel: ProfileViewModel, onDismiss: () -> Unit) {
    var current by rememberSaveable { mutableStateOf("") }
    var new by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                error?.let { ErrorBanner(it) }
                AppTextField(current, { current = it; error = null }, "Current password", password = true)
                AppTextField(new, { new = it; error = null }, "New password (8+ characters)", password = true)
                AppTextField(confirm, { confirm = it; error = null }, "Repeat new password", password = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                viewModel.changePassword(current, new, confirm) { result -> if (result == null) onDismiss() else error = result }
            }) { Text("Change") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DeleteAccountDialog(viewModel: ProfileViewModel, onDismiss: () -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                error?.let { ErrorBanner(it) }
                Text("This permanently deletes your account together with all of your sites and issues. It cannot be undone.")
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.deleteAccount { result -> if (result == null) onDismiss() else error = result } }) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
