package br.com.casaemdia

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.casaemdia.domain.model.ThemeMode
import br.com.casaemdia.ui.navigation.CasaEmDiaNavHost
import br.com.casaemdia.ui.splash.IntroSplash
import br.com.casaemdia.ui.theme.CasaEmDiaTheme
import br.com.casaemdia.ui.viewmodel.AuthViewModel
import br.com.casaemdia.ui.viewmodel.SettingsViewModel
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Precisa vir antes de super.onCreate: mostra a splash do sistema (casa crescendo).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A introdução com o nome só aparece quando o app abre do zero, não ao girar a tela.
        val coldStart = savedInstanceState == null
        setContent {
            val settingsViewModel: SettingsViewModel = koinViewModel()
            val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val authViewModel: AuthViewModel = koinViewModel()
            val authState by authViewModel.authState.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            var showIntro by rememberSaveable { mutableStateOf(coldStart) }
            // Durante a escrita do nome a tela de baixo ainda não é montada, para não disputar
            // quadros com a animação; ela entra na pausa antes do fade.
            var showApp by rememberSaveable { mutableStateOf(!coldStart) }

            // No Android 12+, guarda o tema do app no sistema para a próxima splash já abrir
            // no tema certo (a splash aparece antes do app conseguir ler as preferências).
            LaunchedEffect(settings.themeMode) { syncSplashNightMode(settings.themeMode) }

            // Os ícones da barra de status/navegação acompanham o tema do app, não só o do sistema.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                onDispose {}
            }

            CasaEmDiaTheme(darkTheme = darkTheme) {
                Box {
                    if (showApp) CasaEmDiaNavHost(authState = authState)
                    if (showIntro) {
                        IntroSplash(
                            onWritten = { showApp = true },
                            onFinished = { showIntro = false },
                        )
                    }
                }
            }
        }
    }

    private fun syncSplashNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        val desired = when (mode) {
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        if (uiModeManager.nightMode != desired) uiModeManager.setApplicationNightMode(desired)
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
