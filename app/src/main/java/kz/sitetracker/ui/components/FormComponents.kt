package kz.sitetracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kz.sitetracker.ui.theme.Danger
import kz.sitetracker.ui.theme.DangerSoft
import kz.sitetracker.ui.theme.Flag
import kz.sitetracker.ui.theme.Ink
import kz.sitetracker.ui.theme.NoticeSoft
import kz.sitetracker.ui.theme.Active
import kz.sitetracker.ui.theme.Plaster

private val ButtonShape = RoundedCornerShape(3.dp)
private val ButtonPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)

/** Orange button with an ink border, the web's `.btn-primary`. Shows a spinner while [busy]. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.heightIn(min = 44.dp),
        shape = ButtonShape,
        border = BorderStroke(1.5.dp, if (enabled) Ink else Ink.copy(alpha = 0.3f)),
        colors = ButtonDefaults.buttonColors(containerColor = Flag, contentColor = Ink),
        contentPadding = ButtonPadding
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Ink)
        else Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = ButtonShape,
        border = BorderStroke(1.5.dp, if (enabled) Ink else Ink.copy(alpha = 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
        contentPadding = ButtonPadding
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = ButtonShape,
        border = BorderStroke(1.5.dp, Danger),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
        contentPadding = ButtonPadding
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** A labelled text field that shows its validation error under it and an optional character counter. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    maxLength: Int? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (maxLength == null || it.length <= maxLength) onValueChange(it) },
        label = { Text(label) },
        isError = error != null,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else VisualTransformation.None,
        supportingText = {
            if (error != null || maxLength != null) {
                Row(Modifier.fillMaxWidth()) {
                    Text(error.orEmpty(), modifier = Modifier.weight(1f))
                    if (maxLength != null) Text("${value.length}/$maxLength")
                }
            }
        },
        shape = RoundedCornerShape(3.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Plaster,
            unfocusedContainerColor = Plaster,
            errorContainerColor = Plaster,
            focusedBorderColor = Ink,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedLabelColor = Ink,
            cursorColor = Ink
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** Red banner for a failed action, with the server's reason. */
@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(DangerSoft),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 6.dp, height = 44.dp).background(Danger))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Danger, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/** Green banner for a confirmation. */
@Composable
fun NoticeBanner(message: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(NoticeSoft), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 6.dp, height = 44.dp).background(Active))
        Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/** Shown in place of a screen that needs an account: explains why and offers to sign in. */
@Composable
fun SignInRequired(
    message: String,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Sign in to continue", style = MaterialTheme.typography.titleLarge)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        PrimaryButton("Log in", onSignIn)
        SecondaryButton("Create account", onSignUp)
    }
}

/** The dark navbar of the web app: an orange square and the product name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandBar(modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(14.dp).background(Flag))
                Text("Site Tracker", style = MaterialTheme.typography.titleLarge, color = Plaster)
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Plaster, actionIconContentColor = Plaster),
        modifier = modifier
    )
}
