package dev.orestegabo.sequovendor.ui.chrome

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import dev.orestegabo.sequo.design.SequoNavDestination
import dev.orestegabo.sequo.design.SequoNavigationBar
import dev.orestegabo.sequovendor.model.VendorSection

private val VendorPrimaryDestinations = mapOf(
    VendorSection.Dashboard to Icons.Outlined.Home,
    VendorSection.Orders to Icons.AutoMirrored.Outlined.ReceiptLong,
    VendorSection.Catalog to Icons.Outlined.Inventory2,
    VendorSection.Account to Icons.Outlined.Person,
)

internal val VendorPrimarySections: Set<VendorSection> = VendorPrimaryDestinations.keys

@Composable
internal fun VendorBottomBar(
    selectedSection: VendorSection,
    onSectionSelected: (VendorSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) return

    SequoNavigationBar(
        destinations = VendorPrimaryDestinations.map { (section, icon) -> SequoNavDestination(section.name, section.title(), icon) },
        selectedKey = selectedSection.name,
        onSelect = { key -> VendorPrimarySections.firstOrNull { it.name == key }?.let(onSectionSelected) },
        modifier = modifier,
    )
}
