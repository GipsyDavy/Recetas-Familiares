package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate

/** «Generar lista de la compra» en el menú semanal, y la lista que abre. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class MenuShoppingScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val monday = LocalDate.now().with(DayOfWeek.MONDAY)
    private val asked = mutableListOf<Pair<LocalDate, Boolean>>()
    private val opened = mutableListOf<String>()
    private var weekList: ShoppingListEntity? = null
    private var isFree: () -> Boolean = { true }
    private var canMake by mutableStateOf(true)
    private var making by mutableStateOf(false)
    private var shown by mutableStateOf<RecetasViewModel?>(null)

    private fun show(vararg items: MenuItemEntity) = compose.setContent {
        MenuScreen(
            menuItems = items.toList(), recipes = emptyList(), recipeCovers = emptyMap(),
            isRefreshing = false, onRefresh = {}, onAssignToMenu = { _, _, _ -> }, onRemoveFromMenu = {}, onNavigateToRecipe = {},
            canMakeShoppingList = canMake, makingShoppingList = making,
            onMakeShoppingList = { week, another, free, onExisting ->
                asked += week to another
                isFree = free
                if (!another) weekList?.let(onExisting)
            },
            onOpenShoppingList = { opened += it }
        )
    }

    @Test
    fun seHaceConLaSemanaQueSeVe() {
        show(meal("m1", monday, "r1"), meal("m2", monday.plusWeeks(1), "r1"))
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Semana siguiente").performClick()
        compose.onNodeWithText("Generar lista de la compra").performClick()

        assertEquals(listOf(monday to false, monday.plusWeeks(1) to false), asked)
    }

    @Test
    fun sinRecetasOMientrasSeHaceNoSePuedePulsar() {
        show(meal("m1", monday, null), meal("m2", monday.plusWeeks(1), "r1"))
        compose.onNodeWithText("Generar lista de la compra").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Semana siguiente").performClick()
        compose.onNodeWithText("Generar lista de la compra").assertIsEnabled()

        making = true
        compose.onNodeWithText("Preparando la lista…").assertIsNotEnabled()
    }

    @Test
    fun aQuienNoPuedeEditarNoSeLeOfrece() {
        canMake = false
        show(meal("m1", monday, "r1"))
        compose.onNodeWithText("Generar lista de la compra").assertDoesNotExist()
    }

    @Test
    fun siYaHayUnaSeEligeEntreAbrirlaYHacerOtra() {
        weekList = list("hecha", "Menú de la semana")
        show(meal("m1", monday, "r1"))

        compose.onNodeWithText("Generar lista de la compra").performClick()
        compose.onNodeWithText("Ya hay una lista de esta semana: «Menú de la semana»").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Abrir lista").assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)

        compose.onNodeWithText("Generar lista de la compra").performClick()
        compose.onNodeWithText("Abrir lista").performClick()
        compose.onNodeWithText("Abrir lista").assertDoesNotExist()
        assertEquals(listOf("hecha"), opened)

        compose.onNodeWithText("Generar lista de la compra").performClick()
        compose.onNodeWithText("Crear otra").performClick()
        compose.onNodeWithText("Crear otra").assertDoesNotExist()
        assertEquals(listOf(false, false, false, true), asked.map { it.second })
        assertEquals("La otra es de la misma semana", listOf(monday), asked.map { it.first }.distinct())
    }

    /** Sin permiso, «Crear otra» lo rechazaría el servidor. */
    @Test
    fun siSeDejaDeAdministrarSeCierraLaPregunta() {
        weekList = list("hecha", "Menú de la semana")
        show(meal("m1", monday, "r1"))
        compose.onNodeWithText("Generar lista de la compra").performClick()
        compose.onNodeWithText("Crear otra").assertExists()

        canMake = false
        compose.onNodeWithText("Crear otra").assertDoesNotExist()
        canMake = true // y al recuperarlo no vuelve sola
        compose.onNodeWithText("Crear otra").assertDoesNotExist()
    }

    /** Mientras se elige un plato no se quita la hoja de delante. */
    @Test
    fun eligiendoUnPlatoNoSeEstaEsperando() {
        show(meal("m1", monday, "r1"))
        compose.onNodeWithText("Generar lista de la compra").performClick()
        assertTrue(isFree())
        compose.onNodeWithContentDescription("Lentejas", substring = true).performClick()
        assertFalse("con las opciones de un plato", isFree())
        compose.onNodeWithText("Añadir otro plato").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Añadir otro plato").assertDoesNotExist()
        assertFalse("eligiendo la receta", isFree())
    }

    /** La lista es de la semana en la que se pidió: preguntar por ella mirando otra confundiría. */
    @Test
    fun mirandoOtraSemanaNoSeEstaEsperando() {
        show(meal("m1", monday, "r1"))
        compose.onNodeWithText("Generar lista de la compra").performClick()
        compose.onNodeWithContentDescription("Semana siguiente").performClick()
        compose.waitForIdle()
        assertFalse(isFree())
        compose.onNodeWithContentDescription("Semana anterior").performClick()
        compose.waitForIdle()
        assertTrue(isFree())
    }

    /** H316: en un teléfono estrecho no caben dos en la misma línea. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w280dp-h891dp", fontScale = 2f)
    fun conLaLetraGrandeLosBotonesDeLaPreguntaNoSeParten() {
        weekList = list("hecha", "Menú de la semana")
        show(meal("m1", monday, "r1"))
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        for (button in listOf("Cancelar", "Crear otra", "Abrir lista")) {
            val lines = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(button).assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
            assertEquals(button, 1, lines.single().lineCount)
        }
    }

    @Test
    fun laCompraAbreLaListaPedidaAunqueLlegueDespues() {
        val viewModel = mockk<RecetasViewModel>(relaxed = true) {
            every { isRefreshing } returns MutableStateFlow(false)
            every { hapticsEnabled } returns MutableStateFlow(false)
            every { isAdmin } returns MutableStateFlow(true)
            every { activeFamilyId } returns MutableStateFlow("fam-1")
            every { itemsFor("nueva") } returns flowOf(emptyList())
            every { suggestionsFor(any(), any()) } returns flowOf(emptyList())
        }
        var lists by mutableStateOf(emptyList<ShoppingListEntity>())
        var wanted by mutableStateOf<String?>("nueva")
        compose.setContent {
            ShoppingListScreen(lists, Modifier, viewModel, SnackbarHostState(), openListId = wanted, onListOpened = { wanted = null })
        }
        compose.waitForIdle()
        assertNull("Solo se pide una vez", wanted)

        lists = listOf(list("nueva", "Menú del 21 al 27 de diciembre"), list("otra", "Compra del sábado"))
        compose.onNodeWithText("Menú del 21 al 27 de diciembre").assertIsDisplayed()
        compose.onNodeWithText("Compra del sábado").assertDoesNotExist()
    }

    /** Desde Planificar se pasa a «Compra» con la lista ya abierta. */
    @Test
    fun alTerminarSeVeLaListaEnLaCompra() {
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { shoppingLists } returns MutableStateFlow(listOf(list("nueva", "Menú del 21 al 27 de diciembre"), list("otra", "Compra del sábado")))
            every { makingShoppingList } returns MutableStateFlow(false)
            every { itemsFor("nueva") } returns flowOf(emptyList())
            every { suggestionsFor(any(), any()) } returns flowOf(emptyList())
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { arg<(String) -> Unit>(3)("nueva") }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()

        compose.onNodeWithText("Menú del 21 al 27 de diciembre").assertIsDisplayed()
        compose.onNodeWithText("Compra del sábado").assertDoesNotExist()
        compose.onNodeWithText("Recetas").performClick()
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Compra del sábado").assertIsDisplayed()
    }

    /** Allí puede haber algo a medio escribir. */
    @Test
    fun siSeCambiaDeApartadoMientrasSeHaceNoSeSacaDeAlli() {
        lateinit var ready: (String) -> Unit
        val told = mutableListOf<String>()
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { ready = arg(3) }
            every { teller() } returns { told += it }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        compose.onNodeWithText("Familia").performClick()

        compose.runOnUiThread { ready("nueva") }

        compose.onNodeWithText("Buscar notas").assertIsDisplayed()
        assertEquals(listOf(MENU_LIST_READY), told)
    }

    /** Ni de otra lista en la que se esté escribiendo, ni de la búsqueda. */
    @Test
    fun siSeEstaEnOtraListaOBuscandoTampocoSeSacaDeAlli() {
        lateinit var ready: (String) -> Unit
        val told = mutableListOf<String>()
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { shoppingLists } returns MutableStateFlow(listOf(list("nueva", "Menú de la semana"), list("otra", "Compra del sábado")))
            every { itemsFor(any()) } returns flowOf(emptyList())
            every { suggestionsFor(any(), any()) } returns flowOf(emptyList())
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { ready = arg(3) }
            every { teller() } returns { told += it }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.runOnUiThread { ready("nueva") }
        compose.onNodeWithText("Menú de la semana").assertDoesNotExist()
        assertEquals(listOf(MENU_LIST_READY), told)

        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Compra").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Compra del sábado").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Pan")
        compose.runOnUiThread { ready("nueva") }
        compose.onNodeWithText("Pan").assertExists()
        compose.onNodeWithText("Menú de la semana").assertDoesNotExist()
        assertEquals(listOf(MENU_LIST_READY, MENU_LIST_READY), told)
    }

    /** Desde que se toca, aunque el menú se vea aún mientras se desvanece. */
    @Test
    fun alPasarACompraYaNoSeEstaEsperando() {
        lateinit var ready: (String) -> Unit
        val told = mutableListOf<String>()
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { ready = arg(3) }
            every { teller() } returns { told += it }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Compra").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Generar lista de la compra").assertExists()

        compose.runOnUiThread { ready("nueva") }
        assertEquals(listOf(MENU_LIST_READY), told)
    }

    /** Ni se cierran las opciones de un plato, que están encima del menú. */
    @Test
    fun conLasOpcionesDeUnPlatoALaVistaSeDiceYSiguenAlli() {
        lateinit var ready: (String) -> Unit
        val told = mutableListOf<String>()
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { ready = arg(3) }
            every { teller() } returns { told += it }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Lentejas", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Quitar del menú").assertExists()

        compose.runOnUiThread { ready("nueva") }
        compose.onNodeWithText("Quitar del menú").assertExists()
        assertEquals(listOf(MENU_LIST_READY), told)
    }

    /** R403: al volver, el menú es otro, y lo que se pidió desde el de antes no sabe qué se está haciendo en este. */
    @Test
    fun siSeSaleDelMenuYSeVuelveSeDiceYSigueLoQueSeHacia() {
        for (away in listOf("Familia" to "Planificar", "Compra" to "Menú")) for (exists in listOf(false, true)) {
            lateinit var ready: (String) -> Unit
            lateinit var found: (ShoppingListEntity) -> Unit
            val told = mutableListOf<String>()
            val viewModel = shellViewModel().apply {
                every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
                every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { found = arg(2); ready = arg(3) }
                every { teller() } returns { told += it }
            }
            shown = viewModel
            if (exists || away.first == "Compra") compose.waitForIdle() else compose.setContent { key(shown) { MainShell(shown!!) } }
            compose.onNodeWithText("Planificar").performClick()
            compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
            compose.onNodeWithText(away.first).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.onNodeWithText("Generar lista de la compra").assertDoesNotExist()
            compose.onNodeWithText(away.second).performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithContentDescription("Lentejas", substring = true).performScrollTo().performClick()
            compose.onNodeWithText("Quitar del menú").assertExists()

            compose.runOnUiThread { if (exists) found(list("hecha", "Menú de la semana")) else ready("nueva") }
            compose.onNodeWithText("Quitar del menú").assertExists()
            compose.onNodeWithText("Crear otra").assertDoesNotExist()
            assertEquals(listOf(if (exists) MENU_LIST_EXISTS else MENU_LIST_READY), told)
        }
    }

    /** Lo mismo cuando la semana ya tenía lista: la pregunta no sale encima de otra cosa. */
    @Test
    fun siYaHabiaListaYSeEstaEnOtraCosaSeDiceSinPreguntar() {
        lateinit var exists: (ShoppingListEntity) -> Unit
        val told = mutableListOf<String>()
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { exists = arg(2) }
            every { teller() } returns { told += it }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()

        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.runOnUiThread { exists(list("hecha", "Menú de la semana")) }
        compose.onNodeWithText("Crear otra").assertDoesNotExist()
        assertEquals(listOf(MENU_LIST_EXISTS), told)

        compose.onNodeWithText("Planificar").performClick()
        compose.runOnUiThread { exists(list("hecha", "Menú de la semana")) }
        compose.onNodeWithText("Crear otra").assertExists()
        assertEquals(listOf(MENU_LIST_EXISTS), told)
    }

    private fun meal(id: String, date: LocalDate, recipe: String?) = mockk<MenuItemEntity>(relaxed = true) {
        every { this@mockk.id } returns id
        every { familyId } returns "fam-1"
        every { recipeId } returns recipe
        every { recipeTitle } returns "Lentejas"
        every { plannedDate } returns date.toString()
        every { mealType } returns "LUNCH"
    }

    private fun list(id: String, name: String) =
        ShoppingListEntity(id, "fam-1", name, null, null, null, false, "2026-12-20T10:00:00Z", "2026-12-20T10:00:00Z", 1, false)
}
