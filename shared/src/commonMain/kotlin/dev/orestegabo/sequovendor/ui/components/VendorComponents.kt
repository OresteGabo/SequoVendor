package dev.orestegabo.sequovendor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign

@Composable
internal fun VendorCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    shadowElevation: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isLight = colors.background.luminance() > 0.5f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, if (isLight) colors.outlineVariant else colors.outlineVariant.copy(alpha = 0.3f)),
        shadowElevation = if (isLight) shadowElevation else 0.dp,
        content = content,
    )
}

@Composable
internal fun VendorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Tab,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.primary else colors.surface
    val border = if (selected) Color.Transparent else colors.outlineVariant
    val decoration = Modifier.clip(CircleShape).background(background).border(1.dp, border, CircleShape)
    val interaction = Modifier.selectable(selected = selected, onClick = onClick, role = role)
    Box(
        modifier = modifier.widthIn(min = 48.dp, max = 260.dp)
            .heightIn(min = maxOf(48.dp, SequoDesign.ControlHeight))
            .then(if (compact) interaction.padding(vertical = 8.dp).then(decoration) else decoration.then(interaction))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onPrimary else if (compact) colors.onSurface else colors.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun VendorMark(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(42.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    VendorCard(modifier) {
        Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun KeyValueRow(label: String, value: String, spokenValue: String? = null) {
    val valueSemantics = if (spokenValue == null) Modifier else Modifier.clearAndSetSemantics {
        text = AnnotatedString(spokenValue)
    }
    val labelText: @Composable (Modifier) -> Unit = {
        Text(label, modifier = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val valueText: @Composable (Modifier, TextAlign) -> Unit = { modifier, alignment ->
        Text(value, modifier.then(valueSemantics), textAlign = alignment,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        if (useStackedVendorValues(maxWidth.value, LocalDensity.current.fontScale)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                labelText(Modifier)
                valueText(Modifier, TextAlign.Start)
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                labelText(Modifier.weight(1f))
                valueText(Modifier.weight(1f), TextAlign.End)
            }
        }
    }
}

internal fun useStackedVendorValues(widthDp: Float, fontScale: Float): Boolean =
    widthDp / fontScale < 340f

@Composable
internal fun VendorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Switch(checked, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {}, enabled = enabled)
    }
}

/** Reserve real space for the status; long references cannot squeeze it into a vertical strip. */
@Composable
internal fun VendorTitleStatusRow(title: String, status: String, tone: VendorStatusTone) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val titleHeading = Modifier.semantics { heading() }
        if (useStackedVendorValues(maxWidth.value, LocalDensity.current.fontScale)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, titleHeading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                VendorStatusBadge(status, tone)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top) {
                Text(title, modifier = Modifier.weight(1f).then(titleHeading), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                VendorStatusBadge(status, tone, Modifier.widthIn(max = 180.dp))
            }
        }
    }
}

internal enum class VendorStatusTone { Neutral, Active, Attention, Critical, InTransit, Complete, Cancelled, ReturnRequested }

internal fun MerchantSubOrderStatus.statusTone() = when (this) {
    MerchantSubOrderStatus.MERCHANT_PENDING -> VendorStatusTone.Attention
    MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING,
    MerchantSubOrderStatus.PACKED_READY -> VendorStatusTone.Active
    MerchantSubOrderStatus.HANDED_TO_COURIER -> VendorStatusTone.InTransit
    MerchantSubOrderStatus.REJECTED -> VendorStatusTone.Critical
    MerchantSubOrderStatus.CANCELLED -> VendorStatusTone.Cancelled
}

@Composable
internal fun VendorStatusBadge(
    label: String,
    tone: VendorStatusTone,
    modifier: Modifier = Modifier,
    showActiveDot: Boolean = false,
    showIcon: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() <= 0.5f
    val (container, text) = when (tone) {
        VendorStatusTone.Neutral -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        VendorStatusTone.Active -> colors.primaryContainer to colors.onPrimaryContainer
        VendorStatusTone.Attention -> if (dark) Color(0xFF3B2E15) to Color(0xFFFFD588) else Color(0xFFFDF3D7) to Color(0xFF9A6700)
        VendorStatusTone.Critical -> if (dark) Color(0xFF482526) to Color(0xFFFFB4AB) else Color(0xFFFCE8E6) to Color(0xFFC5221F)
        VendorStatusTone.InTransit -> if (dark) Color(0xFF193A2A) to Color(0xFFA8DFBA) else Color(0xFFE3F3E8) to Color(0xFF1E6B43)
        VendorStatusTone.Complete -> if (dark) Color(0xFF123A23) to Color(0xFFA1E4B0) else Color(0xFFE6F4EA) to Color(0xFF137333)
        VendorStatusTone.Cancelled -> if (dark) Color(0xFF303231) to Color(0xFFC9CDCA) else Color(0xFFEFEFEF) to Color(0xFF5F6368)
        VendorStatusTone.ReturnRequested -> if (dark) Color(0xFF452B1C) to Color(0xFFFFBB87) else Color(0xFFFCE8D8) to Color(0xFFB04A00)
    }
    val icon = when (tone) {
        VendorStatusTone.Neutral, VendorStatusTone.Active -> null
        VendorStatusTone.Attention -> Icons.Outlined.Schedule
        VendorStatusTone.Critical -> Icons.Outlined.ErrorOutline
        VendorStatusTone.InTransit -> Icons.Outlined.LocalShipping
        VendorStatusTone.Complete -> Icons.Outlined.Check
        VendorStatusTone.Cancelled -> Icons.Outlined.Close
        VendorStatusTone.ReturnRequested -> Icons.AutoMirrored.Outlined.Undo
    }
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = text) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showIcon && icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
            if (showActiveDot && tone == VendorStatusTone.Active) {
                Box(Modifier.size(6.dp).background(colors.primary, CircleShape))
            }
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun VendorNotice(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    attention: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (attention) colors.error else colors.primary
    val interaction = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Surface(
        modifier = Modifier.fillMaxWidth().then(interaction),
        shape = MaterialTheme.shapes.medium,
        color = if (attention) colors.errorContainer.copy(alpha = .37f) else colors.surfaceContainerLow,
        border = BorderStroke(1.dp, if (attention) color.copy(alpha = .35f) else colors.outlineVariant),
    ) {
        Row(
            Modifier.padding(11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = color)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
