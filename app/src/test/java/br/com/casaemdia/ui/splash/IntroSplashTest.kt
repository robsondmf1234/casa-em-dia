package br.com.casaemdia.ui.splash

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.casaemdia.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A introdução avisa quando terminou de escrever (para montar o app) e quando acabou. */
@RunWith(AndroidJUnit4::class)
class IntroSplashTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun reportsWrittenAndFinishedInOrderAtTheRightTimes() {
        val events = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            IntroSplash(onWritten = { events += "escrito" }, onFinished = { events += "fim" })
        }

        compose.onNodeWithText(context.getString(R.string.app_name)).assertExists()

        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList<String>(), events)

        // 150 ms de espera + 2 s de escrita.
        compose.mainClock.advanceTimeBy(1_300)
        assertEquals(listOf("escrito"), events)

        // 0,5 s de pausa + 0,35 s de fade.
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf("escrito", "fim"), events)
    }
}
