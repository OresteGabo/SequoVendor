package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Image
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error as accessibilityError
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton as Button
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.catalog.CatalogGalleryImage
import dev.orestegabo.sequovendor.core.catalog.CatalogOptionsWriteResult
import dev.orestegabo.sequovendor.core.catalog.CatalogVariantMatrixRequest
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogVariantMatrix
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

private const val PREPARATION = "PREPARATION"
private val oneChoiceTypes = setOf("SIZE", "COLOR", "MEASURE")
private val measurementUnits = mapOf("KG" to "kg", "G" to "g", "L" to "L", "ML" to "mL", "M" to "m", "CM" to "cm", "UNIT" to "pc")
private val amountPattern = Regex("[0-9]{1,4}(\\.[0-9]{1,3})?")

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
    val savedMatrix: CatalogVariantMatrix? = null,
    val variants: VariantDraft = VariantDraft.from(savedMatrix),
    val groups: List<SellingGroupDraft> = savedGroups.map(::SellingGroupDraft),
) {
    val edited: Boolean get() = groups != savedGroups.map(::SellingGroupDraft) || variants != VariantDraft.from(savedMatrix)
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

    fun withType(type: String): SellingGroupDraft {
        val singleChoice = type in oneChoiceTypes
        val minimum = if (singleChoice) 1 else minimumChoices ?: group.minSelections
        val maximum = if (singleChoice) 1 else maximumChoices ?: group.maxSelections
        val updated = group.copy(
            type = type,
            unit = if (type == "MEASURE") group.unit ?: "KG" else null,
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

@OptIn(ExperimentalUuidApi::class)
@Serializable
private data class SellingChoiceDraft(
    val option: CatalogFoodOption,
    val supplement: String = option.priceDeltaCfa.toString(),
    val key: String = option.id.ifBlank { Uuid.random().toString() },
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
    onSave: (Long, List<CatalogFoodOptionGroup>, CatalogVariantMatrixRequest?) -> Unit,
    category: CatalogCategory? = null,
    galleryActions: CatalogGalleryActions? = null,
    photoDrafts: VendorPhotoDrafts? = null,
    onGallerySaving: () -> Unit = {},
) {
    var encodedDraft by rememberSaveable(product.merchantId, product.id) {
        mutableStateOf(defaultNetworkJson.encodeToString(SellingOptionsDraft.serializer(), SellingOptionsDraft(product.revision, product.foodOptionGroups, product.variantMatrix)))
    }
    val draft = remember(encodedDraft) { defaultNetworkJson.decodeFromString(SellingOptionsDraft.serializer(), encodedDraft) }
    var saved by remember(product.id) { mutableStateOf(false) }
    var replaceDraft by remember(product.id) { mutableStateOf(false) }
    fun setDraft(value: SellingOptionsDraft) {
        encodedDraft = defaultNetworkJson.encodeToString(SellingOptionsDraft.serializer(), value)
    }
    fun edit(groups: List<SellingGroupDraft>, variants: VariantDraft = draft.variants) {
        setDraft(draft.copy(groups = groups, variants = variants))
        saved = false
    }
    val reviewedResult = writeResult?.takeIf { it.productId == product.id && it.reviewedRevision == draft.reviewedRevision }
    val failure = reviewedResult?.error
    val groups = draft.groups
    val currentRevision = product.revision
    val groupsChangedOnServer = draft.savedGroups != product.foodOptionGroups || draft.savedMatrix != product.variantMatrix
    val stale = currentRevision != draft.reviewedRevision || groupsChangedOnServer || failure?.statusCode == 409
    val canUseLatest = !isSaving && !isRefreshing && currentRevision != null &&
        (currentRevision != draft.reviewedRevision || groupsChangedOnServer)
    LaunchedEffect(currentRevision, product.foodOptionGroups, product.variantMatrix, reviewedResult) {
        if (reviewedResult?.confirmedRevision?.let { it == currentRevision } == true) {
            setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups, product.variantMatrix))
            saved = true
        } else if (!draft.edited && (currentRevision != draft.reviewedRevision || groupsChangedOnServer)) {
            setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups, product.variantMatrix))
            saved = false
        }
    }

    val requestedGroups = remember(groups) { groups.map(SellingGroupDraft::toGroup) }
    fun axis(type: String) = groups.filter { it.group.active && it.group.type == type }
        .flatMap { it.choices }.filter { it.option.available && it.option.label.sellingLabelValid(140) }
        .map { VariantAxisOption(it.key, it.option.label.trim(), it.supplement.sellingSupplementCfa() ?: 0) }
    val sizes = axis("SIZE")
    val colors = axis("COLOR")
    val separateAxes = groups.count { it.group.active && it.group.type == "SIZE" } <= 1 &&
        groups.count { it.group.active && it.group.type == "COLOR" } <= 1
    val variantRequest = draft.variants.toRequest(sizes, colors)
    val matrixInUse = variantRequest.enforceCombinations || variantRequest.defaultColorOptionName != null
    val duplicateVariantNames = matrixInUse && listOf(sizes, colors).any { axis ->
        axis.distinctBy { it.label.lowercase() }.size != axis.size
    }
    val invalidMatrixPrice = draft.variants.hasInvalidPrice(sizes, colors) || variantRequest.combinations.any { combination ->
        product.priceCfa?.let { it.toLong() + combination.priceDeltaCfa !in 1..Int.MAX_VALUE.toLong() } == true
    }
    var editingPhoto by rememberSaveable(product.id) { mutableStateOf<String?>(null) }
    val liveDraft by rememberUpdatedState(draft)
    val activeColor = groups.asSequence().filter { it.group.type == "COLOR" }
        .flatMap { it.choices.asSequence() }.firstOrNull { it.key == editingPhoto }
    val activeColorOption = activeColor?.option
    if (activeColor != null && activeColorOption != null && galleryActions != null) {
        VariantPhotoPicker(
            product, activeColor.key, activeColorOption.label, activeColorOption.catalogImageId, galleryActions, photoDrafts,
            onDismiss = { editingPhoto = null },
            onGallerySaving = onGallerySaving,
            canUpload = !stale && draft.reviewedRevision != null,
            onSelect = { photo, confirmedRevision ->
                val current = liveDraft
                val revision = current.reviewedRevision
                val rebased = current.copy(reviewedRevision = confirmedRevision?.takeIf {
                    revision != null && it - revision in 0..1
                } ?: revision)
                applyVariantPhotoSelection(rebased, activeColor.key, photo) { value -> setDraft(value) }
                editingPhoto = null
            },
        )
    }
    val preparationLimitsValid = groups.all {
        !it.isPreparation || (it.preparationMinimumValid && it.preparationMaximumValid)
    }
    val food = category?.allowsFoodOptions ?: product.category.equals("food", ignoreCase = true)
    val allowsMeasurement = (category?.allowsMeasurement ?: !food) && product.packQuantity == null
    val allowsPreparationOptions = food || category == null
    val knownCategory = category?.key?.lowercase()
    val footwear = knownCategory == "footwear"
    val clothingCategory = knownCategory in setOf("fashion", "kids_fashion")
    val allowsSizeColor = category?.allowsSizeColor ?: !food
    val packagedGoods = (category?.allowsPacks ?: !food) && !footwear && !clothingCategory
    val savedTypes = remember(draft.savedGroups) { draft.savedGroups.associate { it.id to it.type } }
    val requiresPreparationType = food && requestedGroups.any {
        it.type != PREPARATION && (it.id.isBlank() || savedTypes[it.id] != it.type)
    }
    val duplicateMeasurements = requestedGroups.count { it.active && it.type == "MEASURE" } > 1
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
                    setDraft(SellingOptionsDraft(currentRevision, product.foodOptionGroups, product.variantMatrix))
                    saved = false
                    replaceDraft = false
                }) { Text(appText(Res.string.selling_options_load_saved)) }
            },
            dismissButton = {
                TextButton(onClick = { replaceDraft = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }
    val firstColorGroup = groups.indexOfFirst { it.group.active && it.group.type == "COLOR" }
    val colorEditor = remember(product.id) { BringIntoViewRequester() }
    var revealColorEditor by remember(product.id) { mutableStateOf(false) }
    val activeColorChoices = groups.filter { it.group.active && it.group.type == "COLOR" }.flatMap { it.choices }
        .filter { it.option.available && it.option.label.isNotBlank() }
    val colorLabel = appText(Res.string.selling_type_color)
    val optionsCurrent = !stale && failure == null && (saved || (groups.isNotEmpty() && !draft.edited))
    LaunchedEffect(revealColorEditor, firstColorGroup) {
        if (revealColorEditor && firstColorGroup >= 0) {
            colorEditor.bringIntoView()
            revealColorEditor = false
        }
    }
    if (!food && allowsSizeColor && (firstColorGroup >= 0 || clothingCategory || footwear)) {
        val currentGroup = groups.getOrNull(firstColorGroup)
        CatalogColorCards(
            activeColorChoices,
            defaultKey = draft.variants.defaultColorKey,
            optionsCurrent = optionsCurrent,
            product = product,
            actions = galleryActions,
            onEdit = { editingPhoto = it },
            canEdit = !isSaving && galleryActions != null,
            onAddColor = {
                if (currentGroup == null) addGroup(colorLabel, "COLOR")
                else edit(groups.replacing(firstColorGroup,
                    currentGroup.copy(choices = currentGroup.choices + SellingChoiceDraft(CatalogFoodOption("", "")))))
                revealColorEditor = true
            },
            canAddColor = !isSaving && (currentGroup?.let { it.choices.size < 50 } ?: canAddGroup),
        )
    }
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CatalogOptionsHeader(appText(if (food) Res.string.selling_prep_title else Res.string.selling_options_title), optionsCurrent)
            Text(appText(if (food) Res.string.selling_prep_save_hint else Res.string.selling_options_hint),
                style = MaterialTheme.typography.bodySmall)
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
                VendorInlineError(appText(failure.catalogPolicyMessage() ?: if (failure.statusCode == 400 || failure.statusCode == 422)
                    Res.string.selling_options_invalid else failure.userMessage),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }

            val clothing = appText(Res.string.selling_clothing_size)
            val shoes = appText(Res.string.selling_shoe_size)
            val color = appText(Res.string.selling_type_color)
            val pack = appText(Res.string.selling_pack)
            val packLabels = listOf(6, 12).map { appText(Res.string.selling_pack_label).replace("{count}", it.toString()) }
            val weight = appText(Res.string.selling_weight)
            val measure = appText(Res.string.selling_type_measure)
            val canAddMeasure = canAddGroup && groups.none { it.group.active && it.group.type == "MEASURE" }
            if (!food) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (clothingCategory || category == null) {
                    SellingTemplateButton(enabled = canAddGroup, active = groups.any { it.group.type == "SIZE" },
                        onClick = { addGroup(clothing, "SIZE", listOf("XS", "S", "M", "L", "XL", "XXL")) }) {
                        Text(clothing)
                    }
                }
                if (footwear || category == null) {
                    TextButton(enabled = canAddGroup, onClick = { addGroup(shoes, "SIZE", (36..46).map(Int::toString)) }) { Text(shoes) }
                }
                if (allowsSizeColor) {
                    SellingTemplateButton(enabled = canAddGroup, active = firstColorGroup >= 0,
                        onClick = { addGroup(color, "COLOR") }) { Text(color) }
                }
                if (packagedGoods && product.packQuantity == null) {
                    TextButton(enabled = canAddGroup, onClick = { addGroup(pack, "OTHER", packLabels) }) { Text(pack) }
                }
                if (allowsMeasurement) {
                    TextButton(enabled = canAddMeasure, onClick = { addGroup(measure, "MEASURE", unit = "KG") }) { Text(measure) }
                    TextButton(enabled = canAddMeasure,
                        onClick = { addGroup(measure, "MEASURE", listOf("0.5", "1", "2", "5"), "KG") }) { Text(weight) }
                }
            }
            groups.forEachIndexed { index, group ->
                key(group.group.id.ifBlank { "draft-$index" }) {
                    HorizontalDivider()
                    SellingGroupEditor(
                        value = group,
                        modifier = if (index == firstColorGroup) Modifier.bringIntoViewRequester(colorEditor) else Modifier,
                        enabled = !isSaving,
                        preparationOnly = food,
                        allowsPreparation = allowsPreparationOptions,
                        allowsMeasurement = allowsMeasurement,
                        allowsSizeColor = allowsSizeColor,
                        savedType = savedTypes[group.group.id]?.takeIf { group.group.id.isNotBlank() },
                        onChoosePhoto = if (galleryActions != null && group.group.type == "COLOR") ({ editingPhoto = it }) else null,
                        pairedPrices = variantRequest.enforceCombinations && group.group.type in setOf("SIZE", "COLOR"),
                        onEdit = { edit(groups.replacing(index, it)) },
                        onRemove = { edit(groups.filterIndexed { groupIndex, _ -> groupIndex != index }) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (allowsPreparationOptions) TextButton(enabled = canAddGroup, onClick = { addGroup("", PREPARATION) }) {
                    Text(appText(Res.string.selling_prep_add_group))
                }
                if (!food) TextButton(enabled = canAddGroup, onClick = { addGroup("", "OTHER") }) {
                    Text(appText(Res.string.catalog_options_add_group))
                }
            }
            if (!food && allowsSizeColor && (colors.isNotEmpty() || draft.variants.enforceCombinations)) {
                VariantOptionsSection(
                    sizes, colors, separateAxes, draft.variants, enabled = !isSaving,
                    onEdit = { edit(groups, it) },
                )
            }
            if (duplicateVariantNames) VendorInlineError(appText(Res.string.selling_variant_distinct))
            if (invalidMatrixPrice) VendorInlineError(appText(Res.string.selling_variant_price_invalid))
            if (requiresPreparationType) VendorInlineError(appText(Res.string.catalog_editor_food_policy))
            if (duplicateMeasurements) VendorInlineError(appText(Res.string.selling_duplicate_measure))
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
                    draft.edited && !requiresPreparationType && !hasDuplicateDraftNames && groupsValid &&
                    (!matrixInUse || separateAxes) && !duplicateVariantNames && !invalidMatrixPrice &&
                    variantRequest.combinations.size <= MaxVariantCombinations,
                onClick = { draft.reviewedRevision?.let {
                    val matrix = variantRequest.takeIf { matrixInUse || draft.savedMatrix != null }
                    onSave(it, requestedGroups, matrix)
                } },
            ) { Text(appText(Res.string.catalog_options_save)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogOptionsHeader(title: String, current: Boolean) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (current) VendorStatusBadge(appText(Res.string.selling_options_saved), VendorStatusTone.Active,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun CatalogColorCards(
    choices: List<SellingChoiceDraft>,
    defaultKey: String?,
    optionsCurrent: Boolean,
    product: CatalogProduct,
    actions: CatalogGalleryActions?,
    onEdit: (String) -> Unit,
    canEdit: Boolean,
    onAddColor: () -> Unit,
    canAddColor: Boolean,
) {
    val defaultText = appText(Res.string.selling_variant_default)
    val coverUrl = product.imageUrl?.takeIf(String::isNotBlank) ?: product.imageUrls.firstOrNull()
    val leadingColorKey = choices.firstOrNull { it.key == defaultKey }?.key
        ?: choices.firstOrNull { coverUrl != null && !it.option.clearPhoto && it.option.imageUrl == coverUrl }?.key
    val displayedChoices = choices.sortedBy { it.key != leadingColorKey }
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = appText(Res.string.catalog_editor_color_overview).replace("{count}", choices.size.toString())
            CatalogOptionsHeader(title, optionsCurrent)
            Text(appText(Res.string.catalog_editor_color_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val spacing = 8.dp
                val cardWidth = if (choices.size <= 3 && constraints.hasBoundedWidth) {
                    with(LocalDensity.current) {
                        val available = constraints.maxWidth - spacing.roundToPx() * choices.size
                        (available / (choices.size + 1)).toDp().coerceIn(68.dp, 92.dp)
                    }
                } else 92.dp
                val minCardHeight = cardWidth + 26.dp
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    items(displayedChoices, key = { it.key }) { choice ->
                        val option = choice.option
                        val isDefault = choice.key == defaultKey
                        val preview = rememberPhotoPreview(listOf(product.id, product.revision, choice.key, option.imageUrl)) {
                            if (actions == null || option.clearPhoto) null
                            else option.imageUrl?.let { source -> actions.loadImage(product, option.catalogImageId.orEmpty(), source) }
                        }
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            modifier = Modifier.width(cardWidth).heightIn(min = minCardHeight).semantics {
                                selected = isDefault
                                if (isDefault) stateDescription = defaultText
                            }.clickable(enabled = canEdit, role = Role.Button, onClick = { onEdit(choice.key) }),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(if (isDefault) 2.dp else 1.dp, if (isDefault) colors.primary else colors.outlineVariant),
                            color = colors.surface,
                        ) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.small,
                                    color = colors.surfaceContainerLow) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (preview is PhotoPreviewState.Ready) {
                                            Image(preview.bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop)
                                        } else Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(24.dp))
                                        if (isDefault) Surface(Modifier.align(Alignment.TopEnd).padding(4.dp),
                                            color = colors.primary, contentColor = colors.onPrimary, shape = MaterialTheme.shapes.extraLarge) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(3.dp).size(12.dp))
                                        }
                                    }
                                }
                                Text(option.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    item(key = "add-color") {
                        Surface(Modifier.width(cardWidth).heightIn(min = minCardHeight)
                            .clickable(enabled = canAddColor, role = Role.Button, onClick = onAddColor),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Text(appText(Res.string.catalog_editor_add_color), style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SellingTemplateButton(
    enabled: Boolean, active: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TextButton(onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.textButtonColors(containerColor = if (active) colors.primary else colors.surfaceContainerLow,
            contentColor = if (active) colors.onPrimary else colors.onSurface), content = content)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SellingGroupEditor(
    value: SellingGroupDraft,
    enabled: Boolean,
    preparationOnly: Boolean,
    allowsPreparation: Boolean,
    allowsMeasurement: Boolean,
    allowsSizeColor: Boolean,
    savedType: String?,
    onChoosePhoto: ((String) -> Unit)?,
    pairedPrices: Boolean,
    modifier: Modifier = Modifier,
    onEdit: (SellingGroupDraft) -> Unit,
    onRemove: () -> Unit,
) {
    val group = value.group
    val choices = value.choices
    val singleChoice = group.type in oneChoiceTypes
    val measured = group.type == "MEASURE"
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SellingTextField(group.name, { onEdit(value.copy(group = group.copy(name = it))) },
            appText(Res.string.catalog_editor_food_group_name), enabled, Modifier.fillMaxWidth(),
            Res.string.selling_group_name_invalid.takeUnless { group.name.sellingLabelValid(120) })
        if (!preparationOnly || !value.isPreparation || (savedType != null && savedType != PREPARATION)) {
            FlowRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sellingGroupTypes.filter { (type, _) ->
                    type == savedType || when {
                        preparationOnly -> type == PREPARATION
                        type == PREPARATION -> allowsPreparation
                        type == "MEASURE" -> allowsMeasurement
                        type == "SIZE" || type == "COLOR" -> allowsSizeColor
                        else -> true
                    }
                }.forEach { (type, resource) ->
                    val selected = group.type == type
                    FilterChip(selected = selected, enabled = enabled,
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary, selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary),
                        leadingIcon = if (selected) {{ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }} else null,
                        label = { Text(appText(resource)) }, onClick = {
                            if (type != group.type) onEdit(value.withType(type))
                        })
                }
            }
        }
        if (singleChoice) {
            Text(appText(Res.string.selling_one_choice), style = MaterialTheme.typography.bodySmall)
            if (group.type == "SIZE" && choices.any { it.option.label.isNotBlank() }) {
                Text(appText(Res.string.catalog_editor_size_overview), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.filter { it.option.label.isNotBlank() }.forEach { choice ->
                        val option = choice.option
                        val availability = appText(if (option.available) Res.string.catalog_available else Res.string.catalog_editor_size_unavailable)
                        Surface(shape = MaterialTheme.shapes.small,
                            color = if (option.available) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Text("${option.label} · $availability", style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }
                }
            }
            SellingCheckbox(Res.string.selling_group_active, group.active, enabled) {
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
            FlowRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                measurementUnits.keys.forEach { code ->
                    val label = sellingUnitName(code).orEmpty()
                    FilterChip(selected = group.unit == code, enabled = enabled, label = { Text(label) },
                        onClick = { onEdit(value.withMeasurementUnit(code)) })
                }
            }
            if (unit == null) VendorInlineError(appText(Res.string.selling_unit_required))
            else Text(appText(Res.string.selling_unit_price_hint).replace("{unit}", unit),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        choices.forEachIndexed { index, choice ->
            key(choice.key) {
                SellingChoiceEditor(choice, measured, group.unit, value.isPreparation, enabled, pairedPrices,
                    onEdit = { onEdit(value.copy(choices = choices.replacing(index, it))) },
                    onRemove = { onEdit(value.copy(choices = choices.filterIndexed { position, _ -> position != index })) })
                if (onChoosePhoto != null) {
                    val showsAssignedPhoto = !choice.option.clearPhoto &&
                        (choice.option.catalogImageId != null || choice.option.imageUrl != null)
                    TextButton(onClick = { onChoosePhoto(choice.key) }, enabled = enabled) {
                        Text(appText(if (showsAssignedPhoto) Res.string.selling_variant_change_photo else Res.string.selling_variant_choose_photo))
                    }
                }
            }
        }
        if (choices.isEmpty()) VendorInlineError(appText(Res.string.selling_choice_required))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(enabled = enabled && choices.size < 50, onClick = {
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
    pairedPrices: Boolean,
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
        } else if (!pairedPrices) {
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

private fun applyVariantPhotoSelection(
    draft: SellingOptionsDraft,
    choiceKey: String,
    photo: CatalogGalleryImage?,
    onUpdate: (SellingOptionsDraft) -> Unit,
) {
    val association = photo?.let { if (it.id == "primary") "primary" else it.catalogImageId }
    onUpdate(draft.copy(groups = draft.groups.map { group ->
        if (group.group.type != "COLOR") group else group.copy(choices = group.choices.map { choice ->
            if (choice.key != choiceKey) choice else choice.copy(option = choice.option.copy(
                catalogImageId = association, imageUrl = photo?.publicUrl, clearPhoto = photo == null,
            ))
        })
    }))
}
