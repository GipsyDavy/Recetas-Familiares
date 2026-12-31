package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NOW = "2026-12-26T10:00:00Z"
private const val ADD_FLOUR = "Añadir Harina a la lista de la compra"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp") // alta, para que la hoja quepa entera
class RecipeDetailScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val family = MutableStateFlow<String?>("fam-a")
    private val role = MutableStateFlow<String?>("OWNER")
    private val photos = MutableStateFlow(emptyList<RecipePhotoEntity>())
    private var pantry: Flow<List<StockItemEntity>> = flowOf(listOf(stock("Sal")))
    private var listed = emptyList<ShoppingListItemEntity>()
    private val lists = flowOf(listOf(ShoppingListEntity("l1", "fam-a", "Compra", null, null, null, false, NOW, NOW, 1, false)))
    private val shopping = mockk<ShoppingListRepository>(relaxed = true) {
        every { shoppingLists } returns lists
        every { itemsFor(any()) } returns flowOf(emptyList())
        coEvery { addToListOrNew(any(), any(), any(), any(), any(), any(), any()) } returns true
    }
    private var recipe = RecipeEntity("r-1", "fam-a", "Bizcocho", null, 4, null, null, null, NOW, NOW, 1, false)

    private fun stock(name: String) = StockItemEntity("s-$name", "fam-a", name, null, null, null, null, null, NOW, NOW, 1, false)
    private fun photo(id: String) = RecipePhotoEntity(id, "r-1", 1, "https://recetas.test/$id", null, null, null, null, NOW, NOW, 1, false)
    private fun ingredient(id: String, name: String) = RecipeIngredientEntity(id, "r-1", 1, name, 200.0, "g", null, NOW, NOW, 1, false)

    private var ratings = emptyList<RecipeRatingDto>()

    private fun viewModel(): RecetasViewModel {
        val session = mockk<SessionStore>(relaxed = true) {
            every { familyId } answers { family.value }
            every { familyIdFlow } returns family
            every { familyRoleFlow } returns role
            every { userId } returns "ana"
        }
        val container = mockk<AppContainer>(relaxed = true) {
            every { sessionStore } returns session
            every { recipeRepository.recipes } returns emptyFlow()
            every { database.stockDao().observeStock("fam-a") } answers { pantry }
            every { database.shoppingListDao().observeShoppingLists("fam-a") } returns lists
            every { database.shoppingListItemDao().observeItems("l1", "fam-a") } answers { flowOf(listed) }
            every { database.stockDao().observeStock("fam-b") } returns flowOf(listOf(stock("Sal")))
            every { database.shoppingListDao().observeShoppingLists("fam-b") } returns flowOf(emptyList())
            coEvery { recipeRatingRepository.loadRatings("r-1") } answers { ratings }
            every { shoppingListRepository } returns shopping
            every { recipePhotoRepository.photosFor("r-1") } returns photos
            every { database.recipeIngredientDao().observeIngredients("r-1", "fam-a") } returns flowOf(listOf(ingredient("i1", "Harina"), ingredient("i2", "Sal")))
            every { authRepository.isLoggedIn } returns true
        }
        return RecetasViewModel(container)
    }

    private fun open() {
        val viewModel = viewModel()
        compose.setContent { RecipeList(listOf(recipe), Modifier, viewModel, onRefresh = {}) }
        compose.onNodeWithText("Bizcocho").performClick()
        compose.waitForIdle()
    }

    private val checkbox = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)

    @Test
    fun loQueFaltaSeApuntaSinTacharElIngrediente() {
        open()
        compose.onAllNodesWithContentDescription("Añadir Sal a la lista de la compra").assertCountEquals(0) // esa la hay

        compose.onNodeWithContentDescription(ADD_FLOUR).assertHeightIsAtLeast(40.dp).performClick()
        compose.waitForIdle()

        coVerify(exactly = 1) { shopping.addToListOrNew("fam-a", "l1", any(), "Harina", 200.0, "g", any()) }
        compose.onNode(checkbox and hasText("Harina", substring = true)).assertIsOff().performClick().assertIsOn()
        compose.onNodeWithContentDescription(ADD_FLOUR).assertDoesNotExist() // ya preparado, no hace falta comprarlo
    }

    /** Un botón dentro de una casilla no se puede alcanzar bien con el lector de pantalla. */
    @Test
    fun elBotonNoEstaDentroDeLaCasilla() {
        open()
        val row = compose.onNode(checkbox and hasText("Harina", substring = true)).fetchSemanticsNode()
        val button = compose.onNodeWithContentDescription(ADD_FLOUR).fetchSemanticsNode()
        assert(!row.boundsInRoot.overlaps(button.boundsInRoot)) { "${row.boundsInRoot} ${button.boundsInRoot}" }
        // La cantidad queda al otro lado del botón: la dice la casilla
        assertEquals("sin preparar, 200 g", row.config[SemanticsProperties.StateDescription]) // que falta ya lo dice el texto
    }

    @Test
    fun quienNoAdministraNoPuedeApuntar() {
        role.value = "MEMBER"
        open()
        compose.onNode(checkbox and hasText("Harina", substring = true)).assertExists()
        compose.onNodeWithContentDescription(ADD_FLOUR).assertDoesNotExist()

        role.value = "ADMIN"
        compose.onNodeWithContentDescription(ADD_FLOUR).assertExists()
    }

    @Test
    fun conLaDespensaVaciaTambienSeApunta() {
        pantry = flowOf(emptyList())
        open()
        compose.onNodeWithContentDescription(ADD_FLOUR).assertExists()
        compose.onNodeWithText("falta", substring = true).assertDoesNotExist() // quien no usa la despensa no lo ve en cada línea
    }

    @Test
    fun mientrasNoSeLeeLaDespensaNoSeSabeQueFalta() {
        pantry = emptyFlow()
        open()
        compose.onNodeWithContentDescription(ADD_FLOUR).assertDoesNotExist()
    }

    /** Lo primero que llega puede ser lo último que se miró, de otra familia: para esta receta es como si no se hubiera leído. */
    @Test
    fun laDespensaDeOtraFamiliaNoCuentaEnEstaReceta() {
        pantry = emptyFlow() // la de esta no acaba de llegar
        family.value = "fam-b"
        val viewModel = viewModel()
        var showing by mutableStateOf(false)
        compose.setContent {
            val household by viewModel.household.collectAsState()
            if (showing) RecipeList(listOf(recipe), Modifier, viewModel, onRefresh = {}) else Text("de ${household?.familyId}")
        }
        compose.onNodeWithText("de fam-b").assertExists()

        family.value = "fam-a"
        showing = true
        compose.onNodeWithText("Bizcocho").performClick()

        compose.onNode(checkbox and hasText("Harina", substring = true)).assertExists()
        compose.onNodeWithText("falta", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription(ADD_FLOUR).assertDoesNotExist()
        assertEquals("fam-b", viewModel.household.value?.familyId) // seguía siendo lo de la otra
    }

    @Test
    fun desdeCienRacionesSePuedeVolverACien() {
        recipe = recipe.copy(servings = 100)
        open()
        compose.onNodeWithContentDescription("Una ración más").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Una ración menos").performClick()
        compose.onNodeWithContentDescription("99 raciones").assertExists()

        compose.onNodeWithContentDescription("Una ración más").performClick()
        compose.onNodeWithContentDescription("100 raciones").assertExists()
    }

    @Test
    fun sinPasosTambienSePuedeCocinar() {
        open() // esta receta solo tiene ingredientes
        compose.onNodeWithContentDescription("Cocinar").performClick()
        compose.onNodeWithText("Esta receta aún no tiene pasos").assertExists()
        compose.onNodeWithText("Desliza o usa las teclas de volumen para cambiar de paso").assertDoesNotExist()
    }

    @Test
    fun laValoracionMediaSeDiceUnaVez() {
        ratings = listOf(RecipeRatingDto("v1", "r-1", "ana", "Ana", 4, null, NOW, NOW, 1, false))
        open()
        compose.onNodeWithContentDescription("Valoración media: 4,0 de 5").assertExists()
        compose.onNodeWithText("4,0").assertDoesNotExist()
    }

    @Test
    fun laUnicaFotoSePuedeBorrar() {
        photos.value = listOf(photo("f1"), photo("f2"))
        open()
        compose.onAllNodesWithContentDescription("Foto. Opciones").assertCountEquals(2)

        photos.value = listOf(photo("f1"))
        compose.onNodeWithContentDescription("Foto. Opciones").performClick()
        compose.onNodeWithText("Eliminar foto").assertExists()
    }

    /** Antes de que dé tiempo a ninguna animación. */
    private fun changeFamilyHalfway() {
        compose.mainClock.autoAdvance = false
        family.value = "fam-b"
        compose.mainClock.advanceTimeBy(48)
    }

    @Test
    fun alCambiarDeFamiliaLaRecetaSeQuitaEnElActo() {
        open()
        changeFamilyHalfway()

        compose.onNode(checkbox and hasText("Harina", substring = true)).assertDoesNotExist()
    }

    @Test
    fun alCambiarDeFamiliaSeCierraElMenuDeLaReceta() {
        open()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Compartir").assertExists()

        changeFamilyHalfway()

        compose.onNodeWithText("Compartir").assertDoesNotExist()
    }

    @Test
    fun loYaApuntadoNoSeRepite() {
        listed = listOf(ShoppingListItemEntity("x", "l1", 1, "harina", null, null, false, null, NOW, NOW, 1, false))
        open()
        compose.onNodeWithContentDescription("Harina, en la lista de la compra").assertIsNotEnabled()
    }
}
