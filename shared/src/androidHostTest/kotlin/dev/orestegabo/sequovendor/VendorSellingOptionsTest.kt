package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.*
import dev.orestegabo.sequovendor.model.*
import dev.orestegabo.sequovendor.ui.catalog.catalogSellingMeasureUnits
import dev.orestegabo.sequovendor.ui.catalog.validMeasureAmount
import dev.orestegabo.sequovendor.ui.catalog.validSellingGroups
import dev.orestegabo.sequovendor.ui.catalog.validSellingMeasurePolicy
import kotlinx.serialization.json.Json
import kotlin.test.*

class VendorSellingOptionsTest {
    @Test fun categoryAndCapacityControlTheMeasuredPricingUnits() {
        val grocery = CatalogProduct("tea", "Tea", category = "grocery")
        val fabric = CatalogProduct("fabric", "Fabric", category = "fashion")
        val shoes = fabric.copy(subcategory = "Sandales")
        val water = grocery.copy(packageVolumeMl = 1_500)

        assertTrue(catalogSellingMeasureUnits(grocery).containsAll(listOf("KG", "L", "ML")))
        assertTrue("M" in catalogSellingMeasureUnits(fabric))
        assertFalse("ML" in catalogSellingMeasureUnits(fabric))
        assertFalse("L" in catalogSellingMeasureUnits(fabric))
        assertTrue(catalogSellingMeasureUnits(shoes).isEmpty())
        assertTrue(catalogSellingMeasureUnits(water).isEmpty())
    }

    @Test fun incompatibleLegacyMeasureCanBePreservedOrDeliberatelyCorrected() {
        val legacy = CatalogFoodOptionGroup("volume", "Volume", required = true, type = "MEASURE", unit = "L",
            options = listOf(CatalogFoodOption("litre", "1 L", measureAmount = "1")))
        val allowedUnits = catalogSellingMeasureUnits(CatalogProduct("fabric", "Fabric", category = "fashion"))
        val saved = listOf(legacy)

        assertTrue(validSellingMeasurePolicy(saved, saved, allowedUnits))
        assertTrue(validSellingMeasurePolicy(emptyList(), saved, allowedUnits))
        assertTrue(validSellingMeasurePolicy(listOf(legacy.copy(active = false)), saved, allowedUnits))
        assertTrue(validSellingMeasurePolicy(listOf(legacy.copy(unit = "M")), saved, allowedUnits))
        assertFalse(validSellingMeasurePolicy(listOf(legacy.copy(name = "Changed")), saved, allowedUnits))
        assertFalse(validSellingMeasurePolicy(saved, emptyList(), allowedUnits))
    }

    @Test fun validatesMeasurementScaleAndRequiredVariantChoices() {
        for (amount in listOf("0.5", "1", "1.25", "0.001", "1000")) assertTrue(validMeasureAmount(amount))
        for (amount in listOf(null, "", "0", "-1", "0.0001", "1001", "1e2")) assertFalse(validMeasureAmount(amount))
        val group = CatalogFoodOptionGroup("weight", "Weight", required = true, minSelections = 1, maxSelections = 1,
            type = "MEASURE", unit = "KG", options = listOf(CatalogFoodOption("half", "0.5 kg", measureAmount = "0.5")))
        assertTrue(validSellingGroups(listOf(group)))
        assertFalse(validSellingGroups(listOf(group.copy(unit = null))))
        assertFalse(validSellingGroups(listOf(group, group.copy(id = "another"))))
        assertFalse(validSellingGroups(listOf(group.copy(minSelections = 0))))
    }
    @Test fun catalogRoundTripRetainsTypeUnitAmountAndAvailability() {
        val group = Json { ignoreUnknownKeys = true }.decodeFromString<CatalogOptionGroupDto>(
            """{"id":"weight","name":"Weight","type":"MEASURE","unit":"KG","minChoices":1,"maxChoices":1,"options":[{"id":"half","name":"Half kilo","measureAmount":"0.5","active":false}]}""")
        val saved = listOf(group.toDomain()).toOptionsRequest().groups.single()
        assertEquals("MEASURE", saved.type)
        assertEquals("KG", saved.unit)
        assertEquals("0.5", saved.options.single().measureAmount)
        assertFalse(saved.options.single().active)
    }

    @Test fun preparationGroupsKeepExactBoundsAndSoldOutChoicesOnSave() {
        val extras = CatalogFoodOptionGroup(
            id = "extras", name = "Suppléments", required = true, minSelections = 2, maxSelections = 3,
            options = listOf(
                CatalogFoodOption("plantain", "Plantain", priceDeltaCfa = 300),
                CatalogFoodOption("egg", "Œuf", priceDeltaCfa = 200),
                CatalogFoodOption("avocado", "Avocat", priceDeltaCfa = 250, available = false),
            ),
        )
        assertTrue(validSellingGroups(listOf(extras)))
        assertFalse(validSellingGroups(listOf(extras.copy(minSelections = 4))))
        val saved = listOf(extras).toOptionsRequest(7).groups.single()
        assertEquals(2, saved.minChoices)
        assertEquals(3, saved.maxChoices)
        assertEquals(listOf("plantain", "egg", "avocado"), saved.options.map { it.id })
        assertEquals(300, saved.options.first().priceDeltaCfa)
        assertFalse(saved.options.last().active)
    }
}
