package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.gipsybuho.recetasfamiliares.core.HelpContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests de renderizado de la ayuda, en la JVM con Robolectric: sin emulador, asi
 * que corren en la misma tarea que el resto y la CI los ejecuta sin cambios.
 *
 * Que cubren y que no: comprueban que la pantalla se compone y muestra lo que
 * debe. NO comprueban pixeles, contraste ni texto recortado, que es donde
 * estuvieron varios de los fallos de la jornada del 2026-08-09. Abrir la
 * aplicacion sigue siendo necesario.
 *
 * Los tests componen [HelpSheetBody] directamente, no [HelpSheet]: bajo
 * Robolectric el `Popup` del `ModalBottomSheet` queda fuera de la ventana visible
 * (ver comentario en HelpSheet.kt). Por eso el envoltorio `HelpSheet` y el propio
 * `ModalBottomSheet` quedan sin cubrir por esta suite.
 *
 * La configuracion comun (SDK y Application vacia) vive en
 * src/test/resources/robolectric.properties.
 */
@RunWith(RobolectricTestRunner::class)
class HelpSheetRenderTest {

    @get:Rule
    val compose = createComposeRule()

    /** Se abre directamente en el indice, que es como entra desde Perfil. */
    @Test
    fun sinPantallaSeAbreDirectamenteElIndice() {
        compose.setContent { HelpSheetBody() }

        compose.onNodeWithText("Centro de ayuda").assertIsDisplayed()
    }

    @Test
    fun alTocarUnaSeccionSeVeSuContenidoYSePuedeVolver() {
        compose.setContent { HelpSheetBody() }

        val seccion = HelpContent.sections().first()
        compose.onNodeWithText(seccion.title, substring = true).performClick()

        compose.onNodeWithText(seccion.blocks.first(), substring = true).assertIsDisplayed()

        compose.onNodeWithText("Volver al índice").performClick()
        compose.onNodeWithText("Centro de ayuda").assertIsDisplayed()
    }
}
