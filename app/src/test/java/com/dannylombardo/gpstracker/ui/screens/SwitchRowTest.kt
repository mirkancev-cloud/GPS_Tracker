package com.dannylombardo.gpstracker.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A switch in a row reads as one thing for TalkBack: the row's label, "switch", and on or off. */
@RunWith(RobolectricTestRunner::class)
class SwitchRowTest {
    @get:Rule
    val compose = createComposeRule()

    /** Later plain-Kotlin tests in the same JVM expect no Android words attached. */
    @org.junit.After
    fun detachWords() = com.dannylombardo.gpstracker.AppText.detach()

    private val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    @Test
    fun theRowCarriesTheLabelTheRoleAndTheState() {
        var taps = 0
        compose.setContent {
            AppTheme {
                var on by remember { mutableStateOf(false) }
                GroupedRow(
                    "Low fuel",
                    subtitle = "After a drive",
                    trailing = {
                        AppSwitch(on, {
                            on = it
                            taps++
                        })
                    },
                )
            }
        }
        // One node has the label and is the switch; there is no second, unlabelled switch to land on.
        compose.onNode(hasText("Low fuel") and isSwitch).assertIsOff()
        assertEquals(1, compose.onAllNodes(isSwitch).fetchSemanticsNodes().size)
        // Tapping anywhere on the row flips it.
        compose.onNodeWithText("Low fuel").performClick()
        compose.onNode(hasText("Low fuel") and isSwitch).assertIsOn()
        assertEquals(1, taps)
    }

    @Test
    fun aRowWithoutASwitchIsUnchanged() {
        var clicks = 0
        compose.setContent { AppTheme { GroupedRow("Your cars", onClick = { clicks++ }) } }
        assertEquals(0, compose.onAllNodes(isSwitch).fetchSemanticsNodes().size)
        compose.onNodeWithText("Your cars").performClick()
        assertEquals(1, clicks)
    }
}
