package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.VendorPaidOrderOption
import dev.orestegabo.sequovendor.ui.orders.OrderMeasurement
import dev.orestegabo.sequovendor.ui.orders.measurement
import dev.orestegabo.sequovendor.ui.orders.optionGroups
import dev.orestegabo.sequovendor.ui.orders.spokenTitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorOrderLinePresentationTest {
    private val paidLine = VendorOrderLine(id = "line-1", productName = "Plantain", quantity = 2, unitPriceCfa = 1500)

    @Test
    fun spokenQuantityAndUnitsUseTheSelectedLanguage() {
        assertEquals("Plantain, quantité 2", paidLine.spokenTitle(AppLanguage.French))
        assertEquals("Plantain, quantity 2", paidLine.spokenTitle(AppLanguage.English))

        val measured = paidLine.copy(measurementAmount = "1.25", measurementUnit = "KG")
        val french = measured.measurement(AppLanguage.French)
        assertEquals(OrderMeasurement("1,25 kg", "1,25 kilogramme"), french)
        assertEquals(OrderMeasurement("1.25 kg", "1.25 kilograms"), measured.measurement(AppLanguage.English))
        assertTrue(french?.matches("1.25 kg") == true)
        assertFalse(french?.matches("1,50 kg") == true)
        assertNull(measured.copy(measurementUnit = "UNKNOWN").measurement(AppLanguage.French))
    }

    @Test
    fun longPaidOptionsKeepOrderAndGroupLabelsWhileDuplicateMeasurementsAreOmitted() {
        val extras = List(12) { "Paid extra ${it + 1}" }
        val measured = paidLine.copy(
            measurementAmount = "0.5",
            measurementUnit = "KG",
            selectedOptions = listOf(
                VendorPaidOrderOption("MEASURE", "Portion", "0,5 kg"),
                VendorPaidOrderOption("PREPARATION", "Cuisson", "Bien cuit"),
            ) + extras.map { VendorPaidOrderOption("EXTRA", "Suppléments", it) } +
                VendorPaidOrderOption("SIZE", "Format", "Grand"),
        )
        val groups = measured.optionGroups(measured.measurement(AppLanguage.English))
        assertEquals(
            listOf("Cuisson" to listOf("Bien cuit"), "Suppléments" to extras, "Format" to listOf("Grand")),
            groups,
        )
    }
}
