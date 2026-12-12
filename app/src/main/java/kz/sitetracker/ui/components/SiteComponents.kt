package kz.sitetracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.sitetracker.data.DashboardStats
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueStatus
import kz.sitetracker.data.PendingIssue
import kz.sitetracker.data.Severity
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.ui.formatDate
import kz.sitetracker.ui.theme.Active
import kz.sitetracker.ui.theme.Completed
import kz.sitetracker.ui.theme.High
import kz.sitetracker.ui.theme.Ink
import kz.sitetracker.ui.theme.Line
import kz.sitetracker.ui.theme.Low
import kz.sitetracker.ui.theme.Paused

fun siteStatusColor(status: SiteStatus): Color = when (status) {
    SiteStatus.ACTIVE -> Active
    SiteStatus.PAUSED -> Paused
    SiteStatus.COMPLETED -> Completed
}

fun severityColor(severity: Severity): Color = when (severity) {
    Severity.LOW -> Low
    Severity.MEDIUM -> Paused
    Severity.HIGH -> High
}

fun issueStatusColor(status: IssueStatus): Color = when (status) {
    IssueStatus.OPEN -> Ink
    IssueStatus.IN_PROGRESS -> Paused
    IssueStatus.RESOLVED -> Active
}

fun Site.locationText(): String = place.ifEmpty { "No address" }

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.15f), modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/** A small coloured square with a label: the web app's status "mark". */
@Composable
fun StatusMark(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(1.dp)))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The register-row look from the web: plaster card, hairline border and a thick stripe in the status colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StripeCard(
    stripe: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, Line)
    val shape = RoundedCornerShape(2.dp)
    val inner: @Composable () -> Unit = {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(8.dp).fillMaxHeight().background(stripe))
            Box(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp)) { content() }
        }
    }
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border) { inner() }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border) { inner() }
    }
}

@Composable
fun SiteCard(site: Site, onClick: () -> Unit, modifier: Modifier = Modifier) {
    StripeCard(stripe = siteStatusColor(site.status), onClick = onClick, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    site.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    site.locationText(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                StatusMark(site.status.title, siteStatusColor(site.status))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(site.issueCount.toString(), style = MaterialTheme.typography.headlineMedium)
                Text("issues", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun IssueCard(
    issue: Issue,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    StripeCard(stripe = severityColor(issue.severity), modifier = modifier, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(issue.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusMark(issue.severity.title, severityColor(issue.severity))
            }
            if (!issue.description.isNullOrBlank()) {
                Text(issue.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusMark(issue.status.title, issueStatusColor(issue.status))
                Text(
                    "${issue.authorName.ifEmpty { "Unknown" }} · ${formatDate(issue.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            actions()
        }
    }
}

/** An issue written offline that has not reached the server yet; dashed look would be hard to read, so it is labelled. */
@Composable
fun PendingIssueCard(
    pending: PendingIssue,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    StripeCard(stripe = severityColor(pending.severity), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pending.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Pill(
                    if (pending.error == null) "Waiting to send" else "Not sent",
                    if (pending.error == null) Paused else MaterialTheme.colorScheme.error
                )
            }
            if (!pending.description.isNullOrBlank()) {
                Text(pending.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text(
                pending.error ?: "Saved on this device. It will be sent automatically when you are online.",
                style = MaterialTheme.typography.bodySmall,
                color = if (pending.error == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
            )
            actions()
        }
    }
}

/** Sites by status as a segmented bar plus a legend, like the web dashboard. */
@Composable
fun StatusBar(stats: DashboardStats, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (stats.totalSites > 0) {
            Row(Modifier.fillMaxWidth().height(24.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                SiteStatus.entries.forEach { status ->
                    val count = stats.sitesByStatus[status] ?: 0
                    if (count > 0) Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(siteStatusColor(status)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            SiteStatus.entries.forEach { status ->
                Column {
                    Text((stats.sitesByStatus[status] ?: 0).toString(), style = MaterialTheme.typography.headlineSmall)
                    StatusMark(status.title, siteStatusColor(status))
                }
            }
        }
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(2.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.displaySmall, color = color)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
        }
    }
}
