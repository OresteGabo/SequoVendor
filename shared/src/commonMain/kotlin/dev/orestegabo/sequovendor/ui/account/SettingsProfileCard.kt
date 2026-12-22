package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.feature.auth.AppleIcon
import dev.orestegabo.sequovendor.feature.auth.GoogleIcon
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.AuthProvider
import dev.orestegabo.sequovendor.model.VendorSession
import sequovendor.shared.generated.resources.*

private val NameWhitespace = Regex("""\s+""")

internal fun VendorSession.settingsAccountProvider(): AuthProvider? =
    AuthProvider.entries.firstOrNull { !localMode && it.name.equals(authProvider?.trim(), ignoreCase = true) }

internal fun AuthProvider.settingsLabel(): String = when (this) {
    AuthProvider.GOOGLE -> "Google"
    AuthProvider.APPLE -> "Apple"
    AuthProvider.FACEBOOK -> "Facebook"
    AuthProvider.PASSKEY -> "Passkey"
    AuthProvider.EMAIL -> "Sequo"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsProfileCard(
    session: VendorSession,
    shop: VendorShopMembership?,
    approvedShop: Boolean,
    onOpenProfile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val displayName = session.displayName.ifBlank { appText(Res.string.drawer_merchant) }
    val role = when {
        shop?.isOwner == true -> appText(Res.string.workspace_role_owner)
        shop?.roles?.contains("MERCHANT_STAFF") == true -> appText(Res.string.workspace_role_staff)
        else -> null
    }
    val shopName = shop?.name?.takeIf(String::isNotBlank)
    val showApproved = approvedShop && !session.localMode && shop?.merchantId == session.merchantId
    val provider = session.settingsAccountProvider()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .65f)),
    ) {
        Column {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clickable(onClickLabel = appText(Res.string.vendor_settings_profile), role = Role.Button, onClick = onOpenProfile)
                    .padding(horizontal = SequoDesign.CardPadding, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsProfileAvatar(displayName)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        session.email?.takeIf(String::isNotBlank)?.let { email ->
                            Text(
                                email,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.size(28.dp).background(colors.surfaceContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (session.localMode) {
                    Text(
                        appText(Res.string.account_demo),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else if (shopName != null || role != null || showApproved) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shopName?.let { name ->
                            Text(
                                appText(Res.string.workspace_current_shop),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                name,
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (role != null || showApproved) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                role?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                                if (showApproved) ApprovedShopPill()
                            }
                        }
                    }
                }
            }
            if (provider != null) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SequoDesign.CardPadding, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        appText(Res.string.account_provider),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    SettingsProviderPill(provider)
                }
            }
        }
    }
}

@Composable
private fun SettingsProfileAvatar(name: String) {
    val colors = MaterialTheme.colorScheme
    val letters = name.split(NameWhitespace).mapNotNull { it.firstOrNull(Char::isLetter) }
    val initials = buildString {
        letters.firstOrNull()?.let { append(it.uppercase()) }
        if (letters.size > 1) append(letters.last().uppercase())
    }
    Box(
        modifier = Modifier.size(44.dp).background(colors.primaryContainer, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (initials.isEmpty()) {
            Icon(Icons.Filled.PersonOutline, null, Modifier.size(22.dp), tint = colors.onPrimaryContainer)
        } else {
            Text(
                initials,
                color = colors.onPrimaryContainer,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun SettingsProviderPill(provider: AuthProvider) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val mark = Modifier.size(14.dp)
            when (provider) {
                AuthProvider.GOOGLE -> Icon(GoogleIcon, null, mark, tint = Color.Unspecified)
                AuthProvider.APPLE -> Icon(AppleIcon, null, mark)
                AuthProvider.PASSKEY -> Icon(Icons.Filled.Key, null, mark)
                AuthProvider.EMAIL, AuthProvider.FACEBOOK -> Unit
            }
            Text(
                provider.settingsLabel(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ApprovedShopPill() {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Verified, null, Modifier.size(13.dp))
            Text(appText(Res.string.first_shop_approved), style = MaterialTheme.typography.labelMedium)
        }
    }
}
