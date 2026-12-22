package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_edit_basics_heading
import sequovendor.shared.generated.resources.catalog_edit_basics_tab
import sequovendor.shared.generated.resources.catalog_edit_photos_heading
import sequovendor.shared.generated.resources.catalog_edit_photos_tab
import sequovendor.shared.generated.resources.catalog_edit_pricing_heading
import sequovendor.shared.generated.resources.catalog_edit_pricing_tab
import sequovendor.shared.generated.resources.catalog_edit_stock_heading
import sequovendor.shared.generated.resources.catalog_edit_stock_tab

internal enum class CatalogEditorTab(val label: StringResource, val heading: StringResource) {
    Basics(Res.string.catalog_edit_basics_tab, Res.string.catalog_edit_basics_heading),
    Pricing(Res.string.catalog_edit_pricing_tab, Res.string.catalog_edit_pricing_heading),
    Photos(Res.string.catalog_edit_photos_tab, Res.string.catalog_edit_photos_heading),
    Stock(Res.string.catalog_edit_stock_tab, Res.string.catalog_edit_stock_heading),
}

@Composable
internal fun CatalogEditorTabBar(activeTab: CatalogEditorTab, onSelect: (CatalogEditorTab) -> Unit) {
    val reveal = remember { CatalogEditorTab.entries.associateWith { BringIntoViewRequester() } }
    LaunchedEffect(activeTab) {
        withFrameNanos { }
        reveal.getValue(activeTab).bringIntoView()
    }
    val colors = MaterialTheme.colorScheme
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (tab in CatalogEditorTab.entries) {
            val selected = tab == activeTab
            Surface(
                modifier = Modifier.widthIn(min = 48.dp, max = 192.dp).heightIn(min = 48.dp)
                    .bringIntoViewRequester(reveal.getValue(tab))
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(vertical = 7.dp),
                shape = CircleShape,
                color = if (selected) colors.primaryContainer else colors.surface,
                contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Text(
                    text = appText(tab.label),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    HorizontalDivider()
}

@Composable
internal fun CatalogEditorSection(content: @Composable () -> Unit) {
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}
