package br.com.casaemdia.ui.login

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.casaemdia.R
import br.com.casaemdia.ui.theme.CasaEmDiaTheme
import br.com.casaemdia.ui.viewmodel.LoginUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun idleShowsGoogleButtonThatTriggersSignIn() {
        var clicks = 0
        compose.setContent { CasaEmDiaTheme { LoginContent(LoginUiState(), onGoogleSignInClick = { clicks++ }) } }

        compose.onNodeWithText(context.getString(R.string.login_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.sign_in_with_google)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun loadingHidesButtonAndShowsProgressText() {
        compose.setContent { CasaEmDiaTheme { LoginContent(LoginUiState(isLoading = true), onGoogleSignInClick = {}) } }

        compose.onNodeWithText(context.getString(R.string.signing_in)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.sign_in_with_google)).assertDoesNotExist()
    }
}
