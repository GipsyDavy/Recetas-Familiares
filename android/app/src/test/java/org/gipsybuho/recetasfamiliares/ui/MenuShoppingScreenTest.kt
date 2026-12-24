package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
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
    private var canMake by mutableStateOf(true)
    private var making by mutableStateOf(false)

    private fun show(vararg items: MenuItemEntity) = compose.setContent {
        MenuScreen(
            menuItems = items.toList(), recipes = emptyList(), recipeCovers = emptyMap(),
            isRefreshing = false, onRefresh = {}, onAssignToMenu = { _, _, _ -> }, onRemoveFromMenu = {}, onNavigateToRecipe = {},
            canMakeShoppingList = canMake, makingShoppingList = making,
            onMakeShoppingList = { week, another, onExisting ->
                asked += week to another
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

    @Test
    fun laCompraAbreLaListaPedidaAunqueLlegueDespues() {
        val viewModel = mockk<RecetasViewModel>(relaxed = true) {
            every { isRefreshing } returns MutableStateFlow(false)
            every { hapticsEnabled } returns MutableStateFlow(false)
            every { isAdmin } returns MutableStateFlow(true)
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
        val viewModel = shellViewModel().apply {
            every { menuItems } returns MutableStateFlow(listOf(meal("m1", monday, "r1")))
            every { makeShoppingListFromMenu(monday, false, any(), any()) } answers { ready = arg(3) }
        }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Generar lista de la compra").performScrollTo().performClick()
        compose.onNodeWithText("Familia").performClick()

        compose.runOnUiThread { ready("nueva") }

        compose.onNodeWithText("Buscar notas").assertIsDisplayed()
    }

    private fun meal(id: String, date: LocalDate, recipe: String?) = mockk<MenuItemEntity>(relaxed = true) {
        every { this@mockk.id } returns id
        every { recipeId } returns recipe
        every { recipeTitle } returns "Lentejas"
        every { plannedDate } returns date.toString()
        every { mealType } returns "LUNCH"
    }

    private fun list(id: String, name: String) =
        ShoppingListEntity(id, "fam-a", name, null, null, null, false, "2026-12-20T10:00:00Z", "2026-12-20T10:00:00Z", 1, false)
}
