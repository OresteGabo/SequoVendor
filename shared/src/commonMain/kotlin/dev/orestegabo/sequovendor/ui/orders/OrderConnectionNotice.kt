package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.formatVendorTime
import dev.orestegabo.sequovendor.ui.components.VendorCard
import sequovendor.shared.generated.resources.*

@Composable
internal fun OrderConnectionNotice(
    hasOrders: Boolean,
    lastSyncedAt: String?,
    timezone: String,
    checking: Boolean,
    onRetry: () -> Unit,
    historyOnly: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val time = formatVendorTime(lastSyncedAt, timezone, LocalAppLanguage.current)
    val syncLabel = time?.let { appText(Res.string.orders_offline_last_synced).replace("{time}", it) }
    val retryLabel = appText(when {
        checking -> Res.string.orders_offline_checking
        historyOnly -> Res.string.orders_offline_history_retry
        else -> Res.string.orders_offline_retry
    })
    val title = appText(when {
        historyOnly -> Res.string.orders_offline_history_title
        hasOrders -> Res.string.orders_offline_saved_title
        else -> Res.string.error_offline_title
    })

    VendorCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            horizontalAlignment = if (hasOrders) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (hasOrders) 8.dp else 14.dp),
        ) {
            if (hasOrders) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    OrderConnectionIcon(compact = true)
                    Column(
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        syncLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                        Text(
                            appText(if (historyOnly) Res.string.orders_offline_history_detail else Res.string.orders_offline_read_only),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                OrderConnectionIcon(compact = false)
                Column(
                    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center)
                    Text(appText(Res.string.orders_offline_none_saved), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    syncLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center) }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SequoDesign.ControlShape,
                    color = colors.tertiaryContainer.copy(alpha = 0.38f),
                ) {
                    Text(
                        appText(Res.string.orders_offline_reconnect_hint),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (hasOrders) {
                TextButton(onClick = onRetry, enabled = !checking, modifier = Modifier.align(Alignment.End)) {
                    Text(retryLabel)
                }
            } else {
                SequoActionButton(onClick = onRetry, modifier = Modifier.fillMaxWidth(), enabled = !checking) {
                    Text(retryLabel)
                    if (!checking) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderConnectionIcon(compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(if (compact) 40.dp else 76.dp),
        shape = CircleShape,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.padding(if (compact) 9.dp else 20.dp))
    }
}
