package com.deepanjanxyz.notepad.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LabelColorPickerInteractionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun completeHexIsSavedWithoutLeavingTheField() {
        var savedColor: Long? = null
        compose.setContent {
            MaterialTheme {
                LabelManagerDialog(
                    labels = emptyList(),
                    onAddLabel = { _, color, _ -> savedColor = color },
                    onUpdateLabel = { _, _, _, _ -> },
                    onDeleteLabel = {},
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithTag("add_label_button").performClick()
        compose.onNodeWithTag("label_editor_name").performTextInput("Work")
        compose.onNodeWithTag("label_color_hex_input").performTextInput("12ABCD")
        compose.onNodeWithTag("save_label_button").performClick()
        compose.runOnIdle { assertEquals(0xFF12ABCDL, savedColor) }
    }

    @Test
    fun paletteGesturesClearTextFocusAndSelectAColor() {
        var color by mutableStateOf<Long?>(null)
        compose.setContent {
            MaterialTheme { LabelColorPicker(selectedColor = color, onColorSelected = { color = it }) }
        }
        val hex = compose.onNodeWithTag("label_color_hex_input")
        hex.performClick()
        compose.onNodeWithTag("label_color_sv_panel").performTouchInput { swipeRight() }
        hex.assertIsNotFocused()
        compose.runOnIdle { check(color != null) }

        hex.performClick()
        compose.onNodeWithTag("label_color_hue_bar").performTouchInput { swipeRight() }
        hex.assertIsNotFocused()
        compose.runOnIdle { check(color != null) }
    }
}
