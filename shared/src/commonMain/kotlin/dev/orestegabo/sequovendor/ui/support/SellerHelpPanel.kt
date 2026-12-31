package dev.orestegabo.sequovendor.ui.support

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.platform.plainTextClipEntry
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal enum class SellerSupportPage(
    val label: StringResource,
    private val frenchPath: String,
    private val englishPath: String,
) {
    Help(Res.string.seller_help_guide, "/aide", "/en/help"),
    Contact(Res.string.seller_help_contact, "/contact", "/en/contact"),
    Privacy(Res.string.seller_help_privacy, "/confidentialite", "/en/privacy"),
    Terms(Res.string.seller_help_terms, "/conditions", "/en/terms"),
    AccountDeletion(Res.string.seller_help_deletion, "/contact", "/en/contact");

    fun url(language: AppLanguage): String =
        "https://www.sequoservice.com" + when (language) {
            AppLanguage.French -> frenchPath
            AppLanguage.English -> englishPath
        }
}

private val supportIdentifier = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
private val shopSupportIdentifier = Regex("[A-Z0-9]{1,12}-[0-9]{4}")

internal fun sellerSupportReference(value: String?): String? =
    value?.takeIf(supportIdentifier::matches)

internal fun sellerShopSupportReference(value: String?): String? =
    value?.takeIf(shopSupportIdentifier::matches)

@Composable
internal fun SellerHelpPanel(
    shopReference: String?,
    onOpenModeration: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val reference = sellerShopSupportReference(shopReference)
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SupportCardTitle(Res.string.seller_help_shop_reference)
            Text(
                appText(if (reference == null) Res.string.vendor_seller_help_reference_unavailable else Res.string.vendor_seller_help_reference_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            if (reference != null) {
                CopySupportReference(reference, Modifier.padding(top = 6.dp)) { copy ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                reference,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FilledTonalButton(
                                onClick = copy,
                                modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                                Text(appText(Res.string.vendor_seller_help_copy), Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SupportCardTitle(Res.string.vendor_moderation_title)
            Text(
                appText(Res.string.vendor_moderation_help),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            onOpenModeration?.let { open ->
                TextButton(onClick = open) { Text(appText(Res.string.vendor_moderation_open)) }
            }
        }
    }

    VendorCard {
        Column {
            SupportLinkRow(SellerSupportPage.Help, Icons.Outlined.HelpOutline)
            SupportDivider()
            SupportLinkRow(SellerSupportPage.Contact, Icons.Outlined.Forum)
            SupportDivider()
            SupportLinkRow(SellerSupportPage.Privacy, Icons.Outlined.PrivacyTip)
        }
    }

    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SupportCardTitle(Res.string.vendor_seller_help_deletion_title)
            Text(
                appText(Res.string.vendor_seller_help_deletion_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            SupportLink(SellerSupportPage.AccountDeletion, Modifier.padding(top = 6.dp)) { open ->
                SequoOutlineButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
                    Text(appText(SellerSupportPage.AccountDeletion.label), color = colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun SupportCardTitle(text: StringResource) {
    Text(appText(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SupportDivider() {
    HorizontalDivider(Modifier.padding(horizontal = SequoDesign.CardPadding), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SupportLinkRow(page: SellerSupportPage, icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    SupportLink(page) { open ->
        Surface(onClick = open, color = colors.surface) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    .padding(horizontal = SequoDesign.CardPadding, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(18.dp))
                    }
                }
                Text(appText(page.label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    Modifier.size(19.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrderSupportActions(orderReference: String?, modifier: Modifier = Modifier) {
    val reference = sellerSupportReference(orderReference) ?: return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CopySupportReference(reference) { copy ->
            TextButton(onClick = copy) { Text(appText(Res.string.seller_help_copy_order)) }
        }
        SellerSupportLink(SellerSupportPage.Contact)
    }
}

@Composable
internal fun SellerSupportLink(page: SellerSupportPage, modifier: Modifier = Modifier) {
    SupportLink(page, modifier) { open ->
        TextButton(onClick = open) { Text(appText(page.label)) }
    }
}

@Composable
private fun SupportLink(
    page: SellerSupportPage,
    modifier: Modifier = Modifier,
    control: @Composable (open: () -> Unit) -> Unit,
) {
    val url = page.url(LocalAppLanguage.current)
    val uriHandler = LocalUriHandler.current
    var failed by remember(url) { mutableStateOf(false) }
    Column(modifier) {
        control { failed = runCatching { uriHandler.openUri(url) }.isFailure }
        if (failed) {
            VendorInlineError(
                appText(Res.string.seller_help_open_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
internal fun CopySupportReference(
    reference: String,
    modifier: Modifier = Modifier,
    control: @Composable (copy: () -> Unit) -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(reference) { mutableStateOf<Boolean?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        control {
            scope.launch {
                try {
                    clipboard.setClipEntry(plainTextClipEntry(reference))
                    copied = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    copied = false
                }
            }
        }
        if (copied == true) {
            Text(
                appText(Res.string.seller_help_copied),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (copied == false) {
            VendorInlineError(
                appText(Res.string.seller_help_copy_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
