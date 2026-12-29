package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.core.catalog.CatalogVariantCombinationRequest
import dev.orestegabo.sequovendor.core.catalog.CatalogVariantMatrixRequest
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogVariantMatrix
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import kotlinx.serialization.Serializable
import sequovendor.shared.generated.resources.*

internal const val MaxVariantCombinations = 400
internal data class VariantAxisOption(val key: String, val label: String, val supplement: Int)

@Serializable
internal data class VariantPairDraft(
    val sizeKey: String,
    val colorKey: String,
    val available: Boolean,
    val priceDifference: String,
) {
    val price get() = if (priceDifference.isBlank()) 0 else priceDifference.toIntOrNull()
}

@Serializable
internal data class VariantDraft(
    val pairs: List<VariantPairDraft> = emptyList(),
    val defaultColorKey: String? = null,
    val enforceCombinations: Boolean = false,
) {
    fun hasInvalidPrice(sizes: List<VariantAxisOption>, colors: List<VariantAxisOption>): Boolean {
        val sizeKeys = sizes.mapTo(mutableSetOf()) { it.key }
        val colorKeys = colors.mapTo(mutableSetOf()) { it.key }
        return enforceCombinations && pairs.any { it.sizeKey in sizeKeys && it.colorKey in colorKeys && it.price == null }
    }

    fun enable(sizes: List<VariantAxisOption>, colors: List<VariantAxisOption>): VariantDraft = copy(
        enforceCombinations = true,
        pairs = colors.flatMap { color ->
            sizes.map { size ->
                val previous = pairs.firstOrNull { it.colorKey == color.key && it.sizeKey == size.key }
                previous ?: VariantPairDraft(size.key, color.key, true,
                    (size.supplement.toLong() + color.supplement).toString())
            }
        },
    )

    fun toRequest(sizes: List<VariantAxisOption>, colors: List<VariantAxisOption>): CatalogVariantMatrixRequest {
        val sizesByKey = sizes.associateBy { it.key }
        val colorsByKey = colors.associateBy { it.key }
        val enforcing = enforceCombinations && sizes.isNotEmpty() && colors.isNotEmpty()
        val combinations = if (!enforcing) emptyList() else pairs.mapNotNull { pair ->
            val size = sizesByKey[pair.sizeKey] ?: return@mapNotNull null
            val color = colorsByKey[pair.colorKey] ?: return@mapNotNull null
            CatalogVariantCombinationRequest(size.label, color.label, pair.available, pair.price ?: 0)
        }
        return CatalogVariantMatrixRequest(combinations, colorsByKey[defaultColorKey]?.label, enforcing)
    }

    fun put(pair: VariantPairDraft): VariantDraft = copy(
        pairs = pairs.filterNot { it.sizeKey == pair.sizeKey && it.colorKey == pair.colorKey } + pair,
    )

    companion object {
        fun from(matrix: CatalogVariantMatrix?): VariantDraft = VariantDraft(
            pairs = matrix?.combinations.orEmpty().map {
                VariantPairDraft(it.sizeOptionId, it.colorOptionId, it.available, it.priceDeltaCfa.toString())
            },
            defaultColorKey = matrix?.defaultColorOptionId,
            enforceCombinations = matrix?.enforceCombinations == true,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VariantOptionsSection(
    sizes: List<VariantAxisOption>,
    colors: List<VariantAxisOption>,
    separateAxes: Boolean,
    draft: VariantDraft,
    enabled: Boolean,
    onEdit: (VariantDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (colors.isNotEmpty()) {
            Text(appText(Res.string.selling_variant_default), style = MaterialTheme.typography.titleSmall)
            Text(appText(Res.string.selling_variant_default_hint), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                colors.forEach { color ->
                    FilterChip(
                        selected = draft.defaultColorKey == color.key, enabled = enabled && separateAxes,
                        onClick = { onEdit(draft.copy(defaultColorKey = color.key.takeUnless { draft.defaultColorKey == it })) },
                        label = { Text(color.label) },
                    )
                }
            }
        }
        if (!separateAxes) {
            VendorInlineError(appText(Res.string.selling_variant_axes))
        } else if (sizes.isNotEmpty() && colors.isNotEmpty()) {
            val tooManyPairs = sizes.size * colors.size > MaxVariantCombinations
            VariantSwitch(appText(Res.string.selling_variant_toggle), draft.enforceCombinations,
                enabled && (!tooManyPairs || draft.enforceCombinations)) {
                onEdit(if (it) draft.enable(sizes, colors) else draft.copy(enforceCombinations = false))
            }
            if (tooManyPairs && !draft.enforceCombinations) VendorInlineError(appText(Res.string.selling_variant_limit))
            if (draft.enforceCombinations) {
                Text(appText(Res.string.selling_variant_pair_hint), style = MaterialTheme.typography.bodySmall)
                var activeColorKey by rememberSaveable { mutableStateOf(draft.defaultColorKey) }
                val activeColor = colors.firstOrNull { it.key == activeColorKey } ?: colors.first()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.forEach { color ->
                        FilterChip(selected = color.key == activeColor.key, onClick = { activeColorKey = color.key },
                            label = { Text(color.label) })
                    }
                }
                val displayedPairs = draft.pairs.filter { it.colorKey == activeColor.key }.associateBy { it.sizeKey }
                val changedPairs = draft.toRequest(sizes, colors).combinations.size
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sizes.forEach { size ->
                            key(size.key, activeColor.key) {
                                val previous = displayedPairs[size.key]
                                val pair = previous ?: VariantPairDraft(size.key, activeColor.key, false, "")
                                val canEdit = enabled && (previous != null || changedPairs < MaxVariantCombinations)
                                VariantSwitch(size.label, pair.available, canEdit) {
                                    onEdit(draft.put(pair.copy(available = it, priceDifference = pair.priceDifference.takeIf { pair.price != null }.orEmpty())))
                                }
                                if (pair.available) {
                                    OutlinedTextField(
                                        value = pair.priceDifference,
                                        onValueChange = { value ->
                                            if (value.length <= 11 && value.removePrefix("-").all { it in '0'..'9' }) {
                                                onEdit(draft.put(pair.copy(priceDifference = value)))
                                            }
                                        },
                                        label = { Text(appText(Res.string.selling_variant_delta)) },
                                        enabled = canEdit,
                                        singleLine = true,
                                        isError = pair.price == null,
                                        modifier = Modifier.widthIn(max = 230.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VariantSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
