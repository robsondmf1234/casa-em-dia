package br.com.casaemdia.ui.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.casaemdia.R
import br.com.casaemdia.domain.model.ThemeMode
import br.com.casaemdia.ui.theme.CasaEmDiaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsMenuTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun text(id: Int) = context.getString(id)

    private var selected: ThemeMode? = null
    private var signedOut = false

    private fun show(email: String? = "voce@exemplo.com") {
        compose.setContent {
            CasaEmDiaTheme {
                SettingsMenu(
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeSelected = { selected = it },
                    userEmail = email,
                    onSignOut = { signedOut = true },
                )
            }
        }
        compose.onNodeWithContentDescription(text(R.string.nav_settings)).performClick()
    }

    @Test
    fun gearOpensMenuWithThemeAboutAndSignOut() {
        show()

        compose.onNodeWithText(text(R.string.settings_theme)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_about)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sign_out)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.signed_in_as, "voce@exemplo.com")).assertIsDisplayed()
    }

    @Test
    fun choosingDarkInThemeDialogReportsIt() {
        show()

        compose.onNodeWithText(text(R.string.settings_theme)).performClick()
        compose.onNodeWithText(text(R.string.settings_theme_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_theme_dark)).performClick()

        assertEquals(ThemeMode.DARK, selected)
        compose.onNodeWithText(text(R.string.settings_theme_title)).assertDoesNotExist()
    }

    @Test
    fun signOutAsksForConfirmationFirst() {
        show()

        compose.onNodeWithText(text(R.string.sign_out)).performClick()
        compose.onNodeWithText(text(R.string.settings_sign_out_title)).assertIsDisplayed()
        assertEquals(false, signedOut)

        compose.onNodeWithText(text(R.string.sign_out)).performClick()

        assertTrue(signedOut)
    }

    @Test
    fun cancellingSignOutKeepsSession() {
        show()

        compose.onNodeWithText(text(R.string.sign_out)).performClick()
        compose.onNodeWithText(text(R.string.settings_cancel)).performClick()

        assertEquals(false, signedOut)
        compose.onNodeWithText(text(R.string.settings_sign_out_title)).assertDoesNotExist()
    }

    @Test
    fun withoutSessionThereIsNoSignOut() {
        show(email = null)

        compose.onNodeWithText(text(R.string.settings_theme)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sign_out)).assertDoesNotExist()
    }
}
