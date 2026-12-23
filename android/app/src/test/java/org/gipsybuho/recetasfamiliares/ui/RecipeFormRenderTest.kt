package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipeFormRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val viewModel = mockk<RecetasViewModel>(relaxed = true)
    private val opened = FormOwner("fam-1", "user-1", 0)

    /** El campo del título queda fuera de pantalla al llegar al botón: el motivo tiene que verse junto a él. */
    @Test
    fun `sin titulo se explica junto al boton por que no se guarda`() {
        showNewRecipe()

        save()

        compose.onNodeWithText("Escribe un título para la receta.").assertIsDisplayed()
        verify(exactly = 0) { viewModel.createRecipe(any(), any(), any(), any()) }
    }

    @Test
    fun `al escribir el titulo el aviso desaparece`() {
        showNewRecipe()
        save()

        writeTitle()

        compose.onNodeWithText("Escribe un título para la receta.").assertDoesNotExist()
    }

    /** La receta es de la familia en la que se empezó, aunque la activa cambie antes de guardar. */
    @Test
    fun `se guarda para la familia que estaba activa al abrirlo`() {
        var active = opened
        every { viewModel.formOwner() } answers { active }
        showNewRecipe()
        compose.waitForIdle()
        active = FormOwner("fam-2", "user-1", 0)
        writeTitle()

        save()

        verify(exactly = 1) { viewModel.createRecipe(match { it.title == "Tarta" }, opened, any(), any()) }
    }

    private fun showNewRecipe() = compose.setContent { RecipeForm(null, emptyList(), emptyList(), viewModel, onSaved = {}, onCancel = {}) }

    private fun writeTitle() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Título *"))
        compose.onNode(hasText("Título *") and hasSetTextAction()).performTextInput("Tarta")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar receta"))
    }

    private fun save() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar receta"))
        compose.onNodeWithText("Guardar receta").performClick()
    }
}
