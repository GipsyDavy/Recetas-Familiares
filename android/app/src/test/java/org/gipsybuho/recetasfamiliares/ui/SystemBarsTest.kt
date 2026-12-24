package org.gipsybuho.recetasfamiliares.ui

import android.os.Build
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.gipsybuho.recetasfamiliares.ui.theme.RecetasTheme
import org.gipsybuho.recetasfamiliares.ui.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class SystemBarsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val originalSdk = Build.VERSION.SDK_INT

    @After
    fun restoreSdk() = pretendSdk(originalSdk)

    /** Android ya aparta la ventana de la barra de estado: si Compose recuerda el margen, todo queda más abajo. */
    @Test
    fun alSalirDeLaFotoNoSeCuentaDosVecesElMargenDeArriba() = assertEquals(0, topMarginAfterPhoto(sdk = 34))

    /** Desde Android 15 no la aparta: sin el margen, la hora queda encima del título. */
    @Test
    fun enAndroid15AlSalirDeLaFotoSeConservaElMargenDeArriba() = assertEquals(144, topMarginAfterPhoto(sdk = 35))

    private fun topMarginAfterPhoto(sdk: Int): Int {
        var overPhoto by mutableStateOf(true)
        var top = -1
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            top = WindowInsets.statusBars.getTop(LocalDensity.current)
            if (overPhoto) BehindSystemBars(darkIcons = false)
        }
        val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 144, 0, 0)).build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, bars) }
        compose.waitForIdle()
        assertEquals("Sobre la foto, el margen lo pone la pantalla", 144, top)

        pretendSdk(sdk)
        // Lo que Android vuelve a mandar cuando se le pide: hasta la 14, con la ventana apartada, nada
        if (sdk >= 35) compose.runOnUiThread { ViewCompat.setOnApplyWindowInsetsListener(compose.activity.window.decorView) { _, _ -> bars } }
        overPhoto = false
        compose.waitForIdle()
        return top
    }

    /** Si el tema cambia con la receta abierta, los iconos de la barra van con el nuevo. */
    @Test
    @Suppress("DEPRECATION")
    fun alSalirDeLaFotoLaBarraVaConElTemaDeAhora() {
        var overPhoto by mutableStateOf(true)
        var mode by mutableStateOf(ThemeMode.DARK)
        compose.setContent { RecetasTheme(themeMode = mode) { if (overPhoto) BehindSystemBars(darkIcons = false) } }
        compose.waitForIdle()

        mode = ThemeMode.LIGHT
        compose.waitForIdle()
        overPhoto = false
        compose.waitForIdle()

        val window = compose.activity.window
        assertEquals(true, WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
        assertEquals(true, Color(window.statusBarColor).luminance() > 0.5f)
    }

    private fun pretendSdk(sdk: Int) = ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)
}
