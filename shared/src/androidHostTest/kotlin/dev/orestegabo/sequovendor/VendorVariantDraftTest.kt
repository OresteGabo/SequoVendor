package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogProductDto
import dev.orestegabo.sequovendor.core.catalog.toDomain
import dev.orestegabo.sequovendor.core.catalog.toOptionsRequest
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.ui.catalog.VariantAxisOption
import dev.orestegabo.sequovendor.ui.catalog.VariantDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VendorVariantDraftTest {
    private val sizes = listOf(VariantAxisOption("s-small", "S", 0), VariantAxisOption("s-medium", "M", 200))
    private val colors = listOf(
        VariantAxisOption("c-cream", "Cream", 0),
        VariantAxisOption("c-blue", "Blue", 50),
        VariantAxisOption("c-green", "Green", 0),
    )

    @Test
    fun keepsCombinationDetailsAfterRenamingAndSupportsTheCoverAsDefault() {
        val draft = VariantDraft(defaultColorKey = "c-cream").enable(sizes, colors)
        val blueMedium = draft.pairs.single { it.colorKey == "c-blue" && it.sizeKey == "s-medium" }
        val edited = draft.put(blueMedium.copy(priceDifference = "-50", available = false))
        val renamed = colors.map { if (it.key == "c-blue") it.copy(label = "Indigo") else it }
        val request = edited.toRequest(sizes, renamed)
        assertEquals(6, request.combinations.size)
        assertEquals("Cream", request.defaultColorOptionName)
        val unavailable = request.combinations.single { it.colorOptionName == "Indigo" && it.sizeOptionName == "M" }
        assertFalse(unavailable.available)
        assertEquals(-50, unavailable.priceDeltaCfa)
        assertTrue(request.enforceCombinations)
        assertEquals(200, request.combinations.single { it.colorOptionName == "Cream" && it.sizeOptionName == "M" }.priceDeltaCfa)
    }

    @Test
    fun keepsExistingPhotoAssociationsAndSendsACompatibleNamedMatrix() {
        val product = defaultNetworkJson.decodeFromString<CatalogProductDto>(
            """{"id":"shirt","name":"Shirt","customizations":[
                {"id":"sizes","name":"Size","type":"SIZE","options":[{"id":"s-small","name":"S"}]},
                {"id":"colors","name":"Color","type":"COLOR","options":[{"id":"c-cream","name":"Cream","catalogImageId":"primary","imageUrl":"/api/catalog/products/shirt/image"}]}
                ],"variantMatrix":{"defaultColorOptionId":"c-cream","combinations":[{"sizeOptionId":"s-small","colorOptionId":"c-cream","available":true,"priceDeltaCfa":50}],"enforceCombinations":true}}
            """.trimIndent(),
        ).toDomain()
        val request = VariantDraft.from(product.variantMatrix).toRequest(sizes, colors)
        assertTrue(request.matches(product))
        val payload = product.foodOptionGroups.toOptionsRequest(expectedRevision = 3, variantMatrix = request)
        val savedColor = payload.groups.single { it.type == "COLOR" }.options.single()
        assertEquals("primary", savedColor.catalogImageId)
        assertEquals(null, savedColor.imageUrl)
        assertEquals("Cream", payload.variantMatrix?.defaultColorOptionName)
        assertEquals("S", payload.variantMatrix?.combinations?.single()?.sizeOptionName)
    }
}
