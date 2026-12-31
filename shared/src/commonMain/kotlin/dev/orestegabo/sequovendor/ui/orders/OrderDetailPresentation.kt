package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.support.CopySupportReference
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal val MerchantSubOrder.detailReference: String
    get() = orderReference?.takeIf(String::isNotBlank) ?: displayReference

@Composable
internal fun orderDetailReferenceLabel(reference: String): String =
    appText(Res.string.order_detail_reference_label).replace("{reference}", reference)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrderDetailSummary(
    order: MerchantSubOrder,
    sla: MerchantSlaInfo?,
    customerState: StringResource?,
    showRecordedPackages: Boolean,
    showDeadline: Boolean,
    timezone: String,
    extraContent: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            CopySupportReference(order.detailReference) { copy ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SelectionContainer(Modifier.weight(1f, fill = false)) {
                        Text(
                            orderDetailReferenceLabel(order.detailReference),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = copy) {
                        Icon(Icons.Outlined.ContentCopy, appText(Res.string.seller_help_copy_order), modifier = Modifier.size(19.dp))
                    }
                }
            }
            order.fulfillmentLabel()?.let { label ->
                val pickup = label == Res.string.orders_handoff_customer || label == Res.string.orders_handoff_relay
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        if (pickup) Icons.Outlined.Storefront else Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = colors.primary,
                    )
                    Text(appText(label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
            }
            if (showDeadline) {
                OrderCurrentDeadline(order, sla, timezone, emphasized = true)
            }
            HorizontalDivider(color = colors.outlineVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                customerState?.let {
                    val label = if (it == Res.string.finance_order_accepted) Res.string.order_status_accepted else it
                    OrderSummaryFact(appText(Res.string.order_detail_customer_state).replace("{status}", appText(label)))
                }
                if (order.lines.isNotEmpty()) {
                    val unitCount = order.lines.sumOf { it.quantity.toLong() }
                    OrderSummaryFact("${orderLineCount(order.lines.size)} (${orderUnitCount(unitCount)})")
                }
                OrderSummaryFact(appText(Res.string.order_detail_subtotal).replace("{amount}", order.itemSubtotalCfa.formatCfa()))
                if (showRecordedPackages) OrderSummaryFact(packingPackageLabel(order.packageCount))
            }
            extraContent()
        }
    }
}

@Composable
private fun OrderSummaryFact(value: String) {
    Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun OrderDetailHint(message: StringResource) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerHigh) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(21.dp), tint = colors.tertiary)
            Text(appText(message), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun OrderDetailLine(
    line: VendorOrderLine,
    checked: Boolean,
    showProgress: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    VendorCard {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (onCheckedChange != null) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        modifier = Modifier.semantics { contentDescription = line.productName },
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f)) { OrderLineTitle(line, prominent = true) }
                        if (showProgress) {
                            val count = if (checked) line.quantity else 0
                            VendorStatusBadge(
                                appText(Res.string.order_detail_units_ready)
                                    .replace("{ready}", count.toString()).replace("{total}", line.quantity.toString()),
                                if (checked) VendorStatusTone.Active else VendorStatusTone.Neutral,
                                Modifier.widthIn(max = 122.dp),
                            )
                        }
                    }
                    Text(
                        appText(Res.string.order_detail_line_prices)
                            .replace("{unit}", line.unitPriceCfa.formatCfa())
                            .replace("{total}", line.lineTotalCfa.formatCfa()),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    OrderLineSelections(line, compactOptions = true)
                    line.productReference?.takeIf(String::isNotBlank)?.let { reference ->
                        Text("${appText(Res.string.order_line_product_reference)}: $reference", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainerLow) {
                Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(appText(Res.string.order_detail_preparation_notes), style = MaterialTheme.typography.titleSmall)
                    Text(
                        line.preparationNote?.takeIf(String::isNotBlank) ?: appText(Res.string.order_packing_no_notes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun orderLineCount(count: Int): String =
    appText(if (count == 1) Res.string.order_detail_line_one else Res.string.order_detail_line_many)
        .replace("{count}", count.toString())

@Composable
private fun orderUnitCount(count: Long): String =
    appText(if (count == 1L) Res.string.order_detail_unit_one else Res.string.order_detail_unit_many)
        .replace("{count}", count.toString())

@Composable
internal fun packingPackageLabel(count: Int): String =
    appText(if (count == 1) Res.string.order_detail_package_one else Res.string.order_detail_package_many)
        .replace("{count}", count.toString())
