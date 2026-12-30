package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal enum class DashboardActionStyle { Primary, Outline, Tonal }

private val DashboardCardShape = RoundedCornerShape(12.dp)

@Composable
internal fun DashboardCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    VendorCard(modifier, shape = DashboardCardShape, shadowElevation = 0.5.dp, content = content)
}

internal data class DashboardFigureNote(val text: String, val tone: VendorStatusTone = VendorStatusTone.Neutral)

@Composable
internal fun DashboardTodayFigures(
    sales: String,
    salesNote: DashboardFigureNote,
    orders: String,
    ordersNote: DashboardFigureNote?,
    returns: Int?,
    offers: Int?,
    loadingFollowUp: Boolean,
) {
    val followUpNote = when {
        (returns ?: 0) > 0 || (offers ?: 0) > 0 -> DashboardFigureNote(
            appText(Res.string.dashboard_today_follow_up), VendorStatusTone.Attention,
        )
        returns != null && offers != null -> null
        loadingFollowUp -> DashboardFigureNote(appText(Res.string.dashboard_today_loading))
        else -> DashboardFigureNote(appText(Res.string.dashboard_today_unavailable))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DashboardHeading(Res.string.dashboard_today_heading)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val salesLabel = appText(Res.string.dashboard_today_sales)
            val ordersLabel = appText(Res.string.nav_orders)
            val followUpLabel = appText(Res.string.dashboard_today_returns_offers)
            val followUp = "${returns ?: "—"} · ${offers ?: "—"}"
            if (maxWidth.value / LocalDensity.current.fontScale >= 300f) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashboardFigure(salesLabel, sales, salesNote, Modifier.weight(1f).fillMaxHeight())
                    DashboardFigure(ordersLabel, orders, ordersNote, Modifier.weight(1f).fillMaxHeight())
                    DashboardFigure(followUpLabel, followUp, followUpNote, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashboardFigure(salesLabel, sales, salesNote)
                    DashboardFigure(ordersLabel, orders, ordersNote)
                    DashboardFigure(followUpLabel, followUp, followUpNote)
                }
            }
        }
    }
}

@Composable
private fun DashboardFigure(label: String, value: String, note: DashboardFigureNote?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    DashboardCard(modifier) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (note != null) {
                val noteColor = when (note.tone) {
                    VendorStatusTone.Active -> colors.primary
                    VendorStatusTone.Attention -> colors.tertiary
                    else -> colors.onSurfaceVariant
                }
                Text(note.text, style = MaterialTheme.typography.bodySmall, color = noteColor)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardHeading(
    title: StringResource,
    count: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                appText(title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            if (count != null) {
                val colors = MaterialTheme.colorScheme
                Surface(shape = CircleShape, color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer) {
                    Text(
                        if (count == 1) appText(Res.string.dashboard_today_task_count_single)
                        else dashboardCount(Res.string.dashboard_today_task_count, count),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        action?.invoke()
    }
}

@Composable
internal fun dashboardCount(label: StringResource, count: Int): String =
    appText(label).replace("{count}", count.toString())

@Composable
internal fun DashboardTaskCard(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    action: String,
    onClick: () -> Unit,
    actionStyle: DashboardActionStyle,
) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (actionStyle) {
        DashboardActionStyle.Primary -> colors.primary to colors.onPrimary
        DashboardActionStyle.Outline -> colors.tertiaryContainer to colors.onTertiaryContainer
        DashboardActionStyle.Tonal -> colors.primaryContainer to colors.onPrimaryContainer
    }
    val outlined = actionStyle == DashboardActionStyle.Outline
    DashboardCard(Modifier.clip(DashboardCardShape).clickable(role = Role.Button, onClickLabel = action, onClick = onClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp)) {
            val stacked = maxWidth.value / LocalDensity.current.fontScale < 280f
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(34.dp), shape = CircleShape,
                    color = background, contentColor = foreground,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.padding(8.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (!detail.isNullOrBlank()) {
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (stacked) Text(action, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
                if (!stacked) {
                    Surface(
                        shape = CircleShape,
                        color = if (outlined) colors.surface else background,
                        contentColor = if (outlined) colors.onSurface else foreground,
                        border = if (outlined) BorderStroke(1.dp, colors.outlineVariant) else null,
                        modifier = Modifier.widthIn(max = 125.dp),
                    ) {
                        Text(
                            action, Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
