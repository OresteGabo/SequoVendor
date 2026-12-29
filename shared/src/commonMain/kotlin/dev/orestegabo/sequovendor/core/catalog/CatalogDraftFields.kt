package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogVolumeUnit

private val volumePattern = Regex("[0-9]{1,10}([.,][0-9]{1,3})?")
private val beverageSubcategories = setOf("beverages", "beverage", "drinks", "drink", "boissons", "boisson", "water", "eau")
private val footwearSubcategories = setOf("footwear", "shoes", "shoe", "chaussures", "chaussure", "sneakers", "baskets", "sandals", "sandales")
private val footwearReferences = setOf("ref-sneakers", "ref-sandals")
private val clothingReferences = setOf("ref-shirt", "ref-tshirt", "ref-jeans", "ref-dress", "ref-trousers")
private val knownClothingNames = setOf(
    "chemise coton", "chemise en coton", "chemise en lin", "chemise manches longues", "chemise a manches longues",
    "pantalon", "pantalon droit", "pantalon enfant", "pantalon chino sable", "pantalon cargo olive",
    "pantalon a taille elastique", "pantalon de jogging ado",
)
private val clothingSubcategories = setOf(
    "clothing", "clothes", "vetements", "vetements adultes", "vetements enfants", "vetements faciles a enfiler",
    "chemises", "pantalons", "robes", "t-shirts", "t shirts",
)
private const val MaxVariantChoices = 50
private const val MaxVariantLabelLength = 140

internal fun CatalogProductReference.compatibleWith(category: String?): Boolean =
    category.isNullOrBlank() || this.category.equals(category.trim(), ignoreCase = true)

internal fun CatalogProductReference.knownSubtype(): String? {
    suggestedSubcategory?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    return when {
        id == "ref-water" -> "Beverages"
        id in footwearReferences -> "Shoes"
        category.equals("fashion", ignoreCase = true) &&
            (id in clothingReferences || name.trim().searchKey() in knownClothingNames) -> "Clothing"
        else -> null
    }
}

internal fun catalogDraftSubtype(category: String, savedSubtype: String, reference: CatalogProductReference?): String =
    savedSubtype.ifBlank {
        reference?.takeIf { it.category.equals(category.trim(), ignoreCase = true) }?.knownSubtype().orEmpty()
    }

internal fun CatalogProduct.usesAutomaticClothingDeliveryWeight(
    category: String? = this.category,
    subcategory: String? = this.subcategory,
    reference: CatalogProductReference? = productReference,
    bulky: Boolean = this.bulky,
    linkedPack: Boolean = productLibraryItemId != null,
): Boolean {
    if (!"fashion".equals(category?.trim(), ignoreCase = true) || bulky || linkedPack ||
        unitDeliveryWeightGrams != null || (packQuantity.takeUnless { packQuantityCleared } ?: 1) != 1 ||
        foodOptionGroups.any { it.active && it.type.equals("MEASURE", ignoreCase = true) }
    ) return false
    val savedType = subcategory?.trim().orEmpty()
    if (savedType.isNotEmpty()) return savedType.searchKey() in clothingSubcategories
    return reference != null && reference.category.equals("fashion", ignoreCase = true) && reference.id in clothingReferences
}

internal data class CatalogProductCapabilities(
    val allowsPackagedVolume: Boolean,
    val allowsSizes: Boolean,
    val allowsColors: Boolean,
    val sizesAreForShoes: Boolean,
)

internal fun catalogProductCapabilities(
    category: String?,
    subcategory: String?,
    reference: CatalogProductReference?,
): CatalogProductCapabilities {
    val key = (reference?.category ?: category)?.trim()?.lowercase()
    val subcategoryKey = subcategory?.trim()?.lowercase()
    val isFashion = key == "fashion"
    val isBeverage = reference?.id == "ref-water" ||
        (key == "food" || key == "grocery") && subcategoryKey in beverageSubcategories
    return CatalogProductCapabilities(
        allowsPackagedVolume = isBeverage,
        allowsSizes = isFashion,
        allowsColors = isFashion,
        sizesAreForShoes = isFashion && (subcategoryKey in footwearSubcategories || reference?.id in footwearReferences),
    )
}

/** A bottle's quantity is stored in whole mL and is independent of the delivery weight. */
internal fun catalogPackageVolumeMl(amount: String, unit: CatalogVolumeUnit): Int? {
    val clean = amount.trim().replace(',', '.')
    if (!volumePattern.matches(clean)) return null
    val whole = clean.substringBefore('.').toLongOrNull() ?: return null
    val fraction = clean.substringAfter('.', missingDelimiterValue = "")
    val result = when (unit) {
        CatalogVolumeUnit.ML -> if (fraction.isEmpty()) whole else return null
        CatalogVolumeUnit.L -> whole * 1_000 + fraction.padEnd(3, '0').toLong()
    }
    return result.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt()
}

internal fun catalogPackageVolumeInput(mL: Int?, unit: CatalogVolumeUnit): String {
    if (mL == null) return ""
    if (unit == CatalogVolumeUnit.ML) return mL.toString()
    val fractionalLitres = (mL % 1_000).toString().padStart(3, '0').trimEnd('0')
    val litres = (mL / 1_000).toString()
    return if (fractionalLitres.isEmpty()) litres else "$litres.$fractionalLitres"
}

internal fun catalogDraftVariantInput(groups: List<CatalogFoodOptionGroup>, type: String): String =
    groups.firstOrNull { it.type == type }?.options.orEmpty().joinToString(", ") { it.label }

internal fun parseCatalogDraftVariantInput(text: String): List<String>? {
    val labels = text.split(',', '\n').map(String::trim).filter(String::isNotEmpty)
    if (labels.any { it.length > MaxVariantLabelLength || it.any(Char::isISOControl) }) return null
    val distinct = labels.distinctBy(String::lowercase)
    return distinct.takeIf { it.size <= MaxVariantChoices }
}

/** Update only the simple size/color groups offered by this form. Null keeps a group as-is. */
internal fun catalogDraftVariantGroups(
    original: List<CatalogFoodOptionGroup>,
    sizes: List<String>?,
    colors: List<String>?,
    sizeGroupName: String,
    colorGroupName: String,
): List<CatalogFoodOptionGroup> = original.toMutableList().apply {
    updateDraftVariant("SIZE", sizes, sizeGroupName)
    updateDraftVariant("COLOR", colors, colorGroupName)
}

private fun MutableList<CatalogFoodOptionGroup>.updateDraftVariant(
    type: String,
    labels: List<String>?,
    title: String,
) {
    if (labels == null) return
    val index = indexOfFirst { it.type == type }
    val existing = getOrNull(index)
    if (existing?.options?.map { it.label } == labels) return
    if (labels.isEmpty()) {
        if (existing != null) removeAt(index)
        return
    }
    val existingOptions = existing?.options.orEmpty().associateBy { it.label.lowercase() }
    val options = labels.map { label ->
        existingOptions[label.lowercase()]?.copy(label = label) ?: CatalogFoodOption(id = "", label = label)
    }
    if (existing == null) {
        add(CatalogFoodOptionGroup(id = "", name = title, required = true, type = type, options = options))
    } else {
        this[index] = existing.copy(options = options)
    }
}
