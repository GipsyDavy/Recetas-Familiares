package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

        verify(exactly = 1) { viewModel.createNote("Comprar", "Pan", false, opened, any(), any()) }
    }

    @Test
    fun `un articulo se guarda para la familia que estaba activa al abrir el formulario`() {
        compose.setContent { StockList(emptyList(), Modifier, viewModel) }
        compose.onNodeWithContentDescription("Nuevo producto").performClick()
        compose.waitForIdle()
        active = FormOwner("fam-2", "user-1", 0); family.value = "fam-2"
        compose.onNodeWithText("Nombre *").performTextInput("Harina")

        compose.onNodeWithText("Guardar").performClick()

        verify(exactly = 1) { viewModel.createStockItem("Harina", null, null, null, null, null, opened, any(), any()) }
    }

    /** Antes, un número que no se entendía borraba el que hubiera sin decirlo. */
    @Test
    fun `una cantidad con coma se guarda y una que no se entiende se explica`() {
        val saved = mutableListOf<Pair<Double?, Double?>>()
        val item = StockItemEntity("s-1", "fam-1", "Leche", 2.0, "l", 1.0, null, null, T0, T0, 1L, false)
        compose.setContent { StockForm(item, onSave = { _, quantity, _, threshold, _, _, _ -> saved += quantity to threshold }, onCancel = {}) }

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
        compose.setContent { StockForm(null, onSave = { _, _, _, _, _, _, _ -> saved++ }, onCancel = {}) }
        compose.onNodeWithText("Nombre *").performTextInput("Harina")
        compose.onNodeWithText("Más opciones").performClick()
        compose.onNodeWithText("Avisar cuando queden").performTextInput("poco")
        compose.onNodeWithText("Menos opciones").performClick()

        compose.onNodeWithText("Guardar").performClick()

        compose.onNodeWithText("Avisar cuando queden").assertExists()
        compose.onNodeWithText(INVALID_STOCK_THRESHOLD).assertExists()
        assertEquals(0, saved)
    }

    /** Antes, sin nombre solo se ponía el borde rojo, y cada motivo era un aviso distinto para el lector de pantalla. */
    @Test
    fun `todo lo que falta se dice en un solo aviso`() {
        compose.setContent { StockForm(null, onSave = { _, _, _, _, _, _, _ -> }, onCancel = {}) }
        compose.onNodeWithText("Cantidad").performTextInput("poca")
        compose.onNodeWithText("Más opciones").performClick()
        compose.onNodeWithText("Avisar cuando queden").performTextInput("poco")

        compose.onNodeWithText("Guardar").performClick()

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .assert(hasText("Ponle un nombre\n$INVALID_STOCK_QUANTITY\n$INVALID_STOCK_THRESHOLD"))
    }

    /** En un móvil apaisado los botones quedaban fuera y no se podía llegar a ellos. */
    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun `en una pantalla baja se llega al boton y se lee por que no se ha guardado`() {
        val reason = "Ya no estás en la familia en la que empezaste a escribir."
        var form by mutableStateOf("nota")
        compose.setContent {
            if (form == "nota") NoteForm("Pan", "Texto", false, onSave = { _, _, _, onProblem -> onProblem(reason) }, onCancel = {})
            else StockForm(null, onSave = { _, _, _, _, _, _, onProblem -> onProblem(reason) }, onCancel = {})
        }
        for (name in listOf("nota", "articulo")) {
            form = name
            compose.waitForIdle()
            if (name == "articulo") {
                compose.onNodeWithText("Nombre *").performTextInput("Harina")
                compose.onNodeWithText("Más opciones").performScrollTo().performClick()
            }
            compose.onNodeWithText("Guardar").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText(reason).assertIsDisplayed()

            // Al cambiar algo se quita: ya no habla de lo que hay escrito
            compose.onNodeWithText(if (name == "nota") "Título" else "Nombre *").performScrollTo().performTextReplacement("Otro")
            compose.onNodeWithText(reason).assertDoesNotExist()
        }
    }

    private companion object {
        const val T0 = "2026-12-20T10:00:00Z"
    }
}
