package org.gipsybuho.recetasfamiliares.ui

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.gipsybuho.recetasfamiliares.ui.theme.AppTheme
import org.gipsybuho.recetasfamiliares.ui.theme.BoardSystemBar
import org.gipsybuho.recetasfamiliares.ui.theme.RecetasTheme
import org.gipsybuho.recetasfamiliares.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SystemBarsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Android ya aparta la ventana de la barra de estado: si Compose recuerda el margen, todo queda más abajo. */
    @Test
    fun alSalirDeLaFotoNoSeCuentaDosVecesElMargenDeArriba() {
        var overPhoto by mutableStateOf(true)
        var top = -1
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            top = WindowInsets.statusBars.getTop(LocalDensity.current)
            if (overPhoto) BehindSystemBars(darkIcons = false)
        }
        compose.runOnUiThread {
            val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 144, 0, 0)).build()
            ViewCompat.dispatchApplyWindowInsets(view, bars)
        }
        compose.waitForIdle()
        assertEquals("Sobre la foto, el margen lo pone la pantalla", 144, top)

        overPhoto = false
        compose.waitForIdle()

        assertEquals(0, top)
    }

    /** El modo noche del teléfono puede cambiar con la pantalla puesta, y el tema vuelve a pintar las barras. */
    @Suppress("DEPRECATION")
    @Test
    fun alCambiarDeModoLasBarrasSiguenComoLasPideLaPantalla() {
        var mode by mutableStateOf(ThemeMode.DARK)
        var open by mutableStateOf(true)
        var paper = 0
        val window = compose.activity.window
        compose.setContent {
            RecetasTheme(AppTheme.PIZARRA, mode) {
                paper = MaterialTheme.colorScheme.background.toArgb()
                BoardSystemBar(Color.Red)
                if (open) BehindSystemBars(darkIcons = false)
            }
        }
        for (next in listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.LIGHT)) {
            mode = next
            compose.waitForIdle()
            val icons = WindowCompat.getInsetsController(window, window.decorView)
            assertEquals("Barra de abajo en $next", Color.Red.toArgb(), window.navigationBarColor)
            assertFalse("Botones de abajo en $next", icons.isAppearanceLightNavigationBars)
            assertEquals("Hora en $next", Color.Transparent.toArgb(), window.statusBarColor)
            assertFalse("Iconos de la hora en $next", icons.isAppearanceLightStatusBars)
        }

        open = false
        compose.waitForIdle()

        assertEquals("Al salir vuelve la del modo de ahora", paper, window.statusBarColor)
        assertTrue(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
    }
}
