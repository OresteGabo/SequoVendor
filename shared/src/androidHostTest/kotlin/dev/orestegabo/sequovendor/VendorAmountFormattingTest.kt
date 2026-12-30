package dev.orestegabo.sequovendor

import androidx.compose.ui.text.AnnotatedString
import dev.orestegabo.sequovendor.ui.components.WholeAmountTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VendorAmountFormattingTest {
    @Test
    fun groupsWholeAmountsWithoutChangingTheEnteredDigitsOrLosingCursorPositions() {
        val input = AnnotatedString("1234567")
        val display = WholeAmountTransformation.filter(input)
        assertEquals("1\u202f234\u202f567", display.text.text)
        assertEquals(input.text, display.text.text.replace("\u202f", ""))

        val offsets = display.offsetMapping
        for (original in 0..input.length) {
            assertEquals(original, offsets.transformedToOriginal(offsets.originalToTransformed(original)))
        }
        val formattedPositions = (0..display.text.length).map(offsets::transformedToOriginal)
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 4, 5, 6, 7), formattedPositions)
    }

    @Test
    fun leavesIncompleteOrInvalidInputAvailableForExistingValidation() {
        for (raw in listOf("", "12", "123", "12.50", "1O00", "-1200")) {
            val input = AnnotatedString(raw)
            val display = WholeAmountTransformation.filter(input)
            assertEquals(input, display.text)
            assertTrue((0..input.length).all { it == display.offsetMapping.originalToTransformed(it) })
        }
    }
}
