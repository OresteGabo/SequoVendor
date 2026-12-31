package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionAction
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorExistingShopAccess(
    scrollState: ScrollState,
    detail: StringResource,
    busy: Boolean,
    refreshing: Boolean,
    failure: String?,
    onRetrySave: (() -> Unit)?,
    onRefresh: () -> Unit,
    onBackToApplication: (() -> Unit)?,
    onAccountChange: () -> Unit,
    onRequestAccountDeletion: (() -> Unit)? = null,
) {
    val backButton: (@Composable () -> Unit)? = onBackToApplication?.let { goBack ->
        @Composable {
            IconButton(
                onClick = goBack,
                enabled = !busy,
                colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back))
            }
        }
    }

    VendorApplicationPage(scrollState, topBar = backButton) {
        ExistingShopAccessHeader()
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }

        VendorApplicationCard(contentPadding = 24.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(appText(detail), style = MaterialTheme.typography.bodyLarge)
                if (onBackToApplication != null) ExistingShopReferenceNote()
                failure?.let { OnboardingError(it) }

                Button(
                    onClick = onRefresh,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = SequoDesign.ControlShape,
                ) {
                    Text(
                        appText(if (refreshing) Res.string.auth_workspaces_checking else Res.string.auth_refresh_shop_access),
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Center,
                    )
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                            color = LocalContentColor.current,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 8.dp).size(20.dp),
                        )
                    }
                }

                if (onBackToApplication != null) {
                    TextButton(
                        onClick = onBackToApplication,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                        )
                        Text(
                            appText(Res.string.vendor_application_back),
                            modifier = Modifier.weight(1f, fill = false),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VendorApplicationSwitchAccount(busy, onAccountChange)
            VendorAccountDeletionAction(onRequestAccountDeletion, enabled = !busy)
        }
    }
}

@Composable
private fun ExistingShopAccessHeader() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(
            painterResource(Res.drawable.vendor_sticker_existing_shop),
            contentDescription = null,
            modifier = Modifier.padding(bottom = 12.dp).size(96.dp),
            contentScale = ContentScale.Fit,
        )
        Text(
            appText(Res.string.vendor_application_existing_title),
            modifier = Modifier.semantics { heading() },
            color = colors.onBackground,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            appText(Res.string.vendor_application_existing_subtitle),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ExistingShopReferenceNote() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SequoDesign.ControlShape,
        color = lerp(colors.surface, colors.primaryContainer, 0.6f),
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(appText(Res.string.vendor_application_existing_reference_help), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
