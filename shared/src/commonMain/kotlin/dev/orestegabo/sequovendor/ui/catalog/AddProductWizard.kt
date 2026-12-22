package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.feature.settings.appText
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

private val AddProductSteps = listOf(
    Res.string.catalog_add_basics_step,
    Res.string.catalog_add_pricing_step,
    Res.string.catalog_add_delivery_step,
)

@Composable
internal fun AddProductProgress(step: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val current = step.coerceIn(AddProductSteps.indices)
    val position = appText(Res.string.vendor_application_step_position)
        .replace("{current}", (current + 1).toString())
        .replace("{total}", AddProductSteps.size.toString())
    val currentLabel = appText(AddProductSteps[current])
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = "$position · $currentLabel"
            liveRegion = LiveRegionMode.Polite
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(position, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AddProductSteps.forEachIndexed { index, label ->
                val selected = index == current
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(5.dp)
                            .background(if (index <= current) colors.primary else colors.outlineVariant, CircleShape),
                    )
                    Text(
                        appText(label),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddProductActions(
    step: Int,
    onPrimary: () -> Unit,
    onSaveDraft: () -> Unit,
    onBack: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    saveDraftEnabled: Boolean = true,
    saving: Boolean = false,
    draftSaved: Boolean = false,
    primaryLabel: StringResource? = null,
    modifier: Modifier = Modifier,
) {
    val label = primaryLabel ?: when (step) {
        0 -> Res.string.catalog_add_continue_pricing
        1 -> Res.string.catalog_add_continue_delivery
        else -> Res.string.catalog_editor_save
    }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SequoActionButton(onPrimary, Modifier.fillMaxWidth(), enabled = primaryEnabled && !saving) {
            when {
                saving -> CircularProgressIndicator(
                    Modifier.size(18.dp),
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                )
                step >= AddProductSteps.lastIndex -> Icon(Icons.Outlined.CloudUpload, null, Modifier.size(18.dp))
            }
            Text(
                appText(if (saving) Res.string.catalog_add_saving else label),
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
            )
            if (!saving && step < AddProductSteps.lastIndex) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
            }
        }
        if (onBack == null) {
            SequoOutlineButton(onSaveDraft, Modifier.fillMaxWidth(), enabled = saveDraftEnabled && !saving) {
                Text(appText(Res.string.catalog_editor_save_draft), textAlign = TextAlign.Center)
            }
        } else {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onBack, Modifier.heightIn(min = SequoDesign.ControlHeight), enabled = !saving) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
                    Text(appText(Res.string.vendor_application_previous_step), modifier = Modifier.padding(start = 4.dp))
                }
                SequoOutlineButton(onSaveDraft, enabled = saveDraftEnabled && !saving) {
                    Text(appText(Res.string.catalog_editor_save_draft), textAlign = TextAlign.Center)
                }
            }
        }
        if (draftSaved && !saving) {
            val statusColor = MaterialTheme.colorScheme.primary
            Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = statusColor)
                Text(
                    appText(Res.string.catalog_editor_saved_local),
                    color = statusColor,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
