package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import io.mockk.every
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Borrar pregunta antes, la búsqueda abre lo que se pulsa y un formulario no se cierra hasta que se ha guardado. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class DetailsAndDialogsTest {

    // La versión 2 pone las corrutinas en cola, como en el móvil
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val lentils = recipe("r1", "Lentejas")
    private val stew = recipe("r2", "Lentejas de la abuela")
    private val rice = StockItemEntity("s1", "fam-1", "Arroz", null, null, null, null, "Del pueblo", T0, T0, 1L, false)
    private val note = FamilyNoteEntity("n1", "fam-1", null, null, "Secreto", "Más canela", false, T0, T0, 1L, false)
    private val myRating = RecipeRatingDto("v1", "r1", "yo", "Yo", 4, "Muy rica", T0, T0, 1L, false)
    private val photo = RecipePhotoEntity("f1", "r1", 0, "", null, "Foto del plato", null, null, "", "", 1L, false)
    private val ana = FamilyMemberDto("ana", "Ana", "ana@example.test", role = "MEMBER")
    private val told = mutableListOf<String>() // lo que sale en el aviso de siempre
    private val viewModel = shellViewModel().apply {
        every { recipes } returns MutableStateFlow(listOf(lentils, stew))
        every { filteredRecipes } returns MutableStateFlow(listOf(lentils)) // con el filtro de la despensa puesto
        every { stockItems } returns MutableStateFlow(listOf(rice))
        every { notes } returns MutableStateFlow(listOf(note))
        every { photosFor(any()) } returns flowOf(listOf(photo))
        every { recipeRatings } returns MutableStateFlow(listOf(myRating))
        every { myUserId } returns "yo"
        every { isAdmin } returns MutableStateFlow(true)
        every { displayName } returns MutableStateFlow("Yo")
        every { email } returns MutableStateFlow("yo@example.test")
        every { avatarUrl } returns MutableStateFlow(null)
        every { serverBaseUrl } returns MutableStateFlow("https://recetas.test/")
        every { emailVerified } returns MutableStateFlow(false)
        every { familyMembers } returns MutableStateFlow(listOf(ana))
        every { userRecipeRankings } returns MutableStateFlow(emptyList())
        every { familyInfo } returns MutableStateFlow(FamilyDto("fam-1", "Los de casa", role = "OWNER"))
        every { familyStats } returns MutableStateFlow(null)
        val said = told // sin «this»: MockK guarda el doble, y con él se quedaría cada pantalla en memoria
        every { teller() } returns { said += it }
        every { tellRecipeChanged("r1") } answers { said += CHANGED_MEANWHILE }
    }

    // ── Borrar ──

    @Test
    fun borrarUnaRecetaPregunta() {
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList()) // su «Eliminar» se confunde con el del menú
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        asksBeforeDeleting("¿Eliminar receta?", { verify(exactly = it) { viewModel.deleteRecipe(lentils) } }) {
            compose.onNodeWithContentDescription("Más opciones").performClick()
            compose.onNodeWithText("Eliminar").performSemanticsAction(SemanticsActions.OnClick)
        }
        compose.onNodeWithContentDescription("Más opciones").assertDoesNotExist()
    }

    @Test
    fun borrarUnaFotoPregunta() {
        compose.setContent { PhotoThumbnail(photo, onChanged = {}, onDelete = { viewModel.deletePhoto(photo) }) }
        asksBeforeDeleting("¿Eliminar foto?", { verify(exactly = it) { viewModel.deletePhoto(photo) } }) {
            compose.onNodeWithContentDescription("Foto del plato", substring = true).performSemanticsAction(SemanticsActions.OnLongClick)
            compose.onNodeWithText("Eliminar foto").performClick()
        }
    }

    @Test
    fun borrarMiValoracionPregunta() {
        compose.setContent {
            RatingsSection(listOf(myRating), "yo", RatingForm(), onSubmit = { _, _, _, _, _ -> }, onDelete = { id, onDone, onError -> viewModel.deleteRating("r1", id, onDone, onError) })
        }
        asksBeforeDeleting("¿Eliminar tu valoración?", { verify(exactly = it) { viewModel.deleteRating("r1", "v1", any(), any()) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
    }

    @Test
    fun borrarUnArticuloPregunta() {
        compose.setContent { StockList(listOf(rice), Modifier, viewModel) }
        compose.onNodeWithText("Arroz").performClick()
        asksBeforeDeleting("¿Quitar de la despensa?", { verify(exactly = it) { viewModel.deleteStockItem(rice) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    @Test
    fun borrarUnaNotaPregunta() {
        compose.setContent { NotesScreen(listOf(note), Modifier, viewModel) }
        compose.onNodeWithText("Secreto").performClick()
        asksBeforeDeleting("¿Eliminar nota?", { verify(exactly = it) { viewModel.deleteNote(note) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
        compose.onNodeWithText("Buscar notas").assertExists()
    }

    /** Antes se quedaba apartada, con el fondo rojo a la vista, aunque no se hubiera borrado. */
    @Test
    fun cancelarTrasDeslizarDevuelveLaTarjetaASuSitio() {
        var tab by mutableStateOf("despensa")
        compose.setContent {
            if (tab == "despensa") StockList(listOf(rice), Modifier, viewModel) else NotesScreen(listOf(note), Modifier, viewModel)
        }
        for ((name, card, question) in listOf(
            Triple("despensa", "Arroz", "¿Quitar de la despensa?"), Triple("notas", "Secreto", "¿Eliminar nota?")
        )) {
            tab = name
            compose.waitForIdle()
            val before = compose.onNodeWithText(card).fetchSemanticsNode().positionInRoot.x
            compose.onNodeWithText(card).performTouchInput { swipeLeft() }
            compose.onNodeWithText(question).assertExists()

            compose.onNodeWithText("Cancelar").performClick()

            compose.onNodeWithText(question).assertDoesNotExist()
            assertEquals(before, compose.onNodeWithText(card).fetchSemanticsNode().positionInRoot.x)
        }
        verify(exactly = 0) { viewModel.deleteStockItem(any()); viewModel.deleteNote(any()) }
    }

    private fun asksBeforeDeleting(question: String, deleted: (times: Int) -> Unit, delete: () -> Unit) {
        delete()
        compose.onNodeWithText(question).assertExists()
        deleted(0)
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText(question).assertDoesNotExist()
        deleted(0)

        delete()
        compose.onNode(hasText("Eliminar") and hasClickAction() and hasConfirm(question)).performClick()
        compose.waitForIdle()
        deleted(1)
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    /** R389: se pregunta por lo que se ve. Si lo cambia otra persona hay que volver a preguntar; si solo se confirma en el servidor, no. */
    private fun <T> asksAgainIfChanged(question: String, now: MutableStateFlow<List<T>>, synced: T, changed: T, deleted: (times: Int) -> Unit, confirm: String = "Eliminar", ask: () -> Unit) {
        ask()
        compose.onNodeWithText(question).assertExists() // que haya preguntado por lo de antes
        now.value = listOf(synced)
        compose.onNodeWithText(question).assertExists()
        assertEquals(emptyList<String>(), told)
        now.value = listOf(changed)
        compose.onNodeWithText(question).assertDoesNotExist()
        deleted(0)
        assertEquals(listOf(CHANGED_MEANWHILE), told) // lo cambiado puede no estar a la vista (H309)

        ask()
        compose.onNode(hasText(confirm) and hasClickAction() and hasConfirm(question)).performClick()
        compose.waitForIdle()
        deleted(1)
    }

    @Test
    fun siCambiaElArticuloLaPreguntaDeBorrarSeCierra() {
        val now = MutableStateFlow(listOf(rice))
        val milk = rice.copy(name = "Leche", updatedAt = "2026-02-01T00:00:00Z", syncVersion = 3L)
        compose.setContent { StockList(now.collectAsState().value, Modifier, viewModel) }
        compose.onNodeWithText("Arroz").performClick()
        asksAgainIfChanged("¿Quitar de la despensa?", now, rice.copy(updatedAt = "2026-01-15T00:00:00Z", syncVersion = 2L), milk,
            { verify(exactly = it) { viewModel.deleteStockItem(any()) }; verify(exactly = it) { viewModel.deleteStockItem(milk) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
    }

    @Test
    fun siCambiaElArticuloTrasDeslizarLaTarjetaVuelveASuSitio() {
        val now = MutableStateFlow(listOf(rice))
        compose.setContent { StockList(now.collectAsState().value, Modifier, viewModel) }
        val before = compose.onNodeWithText("Arroz").fetchSemanticsNode().positionInRoot.x
        compose.onNodeWithText("Arroz").performTouchInput { swipeLeft() }
        compose.onNodeWithText("¿Quitar de la despensa?").assertExists()
        now.value = listOf(rice.copy(name = "Leche"))
        compose.onNodeWithText("¿Quitar de la despensa?").assertDoesNotExist()
        assertEquals(before, compose.onNodeWithText("Leche").fetchSemanticsNode().positionInRoot.x)
        verify(exactly = 0) { viewModel.deleteStockItem(any()) }
    }

    @Test
    fun siCambiaLaNotaLaPreguntaDeBorrarSeCierra() {
        val now = MutableStateFlow(listOf(note))
        val other = note.copy(body = "Menos canela", syncVersion = 3L)
        compose.setContent { NotesScreen(now.collectAsState().value, Modifier, viewModel) }
        compose.onNodeWithText("Secreto").performClick()
        asksAgainIfChanged("¿Eliminar nota?", now, note.copy(syncVersion = 2L), other, { verify(exactly = it) { viewModel.deleteNote(any()) }; verify(exactly = it) { viewModel.deleteNote(other) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
    }

    @Test
    fun siCambiaLaNotaTrasDeslizarLaPreguntaSeCierra() {
        val now = MutableStateFlow(listOf(note))
        compose.setContent { NotesScreen(now.collectAsState().value, Modifier, viewModel) }
        val before = compose.onNodeWithText("Secreto").fetchSemanticsNode().positionInRoot.x
        compose.onNodeWithText("Secreto").performTouchInput { swipeLeft() }
        compose.onNodeWithText("¿Eliminar nota?").assertExists()
        now.value = listOf(note.copy(title = "Truco"))
        compose.onNodeWithText("¿Eliminar nota?").assertDoesNotExist()
        assertEquals(before, compose.onNodeWithText("Truco").fetchSemanticsNode().positionInRoot.x)
        verify(exactly = 0) { viewModel.deleteNote(any()) }
    }

    @Test
    fun siCambiaLaRecetaLaPreguntaDeBorrarSeCierra() {
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList())
        val now = MutableStateFlow(listOf(lentils))
        val steps = MutableStateFlow(listOf(RecipeStepEntity("p1", "r1", 1, "Cocer", null, T0, T0, 1L, false)))
        val ingredients = MutableStateFlow(listOf(RecipeIngredientEntity("i1", "r1", 1, "Lentejas", 400.0, "g", null, T0, T0, 1L, false)))
        every { viewModel.recipes } returns now
        every { viewModel.stepsFor(any()) } returns steps
        every { viewModel.ingredientsFor(any()) } returns ingredients
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        val ask: () -> Unit = {
            compose.onNodeWithContentDescription("Más opciones").performClick()
            compose.onNodeWithText("Eliminar").performSemanticsAction(SemanticsActions.OnClick)
        }
        // También si lo que cambia es un paso o un ingrediente; y no si solo reciben el identificador del servidor
        ask()
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        ingredients.value = ingredients.value.map { it.copy(id = "s2", syncVersion = 2L) }
        steps.value = steps.value.map { it.copy(id = "s1", syncVersion = 2L) }
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        ingredients.value = ingredients.value.map { it.copy(quantity = 500.0) }
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        ask()
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        steps.value = steps.value.map { it.copy(instruction = "Cocer y reposar") }
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        told.clear()

        val other = lentils.copy(title = "Lentejas con chorizo", syncVersion = 3L)
        asksAgainIfChanged("¿Eliminar receta?", now, lentils.copy(syncVersion = 2L, createdByUserId = "yo", createdByDisplayName = "Yo"), other,
            { verify(exactly = it) { viewModel.deleteRecipe(any()) }; verify(exactly = it) { viewModel.deleteRecipe(other) } }, ask = ask)
    }

    /** R396: la receta se borra con sus fotos. Las que se descargan al abrirla no las acaba de añadir nadie. */
    @Test
    fun siOtraPersonaAnadeUnaFotoLaPreguntaDeBorrarLaRecetaSeCierra() {
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList())
        val photos = MutableStateFlow(emptyList<RecipePhotoEntity>())
        every { viewModel.photosFor(any()) } returns photos
        var downloaded: (List<RecipePhotoEntity>) -> Unit = {}
        every { viewModel.loadPhotos("r1", any()) } answers { downloaded = secondArg() }
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        val added = photo.copy(id = "f2")

        askToDeleteRecipe()
        compose.onNodeWithText("¿Eliminar receta?").assertExists() // ya dibujada: si no, contaría como una de las de antes
        photos.value = listOf(photo) // llega antes de que acabe la descarga
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        compose.runOnIdle { downloaded(listOf(photo, photo.copy(id = "f3"))) }
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        photos.value = listOf(photo, photo.copy(id = "f3")) // o después
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        photos.value = listOf(photo) // con una menos se borra menos
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        assertEquals(emptyList<String>(), told)

        photos.value = listOf(photo, added)
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        assertEquals(listOf(CHANGED_MEANWHILE), told)
        askToDeleteRecipe() // al volver a preguntar, ya se veía
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        photos.value = listOf(photo, added.copy(url = "/otra.jpg"))
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        verify(exactly = 0) { viewModel.deleteRecipe(any()) }
    }

    /** H312 y R398: si ya no está, no se dice que ha cambiado. */
    @Test
    fun siOtraPersonaBorraLaRecetaNoSeDiceQueHaCambiado() {
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList())
        val now = MutableStateFlow(listOf(lentils))
        val steps = MutableStateFlow(listOf(RecipeStepEntity("p1", "r1", 1, "Cocer", null, T0, T0, 1L, false)))
        every { viewModel.recipes } returns now
        every { viewModel.stepsFor(any()) } returns steps
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        askToDeleteRecipe()
        now.value = emptyList()
        compose.waitForIdle()
        steps.value = emptyList()
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        assertEquals(emptyList<String>(), told)
    }

    /** R398: que ingredientes y pasos tarden en leerse no es que hayan cambiado. */
    @Test
    fun laRecetaNoPreguntaHastaSaberSusPasos() = asksOnceRead(stepsFirst = false)

    @Test
    fun laRecetaNoPreguntaHastaSaberSusIngredientes() = asksOnceRead(stepsFirst = true)

    private fun asksOnceRead(stepsFirst: Boolean) {
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList())
        val steps = MutableSharedFlow<List<RecipeStepEntity>>(replay = 1)
        val ingredients = MutableSharedFlow<List<RecipeIngredientEntity>>(replay = 1)
        every { viewModel.stepsFor(any()) } returns steps
        every { viewModel.ingredientsFor(any()) } returns ingredients
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        askToDeleteRecipe()
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        val arrive = listOf(
            { ingredients.tryEmit(listOf(RecipeIngredientEntity("i1", "r1", 1, "Lentejas", 400.0, "g", null, T0, T0, 1L, false))) },
            { steps.tryEmit(listOf(RecipeStepEntity("p1", "r1", 1, "Cocer", null, T0, T0, 1L, false))) }
        ).let { if (stepsFirst) it.reversed() else it }
        arrive.first()()
        compose.onNodeWithText("¿Eliminar receta?").assertDoesNotExist()
        arrive.last()()
        compose.onNodeWithText("¿Eliminar receta?").assertExists()
        assertEquals(emptyList<String>(), told)
    }

    /** R397: el servidor puede cambiar la imagen de una foto sin cambiar su identificador. */
    @Test
    fun siCambiaLaImagenLaPreguntaDeBorrarLaFotoSeCierra() {
        val photos = MutableStateFlow(listOf(photo))
        every { viewModel.photosFor(any()) } returns photos
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        val ask = {
            compose.onNodeWithContentDescription("Foto del plato. Opciones", substring = true).performScrollTo().performSemanticsAction(SemanticsActions.OnLongClick)
            compose.onNodeWithText("Eliminar foto").performClick()
        }
        for (other in listOf(photo.copy(url = "/otra.jpg"), photo.copy(url = "/otra.jpg", thumbnailUrl = "/otra-pequena.jpg"))) {
            told.clear()
            ask()
            photos.value = photos.value.map { it.copy(syncVersion = it.syncVersion + 1, updatedAt = "2026-12-21T10:00:00Z") }
            compose.onNodeWithText("¿Eliminar foto?").assertExists()
            photos.value = listOf(other)
            compose.onNodeWithText("¿Eliminar foto?").assertDoesNotExist()
            assertEquals(listOf(CHANGED_MEANWHILE), told)
        }
        verify(exactly = 0) { viewModel.deletePhoto(any()) }
    }

    private fun askToDeleteRecipe() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Eliminar").performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun siCambiaLaListaDeLaCompraLaPreguntaDeBorrarSeCierra() {
        val now = MutableStateFlow(listOf(list("l1", "fam-1", "Compra")))
        val party = now.value.single().copy(name = "Fiesta", syncVersion = 3L)
        every { viewModel.itemsFor(any()) } returns flowOf(emptyList())
        compose.setContent { ShoppingListScreen(now.collectAsState().value, Modifier, viewModel, SnackbarHostState()) }
        var name = "Compra"
        val ask: () -> Unit = {
            compose.onNodeWithContentDescription("Opciones de $name").performClick()
            compose.onNodeWithText("Borrar").performClick()
        }
        ask()
        compose.onNodeWithText("¿Borrar «Compra»?").assertExists()
        now.value = listOf(now.value.single().copy(syncVersion = 2L))
        compose.onNodeWithText("¿Borrar «Compra»?").assertExists()
        now.value = listOf(party)
        compose.onNodeWithText("¿Borrar «Compra»?").assertDoesNotExist()
        compose.onNodeWithText("¿Borrar «Fiesta»?").assertDoesNotExist()
        assertEquals(listOf(CHANGED_MEANWHILE), told)
        verify(exactly = 0) { viewModel.deleteShoppingList(any()) }
        name = "Fiesta"
        ask()
        compose.onNode(hasText("Borrar") and hasClickAction() and hasConfirm("¿Borrar «Fiesta»?")).performClick()
        verify(exactly = 1) { viewModel.deleteShoppingList(party) }
    }

    /** R392: la lista se borra con sus productos, y cambiarlos no cambia la lista. */
    @Test
    fun siCambianLosProductosDeLaListaLaPreguntaDeBorrarSeCierra() {
        val bread = ShoppingListItemEntity("i1", "l1", 0, "Pan", 1.0, "ud", false, null, T0, T0, 1L, false)
        val milk = bread.copy(id = "i2", position = 1, name = "Leche")
        val items = MutableSharedFlow<List<ShoppingListItemEntity>>(replay = 1)
        val others = MutableStateFlow(emptyList<ShoppingListItemEntity>())
        every { viewModel.itemsFor("l1") } returns items
        every { viewModel.itemsFor("l2") } returns others
        val lists = listOf(list("l1", "fam-1", "Compra"), list("l2", "fam-1", "Fiesta"))
        compose.setContent { ShoppingListScreen(lists, Modifier, viewModel, SnackbarHostState()) }
        val asked = "¿Borrar «Compra»?"
        val ask = {
            compose.onNodeWithContentDescription("Opciones de Compra").performClick()
            compose.onNodeWithText("Borrar").performClick()
        }
        fun arrive(rows: List<ShoppingListItemEntity>) { items.tryEmit(rows); compose.waitForIdle() }

        ask()
        compose.onNodeWithText(asked).assertDoesNotExist() // aún no se sabe qué lleva
        arrive(listOf(bread))
        compose.onNodeWithText(asked).assertExists()

        // Otro igual en su lugar, otro añadido, una cantidad, uno marcado, el orden y uno quitado
        val same = bread.copy(updatedAt = "2026-12-21T10:00:00Z", syncVersion = 2L)
        for (now in listOf(listOf(same.copy(id = "i9")), listOf(same, milk), listOf(same, milk.copy(quantity = 2.0)), listOf(same.copy(checked = true), milk), listOf(milk, same.copy(checked = true)), listOf(milk), emptyList())) {
            told.clear()
            arrive(now)
            compose.onNodeWithText(asked).assertDoesNotExist()
            assertEquals(listOf(CHANGED_MEANWHILE), told)
            ask()
            compose.onNodeWithText(asked).assertExists()
        }

        // Los mismos, confirmados por el servidor, o los de otra lista: la pregunta sigue
        arrive(listOf(bread))
        ask()
        compose.onNodeWithText(asked).assertExists() // que haya preguntado por los de antes
        told.clear()
        arrive(listOf(same))
        others.value = listOf(milk.copy(shoppingListId = "l2"))
        compose.onNodeWithText(asked).assertExists()
        assertEquals(emptyList<String>(), told)
        verify(exactly = 0) { viewModel.deleteShoppingList(any()) }

        compose.onNode(hasText("Borrar") and hasClickAction() and hasConfirm(asked)).performClick()
        compose.onNodeWithText(asked).assertDoesNotExist()
        verify(exactly = 1) { viewModel.deleteShoppingList(lists[0]) }
    }

    /** H309: y la valoración, que se pregunta desde la receta abierta. */
    @Test
    fun siCambiaMiValoracionSeDicePorQueSeHaCerradoLaPregunta() {
        val ratings = MutableStateFlow(listOf(myRating))
        every { viewModel.recipeRatings } returns ratings
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        compose.onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Tu valoración:"))
        val ask: () -> Unit = { compose.onNodeWithText("Eliminar").performSemanticsAction(SemanticsActions.OnClick) }
        ask()
        ratings.value = listOf(myRating.copy(stars = 1))
        compose.onNodeWithText("¿Eliminar tu valoración?").assertDoesNotExist()
        assertEquals(listOf(CHANGED_MEANWHILE), told)

        // Si ya no está, no hay nada que revisar
        ask()
        ratings.value = emptyList()
        compose.onNodeWithText("¿Eliminar tu valoración?").assertDoesNotExist()
        ratings.value = listOf(myRating.copy(stars = 1))
        compose.onNodeWithText("¿Eliminar tu valoración?").assertDoesNotExist()
        assertEquals(listOf(CHANGED_MEANWHILE), told)
    }

    /** R394: al cocinar volvía el título de cuando se abrió. */
    @Test
    fun alCocinarElTituloEsElDeAhora() {
        val recipes = MutableStateFlow(listOf(lentils))
        every { viewModel.recipes } returns recipes
        every { viewModel.stepsFor(any()) } returns flowOf(listOf(RecipeStepEntity("p1", "r1", 1, "Cocer", null, T0, T0, 1L, false)))
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        compose.onNodeWithText("Lentejas").assertExists()
        recipes.value = listOf(lentils.copy(title = "Potaje"))
        compose.onNodeWithText("Potaje").assertExists()

        compose.onNodeWithContentDescription("Cocinar").performClick()
        compose.onNodeWithContentDescription("Salir del modo cocina").assertExists()
        compose.onNodeWithText("Potaje").assertExists()
        compose.onNodeWithText("Lentejas").assertDoesNotExist()

        compose.onNodeWithContentDescription("Salir del modo cocina").performClick()
        compose.onNodeWithText("Potaje").assertExists()
    }

    /** Lo abierto se ve, y se edita, como está ahora: antes salía como estaba al abrirlo. */
    @Test
    fun loAbiertoSeVeYSeEditaComoEstaAhora() {
        val items = MutableStateFlow(listOf(rice))
        val notes = MutableStateFlow(listOf(note))
        val recipes = MutableStateFlow(listOf(lentils))
        every { viewModel.recipes } returns recipes
        every { viewModel.recipeRatings } returns MutableStateFlow(emptyList())
        var tab by mutableStateOf("despensa")
        compose.setContent {
            when (tab) {
                "despensa" -> StockList(items.collectAsState().value, Modifier, viewModel)
                "notas" -> NotesScreen(notes.collectAsState().value, Modifier, viewModel)
                else -> RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1")
            }
        }
        compose.onNodeWithText("Arroz").performClick()
        items.value = listOf(rice.copy(name = "Leche"))
        compose.onNodeWithText("Arroz").assertDoesNotExist()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Leche")).assertExists()

        tab = "notas"
        compose.onNodeWithText("Secreto").performClick()
        notes.value = listOf(note.copy(title = "Truco"))
        compose.onNodeWithText("Secreto").assertDoesNotExist()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Truco")).assertExists()

        tab = "recetas"
        compose.onNodeWithText("Lentejas").assertExists()
        recipes.value = listOf(lentils.copy(title = "Potaje"))
        compose.onNodeWithText("Lentejas").assertDoesNotExist()
        compose.onNodeWithText("Potaje").assertExists()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Editar").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(hasSetTextAction() and hasText("Potaje")).assertExists()
    }

    /** Si otra persona ya lo ha borrado, preguntar y confirmar no hace daño: no queda un botón que no responde. */
    @Test
    fun loQueYaNoEstaTambienSePuedeQuitarDeLaVista() {
        val now = MutableStateFlow(listOf(rice))
        compose.setContent { StockList(now.collectAsState().value, Modifier, viewModel) }
        compose.onNodeWithText("Arroz").performClick()
        now.value = emptyList()
        asksBeforeDeleting("¿Quitar de la despensa?", { verify(exactly = it) { viewModel.deleteStockItem(rice) } }) {
            compose.onNodeWithText("Eliminar").performClick()
        }
        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    /** El «Eliminar» del diálogo, no el que hay debajo. */
    private fun hasConfirm(question: String) = hasAnyAncestor(
        isDialog() and hasAnyDescendant(hasText(question))
    )

    // ── Buscar ──

    @Test
    fun laBusquedaAbreLaRecetaAunqueElFiltroDeLaDespensaLaOculte() {
        search("abuela", "Lentejas de la abuela")
        compose.onNodeWithContentDescription("Más opciones").assertExists()
        compose.onNodeWithText("Lentejas de la abuela").assertExists()
    }

    @Test
    fun laBusquedaAbreElArticuloDeLaDespensa() {
        search("arr", "Arroz")
        compose.onNodeWithText("Del pueblo").assertExists()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    @Test
    fun laBusquedaAbreLaNota() {
        search("secr", "Secreto")
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Buscar notas").assertExists()
    }

    @Test
    fun alAbrirLaBusquedaYaSePuedeEscribir() {
        openSearch()
        compose.onNode(hasSetTextAction() and hasText("Buscar en recetas, despensa y notas")).assertIsFocused()
    }

    @Test
    fun cambiarDeApartadoCierraLaBusqueda() {
        openSearch()
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
        compose.onNodeWithText("Buscar notas").assertExists()
    }

    @Test
    fun losResultadosHablanComoElRestoDeLaAplicacion() {
        val quick = RecipeEntity("r3", "fam-1", "Gazpacho", null, null, 10, null, "EASY", T0, T0, 1L, false)
        compose.setContent { GlobalSearchScreen("az", listOf(quick), emptyMap(), listOf(rice.copy(name = "Azafrán")), emptyList(), Modifier) { _, _ -> } }
        compose.onNodeWithText("Fácil", substring = true).assertExists()
        compose.onNodeWithText("Despensa  (1)").assertExists()
    }

    /** Mirar qué hay planificado a mitad de apuntar algo no cierra la lista ni borra lo escrito (R329). */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // sin él, tocar «Compra» no cambia de vista
    fun mirarElMenuNoBorraLoEscritoEnLaCompra() {
        val shopping = MutableStateFlow(listOf(list("l1", "fam-1", "Compra"), list("l2", "fam-1", "Fiesta")))
        val family = MutableStateFlow("fam-1")
        every { viewModel.activeFamilyId } returns family
        compose.setContent {
            var showShopping by remember { mutableStateOf(false) }
            PlanScreen(showShopping, { showShopping = it }, Modifier, menu = { Text("Semana") }) { ShoppingListScreen(shopping.collectAsState().value, Modifier, viewModel, SnackbarHostState()) }
        }
        fun write(list: String) {
            compose.onNodeWithText(list).performClick()
            compose.onNode(hasSetTextAction()).performTextInput("Pan de $list")
        }
        compose.onNodeWithText("Compra").performClick()
        write("Fiesta")
        compose.onNodeWithText("Menú").performClick()
        compose.onNodeWithText("Semana").assertExists()
        compose.onNodeWithText("Pan de Fiesta").assertDoesNotExist()

        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithText("Pan de Fiesta").assertExists()

        // Si entretanto cambia la familia, lo escrito no aparece en una lista de la otra
        compose.onNodeWithText("Menú").performClick()
        family.value = "fam-2"
        shopping.value = listOf(list("l3", "fam-2", "Mercado"))
        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithText("Mercado").performClick()
        compose.onNode(hasSetTextAction()).assertExists()
        compose.onNodeWithText("Pan de Fiesta").assertDoesNotExist()
    }

    /** Si alguien borra la lista mientras se mira el Menú, lo que se apuntaba en ella no aparece en la siguiente que se abra. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun loEscritoEnUnaListaBorradaNoApareceEnOtra() {
        val shopping = MutableStateFlow(listOf(list("l1", "fam-1", "Cena"), list("l2", "fam-1", "Fiesta")))
        compose.setContent {
            var inShopping by remember { mutableStateOf(false) }
            PlanScreen(inShopping, { inShopping = it }, Modifier, menu = { Text("Semana") }) { ShoppingListScreen(shopping.collectAsState().value, Modifier, viewModel, SnackbarHostState()) }
        }
        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithText("Fiesta").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Globos")
        compose.onNodeWithText("Menú").performClick()
        compose.onNodeWithText("Semana").assertExists()
        shopping.value = shopping.value.take(1)

        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithText("Cena").performClick()

        compose.onNode(hasSetTextAction()).assertExists()
        compose.onNodeWithText("Globos").assertDoesNotExist()
    }

    /** Quien deja de administrar la familia no se queda con una pregunta que el servidor va a rechazar (R349). */
    @Test
    @Config(qualifiers = SMALL)
    fun sinPermisoSeCierraLoQueSeIbaACambiarEnLaCompra() {
        val admin = MutableStateFlow(true)
        every { viewModel.isAdmin } returns admin
        every { viewModel.itemsFor(any()) } returns flowOf(listOf(ShoppingListItemEntity("i1", "l1", 0, "Pan", null, null, false, null, T0, T0, 1L, false)))
        every { viewModel.habitualesFor(any()) } returns flowOf(emptyList())
        compose.setContent { ShoppingListScreen(listOf(list("l1", "fam-1", "Compra")), Modifier, viewModel, SnackbarHostState()) }
        fun closes(shown: String, open: () -> Unit) {
            admin.value = true
            compose.waitForIdle()
            open()
            compose.onNodeWithText(shown).assertExists()
            admin.value = false
            compose.onNodeWithText(shown).assertDoesNotExist()
            admin.value = true // y al recuperarlo no vuelve sola
            compose.onNodeWithText(shown).assertDoesNotExist()
        }
        fun menu(option: String) {
            compose.onNodeWithContentDescription("Opciones de Compra").performClick()
            compose.onNodeWithText(option).performClick()
        }
        closes("¿Borrar «Compra»?") { menu("Borrar") }
        closes("Renombrar lista") { menu("Renombrar") }
        compose.onNodeWithText("Compra").performClick()
        closes("Producto") { compose.onNodeWithText("Pan").performClick() }
        closes("Habituales") { compose.onNodeWithText("Habituales", substring = true).performClick() }
        verify(exactly = 0) { viewModel.deleteShoppingList(any()) }
    }

    // ── Un formulario a medias ──

    /** Cambiar de apartado, ir al perfil o buscar taparían lo que se está escribiendo (H288). */
    @Test
    fun conUnFormularioAMediasSePreguntaAntesDeIrAOtraParte() {
        compose.setContent { MainShell(viewModel) }
        val ways = listOf<Pair<String, () -> Unit>>(
            "Buscar en la despensa" to { compose.onNodeWithText("Despensa").performClick() },
            "yo@example.test" to { compose.onNodeWithContentDescription("Mi perfil", useUnmergedTree = true).performClick() },
            "Buscar en recetas, despensa y notas" to { compose.onNodeWithContentDescription("Buscar en todo").performClick() }
        )
        for ((there, go) in ways) {
            compose.onNodeWithText("Familia").performClick()
            writeNote()
            go()
            compose.onNodeWithText("Seguir editando").performClick()
            compose.onNodeWithText("Bizcocho").assertExists()
            compose.onNodeWithText(there, substring = true).assertDoesNotExist()

            go()
            compose.onNodeWithText("Salir sin guardar").performClick()
            compose.onAllNodesWithText(there, substring = true).onFirst().assertExists()
            compose.onNodeWithText("Bizcocho").assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("Cerrar búsqueda").performClick()
        compose.onNodeWithText("Buscar notas").assertExists() // el formulario dejado no vuelve
    }

    /** Lo de debajo sigue ahí aunque se vean resultados, pero no se puede tocar: lo que se empezase quedaría tapado (R374, H297). */
    @Test
    fun buscarNoCierraLoQueHabiaAbierto() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Secreto").performClick()
        val edit = compose.onNodeWithText("Editar").fetchSemanticsNode().boundsInRoot.center
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Escribe al menos dos letras").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("a")
        compose.onNodeWithText("Escribe al menos dos letras").assertExists()
        compose.onRoot().performTouchInput { click(edit) } // donde estaba «Editar»
        compose.onNodeWithText("Más canela").assertDoesNotExist()
        compose.onNodeWithText("Editar").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("rr")
        compose.onNodeWithText("Despensa  (1)").assertExists()
        compose.onNodeWithText("Más canela").assertDoesNotExist()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
        compose.onNodeWithText("Más canela").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Buscar notas").assertIsDisplayed()
    }

    /** Al dejar la edición, la receta de debajo no ocupa la pantalla mientras se busca (H296). */
    @Test
    @Suppress("DEPRECATION")
    fun buscarDesdeUnaRecetaQueSeEditaConservaLasBarras() {
        compose.activity.window.statusBarColor = android.graphics.Color.RED
        val bar = compose.activity.window.statusBarColor
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Lentejas").performClick()
        compose.waitForIdle()
        assertEquals(android.graphics.Color.TRANSPARENT, compose.activity.window.statusBarColor)
        compose.onNodeWithText("Despensa").assertDoesNotExist()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onAllNodesWithText("Editar").onLast().performSemanticsAction(SemanticsActions.OnClick) // la del menú, no la de la valoración
        compose.onNodeWithContentDescription("Buscar en todo").performClick()

        compose.onNodeWithText("Despensa").assertIsDisplayed()
        compose.onNodeWithContentDescription("Más opciones").assertDoesNotExist()
        assertEquals(bar, compose.activity.window.statusBarColor)

        compose.onNodeWithContentDescription("Cerrar búsqueda").performClick()
        compose.onNodeWithContentDescription("Más opciones").assertIsDisplayed()
        compose.onNodeWithText("Despensa").assertDoesNotExist()
    }

    /** Cada receta cambia las barras al abrirse y las devuelve al irse: la que se va no se las quita a la que llega (R381). */
    @Test
    @Suppress("DEPRECATION")
    fun deUnaRecetaAOtraLasBarrasSonDeLaQueLlega() {
        compose.activity.window.statusBarColor = android.graphics.Color.RED
        compose.setContent { MainShell(viewModel) }
        searchWhileEditing()
        compose.onNode(hasSetTextAction()).performTextInput("abuela")
        compose.onNode(hasText("Lentejas de la abuela") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(android.graphics.Color.TRANSPARENT, compose.activity.window.statusBarColor)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(android.graphics.Color.RED, compose.activity.window.statusBarColor)
    }

    /** Mientras se despide, la receta de debajo no vuelve a ocupar la pantalla (H303). */
    @Test
    @Suppress("DEPRECATION")
    fun alIrseDeLaBusquedaAOtroApartadoNoParpadeanLasBarras() {
        compose.activity.window.statusBarColor = android.graphics.Color.RED
        compose.setContent { MainShell(viewModel) }
        searchWhileEditing()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Despensa").performClick()
        repeat(20) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals(android.graphics.Color.RED, compose.activity.window.statusBarColor)
            compose.onNode(hasText("Despensa") and hasClickAction()).assertExists()
        }
    }

    private fun searchWhileEditing() {
        compose.onNodeWithText("Lentejas").performClick()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onAllNodesWithText("Editar").onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
    }

    @Test
    fun atrasCierraLaBusquedaAntesQueLaNotaDeDebajo() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Secreto").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Editar nota").assertDoesNotExist()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
        compose.onNodeWithText("Más canela").assertExists()
        compose.onNodeWithText("Eliminar").assertExists()
    }

    @Test
    fun conElFormularioSinTocarNoSePregunta() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithContentDescription("Nueva nota").performClick()
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertExists()

        // Y cerrado el formulario, tampoco
        compose.onNodeWithText("Familia").performClick()
        writeNote()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    @Test
    fun tocarElMismoApartadoNoPregunta() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        writeNote()
        compose.onNode(hasText("Familia") and isSelectable()).performClick()
        compose.onNodeWithText("Seguir editando").assertDoesNotExist()
        compose.onNodeWithText("Bizcocho").assertExists()
    }

    @Test
    fun mientrasSeGuardaUnaRecetaNoSeCambiaDeApartado() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithContentDescription("Nueva receta").performClick()
        compose.onNode(hasText("Título *") and hasSetTextAction()).performTextInput("Tarta")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar receta"))
        compose.onNodeWithText("Guardar receta").performClick()
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertDoesNotExist()
        compose.onNodeWithText("Seguir editando").assertDoesNotExist()
        compose.onNodeWithText("Guardar receta").assertExists()
    }

    @Test
    fun dosToquesSeguidosLoPidenUnaVez() {
        val sending = Sending()
        var asked = 0
        repeat(2) { sending.send(onDone = {}) { _, _ -> asked++ } }
        assertEquals(1, asked)
    }

    /** Si no, al abrir otra vez el nombre después de guardarlo saldría el fallo de antes. */
    @Test
    fun elMotivoDeAntesSeVaAlVolverAEnviar() {
        val sending = Sending()
        sending.send(onDone = {}) { _, onError -> onError("No ha podido ser") }
        assertEquals("No ha podido ser", sending.problem)
        sending.send(onDone = {}) { onDone, _ -> onDone() }
        assertEquals(null, sending.problem)
    }

    /** El motivo sale al final de un diálogo que en pantallas bajas, con la letra grande, no cabe entero (H299). */
    @Test
    @Config(qualifiers = SMALL, fontScale = 1.5f)
    fun elMotivoSeVeAunqueElDialogoNoQuepa() {
        val answer = Answer()
        every { viewModel.updateMember(any(), any(), any(), any(), any(), any(), any(), any()) } answers { answer.take(arg(6), arg(7)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasText("Contraseña")).performClick()
        compose.onNodeWithText("Definir temporal").performClick()
        compose.onNode(hasText("Contraseña temporal")).performTextInput("x".repeat(12))
        compose.onNode(hasText("Guardar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("No ha podido ser").assertIsDisplayed()
    }

    private fun writeNote() {
        compose.onNodeWithContentDescription("Nueva nota").performClick()
        compose.onNode(hasText("Título") and hasSetTextAction()).performTextInput("Bizcocho")
    }

    private fun list(id: String, family: String, name: String) = ShoppingListEntity(id, family, name, null, null, null, false, T0, T0, 1L, false)

    private fun openSearch() {
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
    }

    private fun search(typed: String, result: String) {
        openSearch()
        compose.onNodeWithText("Buscar en recetas, despensa y notas").performTextInput(typed)
        compose.onNodeWithText(result).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
    }

    // ── Formularios que esperan al servidor ──

    @Test
    @Config(qualifiers = SMALL)
    fun invitarNoSeCierraHastaQueSale() {
        val answer = Answer()
        every { viewModel.inviteMember("fam-1", "leo@example.test", "MEMBER", any(), any()) } answers { answer.take(arg(3), arg(4)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithText("Invitar miembro a la familia").performScrollTo().performClick()
        staysOpen(answer, "Email del miembro", "leo@example.test", "Invitar", listOf("Rol"))
    }

    @Test
    @Config(qualifiers = SMALL)
    fun crearUnaFamiliaNoSeCierraHastaQueSale() {
        val answer = Answer()
        every { viewModel.createFamily("Los López", any(), any()) } answers { answer.take(arg(1), arg(2)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithText("Crear familia").performScrollTo().performClick()
        staysOpen(answer, "Nombre de la nueva familia", "Los López", "Crear")
    }

    @Test
    @Config(qualifiers = SMALL)
    fun editarAUnaPersonaNoSeCierraHastaQueSale() {
        val answer = Answer()
        every { viewModel.updateMember("fam-1", "ana", "Ana María", "ana@example.test", null, null, any(), any()) } answers {
            answer.take(arg(6), arg(7))
        }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
        compose.onNodeWithText("Editar").performClick()
        staysOpen(answer, "Nombre", "Ana María", "Guardar", listOf("Email", "Contraseña"))
    }

    @Test
    @Config(qualifiers = SMALL)
    fun verificarElCorreoNoSeCierraHastaQueSale() {
        val answer = Answer()
        every { viewModel.confirmEmailVerification("ABC", any(), any()) } answers { answer.take(arg(1), arg(2)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithText("Ya tengo el código").performScrollTo().performClick()
        staysOpen(answer, "Código del correo", "ABC", "Verificar")
    }

    @Test
    @Config(qualifiers = SMALL)
    fun cambiarElNombreNoSeCierraHastaQueSale() {
        val answer = Answer()
        every { viewModel.updateDisplayName("Yo misma", any(), any()) } answers { answer.take(arg(1), arg(2)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()
        staysOpen(answer, "Nombre", "Yo misma", "Guardar", dialog = false) {
            compose.onNodeWithContentDescription("Editar nombre").assertIsNotEnabled()
        }
    }

    @Test
    @Config(qualifiers = SMALL)
    fun laContrasenaTemporalNoSeCambiaMientrasSeGuarda() {
        val answer = Answer()
        every { viewModel.updateMember(any(), any(), any(), any(), any(), any(), any(), any()) } answers { answer.take(arg(6), arg(7)) }
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasText("Contraseña")).performClick()
        compose.onNodeWithText("Definir temporal").performClick()
        compose.onNode(hasText("Contraseña temporal")).performTextInput("x".repeat(12))
        compose.onNode(hasText("Guardar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, answer.asked)
        compose.onNode(hasText("Contraseña temporal")).assertIsNotEnabled()
    }

    @Test
    fun valorarNoSeCierraHastaQueSale() {
        val answer = Answer()
        compose.setContent {
            RatingsSection(listOf(myRating), "yo", remember { RatingForm() }, onSubmit = { _, _, _, onDone, onError -> answer.take(onDone, onError) }, onDelete = { _, _, _ -> })
        }
        compose.onNodeWithText("Editar").performClick()
        staysOpen(answer, "Comentario (opcional)", "Le falta sal", "Guardar", dialog = false) {
            compose.onNodeWithText("Editar").assertIsNotEnabled()
            compose.onNodeWithText("Eliminar").assertIsNotEnabled()
            compose.onNodeWithContentDescription("5 estrellas").assertIsNotEnabled()
        }
    }

    /** Con mala conexión, la de antes llega cuando ya se ha escrito otra (R379). */
    @Test
    fun laValoracionDeAntesNoPisaLaQueSeEstaEnviando() {
        val (answer, ratings) = longRecipe()
        rate("Le falta sal")
        ratings.value = listOf(myRating)
        compose.onNodeWithText("Muy rica").assertExists()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNode(hasSetTextAction() and hasText("Le falta sal")).assertExists()

        compose.onNodeWithText("Guardar").performSemanticsAction(SemanticsActions.OnClick) // ha quedado más abajo
        verify { viewModel.submitRating("r1", 2, "Le falta sal", "v1", any(), any()) }
    }

    @Test
    fun laValoracionDeAntesSeCopiaSiNoSeHaEscritoNada() {
        val (_, ratings) = longRecipe()
        compose.onNodeWithText("Añadir valoración").performClick()
        ratings.value = listOf(myRating)
        compose.onNode(hasSetTextAction() and hasText("Muy rica")).assertExists()
    }

    /** Las valoraciones van al final de una lista: lejos de ellas dejan de existir (R380). */
    @Test
    fun alDesplazarLaRecetaNoSePierdeLaValoracion() {
        val (answer, _) = longRecipe()
        rate("Le falta sal")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Valoraciones").assertDoesNotExist()
        toRatings()
        compose.onNodeWithText("Enviando…").assertExists()
        compose.onNodeWithText("Guardar").assertIsNotEnabled()

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        toRatings()
        compose.onNodeWithText("No ha podido ser").assertExists()
        compose.onNode(hasSetTextAction() and hasText("Le falta sal")).assertExists()
        assertEquals(1, answer.asked)
        assertEquals(emptyList<String>(), told)
    }

    @Test
    fun siSeSaleDeLaRecetaElFalloAlValorarSeDiceIgual() {
        val (answer, _) = longRecipe()
        rate("Le falta sal")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Buscar receta o ingrediente").assertExists()
        assertEquals(emptyList<String>(), told)
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        assertEquals(listOf("No ha podido ser"), told)
    }

    /** H304: el fallo llega con las valoraciones fuera de la vista, y se sale sin volver a ellas. */
    @Test
    fun siElFalloAlValorarNoSeHaVistoSeDiceAlSalir() {
        val (answer, _) = longRecipe()
        rate("Le falta sal")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), told)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf("No ha podido ser"), told)
    }

    @Test
    fun siSeCancelaLaValoracionQueFalloAlSalirNoSeDiceNada() {
        val (answer, _) = longRecipe()
        rate("Le falta sal")
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("Cancelar").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), told)
    }

    /** R386: la búsqueda tapa el perfil, y de ella se va a otro apartado sin volver a verlo. */
    @Test
    fun siElFalloDelNombreLlegaDetrasDeLaBusquedaSeDiceAlIrse() {
        val answer = Answer()
        every { viewModel.updateDisplayName(any(), any(), any()) } answers { answer.take(arg(1), arg(2)) }
        compose.setContent { MainShell(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()
        compose.onAllNodes(hasText("Guardar") and hasClickAction() and isEnabled()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, answer.asked)
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), told)
        compose.onNode(hasText("Despensa") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf("No ha podido ser"), told)
    }

    /** R390: el diálogo se quita al cambiar de familia, y el fallo que llegaba después no se decía. */
    @Test
    @Config(qualifiers = SMALL)
    fun siCambiaLaFamiliaElFalloDeUnDialogoDelPerfilSeDiceIgual() {
        val family = MutableStateFlow("fam-1")
        every { viewModel.activeFamilyId } returns family
        val answer = Answer()
        every { viewModel.inviteMember(any(), any(), any(), any(), any()) } answers { answer.take(arg(3), arg(4)) }
        every { viewModel.updateMember(any(), any(), any(), any(), any(), any(), any(), any()) } answers { answer.take(arg(6), arg(7)) }
        compose.setContent { ProfileScreen(viewModel) }
        val invite: () -> Unit = {
            compose.onNodeWithText("Invitar miembro a la familia").performScrollTo().performClick()
            compose.onNodeWithText("Email del miembro").performTextInput("leo@example.test")
            compose.onNodeWithText("Invitar").performClick()
        }
        val change: () -> Unit = {
            compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
            compose.onAllNodesWithText("Editar").onLast().performClick()
            compose.onNode(hasText("Guardar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        }
        for (ask in listOf(invite, change)) {
            told.clear()
            family.value = "fam-1"
            compose.waitForIdle()
            ask()
            family.value = "fam-2"
            compose.waitForIdle()
            compose.onNode(isDialog()).assertDoesNotExist()
            assertEquals(emptyList<String>(), told)
            compose.runOnUiThread { answer.failed("No ha podido ser") }
            assertEquals(listOf("No ha podido ser"), told)

            // Si se cancela después de verlo, no se repite
            told.clear()
            ask()
            compose.runOnUiThread { answer.failed("Tampoco") }
            compose.onNodeWithText("Tampoco").assertExists()
            compose.onNode(hasText("Cancelar") and hasAnyAncestor(isDialog())).performClick()
            compose.waitForIdle()
            assertEquals(emptyList<String>(), told)
        }
        assertEquals(4, answer.asked)
    }

    /** H307: el lápiz volvía a poner el nombre de antes sobre lo escrito. */
    @Test
    fun conElNombreAbiertoElLapizNoBorraLoEscrito() {
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Editar nombre").assertIsNotEnabled()
        compose.onAllNodes(hasText("Cancelar") and hasClickAction()).onFirst().performClick()
        compose.onNodeWithContentDescription("Editar nombre").assertIsEnabled()
    }

    @Test
    fun siSeCancelaElNombreQueFalloAlSalirNoSeDiceNada() {
        every { viewModel.updateDisplayName(any(), any(), any()) } answers { arg<(String) -> Unit>(2)("No ha podido ser") }
        var open by mutableStateOf(true)
        compose.setContent { if (open) ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()
        compose.onAllNodes(hasText("Guardar") and hasClickAction() and isEnabled()).onFirst().performClick()
        compose.onNodeWithText("No ha podido ser").assertExists()
        compose.onAllNodes(hasText("Cancelar") and hasClickAction()).onFirst().performClick()
        open = false
        compose.waitForIdle()
        assertEquals(emptyList<String>(), told)
    }

    /** R382: el motivo sale junto al botón; si ya no hay botón, en el aviso de siempre. */
    @Test
    fun siSeSaleDelPerfilElFalloAlCambiarElNombreSeDiceIgual() {
        val answer = Answer()
        every { viewModel.updateDisplayName(any(), any(), any()) } answers { answer.take(arg(1), arg(2)) }
        var open by mutableStateOf(true)
        compose.setContent { if (open) ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()
        compose.onAllNodes(hasText("Guardar") and hasClickAction() and isEnabled()).onFirst().performClick()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("No ha podido ser").assertExists()
        assertEquals(emptyList<String>(), told)

        compose.onAllNodes(hasText("Guardar") and hasClickAction()).onFirst().performClick()
        open = false
        compose.waitForIdle()
        compose.runOnUiThread { answer.failed("Tampoco") }
        assertEquals(listOf("Tampoco"), told)
    }

    /** Una receta sin valorar y tan larga que las valoraciones no caben con el principio. */
    private fun longRecipe(): Pair<Answer, MutableStateFlow<List<RecipeRatingDto>>> {
        val answer = Answer()
        val ratings = MutableStateFlow(emptyList<RecipeRatingDto>())
        every { viewModel.recipeRatings } returns ratings
        every { viewModel.photosFor(any()) } returns flowOf(emptyList())
        every { viewModel.stepsFor(any()) } returns flowOf(List(40) { RecipeStepEntity("p$it", "r1", it + 1, "Paso número $it", null, T0, T0, 1L, false) })
        every { viewModel.submitRating(any(), any(), any(), any(), any(), any()) } answers { answer.take(arg(4), arg(5)) }
        compose.setContent { RecipeList(listOf(lentils), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        toRatings()
        return answer to ratings
    }

    private fun toRatings() {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Valoraciones"))
    }

    private fun rate(comment: String) {
        compose.onNodeWithText("Añadir valoración").performClick()
        compose.onNodeWithContentDescription("2 estrellas").performClick()
        compose.onNodeWithText("Comentario (opcional)").performTextInput(comment)
        compose.onNodeWithText("Guardar").performClick()
    }

    /** R385: el formulario solo se cierra si se ha borrado. */
    @Test
    fun siFallaElBorradoDeMiValoracionSeDiceYNoSePierdeLoEscrito() {
        val answer = deletingMyRating()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Le falta sal. ")
        deleteMyRating()
        assertEquals(1, answer.asked)
        compose.onNodeWithText("Eliminando…").assertExists()
        compose.onNodeWithText("Eliminar").assertIsNotEnabled()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("No ha podido ser").assertExists()
        compose.onNode(hasSetTextAction() and hasText("Le falta sal. ", substring = true)).assertExists()

        compose.onNodeWithText("Guardar").performClick() // ahora se envía, no se elimina
        compose.onNodeWithText("Enviando…").assertExists()
        compose.runOnUiThread { answer.failed("Tampoco") }

        deleteMyRating()
        compose.runOnUiThread { answer.done() }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun siFallaElBorradoSinElFormularioAbiertoTambienSeDice() {
        val answer = deletingMyRating()
        deleteMyRating()
        compose.onNodeWithText("Eliminando…").assertExists()
        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("No ha podido ser").assertExists()

        compose.onNodeWithText("Editar").performClick()
        compose.onNodeWithText("No ha podido ser").assertDoesNotExist()
    }

    /** R384: se pregunta por una valoración; si llega otra, o cambia, no se borra sin volver a preguntar. */
    @Test
    fun siCambiaMiValoracionLaPreguntaDeBorrarSeCierra() {
        val asked = "¿Eliminar tu valoración?"
        var mine by mutableStateOf(myRating, neverEqualPolicy()) // que avise también si llega otra igual
        val deleted = mutableListOf<String>()
        var drawn = 0
        compose.setContent { SideEffect { drawn++ }; RatingsSection(listOf(mine), "yo", remember { RatingForm() }, onSubmit = { _, _, _, _, _ -> }, onDelete = { id, _, _ -> deleted += id }) }
        for (other in listOf(myRating.copy(id = "v2"), myRating.copy(id = "v2", syncVersion = 2L), myRating.copy(id = "v2", stars = 1, syncVersion = 2L))) {
            compose.onNodeWithText("Eliminar").performClick()
            val before = drawn
            mine = mine.copy() // la misma, otra vez: la pregunta sigue
            compose.onNodeWithText(asked).assertExists()
            assertEquals(before + 1, drawn)
            mine = other
            compose.onNodeWithText(asked).assertDoesNotExist()
        }
        assertEquals(emptyList<String>(), deleted)
        deleteMyRating()
        assertEquals(listOf("v2"), deleted)
    }

    /** R388: la respuesta del borrado cerraba la valoración nueva que se estuviera escribiendo. */
    @Test
    fun mientrasSeBorraMiValoracionNoSeEmpiezaOtra() {
        val answer = Answer()
        var ratings by mutableStateOf(listOf(myRating))
        compose.setContent {
            RatingsSection(ratings, "yo", remember { RatingForm() }, onSubmit = { _, _, _, _, _ -> }, onDelete = { _, onDone, onError -> answer.take(onDone, onError) })
        }
        for (ends in listOf({ answer.failed("No ha podido ser") }, { answer.done() })) {
            ratings = listOf(myRating)
            deleteMyRating()
            ratings = emptyList() // la lista llega sin ella antes que la respuesta
            compose.onNodeWithText("Añadir valoración").assertIsNotEnabled()
            compose.onNodeWithText("Eliminando…").assertExists()
            compose.runOnUiThread { ends() }
            compose.onNodeWithText("Añadir valoración").assertIsEnabled()
            compose.onNodeWithText("Eliminando…").assertDoesNotExist()
            compose.onAllNodesWithText("No ha podido ser").assertCountEquals(if (answer.asked == 1) 1 else 0)
        }
    }

    /** R387: volvía a empezar, y se perdía lo escrito. */
    @Test
    fun conElFormularioAbiertoNoSePuedeVolverAEditar() {
        deletingMyRating()
        compose.onNodeWithText("Editar").assertIsEnabled().performClick()
        compose.onNodeWithText("Editar").assertIsNotEnabled()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Editar").assertIsEnabled()
    }

    private fun deletingMyRating(): Answer {
        val answer = Answer()
        compose.setContent {
            RatingsSection(listOf(myRating), "yo", remember { RatingForm() }, onSubmit = { _, _, _, onDone, onError -> answer.take(onDone, onError) },
                onDelete = { _, onDone, onError -> answer.take(onDone, onError) })
        }
        return answer
    }

    private fun deleteMyRating() {
        compose.onNodeWithText("Eliminar").performClick()
        compose.onNode(hasText("Eliminar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
    }

    @Test
    fun alVolverAValorarNoSigueElErrorDeAntes() {
        compose.setContent {
            RatingsSection(listOf(myRating), "yo", remember { RatingForm() }, onSubmit = { _, _, _, _, onError -> onError("No ha podido ser") }, onDelete = { _, _, _ -> })
        }
        compose.onNodeWithText("Editar").performClick()
        compose.onNodeWithText("Guardar").performClick()
        compose.onNodeWithText("No ha podido ser").assertExists()
        compose.onNodeWithText("Cancelar").performClick()

        compose.onNodeWithText("Editar").performClick()

        compose.onNodeWithText("No ha podido ser").assertDoesNotExist()
    }

    /** Lo que responde el servidor, cuando la prueba quiere. */
    private class Answer {
        var asked = 0
        lateinit var done: () -> Unit
        lateinit var failed: (String) -> Unit
        fun take(onDone: () -> Unit, onError: (String) -> Unit) {
            asked++
            done = onDone
            failed = onError
        }
    }

    /** [others]: los demás campos. Mientras se envía nada se puede cambiar: al llegar el éxito se perdería (R375). */
    private fun staysOpen(
        answer: Answer, field: String, typed: String, button: String,
        others: List<String> = emptyList(), dialog: Boolean = true, whileSending: () -> Unit = {}
    ) {
        val input = hasSetTextAction() and hasText(field)
        var save = hasText(button) and hasClickAction() // el perfil tiene otro «Guardar», más abajo
        if (dialog) save = save and hasAnyAncestor(isDialog())
        // El motivo sale al final: si no cabe, hay que poder llegar a él (H299)
        if (dialog) compose.onNode(input).assert(hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)))
        compose.onNode(input).performTextReplacement(typed)
        compose.onAllNodes(save).onFirst().performClick()
        assertEquals(1, answer.asked)
        compose.onAllNodes(save).onFirst().assertIsNotEnabled()
        for (label in others + field) compose.onNode(hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).assertIsNotEnabled()
        for (list in others) compose.onNode(hasText(list) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).performTouchInput { click() }
        compose.onNodeWithText("Enviando…").assertExists()
        compose.onNodeWithText("Administrador").assertDoesNotExist()
        compose.onNodeWithText("Definir temporal").assertDoesNotExist()
        whileSending()

        compose.runOnUiThread { answer.failed("No ha podido ser") }
        compose.onNodeWithText("No ha podido ser").assertExists()
        compose.onNode(input and hasText(typed)).assertExists()

        compose.onAllNodes(save).onFirst().assertIsEnabled().performClick()
        assertEquals(2, answer.asked)
        compose.onNodeWithText("No ha podido ser").assertDoesNotExist()
        compose.runOnUiThread { answer.done() }
        compose.onNode(input).assertDoesNotExist()
    }

    private fun recipe(id: String, title: String) = RecipeEntity(id, "fam-1", title, null, null, null, null, null, T0, T0, 1L, false)

    private companion object {
        const val T0 = "2026-12-20T10:00:00Z"

        /** Con la ventana grande, Robolectric no deja de medir los diálogos que se abren sobre el perfil. */
        const val SMALL = "w320dp-h470dp"
    }
}
