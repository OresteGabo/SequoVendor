package dev.orestegabo.sequovendor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.feature.settings.appText
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.error_offline_detail
import sequovendor.shared.generated.resources.error_offline_title
import sequovendor.shared.generated.resources.orders_retry

@Composable
internal fun VendorOfflinePanel(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    VendorCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    shape = SequoDesign.ControlShape,
                    color = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                ) {
                    Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.padding(8.dp).size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        appText(Res.string.error_offline_title),
                        Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(appText(Res.string.error_offline_detail), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
            }
            SequoOutlineButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.orders_retry))
            }
        }
    }
}

@Composable
internal fun VendorInlineError(message: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    InlineMessage(message, Icons.Filled.ErrorOutline, colors.errorContainer, colors.onErrorContainer, modifier)
}

@Composable
internal fun VendorConfirmedMessage(message: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    InlineMessage(message, Icons.Filled.CheckCircle, colors.primaryContainer, colors.onPrimaryContainer, modifier)
}

@Composable
private fun InlineMessage(
    message: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        shape = SequoDesign.ControlShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun VendorLoadingIndicator(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
