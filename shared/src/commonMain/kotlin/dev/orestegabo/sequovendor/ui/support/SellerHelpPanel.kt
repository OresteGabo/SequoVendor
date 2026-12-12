package dev.orestegabo.sequovendor.ui.support

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.platform.plainTextClipEntry
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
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

internal fun sellerSupportReference(value: String?): String? =
    value?.takeIf(supportIdentifier::matches)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SellerHelpPanel(shopReference: String?, modifier: Modifier = Modifier) {
    VendorCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                appText(Res.string.seller_help_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            sellerSupportReference(shopReference)?.let { reference ->
                KeyValueRow(appText(Res.string.seller_help_shop_reference), reference)
                CopySupportReference(reference, Res.string.seller_help_copy_shop)
            }
            Text(appText(Res.string.legal_detail), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SellerSupportLink(SellerSupportPage.Help)
                SellerSupportLink(SellerSupportPage.Contact)
                SellerSupportLink(SellerSupportPage.Privacy)
            }
            HorizontalDivider()
            Text(
                appText(Res.string.seller_help_deletion_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SellerSupportLink(SellerSupportPage.AccountDeletion)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrderSupportActions(orderReference: String?, modifier: Modifier = Modifier) {
    val reference = sellerSupportReference(orderReference) ?: return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CopySupportReference(reference, Res.string.seller_help_copy_order)
        SellerSupportLink(SellerSupportPage.Contact)
    }
}

@Composable
internal fun SellerSupportLink(page: SellerSupportPage, modifier: Modifier = Modifier) {
    val url = page.url(LocalAppLanguage.current)
    val uriHandler = LocalUriHandler.current
    var failed by remember(url) { mutableStateOf(false) }
    Column(modifier) {
        TextButton(onClick = {
            failed = runCatching { uriHandler.openUri(url) }.isFailure
        }) { Text(appText(page.label)) }
        if (failed) {
            VendorInlineError(
                appText(Res.string.seller_help_open_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun CopySupportReference(reference: String, label: StringResource) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(reference) { mutableStateOf(false) }
    var failed by remember(reference) { mutableStateOf(false) }
    Column {
        TextButton(onClick = {
            scope.launch {
                try {
                    clipboard.setClipEntry(plainTextClipEntry(reference))
                    copied = true
                    failed = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    copied = false
                    failed = true
                }
            }
        }) { Text(appText(label)) }
        if (copied) {
            Text(
                appText(Res.string.seller_help_copied),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (failed) {
            VendorInlineError(
                appText(Res.string.seller_help_copy_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
