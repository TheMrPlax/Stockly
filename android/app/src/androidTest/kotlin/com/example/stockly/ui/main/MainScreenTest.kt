package com.example.stockly.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.theme.CriticalRed
import com.example.stockly.ui.theme.StocklyTheme
import org.junit.Rule
import org.junit.Test

/** Instrumented UI smoke test for shared Stockly components. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun statusChip_showsLabel() {
    composeTestRule.setContent { StocklyTheme { StatusChip("Out of Stock", CriticalRed) } }
    composeTestRule.onNodeWithText("Out of Stock").assertExists()
  }
}
