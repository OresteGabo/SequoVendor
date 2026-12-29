package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error as accessibilityError
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton as Button
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.catalog.CatalogOptionsWriteResult
import dev.orestegabo.sequovendor.core.catalog.catalogProductCapabilities
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

private const val PREPARATION = "PREPARATION"
private val oneChoiceTypes = setOf("SIZE", "COLOR", "MEASURE")
private val measurementUnits = mapOf("KG" to "kg", "G" to "g", "L" to "L", "ML" to "mL", "M" to "m", "CM" to "cm", "UNIT" to "pc")
private val volumePricingUnits = setOf("L", "ML")
private val amountPattern = Regex("[0-9]{1,4}(\\.[0-9]{1,3})?")

internal fun catalogSellingMeasureUnits(product: CatalogProduct): Set<String> {
    val fashion = product.category.equals("fashion", ignoreCase = true)
    val footwear = catalogProductCapabilities(product.category, product.subcategory, product.productReference).sizesAreForShoes
    return when {
        product.packageVolumeMl != null || footwear -> emptySet()
        fashion -> measurementUnits.keys - volumePricingUnits
        else -> measurementUnits.keys
    }
}

internal fun validSellingMeasurePolicy(
    requested: List<CatalogFoodOptionGroup>,
    saved: List<CatalogFoodOptionGroup>,
    allowedMeasureUnits: Set<String>,
): Boolean = requested.none { group ->
    group.active && group.type == "MEASURE" && group.unit !in allowedMeasureUnits && group !in saved
}

internal fun validMeasureAmount(raw: String?): Boolean = raw != null &&
    amountPattern.matches(raw) && raw.toDoubleOrNull()?.let { it > 0 && it <= 1000 } == true

private fun String.sellingLabelValid(max: Int) = trim().let { it.length in 1..max && it.none(Char::isISOControl) }
private fun String.sellingSupplementCfa(): Int? = if (isBlank()) 0 else catalogWholeNumber()
private fun String?.normalizedMeasureAmount(): String? = this?.trim()?.replace(',', '.')
private fun String?.measurementLabel(symbol: String): String =
    normalizedMeasureAmount()?.takeIf(String::isNotEmpty)?.let { "$it $symbol" }.orEmpty()

internal fun validSellingGroups(groups: List<CatalogFoodOptionGroup>): Boolean =
    groups.size <= 20 && groups.count { it.active && it.type == "MEASURE" } <= 1 && groups.all { group ->
        group.name.sellingLabelValid(120) && group.options.size in 1..50 && group.minSelections in 0..group.maxSelections &&
            group.maxSelections in 0..50 && group.minSelections <= group.options.size &&
            (group.type !in oneChoiceTypes || group.minSelections == 1 && group.maxSelections == 1) &&
            (group.type != "MEASURE" || group.unit in measurementUnits) && group.options.all { option ->
                option.label.sellingLabelValid(140) && option.priceDeltaCfa >= 0 &&
                    if (group.type == "MEASURE") option.priceDeltaCfa == 0 && validMeasureAmount(option.measureAmount)
                    else option.measureAmount == null
            }
    }

@Serializable
private data class SellingOptionsDraft(
    val reviewedRevision: Long?,
    val savedGroups: List<CatalogFoodOptionGroup>,
    val groups: List<SellingGroupDraft> = savedGroups.map(::SellingGroupDraft),
) {
    val edited: Boolean get() = groups != savedGroups.map(::SellingGroupDraft)
}

@Serializable
private data class SellingGroupDraft(
    val group: CatalogFoodOptionGroup,
    val choices: List<SellingChoiceDraft> = group.options.map(::SellingChoiceDraft),
    val preparationMinimum: String = group.minSelections.toString(),
    val preparationMaximum: String = group.maxSelections.toString(),
) {
    val isPreparation get() = group.type == PREPARATION
    val preparationRequired get() = group.minSelections > 0
    val preparationMultiple get() = group.maxSelections > 1
    val minimumChoices: Int? get() =
        if (isPreparation) preparationMinimum.catalogWholeNumber() else group.minSelections
    val maximumChoices: Int? get() =
        if (isPreparation) preparationMaximum.catalogWholeNumber() else group.maxSelections
    val preparationMinimumValid: Boolean get() = minimumChoices?.let {
        it in (if (preparationRequired) 1 else 0)..choices.size
    } == true
    val preparationMaximumValid: Boolean get() = maximumChoices?.let {
        it in (if (preparationMultiple) 2 else 0)..50 && it >= (minimumChoices ?: 0)
    } == true

    fun toGroup() = group.copy(
        name = group.name.trim(), minSelections = minimumChoices ?: -1, maxSelections = maximumChoices ?: -1,
        options = choices.map { it.toOption(group.type == "MEASURE") },
    )

    fun withType(type: String, defaultMeasureUnit: String?): SellingGroupDraft {
        val singleChoice = type in oneChoiceTypes
        val minimum = if (singleChoice) 1 else minimumChoices ?: group.minSelections
        val maximum = if (singleChoice) 1 else maximumChoices ?: group.maxSelections
        val updated = group.copy(
            type = type,
            unit = if (type == "MEASURE") group.unit ?: defaultMeasureUnit else null,
            required = minimum > 0,
            minSelections = minimum,
            maxSelections = maximum,
        )
        return copy(group = updated, preparationMinimum = minimum.toString(), preparationMaximum = maximum.toString())
    }

    fun withPreparationRequired(required: Boolean): SellingGroupDraft {
        val minimum = if (required) (minimumChoices ?: 1).coerceAtLeast(1) else 0
        val maximum = if (required && group.maxSelections == 0) 1 else group.maxSelections
        return copy(
            group = group.copy(required = required, minSelections = minimum, maxSelections = maximum),
            preparationMinimum = minimum.toString(),
            preparationMaximum = if (maximum != group.maxSelections) maximum.toString() else preparationMaximum,
        )
    }

    fun withPreparationMultiple(multiple: Boolean): SellingGroupDraft {
        val minimum = when {
            !preparationRequired -> 0
            multiple -> (minimumChoices ?: 1).coerceAtLeast(1)
            else -> 1
        }
        val maximum = if (multiple) maxOf(2, choices.size) else 1
        return copy(
            group = group.copy(minSelections = minimum, maxSelections = maximum),
            preparationMinimum = minimum.toString(),
            preparationMaximum = maximum.toString(),
        )
    }

    fun withMeasurementUnit(unit: String): SellingGroupDraft {
        val previousSymbol = measurementUnits[group.unit]
        val nextSymbol = measurementUnits.getValue(unit)
        val updatedChoices = if (previousSymbol == null || previousSymbol == nextSymbol) choices else choices.map { choice ->
            val option = choice.option
            val amount = option.measureAmount
            if (option.label == amount.measurementLabel(previousSymbol)) {
                choice.copy(option = option.copy(label = amount.measurementLabel(nextSymbol)))
            } else choice
        }
        return copy(group = group.copy(unit = unit), choices = updatedChoices)
    }
}

@Serializable
private data class SellingChoiceDraft(
    val option: CatalogFoodOption,
    val supplement: String = option.priceDeltaCfa.toString(),
) {
    fun toOption(measured: Boolean): CatalogFoodOption = option.copy(
        label = option.label.trim(),
        priceDeltaCfa = if (measured) 0 else supplement.sellingSupplementCfa() ?: -1,
        measureAmount = if (measured) option.measureAmount.normalizedMeasureAmount() else null,
    )
}

private val sellingGroupTypes = listOf(
    PREPARATION to Res.string.selling_type_preparation,
    "SIZE" to Res.string.selling_type_size,
    "COLOR" to Res.string.selling_type_color,
    "MEASURE" to Res.string.selling_type_measure,
    "OTHER" to Res.string.selling_type_other,
)

private fun <T> List<T>.replacing(index: Int, updated: T) = toMutableList().apply { set(index, updated) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FoodOptionsEditor(
    product: CatalogProduct,
    isSaving: Boolean,
    isRefreshing: Boolean,
    writeResult: CatalogOptionsWriteResult?,
    onRefresh: () -> Unit,
    onSave: (Long, List<CatalogFoodOptionGroup>) -> Unit,
) {
    var encodedDraft by rememberSaveable(product.merchantId, product.id) {
        mutableStateOf(defaultNetworkJson.encodeToString(SellingOptionsDraft.serializer(), SellingOptionsDraft(product.revision, product.foodOptionGroups)))
    }
    val draft = remember(encodedDraft) { defaultNetworkJson.decodeFromString(SellingOptionsDraft.serializer(), encodedDraft) }
    var saved by remember(product.id) { mutableStateOf(false) }
    var replaceDraft by remember(product.id) { mutableStateOf(false) }
    fun setDraft(value: SellingOptionsDraft) {
        encodedDraft = defaultNetworkJson.encodeToString(SellingOptionsDraft.serializer(), value)
    }
    fun edit(groups: List<SellingGroupDraft>) {
        setDraft(draft.copy(groups = groups))
        saved = false
    }
    val reviewedResult = writeResult?.takeIf { it.productId == product.id && it.reviewedRevision == draft.reviewedRevision }
    val failure = reviewedResult?.error
    val groups = draft.groups
    val currentRevision = product.revision
    val groupsChangedOnServer = draft.savedGroups != product.foodOptionGroups
    val stale = currentRevision != draft.reviewedRevision || groupsChangedOnServer || failure?.statusCode == 409
    val canUseLatest = !isSaving && !isRefreshing && currentRevision != null &&
        (currentRevision != draft.reviewedRevision || groupsChangedOnServer)
    LaunchedEffect(currentRevision, product.foodOptionGroups, reviewedResult) {
        if (reviewedResult?.confirmedRevision?.let { it == currentRevision } == true) {
            setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups))
            saved = true
        } else if (!draft.edited && (currentRevision != draft.reviewedRevision || groupsChangedOnServer)) {
            setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups))
            saved = false
        }
    }

    val requestedGroups = remember(groups) { groups.map(SellingGroupDraft::toGroup) }
    val preparationLimitsValid = groups.all {
        !it.isPreparation || (it.preparationMinimumValid && it.preparationMaximumValid)
    }
    val food = product.category.equals("food", ignoreCase = true)
    val capabilities = catalogProductCapabilities(product.category, product.subcategory, product.productReference)
    val allowedMeasureUnits = catalogSellingMeasureUnits(product)
    val defaultMeasureUnit = allowedMeasureUnits.firstOrNull()
    val savedTypes = remember(draft.savedGroups) { draft.savedGroups.associate { it.id to it.type } }
    val requiresPreparationType = food && requestedGroups.any {
        it.type != PREPARATION && (it.id.isBlank() || savedTypes[it.id] != it.type)
    }
    val duplicateMeasurements = requestedGroups.count { it.active && it.type == "MEASURE" } > 1
    val measurePolicyValid = validSellingMeasurePolicy(requestedGroups, draft.savedGroups, allowedMeasureUnits)
    val hasDuplicateDraftNames = remember(requestedGroups) {
        requestedGroups.any { group ->
            (group.id.isBlank() && group.name.isNotBlank() && requestedGroups.count { it.name == group.name } > 1) ||
                group.options.any { option ->
                    option.id.isBlank() && option.label.isNotBlank() && group.options.count { it.label == option.label } > 1
                }
        }
    }
    val canAddGroup = !isSaving && groups.size < 20
    fun addGroup(name: String, type: String, labels: List<String> = listOf(""), unit: String? = null) {
        val singleChoice = type in oneChoiceTypes
        val group = CatalogFoodOptionGroup(
            id = "", name = name, required = singleChoice, minSelections = if (singleChoice) 1 else 0,
            type = type, unit = unit,
            options = labels.map { value ->
                CatalogFoodOption("", if (unit == null) value else value.measurementLabel(measurementUnits.getValue(unit)),
                    measureAmount = value.takeIf { unit != null && it.isNotBlank() })
            },
        )
        edit(groups + SellingGroupDraft(group))
    }

    if (replaceDraft) {
        AlertDialog(
            onDismissRequest = { replaceDraft = false },
            title = { Text(appText(Res.string.selling_options_load_saved)) },
            text = { Text(appText(Res.string.selling_options_replace_note)) },
            confirmButton = {
                TextButton(enabled = canUseLatest, onClick = {
                    setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups))
                    saved = false
                    replaceDraft = false
                }) { Text(appText(Res.string.selling_options_load_saved)) }
            },
            dismissButton = {
                TextButton(onClick = { replaceDraft = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(appText(if (food) Res.string.selling_prep_title else Res.string.selling_options_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Text(appText(if (food) Res.string.selling_prep_save_hint else Res.string.selling_options_hint),
            style = MaterialTheme.typography.bodySmall)
        if (!food && product.packageVolumeMl != null) {
            Text(appText(Res.string.selling_measure_fixed_package), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (stale || groups.any { it.group.type == "MEASURE" }) {
            product.priceCfa?.let { price ->
                Text(appText(Res.string.selling_saved_price).replace("{price}", price.formatCfa()),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (stale || currentRevision == null) {
            VendorInlineError(appText(if (currentRevision == null) Res.string.selling_options_version_required else Res.string.selling_options_stale))
            if (canUseLatest && groupsChangedOnServer) {
                TextButton(onClick = { replaceDraft = true }) { Text(appText(Res.string.selling_options_load_saved)) }
            } else if (canUseLatest) {
                TextButton(onClick = { setDraft(draft.copy(reviewedRevision = currentRevision)) }) {
                    Text(appText(Res.string.selling_options_keep_edits))
                }
            } else {
                TextButton(enabled = !isSaving && !isRefreshing, onClick = onRefresh) {
                    Text(appText(Res.string.catalog_refresh))
                }
            }
        } else if (failure != null) {
            VendorInlineError(appText(if (failure.statusCode == 400 || failure.statusCode == 422)
                Res.string.selling_options_invalid else failure.userMessage),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        } else if (saved) {
            Text(appText(Res.string.selling_options_saved), color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }

        val clothing = appText(Res.string.selling_clothing_size)
        val shoes = appText(Res.string.selling_shoe_size)
        val color = appText(Res.string.selling_type_color)
        val pack = appText(Res.string.selling_pack)
        val packLabels = listOf(6, 12).map { appText(Res.string.selling_pack_label).replace("{count}", it.toString()) }
        val weight = appText(Res.string.selling_weight)
        val measure = appText(Res.string.selling_type_measure)
        val canAddMeasure = canAddGroup && groups.none { it.group.active && it.group.type == "MEASURE" }
        if (!food) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (capabilities.allowsSizes && !capabilities.sizesAreForShoes) {
                SellingOptionPreset(clothing, enabled = canAddGroup) {
                    addGroup(clothing, "SIZE", listOf("XS", "S", "M", "L", "XL", "XXL"))
                }
            }
            if (capabilities.sizesAreForShoes || capabilities.allowsSizes && product.subcategory.isNullOrBlank()) {
                SellingOptionPreset(shoes, enabled = canAddGroup) {
                    addGroup(shoes, "SIZE", (36..46).map(Int::toString))
                }
            }
            SellingOptionPreset(color, enabled = canAddGroup) { addGroup(color, "COLOR") }
            SellingOptionPreset(pack, enabled = canAddGroup) { addGroup(pack, "SIZE", packLabels) }
            if (defaultMeasureUnit != null) {
                SellingOptionPreset(measure, enabled = canAddMeasure) {
                    addGroup(measure, "MEASURE", unit = defaultMeasureUnit)
                }
                SellingOptionPreset(weight, enabled = canAddMeasure) {
                    addGroup(measure, "MEASURE", listOf("0.5", "1", "2", "5"), "KG")
                }
            }
        }
        groups.forEachIndexed { index, group ->
            key(group.group.id.ifBlank { "draft-$index" }) {
                HorizontalDivider()
                SellingGroupEditor(
                    value = group,
                    enabled = !isSaving,
                    preparationOnly = food,
                    allowedMeasureUnits = allowedMeasureUnits,
                    savedType = savedTypes[group.group.id]?.takeIf { group.group.id.isNotBlank() },
                    onEdit = { edit(groups.replacing(index, it)) },
                    onRemove = { edit(groups.filterIndexed { groupIndex, _ -> groupIndex != index }) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(enabled = canAddGroup, onClick = { addGroup("", PREPARATION) }) {
                Text(appText(Res.string.selling_prep_add_group))
            }
            if (!food) TextButton(enabled = canAddGroup, onClick = { addGroup("", "OTHER") }) {
                Text(appText(Res.string.catalog_options_add_group))
            }
        }
        if (requiresPreparationType) VendorInlineError(appText(Res.string.catalog_editor_food_policy))
        if (duplicateMeasurements) VendorInlineError(appText(Res.string.selling_duplicate_measure))
        if (!measurePolicyValid) VendorInlineError(appText(Res.string.selling_measure_unit_unavailable))
        if (hasDuplicateDraftNames) VendorInlineError(appText(Res.string.selling_duplicate_name))
        if (requestedGroups.any { it.active && it.type in oneChoiceTypes && it.options.none(CatalogFoodOption::available) }) {
            Text(appText(Res.string.selling_unavailable_warning), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val groupsValid = preparationLimitsValid && validSellingGroups(requestedGroups)
        if (draft.edited && !groupsValid) {
            VendorInlineError(appText(Res.string.selling_options_invalid))
        }
        Button(
            enabled = !isSaving && !isRefreshing && !stale && draft.reviewedRevision != null &&
                draft.edited && !requiresPreparationType && !hasDuplicateDraftNames && groupsValid && measurePolicyValid,
            onClick = { draft.reviewedRevision?.let { onSave(it, requestedGroups) } },
        ) { Text(appText(Res.string.catalog_options_save)) }
    }
}

@Composable
private fun SellingOptionPreset(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .sizeIn(minWidth = SequoDesign.ControlHeight, minHeight = SequoDesign.ControlHeight),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainerLow,
            contentColor = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Text(
                label,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SellingGroupEditor(
    value: SellingGroupDraft,
    enabled: Boolean,
    preparationOnly: Boolean,
    allowedMeasureUnits: Set<String>,
    savedType: String?,
    onEdit: (SellingGroupDraft) -> Unit,
    onRemove: () -> Unit,
) {
    val group = value.group
    val choices = value.choices
    val singleChoice = group.type in oneChoiceTypes
    val measured = group.type == "MEASURE"
    val unavailableMeasureUnit = measured && group.unit != null && group.unit !in allowedMeasureUnits
    val detailsEditable = enabled && !(group.active && unavailableMeasureUnit)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SellingTextField(group.name, { onEdit(value.copy(group = group.copy(name = it))) },
            appText(Res.string.catalog_editor_food_group_name), detailsEditable, Modifier.fillMaxWidth(),
            Res.string.selling_group_name_invalid.takeUnless { group.name.sellingLabelValid(120) })
        if (!preparationOnly || !value.isPreparation || (savedType != null && savedType != PREPARATION)) {
            FlowRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sellingGroupTypes.filter { (type, _) ->
                    (!preparationOnly || type == PREPARATION || type == savedType) &&
                        (type != "MEASURE" || type == group.type || allowedMeasureUnits.isNotEmpty())
                }.forEach { (type, resource) ->
                    FilterChip(selected = group.type == type, enabled = enabled,
                        label = { Text(appText(resource)) }, onClick = {
                            if (type != group.type) onEdit(value.withType(type, allowedMeasureUnits.firstOrNull()))
                        })
                }
            }
        }
        if (singleChoice) {
            Text(appText(Res.string.selling_one_choice), style = MaterialTheme.typography.bodySmall)
            SellingCheckbox(Res.string.selling_group_active, group.active, enabled && (group.active || !unavailableMeasureUnit)) {
                onEdit(value.copy(group = group.copy(active = it)))
            }
        } else if (value.isPreparation) {
            PreparationGroupLimits(value, enabled, onEdit)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SellingCheckbox(Res.string.catalog_editor_food_required, group.minSelections > 0, enabled, Modifier.fillMaxWidth()) {
                    onEdit(value.copy(group = group.copy(required = it, minSelections = if (it) 1 else 0)))
                }
                SellingTextField(group.maxSelections.toString(), { raw ->
                    val max = raw.filter { it in '0'..'9' }.take(2).toIntOrNull() ?: 0
                    onEdit(value.copy(group = group.copy(maxSelections = max)))
                }, appText(Res.string.catalog_editor_food_max_selections), enabled, Modifier.fillMaxWidth(),
                    Res.string.selling_constraints_invalid.takeUnless {
                        group.maxSelections in group.minSelections..50 && group.minSelections <= choices.size
                    }, KeyboardType.Number)
            }
        }
        val unit = sellingUnitName(group.unit)
        if (measured) {
            if (allowedMeasureUnits.isNotEmpty()) {
                FlowRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allowedMeasureUnits.forEach { code ->
                        val label = sellingUnitName(code).orEmpty()
                        FilterChip(selected = group.unit == code, enabled = enabled, label = { Text(label) },
                            onClick = { if (group.unit != code) onEdit(value.withMeasurementUnit(code)) })
                    }
                }
            }
            if (unit == null) VendorInlineError(appText(Res.string.selling_unit_required))
            else Text(appText(Res.string.selling_unit_price_hint).replace("{unit}", unit),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (group.active && unavailableMeasureUnit) {
                Text(appText(Res.string.selling_measure_unit_unavailable), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        choices.forEachIndexed { index, choice ->
            key(choice.option.id.ifBlank { "draft-$index" }) {
                SellingChoiceEditor(choice, measured, group.unit, value.isPreparation, detailsEditable,
                    onEdit = { onEdit(value.copy(choices = choices.replacing(index, it))) },
                    onRemove = { onEdit(value.copy(choices = choices.filterIndexed { position, _ -> position != index })) })
            }
        }
        if (choices.isEmpty()) VendorInlineError(appText(Res.string.selling_choice_required))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(enabled = detailsEditable && choices.size < 50, onClick = {
                onEdit(value.copy(choices = choices + SellingChoiceDraft(CatalogFoodOption("", ""))))
            }) { Text(appText(if (value.isPreparation) Res.string.selling_prep_add_choice else Res.string.catalog_options_add_choice)) }
            TextButton(enabled = enabled, onClick = onRemove) {
                Text(if (group.name.isBlank()) appText(Res.string.catalog_options_remove_group)
                    else appText(Res.string.catalog_options_remove_group_named).replace("{name}", group.name.trim()))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreparationGroupLimits(
    value: SellingGroupDraft,
    enabled: Boolean,
    onEdit: (SellingGroupDraft) -> Unit,
) {
    val required = value.preparationRequired
    val multiple = value.preparationMultiple
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(selected = !required, enabled = enabled,
            onClick = { if (required) onEdit(value.withPreparationRequired(false)) },
            label = { Text(appText(Res.string.selling_prep_optional)) })
        FilterChip(selected = required, enabled = enabled,
            onClick = { if (!required) onEdit(value.withPreparationRequired(true)) },
            label = { Text(appText(Res.string.catalog_editor_food_required)) })
    }
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(selected = value.group.maxSelections == 1, enabled = enabled,
            onClick = { if (value.group.maxSelections != 1) onEdit(value.withPreparationMultiple(false)) },
            label = { Text(appText(Res.string.selling_prep_single)) })
        FilterChip(selected = multiple, enabled = enabled,
            onClick = { if (!multiple) onEdit(value.withPreparationMultiple(true)) },
            label = { Text(appText(Res.string.selling_prep_multiple)) })
    }
    if (multiple) {
        SellingFieldRow {
            if (required) {
                SellingTextField(value.preparationMinimum, { onEdit(value.copy(preparationMinimum = it.take(20))) },
                    appText(Res.string.selling_prep_minimum), enabled, Modifier.widthIn(min = 170.dp).weight(1f),
                    Res.string.selling_prep_minimum_invalid.takeUnless { value.preparationMinimumValid }, KeyboardType.Number)
            }
            SellingTextField(value.preparationMaximum, { onEdit(value.copy(preparationMaximum = it.take(20))) },
                appText(Res.string.selling_prep_maximum), enabled, Modifier.widthIn(min = 170.dp).weight(1f),
                Res.string.selling_prep_maximum_invalid.takeUnless { value.preparationMaximumValid }, KeyboardType.Number)
        }
        Text(appText(Res.string.selling_prep_distinct_choices), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if (value.group.maxSelections == 0) {
        Text(appText(Res.string.selling_prep_no_choices), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SellingCheckbox(Res.string.selling_group_active, value.group.active, enabled) {
        onEdit(value.copy(group = value.group.copy(active = it)))
    }
    val minimum = value.minimumChoices
    if (value.group.active && value.preparationMinimumValid && minimum != null &&
        value.choices.count { it.option.available } < minimum
    ) {
        Text(appText(Res.string.selling_prep_sold_out_warning), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SellingChoiceEditor(
    value: SellingChoiceDraft,
    measured: Boolean,
    unit: String?,
    preparation: Boolean,
    enabled: Boolean,
    onEdit: (SellingChoiceDraft) -> Unit,
    onRemove: () -> Unit,
) {
    val option = value.option
    SellingFieldRow {
        SellingTextField(option.label, { onEdit(value.copy(option = option.copy(label = it))) },
            appText(Res.string.selling_choice_label), enabled, Modifier.widthIn(min = 170.dp).weight(1f),
            Res.string.selling_option_label_invalid.takeUnless { option.label.sellingLabelValid(140) })
        if (measured) {
            val label = appText(Res.string.selling_amount)
            val symbol = measurementUnits[unit]
            val unitLabel = sellingUnitName(unit)
            SellingTextField(option.measureAmount.orEmpty(), { amount ->
                val nextLabel = if (symbol != null && option.label == option.measureAmount.measurementLabel(symbol)) {
                    amount.measurementLabel(symbol)
                } else option.label
                onEdit(value.copy(option = option.copy(measureAmount = amount, label = nextLabel)))
            }, if (unitLabel != null) "$label ($unitLabel)" else label, enabled, Modifier.widthIn(min = 170.dp).weight(1f),
                Res.string.selling_measure_invalid.takeUnless { validMeasureAmount(option.measureAmount.normalizedMeasureAmount()) },
                KeyboardType.Decimal)
        } else {
            SellingTextField(value.supplement, { onEdit(value.copy(supplement = it)) },
                appText(Res.string.selling_price_supplement), enabled, Modifier.widthIn(min = 170.dp).weight(1f),
                Res.string.selling_supplement_invalid.takeIf { value.supplement.sellingSupplementCfa() == null },
                KeyboardType.Number)
        }
    }
    Column {
        val availabilityLabel = if (preparation) Res.string.selling_prep_sold_out else Res.string.catalog_editor_food_option_available
        SellingCheckbox(availabilityLabel, if (preparation) !option.available else option.available, enabled, Modifier.fillMaxWidth()) {
            onEdit(value.copy(option = option.copy(available = if (preparation) !it else it)))
        }
        TextButton(enabled = enabled, onClick = onRemove) {
            Text(if (option.label.isBlank()) appText(Res.string.catalog_options_remove)
                else appText(Res.string.catalog_options_remove_named).replace("{name}", option.label.trim()))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SellingFieldRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.4f) 1 else 2,
        content = content,
    )
}

@Composable
private fun sellingUnitName(unit: String?): String? = when (unit) {
    "KG" -> appText(Res.string.order_unit_kg_one)
    "G" -> appText(Res.string.order_unit_g_one)
    "L" -> appText(Res.string.order_unit_l_one)
    "ML" -> appText(Res.string.order_unit_ml_one)
    "M" -> appText(Res.string.order_unit_m_one)
    "CM" -> appText(Res.string.order_unit_cm_one)
    "UNIT" -> appText(Res.string.selling_unit_piece)
    else -> null
}

@Composable
private fun SellingTextField(
    value: String,
    onEdit: (String) -> Unit,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    error: StringResource?,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val message = error?.let { appText(it) }
    VendorTextField(value = value, onValueChange = { onEdit(it.take(500)) },
        modifier = if (message == null) modifier else modifier.semantics { accessibilityError(message) },
        enabled = enabled,
        label = { Text(label) }, singleLine = true, isError = error != null,
        supportingText = message?.let { { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next))
}

@Composable
private fun SellingCheckbox(
    label: StringResource,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    Row(modifier.heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(appText(label))
    }
}
