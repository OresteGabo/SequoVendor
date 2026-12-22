package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequovendor.feature.settings.appText
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationReconnectNotice(
    busy: Boolean,
    onReconnect: () -> Unit,
) {
    VendorApplicationPage(rememberScrollState()) {
        VendorApplicationCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    appText(Res.string.vendor_application_reconnect_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    appText(Res.string.vendor_application_reconnect_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SequoActionButton(
                    onClick = onReconnect,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(appText(Res.string.vendor_application_sign_in_again)) }
            }
        }
    }
}
