package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogProductDto
import dev.orestegabo.sequovendor.core.catalog.CatalogProductReference
import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraft
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDrafts
import dev.orestegabo.sequovendor.core.catalog.catalogDraftSubtype
import dev.orestegabo.sequovendor.core.catalog.catalogDraftVariantGroups
import dev.orestegabo.sequovendor.core.catalog.catalogDraftVariantInput
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeInput
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeMl
import dev.orestegabo.sequovendor.core.catalog.catalogProductCapabilities
import dev.orestegabo.sequovendor.core.catalog.compatibleWith
import dev.orestegabo.sequovendor.core.catalog.confirmedBy
import dev.orestegabo.sequovendor.core.catalog.knownSubtype
import dev.orestegabo.sequovendor.core.catalog.parseCatalogDraftVariantInput
import dev.orestegabo.sequovendor.core.catalog.toDomain
import dev.orestegabo.sequovendor.core.catalog.toManageCatalogProductRequest
import dev.orestegabo.sequovendor.core.catalog.toPatchCatalogProductRequest
import dev.orestegabo.sequovendor.core.catalog.usesAutomaticClothingDeliveryWeight
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.model.CatalogDraftStep
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.model.CatalogVolumeUnit
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class VendorCatalogDraftFieldsTest {
    private val water = CatalogProductReference("ref-water", "Eau", "grocery")

    @Test
    fun featuredReferenceKeepsWaterInGroceryAndShoesUseFashionVariants() {
        assertTrue(water.compatibleWith(" Grocery "))
        assertFalse(water.compatibleWith("fashion"))

        val waterFields = catalogProductCapabilities("grocery", null, water)
        assertTrue(waterFields.allowsPackagedVolume)
        assertFalse(waterFields.allowsSizes)
        assertFalse(waterFields.allowsColors)

        val shoeFields = catalogProductCapabilities("fashion", "Chaussures", null)
        assertFalse(shoeFields.allowsPackagedVolume)
        assertTrue(shoeFields.allowsSizes)
        assertTrue(shoeFields.sizesAreForShoes)
        assertTrue(shoeFields.allowsColors)

        assertTrue(catalogProductCapabilities("food", "Boissons", null).allowsPackagedVolume)
        assertFalse(catalogProductCapabilities("grocery", "Pantry", null).allowsPackagedVolume)
        assertFalse(catalogProductCapabilities("fashion", "Accessories", null).sizesAreForShoes)
    }

    @Test
    fun referenceSubcategoryUsesServerMetadataAndKeepsReviewedFallbacks() {
        val reference = defaultNetworkJson.decodeFromString(
            CatalogProductReference.serializer(),
            """{"id":"ref-shirt","name":"Chemise","category":"fashion","suggestedSubcategory":"  Clothing  "}""",
        )
        assertEquals("Clothing", reference.knownSubtype())
        assertEquals("Vêtements enfants", reference.copy(suggestedSubcategory = "Vêtements enfants").knownSubtype())
        assertEquals("Clothing", reference.copy(suggestedSubcategory = null).knownSubtype())
        assertEquals("Clothing", CatalogProductReference("ref-custom-shirt", "Chemise coton", "fashion").knownSubtype())
        assertNull(CatalogProductReference("ref-custom-unknown", "Chemise de présentation", "fashion").knownSubtype())
        assertNull(CatalogProductReference("ref-other-category", "Chemise coton", "home").knownSubtype())
        assertEquals("Beverages", water.knownSubtype())
        assertEquals("Shoes", CatalogProductReference("ref-sneakers", "Baskets", "fashion").knownSubtype())
    }

    @Test
    fun automaticDeliveryWeightAppliesOnlyToOrdinaryClothingWithoutRecordedWeight() {
        val trousers = CatalogProduct(
            id = "trousers", name = "Pantalon droit", category = "fashion",
            productReference = CatalogProductReference("ref-trousers", "Pantalon", "fashion"),
        )
        val manuallyClassified = trousers.copy(productReference = null)
        assertTrue(trousers.usesAutomaticClothingDeliveryWeight())
        assertTrue(manuallyClassified.copy(subcategory = "Vêtements adultes").usesAutomaticClothingDeliveryWeight())
        assertTrue(manuallyClassified.copy(subcategory = "Vetements faciles a enfiler").usesAutomaticClothingDeliveryWeight())
        assertTrue(manuallyClassified.copy(subcategory = "T-shirts", packQuantity = 1).usesAutomaticClothingDeliveryWeight())
        assertFalse(manuallyClassified.usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(subcategory = "Tissus").usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(category = "footwear").usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(bulky = true).usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(unitDeliveryWeightGrams = 750).usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(productLibraryItemId = "pack").usesAutomaticClothingDeliveryWeight())
        assertFalse(trousers.copy(packQuantity = 2).usesAutomaticClothingDeliveryWeight())
        val measure = CatalogFoodOptionGroup(id = "measure", name = "Poids", type = "MEASURE", unit = "KG")
        assertFalse(trousers.copy(foodOptionGroups = listOf(measure)).usesAutomaticClothingDeliveryWeight())
        assertTrue(trousers.copy(foodOptionGroups = listOf(measure.copy(active = false))).usesAutomaticClothingDeliveryWeight())
        val customReference = CatalogProductReference("ref-custom-trousers", "Pantalon à taille élastique", "fashion")
        assertEquals("Clothing", customReference.knownSubtype())
        assertFalse(trousers.copy(productReference = customReference).usesAutomaticClothingDeliveryWeight())
        assertTrue(trousers.copy(productReference = customReference, subcategory = customReference.knownSubtype())
            .usesAutomaticClothingDeliveryWeight())
    }

    @Test
    fun recalledDraftFillsCompatibleBlankSubtypeAndKeepsExistingClassification() {
        val shirt = CatalogProductReference("ref-shirt", "Chemise", "fashion")
        assertEquals("Clothing", catalogDraftSubtype("fashion", "", shirt))
        assertEquals("Vetements adultes", catalogDraftSubtype("fashion", "Vetements adultes", shirt))
        assertEquals("", catalogDraftSubtype("home", "", shirt))
        assertEquals("", catalogDraftSubtype("fashion", "", null))
    }

    @Test
    fun packageVolumeConvertsExactlyAndDoesNotMutateShippingWeight() {
        assertEquals(1500, catalogPackageVolumeMl("1,5", CatalogVolumeUnit.L))
        assertEquals(1, catalogPackageVolumeMl("0.001", CatalogVolumeUnit.L))
        assertEquals(500, catalogPackageVolumeMl("500", CatalogVolumeUnit.ML))
        assertEquals("1.5", catalogPackageVolumeInput(1500, CatalogVolumeUnit.L))
        assertEquals("500", catalogPackageVolumeInput(500, CatalogVolumeUnit.ML))
        assertNull(catalogPackageVolumeMl("2e2", CatalogVolumeUnit.ML))
        assertNull(catalogPackageVolumeMl("3.5", CatalogVolumeUnit.ML))
        assertNull(catalogPackageVolumeMl("0.0001", CatalogVolumeUnit.L))
        assertNull(catalogPackageVolumeMl("0", CatalogVolumeUnit.ML))
        assertNull(catalogPackageVolumeMl("9999999999", CatalogVolumeUnit.L))

        val offer = CatalogProduct(
            id = "local-water", name = "Eau 1,5 L", category = "grocery", productReference = water,
            packageVolumeMl = 1500, unitDeliveryWeightGrams = 1800, revision = 4,
        )
        val create = offer.toManageCatalogProductRequest("shop-a")
        assertEquals(1500, create.packageVolumeMl)
        assertEquals(1800, create.unitDeliveryWeightGrams)
        assertNull(create.options)
        val edit = offer.copy(packageVolumeMl = null, packageVolumeCleared = true).toPatchCatalogProductRequest()
        assertTrue("packageVolumeMl" in edit.clearFields)
        assertEquals(1800, edit.unitDeliveryWeightGrams)
        assertTrue(edit.confirmedBy(offer.copy(packageVolumeMl = null, revision = 5)))
        assertFalse(edit.confirmedBy(offer.copy(revision = 5)))
    }

    @Test
    fun simpleVariantsPreserveOtherGroupsAndWireShoeOptionsWithCreate() {
        val notes = CatalogFoodOptionGroup(
            id = "", name = "Packaging", options = listOf(CatalogFoodOption("", "Gift wrap")),
        )
        val navy = CatalogFoodOption("option-navy", "Navy", priceDeltaCfa = 500, available = false)
        val palette = CatalogFoodOptionGroup("palette", "Color", required = true, type = "COLOR", options = listOf(navy))
        assertEquals("Navy", catalogDraftVariantInput(listOf(notes, palette), "COLOR"))

        val groups = catalogDraftVariantGroups(
            listOf(notes, palette),
            sizes = parseCatalogDraftVariantInput("38, 40\n42, 38 "),
            colors = parseCatalogDraftVariantInput("Navy, Black"),
            sizeGroupName = "Shoe size",
            colorGroupName = "Color",
        )
        assertEquals(notes, groups[0])
        assertEquals(navy, groups[1].options.first())
        assertEquals(listOf("38", "40", "42"), groups[2].options.map { it.label })
        assertNull(parseCatalogDraftVariantInput("Z".repeat(141)))
        assertNull(parseCatalogDraftVariantInput((1..51).joinToString(",")))
        val offer = CatalogProduct(
            id = "local-shoes", name = "Sandals", category = "fashion", subcategory = "Shoes",
            foodOptionGroups = groups,
        )
        val creation = offer.toManageCatalogProductRequest("shop-a")
        val wire = requireNotNull(creation.options)
        val sizes = wire.single { it.type == "SIZE" }
        assertEquals(1, sizes.minChoices)
        assertEquals(1, sizes.maxChoices)
        assertEquals(listOf("38", "40", "42"), sizes.options.map { it.name })
        assertTrue(sizes.options.all { it.id == null })
        assertNull(creation.packageVolumeMl)

        assertEquals(listOf(notes, palette), catalogDraftVariantGroups(
            groups, sizes = emptyList(), colors = listOf("Navy"), sizeGroupName = "Shoe size", colorGroupName = "Color",
        ))
    }

    @Test
    fun oldDraftsDefaultToBasicsAndEditedProgressAndVolumeSurviveReload() = runBlocking {
        val scope = VendorCatalogDraftScope("fixture", "owner-a", "shop-a")
        val storage = InMemoryVendorCatalogDraftStore()
        storage.write(scope, """[{"product":{"id":"local-old","name":"Old draft","merchantId":"shop-a","status":"DRAFT","syncState":"LOCAL_DRAFT"}}]""")
        val drafts = VendorCatalogDrafts(storage, scope)
        assertIs<ApiResult.Success<Unit>>(drafts.load())
        val old = drafts.list(scope.merchantId).single().product
        assertEquals(CatalogDraftStep.BASICS, old.draftEditorStep)
        assertEquals("", old.draftPackageVolumeAmount)
        assertNull(old.packageVolumeMl)

        val updated = old.copy(
            name = "Cristaline", category = "grocery", productReference = water,
            packageVolumeMl = 1500, draftPackageVolumeAmount = "1,5", draftPackageVolumeUnit = CatalogVolumeUnit.L,
            draftEditorStep = CatalogDraftStep.DELIVERY,
        )
        assertIs<ApiResult.Success<Unit>>(drafts.put(VendorCatalogDraft(updated)))
        val reloaded = VendorCatalogDrafts(storage, scope)
        assertIs<ApiResult.Success<Unit>>(reloaded.load())
        assertEquals(updated, reloaded.list(scope.merchantId).single().product)
        val neverExposed = VendorCatalogDrafts(storage, scope.copy(merchantId = "shop-z"))
        assertIs<ApiResult.Success<Unit>>(neverExposed.load())
        assertTrue(neverExposed.list("shop-z").isEmpty())
    }

    @Test
    fun atomicVariantCreateRetriesTheSamePayloadAfterAResponseIsLost(): Unit = runBlocking {
        val scope = VendorCatalogDraftScope("fixture", "owner-a", "shop-a")
        val storage = InMemoryVendorCatalogDraftStore()
        val requests = mutableListOf<String>()
        val headers = headersOf(HttpHeaders.ContentType, "application/json")
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
            requests += (request.body as TextContent).text
            if (requests.size == 1) respond("{}", HttpStatusCode.ServiceUnavailable, headers)
            else respond("""{"id":"server-shoe","merchantId":"shop-a","name":"Sandals","status":"INACTIVE","revision":0}""", HttpStatusCode.OK, headers)
        }
        val url = "https://catalog.sequoservice.test"
        createSequoVendorHttpClient(url, engine = engine).use { http ->
            fun repository() = NetworkVendorCatalogRepository(CatalogApiClient(url, http), VendorCatalogDrafts(storage, scope))
            val local = CatalogProduct(
                id = "local-product-shoe",
                name = "Sandals",
                category = "fashion",
                subcategory = "Shoes",
                status = CatalogProductStatus.INACTIVE,
                priceCfa = 3500,
                foodOptionGroups = catalogDraftVariantGroups(
                    emptyList(), sizes = listOf("38", "40"), colors = listOf("Navy"),
                    sizeGroupName = "Shoe size", colorGroupName = "Color",
                ),
                draftEditorStep = CatalogDraftStep.DELIVERY,
            )
            assertIs<ApiResult.Failure>(repository().saveProduct(scope.merchantId, local))
            val restored = repository()
            assertIs<ApiResult.Success<Unit>>(restored.loadDrafts(scope.merchantId))
            val pending = restored.localDrafts(scope.merchantId).single()
            assertTrue(pending.pendingCreate)
            assertEquals(local.foodOptionGroups, pending.foodOptionGroups)
            assertIs<ApiResult.Success<*>>(restored.retryCreate(scope.merchantId, pending.id))
            assertEquals(2, requests.size)
            assertEquals(requests.first(), requests.last())
            val payload = defaultNetworkJson.parseToJsonElement(requests.first()).jsonObject
            assertEquals(local.id, payload.getValue("idempotencyKey").jsonPrimitive.content)
            assertEquals(listOf("SIZE", "COLOR"), payload.getValue("options").jsonArray.map {
                it.jsonObject.getValue("type").jsonPrimitive.content
            })
            assertNull(payload["packageVolumeMl"])
            assertTrue(restored.localDrafts(scope.merchantId).isEmpty())
        }
    }

    @Test
    fun oldServerOffersDecodeAndCapacityOnlyAppearsWhenSupplied() {
        val base = """{"id":"server-a","merchantId":"shop-a","name":"Eau", "status":"ACTIVE" """
        val old = defaultNetworkJson.decodeFromString<CatalogProductDto>("$base}").toDomain()
        assertEquals(CatalogProductStatus.ACTIVE, old.status)
        assertEquals(CatalogProductSyncState.SERVER_SYNCED, old.syncState)
        assertNull(old.packageVolumeMl)
        val modern = defaultNetworkJson.decodeFromString<CatalogProductDto>("$base,\"packageVolumeMl\":500}").toDomain()
        assertEquals(500, modern.packageVolumeMl)
    }
}
