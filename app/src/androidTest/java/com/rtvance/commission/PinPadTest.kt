package com.rtvance.commission

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.rtvance.commission.ui.login.PinPad
import com.rtvance.commission.ui.theme.CommissionTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PinPadTest {
    @get:Rule val rule = createComposeRule()

    @Test fun zeroKeyExistsAndReportsDigit() {
        val pressed = mutableListOf<Char>()
        rule.setContent {
            CommissionTheme { PinPad(digits = "", enabled = true, onDigit = { pressed += it }, onBackspace = {}) }
        }
        rule.onNodeWithTag("key_0").assertIsDisplayed().performClick()
        rule.onNodeWithTag("key_7").performClick()
        assertEquals(listOf('0', '7'), pressed)
    }

    @Test fun backspaceKeyExists() {
        var back = 0
        rule.setContent {
            CommissionTheme { PinPad(digits = "12", enabled = true, onDigit = {}, onBackspace = { back++ }) }
        }
        rule.onNodeWithTag("key_back").performClick()
        assertEquals(1, back)
    }

    @Test fun disabledKeysDoNothing() {
        val pressed = mutableListOf<Char>()
        rule.setContent {
            CommissionTheme { PinPad(digits = "", enabled = false, onDigit = { pressed += it }, onBackspace = {}) }
        }
        rule.onNodeWithTag("key_1").performClick()
        assertEquals(emptyList<Char>(), pressed)
    }
}
