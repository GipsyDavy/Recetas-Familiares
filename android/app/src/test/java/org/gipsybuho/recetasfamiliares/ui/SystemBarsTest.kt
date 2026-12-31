package org.gipsybuho.recetasfamiliares.ui

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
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
}
