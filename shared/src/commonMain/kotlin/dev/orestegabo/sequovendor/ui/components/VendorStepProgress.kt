package dev.orestegabo.sequovendor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.vendor_application_step_position

@Composable
internal fun VendorStepProgress(
    labels: List<String>,
    activeStep: Int,
    modifier: Modifier = Modifier,
    onStepSelected: ((Int) -> Unit)? = null,
) {
    if (labels.isEmpty()) return
    val current = activeStep.coerceIn(labels.indices)
    val colors = MaterialTheme.colorScheme
    val markerSize = 22.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val positionLabel = appText(Res.string.vendor_application_step_position)
    fun stepDescription(index: Int): String {
        val position = positionLabel.replace("{current}", (index + 1).toString())
            .replace("{total}", labels.size.toString())
        return "$position · ${labels[index]}"
    }

    val description = if (onStepSelected == null) Modifier.clearAndSetSemantics {
        contentDescription = stepDescription(current)
        liveRegion = LiveRegionMode.Polite
    } else Modifier
    Box(modifier.fillMaxWidth().then(description)) {
        Canvas(Modifier.fillMaxWidth().height(markerSize)) {
            val stepSpacing = size.width / labels.size
            val halfLaneWidth = stepSpacing / 2f - markerSize.toPx() / 2f - 7.dp.toPx()
            if (halfLaneWidth <= 0f) return@Canvas
            val laneHeight = 3.dp.toPx()
            val laneSize = Size(2f * halfLaneWidth, laneHeight)
            val cornerRadius = CornerRadius(laneHeight / 2f)
            val isLtr = layoutDirection == LayoutDirection.Ltr
            for (index in 0 until labels.lastIndex) {
                val slotBoundary = stepSpacing * (index + 1)
                val laneCenter = if (isLtr) slotBoundary else size.width - slotBoundary
                val laneStart = Offset(laneCenter - halfLaneWidth, center.y - laneHeight / 2f)
                drawRoundRect(
                    color = if (index < current) colors.primary else colors.outlineVariant,
                    topLeft = laneStart,
                    size = laneSize,
                    cornerRadius = cornerRadius,
                )
                if (current == 0 && index == 0) {
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(if (isLtr) laneStart.x else laneCenter, laneStart.y),
                        size = Size(halfLaneWidth, laneHeight),
                        cornerRadius = cornerRadius,
                    )
                }
            }
        }
        val stepGroup = if (onStepSelected == null) Modifier else Modifier.selectableGroup()
        Row(Modifier.fillMaxWidth().then(stepGroup)) {
            labels.forEachIndexed { index, label ->
                val selected = index == current
                val complete = index < current
                val selection = if (onStepSelected == null) Modifier else Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .selectable(selected = selected, role = Role.Tab, onClick = { onStepSelected(index) })
                    .semantics { contentDescription = stepDescription(index) }
                    .heightIn(min = SequoDesign.ControlHeight)
                Column(
                    Modifier.weight(1f).then(selection).padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(markerSize),
                        shape = CircleShape,
                        color = if (selected || complete) colors.primary else colors.surfaceContainerHigh,
                        contentColor = if (selected || complete) colors.onPrimary else colors.onSurfaceVariant,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (complete) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                            } else {
                                Text(
                                    (index + 1).toString(),
                                    modifier = Modifier.clearAndSetSemantics {},
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Text(
                        label,
                        modifier = Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            selected -> colors.primary
                            complete -> colors.onSurface
                            else -> colors.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
