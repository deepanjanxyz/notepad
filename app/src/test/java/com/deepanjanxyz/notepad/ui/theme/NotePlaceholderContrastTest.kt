package com.deepanjanxyz.notepad.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class NotePlaceholderContrastTest {
    @Test
    fun everyColoredNotePlaceholderMeetsWcagAaContrast() {
        for (colorIndex in 1 until NoteColorOptions.size) {
            val contrast = contrastRatioOver(
                foreground = NotePlaceholderColors[colorIndex],
                background = NoteColorOptions[colorIndex]
            )
            assertTrue("Swatch $colorIndex has contrast $contrast", contrast >= 4.5)
        }
    }
}
