package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionAction
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorAccessContent(
    user: CurrentUser?,
    isChecking: Boolean,
    failure: String?,
    onRefresh: () -> Unit,
    onShopSelected: (String) -> Unit,
    onAccountChange: () -> Unit,
    shops: List<VendorShopMembership> = emptyList(),
    currentShopId: String? = null,
    onDismiss: (() -> Unit)? = null,
    onRequestAccountDeletion: (() -> Unit)? = null,
) {
    val title = appText(when {
        user == null -> Res.string.auth_workspaces_unavailable
        shops.isEmpty() -> Res.string.auth_no_shop_title
        else -> Res.string.auth_choose_merchant
    })
    val pane = if (onDismiss != null) Modifier.semantics { paneTitle = title } else Modifier
    val statusAnnouncement = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Box(
        Modifier.fillMaxSize().safeContentPadding().verticalScroll(rememberScrollState())
            .padding(SequoDesign.ScreenGutter),
        contentAlignment = Alignment.Center,
    ) {
        VendorCard(pane.widthIn(max = 520.dp).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
                if (isChecking && user == null && failure == null) {
                    VendorLoadingIndicator(appText(Res.string.auth_workspaces_checking), statusAnnouncement)
                } else {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    if (user != null && shops.isEmpty()) {
                        Text(appText(Res.string.auth_no_shop_detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    failure?.let { VendorInlineError(it, statusAnnouncement) }
                    shops.sortedWith(compareBy({ it.name.ifBlank { it.merchantId }.lowercase() }, { it.merchantId })).forEach { shop ->
                        key(shop.merchantId) {
                            if (shop.merchantId == currentShopId) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(appText(Res.string.workspace_current_shop), style = MaterialTheme.typography.labelLarge)
                                    ShopLabel(shop)
                                }
                            } else {
                                SequoOutlineButton(
                                    onClick = { onShopSelected(shop.merchantId) },
                                    enabled = !isChecking,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { ShopLabel(shop) }
                            }
                        }
                    }
                    if (isChecking) VendorLoadingIndicator(appText(Res.string.auth_workspaces_checking), statusAnnouncement)
                    SequoOutlineButton(onClick = onRefresh, enabled = !isChecking, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.auth_refresh_shop_access))
                    }
                    if (onDismiss != null) {
                        SequoOutlineButton(onClick = onDismiss, enabled = !isChecking, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.cd_back))
                        }
                    } else {
                        SequoOutlineButton(onClick = onAccountChange, enabled = !isChecking, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.auth_use_another_account))
                        }
                    }
                    if (user != null) {
                        VendorAccountDeletionAction(onRequestAccountDeletion, Modifier.fillMaxWidth(), enabled = !isChecking)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShopLabel(shop: VendorShopMembership, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(shop.name.ifBlank { shop.merchantId }, style = MaterialTheme.typography.titleMedium)
        val owner = if ("MERCHANT_OWNER" in shop.roles) appText(Res.string.workspace_role_owner) else null
        val staff = if ("MERCHANT_STAFF" in shop.roles) appText(Res.string.workspace_role_staff) else null
        val roles = listOfNotNull(owner, staff)
        if (roles.isNotEmpty()) {
            Text(roles.joinToString(", "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
