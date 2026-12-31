package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionAction
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApprovalNextSteps(
    businessName: String?,
    shopAccess: Boolean,
    busy: Boolean,
    onOpenCatalog: () -> Unit,
    onOpenDashboard: () -> Unit,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
    onRefreshAccess: (() -> Unit)? = null,
    onRequestAccountDeletion: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val canRefreshAccess = !shopAccess && onRefreshAccess != null
    Box(modifier.fillMaxSize()) {
        VendorApplicationPage(rememberScrollState()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    modifier = Modifier.padding(bottom = 6.dp).size(64.dp),
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                }
                Text(
                    appText(Res.string.vendor_approval_next_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                businessName?.trim()?.takeIf(String::isNotEmpty)?.let { name ->
                    Text(name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
                Text(
                    appText(Res.string.vendor_approval_next_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant,
                )
            }

            VendorApplicationCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        appText(Res.string.vendor_approval_next_heading),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    ApprovalNextStep(
                        Icons.Outlined.Inventory2,
                        Res.string.vendor_approval_next_products_title,
                        Res.string.vendor_approval_next_products_detail,
                    )
                    HorizontalDivider(color = colors.outlineVariant)
                    ApprovalNextStep(
                        Icons.Outlined.Schedule,
                        Res.string.vendor_approval_next_hours_title,
                        Res.string.vendor_approval_next_hours_detail,
                    )
                    HorizontalDivider(color = colors.outlineVariant)
                    ApprovalNextStep(
                        Icons.AutoMirrored.Outlined.FactCheck,
                        Res.string.vendor_approval_next_publish_title,
                        Res.string.vendor_approval_next_publish_detail,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!shopAccess) {
                    Text(
                        appText(
                            if (canRefreshAccess) Res.string.vendor_approval_next_access_pending
                            else Res.string.vendor_approval_next_reconnect,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = colors.onSurfaceVariant,
                    )
                }
                SequoActionButton(
                    onClick = if (shopAccess) onOpenCatalog else onRefreshAccess ?: onReconnect,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        appText(
                            when {
                                shopAccess -> Res.string.vendor_approval_next_add_products
                                canRefreshAccess -> Res.string.auth_refresh_shop_access
                                else -> Res.string.vendor_application_sign_in_again
                            },
                        ),
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Center,
                    )
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                            color = LocalContentColor.current,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            if (canRefreshAccess) Icons.Filled.Refresh else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                        )
                    }
                }
                if (shopAccess || canRefreshAccess) {
                    SequoOutlineButton(
                        onClick = if (shopAccess) onOpenDashboard else onReconnect,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            appText(
                                if (shopAccess) Res.string.vendor_approval_next_dashboard
                                else Res.string.vendor_application_sign_in_again,
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            VendorAccountDeletionAction(onRequestAccountDeletion, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}

@Composable
private fun ApprovalNextStep(icon: ImageVector, title: StringResource, detail: StringResource) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = MaterialTheme.shapes.small,
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(appText(title), style = MaterialTheme.typography.titleSmall)
            Text(appText(detail), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
