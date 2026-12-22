package dev.orestegabo.sequovendor.ui.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.model.VendorSection

private val VendorPrimaryDestinations = mapOf(
    VendorSection.Dashboard to Icons.Filled.Home,
    VendorSection.Orders to Icons.AutoMirrored.Filled.ReceiptLong,
    VendorSection.Catalog to Icons.Filled.Inventory2,
    VendorSection.Account to Icons.Filled.Settings,
)

internal val VendorPrimarySections: Set<VendorSection> = VendorPrimaryDestinations.keys

@Composable
internal fun VendorBottomBar(
    selectedSection: VendorSection,
    onSectionSelected: (VendorSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) return

    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = colors.surface) {
        Column {
            HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.Top,
            ) {
                VendorPrimaryDestinations.forEach { (section, icon) ->
                    val selected = section == selectedSection
                    Column(
                        Modifier.weight(1f).heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .selectable(selected, role = Role.Tab, onClick = { onSectionSelected(section) })
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp, 28.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) colors.primary else Color.Transparent,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(21.dp),
                                    tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            section.title(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
