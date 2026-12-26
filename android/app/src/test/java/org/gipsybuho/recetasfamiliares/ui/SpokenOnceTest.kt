package org.gipsybuho.recetasfamiliares.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lo que dice el lector de pantalla al llegar a cada control: una vez, y entero. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // sin esto cada letra mide un píxel y nada se corta nunca
class SpokenOnceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** En orden, la descripción de cada pieza o, si no tiene, su texto. */
    private fun spoken(node: SemanticsNode): List<String> =
        (node.config.getOrNull(SemanticsProperties.ContentDescription) ?: node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }).orEmpty() +
            // Lo que se sustituye sigue en el árbol sin fusionar, pero ya no se dice
            if (node.config.isClearingSemantics) emptyList() else node.children.flatMap(::spoken)

    private fun SemanticsNodeInteraction.says(vararg expected: String) = assertEquals(expected.toList(), spoken(fetchSemanticsNode()))

    private fun button(text: String) = compose.onNode(
        hasClickAction() and (hasText(text) or hasContentDescription(text) or hasAnyDescendant(hasText(text) or hasContentDescription(text))), useUnmergedTree = true
    )

    @Test
    fun losBotonesDeAnadir() {
        compose.setContent { AddButton("Receta", "Nueva receta", {}) }
        button("Nueva receta").says("Nueva receta")
    }

    @Test
    fun losChatsConSusMensajesNuevos() {
        compose.setContent { FamilyScreen(1, 120, {}, {}, Modifier) {} }
        button("Chat familiar").says("Chat familiar", "1 mensaje nuevo")
        button("Chat privado").says("Chat privado", "120 mensajes nuevos")
    }

    @Test
    fun miPerfil() {
        compose.setContent { Column { MyAvatar("Ana", null) } }
        compose.onNode(hasContentDescription("Mi perfil"), useUnmergedTree = true).says("Mi perfil")
    }

    /** Con la letra al doble y en un teléfono estrecho, «Siguiente» se cortaba. */
    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun conLetraGrandeLosBotonesDeCocinarSeLeenEnteros() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { CookButtons(1, 4, {}, {}) }
        }
        for (word in listOf("Anterior", "Siguiente")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(word, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(word, layouts.single().hasVisualOverflow)
        }
    }

    /** Lo mismo con el botón del reloj, que partía la palabra: «Empeza / r». */
    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun conLetraGrandeElBotonDelRelojNoParteLaPalabra() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.padding(24.dp)) { TimerRing(StepTimer(300), 196) }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Empezar", useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertFalse(layouts.single().hasVisualOverflow)
    }

    /** Con el teléfono girado, el reloj solo tiene dos quintos del ancho. */
    @Test
    fun conLetraGrandeYElTelefonoGiradoElBotonDelRelojSeLeeEntero() {
        val timer = StepTimer(300)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.width(231.dp)) { TimerRing(timer, 148) }
            }
        }
        fun readsWhole(word: String) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(word, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(word, layouts.single().hasVisualOverflow)
        }
        readsWhole("Empezar")
        timer.left = 0
        readsWhole("Otra vez")
    }

    /** En la pizarra de hoy, la comida y el tiempo dejaban al plato unas pocas letras. */
    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun conLetraGrandeLaPizarraDeHoySeLeeEntera() {
        val meals = listOf(TodayMeal("Desayuno", "Tortilla de patatas", "1 h 10 min", "r-1", now = true), TodayMeal("Cena", null, null, null, now = false))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                TodayBoard(java.time.LocalDate.of(2026, 12, 23), meals, listOf(UseSoon("Nata", "mañana")), {}, {}, {}, Modifier.padding(horizontal = 16.dp))
            }
        }
        for (word in listOf("Desayuno", "1 h 10 min", "Tortilla de patatas", "Gastar pronto", "Ver recetas", "miércoles 23")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(word, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val text = layouts.single()
            assertFalse(word, text.isLineEllipsized(text.lineCount - 1))
            if (word != "Tortilla de patatas") assertEquals(word, 1, text.lineCount)
        }
    }

    /** El reloj no crece con la letra del sistema, y el hueco entre sus líneas tampoco: el aro mide siempre lo mismo. */
    @Test
    fun conLetraGrandeElRelojSigueCentradoEnElAro() {
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { fontScale = scale }
            CompositionLocalProvider(LocalConfiguration provides configuration, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                TimerRing(StepTimer(300), 200)
            }
        }
        fun total() = compose.onNodeWithText("de 05:00").fetchSemanticsNode().boundsInRoot
        val normal = total()
        scale = 2f
        val large = total()
        assertEquals(normal.top, large.top, 2f)
        assertEquals(normal.height, large.height, 2f)
    }

    /** Con la letra al doble, las dos fichas en fila partirían las palabras. */
    @Test
    fun conLetraGrandeLosChatsVanUnoDebajoDelOtro() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { FamilyScreen(3, 3, {}, {}, Modifier) {} }
        }
        val family = button("Chat familiar").fetchSemanticsNode().boundsInRoot
        val private = button("Chat privado").fetchSemanticsNode().boundsInRoot
        assertTrue("$family $private", private.top >= family.bottom && private.left == family.left)
    }
}
