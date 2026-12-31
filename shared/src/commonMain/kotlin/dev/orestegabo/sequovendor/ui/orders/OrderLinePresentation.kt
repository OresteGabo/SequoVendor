package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun OrderLineTitle(line: VendorOrderLine, prominent: Boolean = false) {
    val spoken = line.spokenTitle(LocalAppLanguage.current)
    Text(
        "${line.quantity} × ${line.productName}",
        modifier = Modifier.clearAndSetSemantics {
            heading()
            contentDescription = spoken
        },
        style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
}

internal fun VendorOrderLine.spokenTitle(language: AppLanguage): String =
    appText(Res.string.order_line_spoken_title, language)
        .replace("{count}", quantity.toString())
        .replace("{product}", productName)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrderLineSelections(line: VendorOrderLine, compactOptions: Boolean = false) {
    val measurement = line.measurement(LocalAppLanguage.current)
    measurement?.let {
        KeyValueRow(appText(Res.string.order_line_measurement), it.visible, spokenValue = it.spoken)
    }
    if (line.selectedOptions.isEmpty()) {
        line.optionLabel?.takeIf { it.isNotBlank() && measurement?.matches(it) != true }?.let {
            if (compactOptions) VendorStatusBadge(it, VendorStatusTone.Neutral)
            else Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        line.optionGroups(measurement).forEach { (group, choices) ->
            if (compactOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (group.isNotBlank()) Text(group, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        choices.forEach { VendorStatusBadge(it, VendorStatusTone.Neutral) }
                    }
                }
            } else LineInstruction(group, choices)
        }
    }
    if (compactOptions) return
    val note = line.preparationNote?.takeIf(String::isNotBlank)
    if (note != null) LineInstruction(appText(Res.string.order_line_preparation_note), listOf(note))
}

internal fun VendorOrderLine.optionGroups(measurement: OrderMeasurement?): List<Pair<String, List<String>>> =
    selectedOptions
        .filterNot { it.type == "MEASURE" && measurement?.matches(it.choiceLabel) == true }
        .groupBy({ it.type to it.groupLabel }, { it.choiceLabel })
        .map { (group, choices) -> group.second to choices }

@Composable
private fun LineInstruction(label: String, values: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (label.isNotBlank()) {
            Text(label, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
        }
        values.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

internal data class OrderMeasurement(val visible: String, val spoken: String) {
    fun matches(value: String): Boolean {
        val normalized = value.measurementKey()
        return normalized == visible.measurementKey() || normalized == spoken.measurementKey()
    }
}

internal fun VendorOrderLine.measurement(language: AppLanguage): OrderMeasurement? {
    val amount = measurementAmount?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val unit = when (measurementUnit) {
        "KG" -> UnitLabel("kg", Res.string.order_unit_kg_one, Res.string.order_unit_kg_other)
        "G" -> UnitLabel("g", Res.string.order_unit_g_one, Res.string.order_unit_g_other)
        "L" -> UnitLabel("L", Res.string.order_unit_l_one, Res.string.order_unit_l_other)
        "ML" -> UnitLabel("mL", Res.string.order_unit_ml_one, Res.string.order_unit_ml_other)
        "M" -> UnitLabel("m", Res.string.order_unit_m_one, Res.string.order_unit_m_other)
        "CM" -> UnitLabel("cm", Res.string.order_unit_cm_one, Res.string.order_unit_cm_other)
        "UNIT" -> UnitLabel(appText(Res.string.order_measure_unit_piece, language),
            Res.string.order_unit_piece_one, Res.string.order_unit_piece_other)
        else -> return null
    }
    val decimal = amount.replace(',', '.')
    val number = decimal.toDoubleOrNull()
    val singular = when (language) {
        AppLanguage.French -> number != null && number >= 0.0 && number < 2.0
        AppLanguage.English -> number == 1.0
    }
    val displayAmount = if (language == AppLanguage.French) decimal.replace('.', ',') else decimal
    val unitName = appText(if (singular) unit.singular else unit.plural, language)
    return OrderMeasurement("$displayAmount ${unit.symbol}", "$displayAmount $unitName")
}

private data class UnitLabel(val symbol: String, val singular: StringResource, val plural: StringResource)

private fun String.measurementKey(): String = filterNot(Char::isWhitespace).replace(',', '.').lowercase()

@Composable
internal fun OrderActionLabel(label: String, reference: String) {
    val spoken = appText(Res.string.order_action_for_reference)
        .replace("{action}", label)
        .replace("{reference}", reference)
    Text(label, modifier = Modifier.clearAndSetSemantics { contentDescription = spoken })
}
