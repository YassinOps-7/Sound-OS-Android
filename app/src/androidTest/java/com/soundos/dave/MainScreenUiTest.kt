package com.soundos.dave

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.soundos.dave.nlp.IntentParser
import com.soundos.dave.nlp.IntentRules
import com.soundos.dave.safety.SafetyDecision
import com.soundos.dave.safety.SafetyLayer
import com.soundos.dave.ui.DaveUiState
import com.soundos.dave.ui.MainScreen
import com.soundos.dave.ui.PendingConfirmation
import com.soundos.dave.ui.dave.DaveStateMachine
import com.soundos.dave.ui.theme.SoundOSDaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mainScreen_rendersGreetingAndSubmitsCommand() {
        var submitted = ""
        composeRule.setContent {
            SoundOSDaveTheme(darkTheme = true, dynamicColor = false) {
                MainScreen(
                    uiState = DaveUiState(),
                    daveStateMachine = DaveStateMachine(0.0),
                    isSpeaking = false,
                    mouthLevel = 0f,
                    onSubmitText = { submitted = it },
                    onTapSpeak = {},
                    onTapDave = {},
                    onToggleLanguage = {},
                    onToggleOfflineStt = {},
                    onToggleBackgroundService = {},
                    onToggleFloatingOverlay = {},
                    onOpenPermissions = {},
                    onConfirmDangerous = {}
                )
            }
        }

        composeRule.onNodeWithText("Hi, I'm Dave!\nHow can I help?").assertIsDisplayed()
        composeRule.onNodeWithText("Type a command (Arabic or English)…").performTextInput("افتح المتصفح")
        composeRule.onNodeWithContentDescription("Send").performClick()
        assertEquals("افتح المتصفح", submitted)
    }

    @Test
    fun mainScreen_showsDangerousConfirmationDialog() {
        var decision: Boolean? = null
        composeRule.setContent {
            SoundOSDaveTheme(darkTheme = true, dynamicColor = false) {
                MainScreen(
                    uiState = DaveUiState(
                        pendingConfirmation = PendingConfirmation("متأكد؟", "ar")
                    ),
                    daveStateMachine = DaveStateMachine(0.0),
                    isSpeaking = false,
                    mouthLevel = 0f,
                    onSubmitText = {},
                    onTapSpeak = {},
                    onTapDave = {},
                    onToggleLanguage = {},
                    onToggleOfflineStt = {},
                    onToggleBackgroundService = {},
                    onToggleFloatingOverlay = {},
                    onOpenPermissions = {},
                    onConfirmDangerous = { decision = it }
                )
            }
        }

        composeRule.onNodeWithText("متأكد؟").assertIsDisplayed()
        composeRule.onNodeWithText("Yes, Continue").performClick()
        assertEquals(true, decision)
    }
}
