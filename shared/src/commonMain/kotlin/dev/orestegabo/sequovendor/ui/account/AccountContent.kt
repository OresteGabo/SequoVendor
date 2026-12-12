package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.core.network.ApiHealthStatus
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import dev.orestegabo.sequovendor.core.store.editableStoreSettings
import dev.orestegabo.sequovendor.feature.auth.ShopLabel
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.AppThemePreference
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.model.VendorSession
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorToggleRow
import dev.orestegabo.sequovendor.ui.store.storeAvailabilityLabel
import dev.orestegabo.sequovendor.ui.support.SellerHelpPanel
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountContent(
    session: VendorSession,
    availability: StoreAvailabilityState,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit,
    apiHealthStatus: ApiHealthStatus?,
    onCheckApiHealth: () -> Unit,
    onAvailabilityChange: (Boolean) -> Unit,
    onStoreClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onOpenNegotiations: () -> Unit,
    onFinancialRecordsClick: () -> Unit,
    onLogout: () -> Unit,
    storeChangesEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    shop: VendorShopMembership? = null,
    hasOtherShops: Boolean = false,
    pushPermission: VendorPushPermission? = null,
    onSwitchShop: (() -> Unit)? = null,
    switchEnabled: Boolean = true,
    canViewFinance: Boolean = true,
) {
    LazyColumn(
        modifier.padding(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        item(key = "identity") {
            VendorCard {
                Column(
                    Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(appText(Res.string.account_profile), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
                            Text(session.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            session.email?.takeIf(String::isNotBlank)?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                if (session.localMode) appText(Res.string.account_demo)
                                else appText(Res.string.account_signed_in_with).replace("{provider}", session.authProvider.providerLabel()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(appText(Res.string.shell_sign_out))
                    }
                }
            }
        }

        if (shop != null || onSwitchShop != null) item {
            VendorCard {
                Column(
                    Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (shop != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(appText(Res.string.workspace_current_shop), Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.labelLarge)
                                ShopLabel(shop)
                            }
                        }
                    }
                    if (onSwitchShop != null) {
                        OutlinedButton(onClick = onSwitchShop, enabled = switchEnabled, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(if (hasOtherShops) Res.string.workspace_switch_shop else Res.string.auth_refresh_shop_access))
                        }
                        if (!switchEnabled) {
                            Text(appText(Res.string.workspace_switch_busy), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (shop?.isOwner == true) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(appText(Res.string.workspace_staff_access), style = MaterialTheme.typography.titleSmall)
                        Text(
                            appText(Res.string.workspace_staff_access_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(appText(Res.string.account_language), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VendorChip(appText(Res.string.language_fr), language == AppLanguage.French, { onLanguageChange(AppLanguage.French) }, role = Role.RadioButton)
                        VendorChip(appText(Res.string.language_en), language == AppLanguage.English, { onLanguageChange(AppLanguage.English) }, role = Role.RadioButton)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(appText(Res.string.account_theme), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VendorChip(appText(Res.string.drawer_theme_system), themePreference == AppThemePreference.System, { onThemePreferenceChange(AppThemePreference.System) }, role = Role.RadioButton)
                        VendorChip(appText(Res.string.drawer_theme_light), themePreference == AppThemePreference.Light, { onThemePreferenceChange(AppThemePreference.Light) }, role = Role.RadioButton)
                        VendorChip(appText(Res.string.drawer_theme_dark), themePreference == AppThemePreference.Dark, { onThemePreferenceChange(AppThemePreference.Dark) }, role = Role.RadioButton)
                    }
                }
            }
        }

        item {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(appText(Res.string.account_notifications_entry), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (pushPermission == VendorPushPermission.DENIED) {
                        Text(appText(Res.string.notifications_push_denied), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onNotificationsClick, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.account_open_notifications))
                    }
                }
            }
        }

        item(key = "seller-help") {
            SellerHelpPanel(shopReference = shop?.merchantId?.takeUnless { session.localMode })
        }

        if (canViewFinance) item {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(appText(Res.string.account_sales_payments), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onFinancialRecordsClick) {
                        Text(appText(Res.string.finance_open_dashboard))
                    }
                }
            }
        }

        item(key = "negotiations") {
            VendorCard {
                OutlinedButton(
                    onClick = onOpenNegotiations,
                    modifier = Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                ) {
                    Text(appText(Res.string.account_negotiations))
                }
            }
        }

        item {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(appText(Res.string.account_availability), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(storeAvailabilityLabel(availability), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    VendorToggleRow(
                        appText(Res.string.store_open_control),
                        availability.editableStoreSettings().open,
                        onAvailabilityChange,
                        enabled = storeChangesEnabled,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    KeyValueRow(appText(Res.string.store_weekday), availability.weekdayHours)
                    KeyValueRow(appText(Res.string.store_weekend), availability.weekendHours)
                    availability.temporaryClosure?.reason?.takeIf { availability.openStatus == "TEMPORARILY_CLOSED" && it.isNotBlank() }?.let {
                        KeyValueRow(appText(Res.string.account_exceptional_closure), it)
                    }
                    OutlinedButton(onClick = onStoreClick, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.account_manage_store))
                    }
                }
            }
        }

        if (NetworkConfig.Environment == "LOCAL_FIXTURE" && !session.localMode) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(appText(Res.string.account_build) + " · " + NetworkConfig.Environment,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(NetworkConfig.ReleaseId, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(NetworkConfig.BaseUrl, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(appText(Res.string.account_merchant_id) + ": " + session.merchantId,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(appText(Res.string.account_api_health) + ": " + apiHealthStatus.healthLabel(),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = onCheckApiHealth) { Text(appText(Res.string.account_api_check)) }
                }
            }
        }

    }
}

private fun String?.providerLabel(): String =
    when (this?.uppercase()) {
        "GOOGLE" -> "Google"
        "APPLE" -> "Apple"
        "FACEBOOK" -> "Facebook"
        "EMAIL" -> "Email"
        "PASSKEY" -> "Passkey"
        else -> "Sequo"
    }

@Composable
private fun ApiHealthStatus?.healthLabel(): String =
    when {
        this == null -> appText(Res.string.account_api_not_checked)
        healthy -> "${appText(Res.string.account_api_healthy)} (${actuatorStatus?.takeIf(String::isNotBlank) ?: "UP"})"
        else -> appText(Res.string.account_api_unreachable)
    }
