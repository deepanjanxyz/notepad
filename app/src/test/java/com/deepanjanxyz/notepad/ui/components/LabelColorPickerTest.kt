package com.deepanjanxyz.notepad.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelColorPickerTest {
    @Test
    fun parsesAndFormatsOpaqueHexColors() {
        val parsed = parseLabelHexColor("#12aBcD")

        assertEquals(0xFF12ABCDL, parsed)
        assertEquals("#12ABCD", formatLabelHexColor(parsed!!))
    }

    @Test
    fun rejectsIncompleteOrInvalidHexColors() {
        assertNull(parseLabelHexColor("#12345"))
        assertNull(parseLabelHexColor("#12GG56"))
    }

    @Test
    fun hsvConversionRoundTripsRepresentativeColors() {
        val original = 0xFF3A78C4L
        val roundTrip = argbLongToHsv(original).let { (hue, saturation, value) ->
            hsvToArgbLong(hue, saturation, value)
        }

        assertEquals(original, roundTrip)
    }
}
