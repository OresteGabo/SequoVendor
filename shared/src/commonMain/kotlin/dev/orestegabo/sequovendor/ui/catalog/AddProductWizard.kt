package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorFormButton
import dev.orestegabo.sequovendor.ui.components.VendorStepProgress
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

private val AddProductSteps = listOf(
    Res.string.catalog_add_basics_step,
    Res.string.catalog_add_pricing_step,
    Res.string.catalog_add_delivery_step,
)

@Composable
internal fun AddProductProgress(step: Int, modifier: Modifier = Modifier) {
    VendorStepProgress(
        labels = AddProductSteps.map { appText(it) },
        activeStep = step,
        modifier = modifier.padding(horizontal = SequoDesign.ScreenGutter / 2),
    )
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
        VendorFormButton(onPrimary, Modifier.fillMaxWidth(), enabled = primaryEnabled && !saving, primary = true) {
            if (saving) {
                CircularProgressIndicator(
                    Modifier.size(18.dp),
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                )
            }
            Text(
                appText(if (saving) Res.string.catalog_add_saving else label),
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
            )
            if (!saving) {
                Icon(
                    if (step < AddProductSteps.lastIndex) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (onBack == null) {
            VendorFormButton(onSaveDraft, Modifier.fillMaxWidth(), enabled = saveDraftEnabled && !saving) {
                Text(appText(Res.string.catalog_editor_save_draft), textAlign = TextAlign.Center)
            }
        } else {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                VendorFormButton(onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
                    Text(appText(Res.string.vendor_application_previous_step), modifier = Modifier.padding(start = 4.dp))
                }
                VendorFormButton(onSaveDraft, enabled = saveDraftEnabled && !saving) {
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
