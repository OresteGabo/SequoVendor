package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.AppThemePreference
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.model.VendorSession
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.store.storeAvailabilityLabel
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun AccountContent(
    session: VendorSession,
    availability: StoreAvailabilityState,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit,
    onStoreClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onOpenNegotiations: () -> Unit,
    onFinancialRecordsClick: () -> Unit,
    onLogout: () -> Unit,
    onProfileClick: () -> Unit,
    onPublicProfileClick: (() -> Unit)?,
    onStaffClick: (() -> Unit)?,
    onHelpClick: () -> Unit,
    onModerationClick: (() -> Unit)? = null,
    isStoreStatusCurrent: Boolean,
    modifier: Modifier = Modifier,
    shop: VendorShopMembership? = null,
    approvedShop: Boolean = false,
    pushPermission: VendorPushPermission? = null,
    canViewFinance: Boolean = true,
    onRequestAccountDeletion: (() -> Unit)? = null,
) {
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = SequoDesign.ScreenGutter, end = SequoDesign.ScreenGutter, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        item(key = "identity") {
            SettingsProfileCard(session, shop, approvedShop = approvedShop, onOpenProfile = onProfileClick)
        }
        item(key = "shop") {
            SettingsGroup(Res.string.vendor_settings_shop) {
                val storeStatus = if (isStoreStatusCurrent) storeAvailabilityLabel(availability)
                    else appText(Res.string.store_status_unavailable)
                SettingsRow(
                    icon = Icons.Filled.Storefront,
                    title = Res.string.vendor_settings_store_hours,
                    subtitle = "$storeStatus · ${appText(Res.string.vendor_settings_schedule)}",
                    onClick = onStoreClick,
                )
                onPublicProfileClick?.let { open ->
                    SettingsDivider()
                    SettingsRow(
                        Icons.Filled.Badge,
                        Res.string.storefront_title,
                        subtitle = appText(Res.string.vendor_settings_shop_profile_detail),
                        onClick = open,
                    )
                }
                onStaffClick?.let { open ->
                    SettingsDivider()
                    SettingsRow(
                        Icons.Filled.Groups,
                        Res.string.vendor_settings_staff_roles,
                        subtitle = appText(Res.string.vendor_settings_staff_detail),
                        onClick = open,
                    )
                }
            }
        }
        item(key = "preferences") {
            SettingsGroup(Res.string.vendor_settings_preferences) {
                SettingsChoiceRow(Icons.Filled.Translate, Res.string.account_language, language, languageChoices, onLanguageChange)
                SettingsDivider()
                SettingsChoiceRow(Icons.Filled.DarkMode, Res.string.account_theme, themePreference, themeChoices, onThemePreferenceChange)
                SettingsDivider()
                SettingsRow(
                    Icons.Filled.NotificationsNone,
                    Res.string.vendor_settings_notifications,
                    subtitle = appText(if (pushPermission == VendorPushPermission.DENIED) Res.string.notifications_push_denied
                        else Res.string.vendor_settings_notifications_detail),
                    onClick = onNotificationsClick,
                )
            }
        }
        item(key = "support") {
            SettingsGroup(Res.string.vendor_settings_support_account) {
                onModerationClick?.let { open ->
                    SettingsRow(Icons.Filled.Shield, Res.string.vendor_moderation_title, onClick = open)
                    SettingsDivider()
                }
                SettingsRow(
                    Icons.AutoMirrored.Outlined.HelpOutline,
                    Res.string.vendor_settings_help,
                    subtitle = appText(Res.string.vendor_settings_help_detail),
                    onClick = onHelpClick,
                )
                SettingsDivider()
                SettingsRow(Icons.AutoMirrored.Filled.Logout, Res.string.shell_sign_out, signOut = true, onClick = onLogout)
                onRequestAccountDeletion?.let { request ->
                    SettingsDivider()
                    SettingsRow(Icons.Outlined.DeleteOutline, Res.string.vendor_account_deletion_action, onClick = request)
                }
            }
        }
        item(key = "seller-tools") {
            SettingsGroup(Res.string.vendor_settings_seller_tools) {
                SettingsRow(Icons.Filled.Handshake, Res.string.account_negotiations, onClick = onOpenNegotiations)
                if (canViewFinance) {
                    SettingsDivider()
                    SettingsRow(Icons.Filled.Payments, Res.string.account_sales_payments, onClick = onFinancialRecordsClick)
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: StringResource, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            appText(title),
            Modifier.padding(start = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(start = 62.dp, end = SequoDesign.CardPadding),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: StringResource,
    subtitle: String? = null,
    signOut: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = SequoDesign.CardPadding, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(icon, muted = signOut)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(appText(title), style = MaterialTheme.typography.bodyLarge,
                color = if (signOut) colors.onSurfaceVariant else colors.onSurface)
            subtitle?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        if (!signOut) Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            null,
            Modifier.size(18.dp),
            tint = colors.onSurfaceVariant.copy(alpha = .65f),
        )
    }
}

@Composable
private fun SettingsIcon(icon: ImageVector, muted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(34.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (muted) colors.surfaceContainerLow else colors.primaryContainer.copy(alpha = .4f),
        contentColor = if (muted) colors.onSurfaceVariant else colors.primary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp))
        }
    }
}

private data class SettingsChoice<T>(val value: T, val label: StringResource, val spokenLabel: StringResource = label)

private val languageChoices = listOf(
    SettingsChoice(AppLanguage.French, Res.string.language_fr, Res.string.vendor_settings_french),
    SettingsChoice(AppLanguage.English, Res.string.language_en, Res.string.vendor_settings_english),
)
private val themeChoices = listOf(
    SettingsChoice(AppThemePreference.System, Res.string.drawer_theme_system),
    SettingsChoice(AppThemePreference.Light, Res.string.drawer_theme_light),
    SettingsChoice(AppThemePreference.Dark, Res.string.drawer_theme_dark),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SettingsChoiceRow(
    icon: ImageVector,
    title: StringResource,
    selected: T,
    choices: List<SettingsChoice<T>>,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = SequoDesign.CardPadding, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIcon(icon)
            Text(appText(title), style = MaterialTheme.typography.bodyLarge)
        }
        if (LocalDensity.current.fontScale < 1.5f) {
            SettingsSegments(selected, choices, onSelect)
        } else {
            FlowRow(Modifier.selectableGroup().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (choice in choices) {
                    val label = appText(choice.spokenLabel)
                    VendorChip(appText(choice.label), selected == choice.value, { onSelect(choice.value) },
                        modifier = Modifier.semantics { contentDescription = label }, role = Role.RadioButton)
                }
            }
        }
    }
}

@Composable
private fun <T> SettingsSegments(selected: T, choices: List<SettingsChoice<T>>, onSelect: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val curve = 20.dp
    Box {
        Box(Modifier.matchParentSize().padding(vertical = 10.dp).border(1.dp, colors.outlineVariant, CircleShape))
        Row(Modifier.selectableGroup()) {
            choices.forEachIndexed { index, choice ->
                val isSelected = selected == choice.value
                val label = appText(choice.spokenLabel)
                val start = if (index == 0) curve else 0.dp
                val end = if (index == choices.lastIndex) curve else 0.dp
                Box(
                    Modifier.widthIn(min = 48.dp).heightIn(min = SequoDesign.ControlHeight)
                        .selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(choice.value) })
                        .semantics { contentDescription = label }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Box(Modifier.matchParentSize().background(colors.primary,
                            RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)))
                    }
                    Text(
                        appText(choice.label),
                        Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
