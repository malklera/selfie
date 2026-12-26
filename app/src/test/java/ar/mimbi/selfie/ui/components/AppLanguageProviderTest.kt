package ar.mimbi.selfie.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import ar.mimbi.selfie.R
import ar.mimbi.selfie.data.AppLanguage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLanguageProviderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testLiveLanguageSwitchingUpdatesUserFacingStrings() {
        var currentLanguage by mutableStateOf(AppLanguage.SPANISH)

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = currentLanguage) {
                Text(text = stringResource(R.string.config_title))
            }
        }
        composeTestRule.waitForIdle()

        // Verify Spanish text is displayed
        composeTestRule.onNodeWithText("Configuración").assertExists()

        // Switch live to English
        currentLanguage = AppLanguage.ENGLISH
        composeTestRule.waitForIdle()

        // Verify English text updates live on screen
        composeTestRule.onNodeWithText("Settings").assertExists()

        // Switch live to Portuguese
        currentLanguage = AppLanguage.PORTUGUESE
        composeTestRule.waitForIdle()

        // Verify Portuguese text updates live on screen
        composeTestRule.onNodeWithText("Configurações").assertExists()
    }
}
