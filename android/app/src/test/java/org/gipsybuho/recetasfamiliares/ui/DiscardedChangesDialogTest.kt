package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class DiscardedChangesDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val activeFamily = MutableStateFlow<String?>("fam-a")
    private val stored = MutableStateFlow(listOf(discarded("Pan")))
    private val viewModel = mockk<RecetasViewModel>(relaxed = true) {
        every { activeFamilyId } returns activeFamily
        every { discardedChanges } returns stored
    }

    @Test
    fun `cada aviso dice que era y que ha pasado`() {
        assertEquals("Receta «Tarta»: tu cambio no se ha guardado", describe(DiscardedKind.RECIPE, "Tarta", DiscardedChange.EDIT))
        assertEquals(
            "Nota «Lunes»: no se ha guardado tu cambio porque se borró en otro dispositivo",
            describe(DiscardedKind.NOTE, "Lunes", DiscardedChange.EDIT_OF_DELETED)
        )
        assertEquals("Despensa «Sal»: no se ha borrado", describe(DiscardedKind.STOCK, "Sal", DiscardedChange.DELETE))
        assertEquals("Lista de la compra «Mercado»: no se ha borrado", describe(DiscardedKind.SHOPPING_LIST, "Mercado", DiscardedChange.DELETE))
        assertEquals("Producto de la compra «Pan»: tu cambio no se ha guardado", describe(DiscardedKind.SHOPPING_ITEM, "Pan", DiscardedChange.EDIT))
    }

    /** El que llega mientras se lee otro sale después, y no se olvida con él. */
    @Test
    fun `entendido solo olvida lo que se ha ensenado`() {
        compose.setContent { DiscardedChanges(viewModel) }
        stored.value += discarded("Leche")
        compose.waitForIdle()
        shown("Pan", yes = true)
        shown("Leche", yes = false)

        compose.onNodeWithText("Entendido").performClick()
        verify(exactly = 1) { viewModel.acknowledgeDiscarded(listOf(discarded("Pan"))) }

        stored.value = listOf(discarded("Leche"))
        compose.waitForIdle()
        shown("Pan", yes = false)
        shown("Leche", yes = true)
    }

    /** Se toca el botón que se veía cuando el aviso ya se ha sustituido por otro, antes de que cambie la pantalla. */
    @Test
    fun `entendido no da por visto lo que aun no se ha pintado`() {
        compose.setContent { DiscardedChanges(viewModel) }
        val tap = compose.onNodeWithText("Entendido").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.mainClock.autoAdvance = false
        stored.value = listOf(discarded("Leche"))

        compose.runOnUiThread { tap() }

        verify(exactly = 1) { viewModel.acknowledgeDiscarded(listOf(discarded("Pan"))) }
        verify(exactly = 0) { viewModel.acknowledgeDiscarded(listOf(discarded("Leche"))) }
    }

    /** Room tarda en traer los de la otra familia y mientras tanto siguen aquí los de la anterior. */
    @Test
    fun `al cambiar de familia no se ensenan los avisos de la anterior`() {
        compose.setContent { DiscardedChanges(viewModel) }
        shown("Pan", yes = true)

        activeFamily.value = "fam-b"
        compose.waitForIdle()
        shown("Pan", yes = false)
        compose.onNodeWithText("Entendido").assertDoesNotExist()

        stored.value = listOf(discarded("Sal", family = "fam-b"))
        compose.waitForIdle()
        shown("Sal", yes = true)
    }

    @Test
    fun `mas tarde lo quita de en medio sin olvidarlo y lo nuevo si sale`() {
        compose.setContent { DiscardedChanges(viewModel) }

        compose.onNodeWithText("Más tarde").performClick()
        compose.onNodeWithText("Entendido").assertDoesNotExist()
        stored.value += discarded("Leche")
        compose.waitForIdle()

        shown("Pan", yes = false)
        shown("Leche", yes = true)
        verify(exactly = 0) { viewModel.acknowledgeDiscarded(any()) }
    }

    /** El título y los botones ocupaban casi toda la pantalla, y de los avisos no se veía ni una línea. */
    @Test
    @Config(qualifiers = "w568dp-h320dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `con el movil girado y la letra grande se leen`() {
        compose.setContent { DiscardedChanges(viewModel) }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Pan", substring = true))

        val line = compose.onNodeWithText("Pan", substring = true).assertIsDisplayed().fetchSemanticsNode()
        assertTrue(line.boundsInRoot.height >= line.size.height)
    }

    @Test
    fun `con varios dice cuantos hay`() {
        compose.setContent { DiscardedChanges(viewModel) }
        compose.onNodeWithText("Son", substring = true).assertDoesNotExist()

        compose.onNodeWithText("Más tarde").performClick()
        stored.value = listOf(discarded("Leche"), discarded("Sal"))
        compose.waitForIdle()

        compose.onNodeWithText("Son 2 avisos.").assertIsDisplayed()
    }

    @Test
    fun `con muchisimos solo prepara los que se ven y se llega al ultimo`() {
        stored.value = List(1_000) { discarded("$it") }
        compose.setContent { DiscardedChanges(viewModel) }

        assertTrue(compose.onAllNodesWithText("• ", substring = true).fetchSemanticsNodes().size in 1..100)
        compose.onNodeWithText("Entendido").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("«999»", substring = true))
        shown("999", yes = true)
    }

    private fun shown(name: String, yes: Boolean) {
        val notice = compose.onNodeWithText("• Producto de la compra «$name»: tu cambio no se ha guardado")
        if (yes) notice.assertIsDisplayed() else notice.assertDoesNotExist()
    }

    private fun discarded(name: String, family: String = "fam-a") =
        DiscardedChangeEntity("id-$name", family, DiscardedKind.SHOPPING_ITEM, name, DiscardedChange.EDIT, "vez-$name")

    private fun describe(kind: DiscardedKind, name: String, change: DiscardedChange) =
        DiscardedChangeEntity("1", "familia", kind, name, change, "vez-1").description()
}
