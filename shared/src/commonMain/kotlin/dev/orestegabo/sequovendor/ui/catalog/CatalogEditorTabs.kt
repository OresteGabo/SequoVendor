package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorFormButton
import dev.orestegabo.sequovendor.ui.components.VendorStepProgress
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_add_saving
import sequovendor.shared.generated.resources.catalog_edit_basics_description
import sequovendor.shared.generated.resources.catalog_edit_basics_heading
import sequovendor.shared.generated.resources.catalog_edit_basics_tab
import sequovendor.shared.generated.resources.catalog_edit_continue
import sequovendor.shared.generated.resources.catalog_edit_photos_description
import sequovendor.shared.generated.resources.catalog_edit_photos_heading
import sequovendor.shared.generated.resources.catalog_edit_photos_tab
import sequovendor.shared.generated.resources.catalog_edit_previous
import sequovendor.shared.generated.resources.catalog_edit_pricing_heading
import sequovendor.shared.generated.resources.catalog_edit_pricing_tab
import sequovendor.shared.generated.resources.catalog_edit_save_as_draft
import sequovendor.shared.generated.resources.catalog_edit_save_changes
import sequovendor.shared.generated.resources.catalog_edit_stock_description
import sequovendor.shared.generated.resources.catalog_edit_stock_heading
import sequovendor.shared.generated.resources.catalog_edit_stock_tab
import sequovendor.shared.generated.resources.catalog_editor_discard_draft
import sequovendor.shared.generated.resources.catalog_remove_offer

internal enum class CatalogEditorTab(
    val label: StringResource,
    val heading: StringResource,
    val description: StringResource?,
) {
    Basics(Res.string.catalog_edit_basics_tab, Res.string.catalog_edit_basics_heading, Res.string.catalog_edit_basics_description),
    Pricing(Res.string.catalog_edit_pricing_tab, Res.string.catalog_edit_pricing_heading, null),
    Photos(Res.string.catalog_edit_photos_tab, Res.string.catalog_edit_photos_heading, Res.string.catalog_edit_photos_description),
    Stock(Res.string.catalog_edit_stock_tab, Res.string.catalog_edit_stock_heading, Res.string.catalog_edit_stock_description),
}

@Composable
internal fun CatalogEditorTabBar(activeTab: CatalogEditorTab, onSelect: (CatalogEditorTab) -> Unit) {
    val steps = CatalogEditorTab.entries
    HorizontalDivider()
    VendorStepProgress(
        labels = steps.map { appText(it.label) },
        activeStep = activeTab.ordinal,
        modifier = Modifier.padding(
            start = SequoDesign.ScreenGutter / 2,
            end = SequoDesign.ScreenGutter / 2,
            top = 10.dp,
            bottom = 5.dp,
        ),
        onStepSelected = { onSelect(steps[it]) },
    )
}

@Composable
internal fun CatalogEditorStepHeading(tab: CatalogEditorTab) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            appText(tab.heading),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        tab.description?.let {
            Text(appText(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogEditorStepActions(
    activeTab: CatalogEditorTab,
    onSelectStep: (CatalogEditorTab) -> Unit,
    onSaveOffer: () -> Unit,
    onSaveDraft: () -> Unit,
    onDiscardDraft: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    canSaveOffer: Boolean,
    saving: Boolean,
) {
    val previousStep = CatalogEditorTab.entries.getOrNull(activeTab.ordinal - 1)
    val nextStep = CatalogEditorTab.entries.getOrNull(activeTab.ordinal + 1)
    val colors = MaterialTheme.colorScheme
    val leading: @Composable (Modifier) -> Unit = { modifier ->
        VendorFormButton(
            onClick = { if (previousStep == null) onSaveDraft() else onSelectStep(previousStep) },
            modifier = modifier,
            enabled = !saving,
        ) {
            if (previousStep != null) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(
                appText(if (previousStep == null) Res.string.catalog_edit_save_as_draft else Res.string.catalog_edit_previous),
                modifier = Modifier.padding(start = if (previousStep == null) 0.dp else 6.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
    val primary: @Composable (Modifier) -> Unit = { modifier ->
        VendorFormButton(
            onClick = { if (nextStep == null) onSaveOffer() else onSelectStep(nextStep) },
            modifier = modifier,
            enabled = !saving && (nextStep != null || canSaveOffer),
            primary = true,
        ) {
            Text(
                appText(
                    when {
                        nextStep != null -> Res.string.catalog_edit_continue
                        saving -> Res.string.catalog_add_saving
                        else -> Res.string.catalog_edit_save_changes
                    },
                ),
                textAlign = TextAlign.Center,
            )
            if (!saving) {
                Icon(
                    if (nextStep != null) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 6.dp).size(16.dp),
                )
            }
        }
    }

    Surface(Modifier.fillMaxWidth(), color = colors.surface) {
        Column {
            HorizontalDivider()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth.value / LocalDensity.current.fontScale >= 225f) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            leading(Modifier.weight(1f))
                            primary(Modifier.weight(1f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            leading(Modifier.fillMaxWidth())
                            primary(Modifier.fillMaxWidth())
                        }
                    }
                }
                if (previousStep != null || onDiscardDraft != null || onRemove != null) {
                    val destructiveColors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                    val showSeparator = previousStep != null && onRemove != null && onDiscardDraft == null
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        maxItemsInEachRow = if (showSeparator) 3 else 2,
                    ) {
                        if (previousStep != null) {
                            TextButton(onClick = onSaveDraft, enabled = !saving, modifier = Modifier.weight(1f, fill = false)) {
                                Text(appText(Res.string.catalog_edit_save_as_draft), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (showSeparator) {
                            Text("·", Modifier.clearAndSetSemantics {}, color = colors.onSurfaceVariant)
                        }
                        if (onDiscardDraft != null) {
                            TextButton(onClick = onDiscardDraft, enabled = !saving, colors = destructiveColors, modifier = Modifier.weight(1f, fill = false)) {
                                Text(appText(Res.string.catalog_editor_discard_draft), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (onRemove != null) {
                            TextButton(onClick = onRemove, enabled = !saving, colors = destructiveColors, modifier = Modifier.weight(1f, fill = false)) {
                                Text(appText(Res.string.catalog_remove_offer), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogEditorSection(contentSpacing: Dp = 8.dp, content: @Composable () -> Unit) {
    VendorCard(shadowElevation = 1.dp) {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
        ) { content() }
    }
}
