package dev.orestegabo.sequovendor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoPanel

@Composable
internal fun VendorCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SequoPanel(modifier = modifier, content = content)
}

@Composable
internal fun VendorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Tab,
    shape: Shape = SequoDesign.ControlShape,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.primary else colors.surface.copy(alpha = 0.78f)
    val border = if (selected) Color.Transparent else colors.outline
    Box(
        modifier = modifier
            .widthIn(min = 48.dp, max = 260.dp)
            .heightIn(min = maxOf(48.dp, SequoDesign.ControlHeight))
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .selectable(selected = selected, onClick = onClick, role = role)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onPrimary else colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun VendorMark(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(42.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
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

internal enum class VendorStatusTone { Neutral, Active, Attention, Critical }

internal fun MerchantSubOrderStatus.statusTone() = when (this) {
    MerchantSubOrderStatus.MERCHANT_PENDING -> VendorStatusTone.Attention
    MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING,
    MerchantSubOrderStatus.PACKED_READY, MerchantSubOrderStatus.HANDED_TO_COURIER -> VendorStatusTone.Active
    MerchantSubOrderStatus.REJECTED, MerchantSubOrderStatus.CANCELLED -> VendorStatusTone.Critical
}

@Composable
internal fun VendorStatusBadge(
    label: String,
    tone: VendorStatusTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (container, text) = when (tone) {
        VendorStatusTone.Neutral -> colors.surfaceContainerHigh to colors.onSurface
        VendorStatusTone.Active -> colors.primaryContainer to colors.onPrimaryContainer
        VendorStatusTone.Attention -> colors.tertiaryContainer to colors.onTertiaryContainer
        VendorStatusTone.Critical -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(modifier = modifier, shape = SequoDesign.ControlShape,
        color = container, contentColor = text) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(14.dp)) }
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
