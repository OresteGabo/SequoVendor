package dev.orestegabo.sequovendor.feature.settings

import sequovendor.shared.generated.resources.*

internal fun catalogCategoryLabel(key: String, language: AppLanguage, serverTitle: String? = null): String {
    val label = when (key.trim().lowercase()) {
        "food" -> Res.string.first_shop_category_food
        "grocery" -> Res.string.first_shop_category_grocery
        "fashion" -> Res.string.first_shop_category_fashion
        "footwear" -> Res.string.catalog_wizard_shoes
        "accessories" -> Res.string.catalog_category_accessories
        "electronics" -> Res.string.first_shop_category_electronics
        "pharmacy" -> Res.string.first_shop_category_pharmacy
        "home" -> Res.string.first_shop_category_home
        "beauty" -> Res.string.catalog_essentials_care
        "baby" -> Res.string.catalog_essentials_baby
        else -> null
    }
    return label?.let { appText(it, language) }
        ?: serverTitle?.takeIf(String::isNotBlank)
        ?: key.replaceFirstChar { it.titlecase() }
}

internal fun catalogSubcategoryLabel(category: String?, subcategory: String, language: AppLanguage): String {
    val type = subcategory.trim().lowercase()
    val label = when (category?.trim()?.lowercase()) {
        "food", "grocery" -> when (type) {
            "beverages", "boissons" -> Res.string.catalog_wizard_beverages
            "produce" -> Res.string.catalog_subcategory_produce
            "pantry" -> Res.string.catalog_subcategory_pantry
            else -> null
        }
        "fashion", "footwear" -> when (type) {
            "clothes", "clothing", "vêtements" -> Res.string.catalog_wizard_clothing
            "footwear", "shoes", "chaussures" -> Res.string.catalog_wizard_shoes
            else -> null
        }
        "electronics" -> when (type) {
            "laptop", "laptops" -> Res.string.catalog_subcategory_laptops
            "phones" -> Res.string.catalog_subcategory_phones
            else -> null
        }
        "pharmacy" -> Res.string.catalog_subcategory_care.takeIf { type == "care" }
        else -> null
    }
    return label?.let { appText(it, language) } ?: subcategory
}

internal fun catalogCategorySummary(
    category: String?,
    subcategory: String?,
    language: AppLanguage,
    serverTitle: String? = null,
): String = listOfNotNull(
    category?.takeIf(String::isNotBlank)?.let { catalogCategoryLabel(it, language, serverTitle) },
    subcategory?.takeIf(String::isNotBlank)?.let { catalogSubcategoryLabel(category, it, language) },
).distinct().joinToString(" · ")
