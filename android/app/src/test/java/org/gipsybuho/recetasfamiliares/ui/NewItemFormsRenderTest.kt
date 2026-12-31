package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pantalla de un móvil corriente: en la pequeña de serie los botones de estos formularios quedan fuera. */
@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class NewItemFormsRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val opened = FormOwner("fam-1", "user-1", 0)
    private var active = opened
    private val family = MutableStateFlow<String?>("fam-1")
    private val viewModel = mockk<RecetasViewModel>(relaxed = true) {
        every { activeFamilyId } returns family
        every { isRefreshing } returns MutableStateFlow(false)
        every { isAdmin } returns MutableStateFlow(true)
        every { formOwner() } answers { active }
    }

    @Test
    fun `una nota se guarda para la familia que estaba activa al abrir el formulario`() {
        compose.setContent { NotesScreen(emptyList(), Modifier, viewModel) }
        compose.onAllNodesWithContentDescription("Nueva nota").onFirst().performClick()
        compose.waitForIdle()
        active = FormOwner("fam-2", "user-1", 0); family.value = "fam-2"
        compose.onNodeWithText("Título").performTextInput("Comprar")
        compose.onNodeWithText("Contenido").performTextInput("Pan")

        compose.onNodeWithText("Guardar").performClick()

        verify(exactly = 1) { viewModel.createNote("Comprar", "Pan", false, opened, any()) }
    }

    @Test
    fun `un articulo se guarda para la familia que estaba activa al abrir el formulario`() {
        compose.setContent { StockList(emptyList(), Modifier, viewModel) }
        compose.onNodeWithContentDescription("Nuevo producto").performClick()
        compose.waitForIdle()
        active = FormOwner("fam-2", "user-1", 0); family.value = "fam-2"
        compose.onNodeWithText("Nombre *").performTextInput("Harina")

        compose.onNodeWithText("Guardar").performClick()

        verify(exactly = 1) { viewModel.createStockItem("Harina", null, null, null, null, null, opened, any()) }
    }

    /** Antes, un número que no se entendía borraba el que hubiera sin decirlo. */
    @Test
    fun `una cantidad con coma se guarda y una que no se entiende se explica`() {
        val saved = mutableListOf<Pair<Double?, Double?>>()
        val item = StockItemEntity("s-1", "fam-1", "Leche", 2.0, "l", 1.0, null, null, T0, T0, 1L, false)
        compose.setContent { StockForm(item, onSave = { _, quantity, _, threshold, _, _ -> saved += quantity to threshold }, onCancel = {}) }

        // Escritos aquí: comparados con las constantes, dos avisos iguales o sin el motivo pasarían
        val fields = mapOf(
            "Cantidad" to "La cantidad debe ser un número igual o mayor que cero, por ejemplo 1,5",
            "Avisar cuando queden" to "La cantidad para avisar debe ser un número igual o mayor que cero, por ejemplo 1,5"
        )
        for ((field, problem) in fields) {
            for (wrong in listOf("1,5,2", "-1")) {
                compose.onNodeWithText(field).performTextReplacement(wrong)
                compose.onNodeWithText("Guardar cambios").performClick()
                fields.values.forEach { compose.onAllNodesWithText(it).assertCountEquals(if (it == problem) 1 else 0) }
                compose.onNodeWithText(problem).assertIsDisplayed()
                compose.onNodeWithText(field).performTextReplacement("1,5")
                compose.onNodeWithText(problem).assertDoesNotExist()
            }
        }
        assertEquals(emptyList<Any>(), saved)

        compose.onNodeWithText("Guardar cambios").performClick()

        assertEquals(listOf<Pair<Double?, Double?>>(1.5 to 1.5), saved)
    }

    /** El umbral puede estar oculto: el motivo tiene que verse igual. */
    @Test
    fun `si el umbral no se entiende y esta oculto se enseña`() {
        var saved = 0
        compose.setContent { StockForm(null, onSave = { _, _, _, _, _, _ -> saved++ }, onCancel = {}) }
        compose.onNodeWithText("Nombre *").performTextInput("Harina")
        compose.onNodeWithText("Más opciones").performClick()
        compose.onNodeWithText("Avisar cuando queden").performTextInput("poco")
        compose.onNodeWithText("Menos opciones").performClick()

        compose.onNodeWithText("Guardar").performClick()

        compose.onNodeWithText("Avisar cuando queden").assertExists()
        compose.onNodeWithText(INVALID_STOCK_THRESHOLD).assertExists()
        assertEquals(0, saved)
    }

    private companion object {
        const val T0 = "2026-12-20T10:00:00Z"
    }
}
