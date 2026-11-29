package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.chess.ui.ChessScreen
import com.example.ui.theme.CrownChessTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches PomChess`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PomChess", appName)
    }

    @Test
    fun `chess screen renders board and allows opening pawn move in pass and play`() {
        composeTestRule.setContent {
            CrownChessTheme {
                ChessScreen()
            }
        }

        composeTestRule.onNodeWithTag("chess_board").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mode_pass_and_play").performClick()
        composeTestRule.onNodeWithTag("square_e2").performClick()
        composeTestRule.onNodeWithTag("square_e4").performClick()
        composeTestRule.onNodeWithTag("undo_button").assertIsDisplayed()
    }
}
