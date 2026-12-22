package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.feature.auth.ShopLabel
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.VendorSession
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.support.SellerHelpPanel
import dev.orestegabo.sequovendor.ui.support.SellerSupportLink
import dev.orestegabo.sequovendor.ui.support.SellerSupportPage
import sequovendor.shared.generated.resources.*

@Composable
internal fun SettingsProfileDetails(
    session: VendorSession,
    shop: VendorShopMembership?,
    hasOtherShops: Boolean,
    switchEnabled: Boolean,
    onSwitchShop: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SettingsDetailPage(modifier) {
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    session.displayName.ifBlank { appText(Res.string.drawer_merchant) },
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                session.email?.takeIf(String::isNotBlank)?.let { email ->
                    Text(email, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (session.localMode) {
                    Text(appText(Res.string.account_demo), style = MaterialTheme.typography.bodyMedium)
                } else session.settingsAccountProvider()?.let { provider ->
                    HorizontalDivider()
                    KeyValueRow(appText(Res.string.account_provider), provider.settingsLabel())
                }
            }
        }
        if (shop != null || onSwitchShop != null) {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        appText(Res.string.workspace_current_shop),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    shop?.let { ShopLabel(it) }
                    onSwitchShop?.let { switch ->
                        SequoOutlineButton(onClick = switch, enabled = switchEnabled, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(if (hasOtherShops) Res.string.workspace_switch_shop else Res.string.auth_refresh_shop_access))
                        }
                        if (!switchEnabled) Text(appText(Res.string.workspace_switch_busy), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsStaffDetails(shop: VendorShopMembership, modifier: Modifier = Modifier) {
    SettingsDetailPage(modifier) {
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShopLabel(shop)
                HorizontalDivider()
                Text(
                    appText(Res.string.workspace_staff_access_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SellerSupportLink(SellerSupportPage.Contact)
            }
        }
    }
}

@Composable
internal fun SettingsHelpDetails(
    shopReference: String?,
    modifier: Modifier = Modifier,
    onOpenModeration: (() -> Unit)? = null,
) {
    SettingsDetailPage(modifier) {
        SellerHelpPanel(shopReference, onOpenModeration)
    }
}

@Composable
private fun SettingsDetailPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = SequoDesign.ScreenGutter, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        content = content,
    )
}
