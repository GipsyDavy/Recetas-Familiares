package org.gipsybuho.recetasfamiliares.ui

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.gipsybuho.recetasfamiliares.MainActivity
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.gipsybuho.recetasfamiliares.ui.theme.AppTheme
import org.gipsybuho.recetasfamiliares.ui.theme.ThemeMode
import org.gipsybuho.recetasfamiliares.core.SoundLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lo que la pantalla principal lee al abrirse. */
internal fun shellViewModel(steps: Flow<List<RecipeStepEntity>> = flowOf(emptyList())) = mockk<RecetasViewModel>(relaxed = true) {
    every { isRefreshing } returns MutableStateFlow(false)
    every { hapticsEnabled } returns MutableStateFlow(false)
    every { formOwner() } returns FormOwner("fam-1", "user-1", 0)
    every { stepsFor(any()) } returns steps
    every { ingredientsFor(any()) } returns flowOf(emptyList())
    every { isFavorite(any()) } returns flowOf(false)
    every { conversations } returns MutableStateFlow(emptyList())
    every { conversationsLoaded } returns MutableStateFlow(true)
    every { conversationsFailed } returns MutableStateFlow(false)
    every { privateChatUnread } returns MutableStateFlow(emptyMap())
    every { userMessage } returns MutableSharedFlow()
    every { recipeHasMore } returns MutableStateFlow(false)
    every { recipeCovers } returns MutableStateFlow(emptyMap())
    every { photosFor(any()) } returns flowOf(emptyList())
    every { recipeRatings } returns MutableStateFlow(emptyList())
    every { families } returns MutableStateFlow(emptyList())
    every { activeFamilyId } returns MutableStateFlow("fam-1")
    every { chatMessages } returns MutableStateFlow(emptyList())
    every { chatConnected } returns MutableStateFlow(true)
    every { chatLoading } returns MutableStateFlow(false)
    every { chatFailed } returns MutableStateFlow(false)
    every { chatHasMoreOlder } returns MutableStateFlow(false)
    every { privateMessages } returns MutableStateFlow(emptyList())
    every { privateChatConnected } returns MutableStateFlow(true)
    every { privateChatLoading } returns MutableStateFlow(false)
    every { privateChatFailed } returns MutableStateFlow(false)
    every { privateChatHasMoreOlder } returns MutableStateFlow(false)
    every { recipes } returns MutableStateFlow(emptyList())
    every { filteredRecipes } returns MutableStateFlow(emptyList())
    every { filterByStock } returns MutableStateFlow(false)
    every { stockItems } returns MutableStateFlow(emptyList())
    every { shoppingLists } returns MutableStateFlow(emptyList())
    every { notes } returns MutableStateFlow(emptyList())
    every { menuItems } returns MutableStateFlow(emptyList())
    every { makingShoppingList } returns MutableStateFlow(false)
    every { discardedChanges } returns MutableStateFlow(emptyList())
    every { selectedTheme } returns MutableStateFlow(AppTheme.entries.first())
    every { themeMode } returns MutableStateFlow(ThemeMode.entries.first())
    every { soundLevel } returns MutableStateFlow(SoundLevel.entries.first())
    every { sectionsWithUnseenActivity } returns MutableStateFlow(emptySet())
    every { onlineUserIds } returns MutableStateFlow(emptySet())
    every { chatUnread } returns MutableStateFlow(0)
    every { updateAvailable } returns MutableStateFlow(null)
    every { familyNotice } returns MutableStateFlow(null)
    every { favoriteIds } returns MutableStateFlow(emptySet())
    every { ingredientNames } returns MutableStateFlow(emptyMap())
    every { openListNames } returns MutableStateFlow(emptySet())
    every { displayName } returns MutableStateFlow("Yo")
    every { avatarUrl } returns MutableStateFlow(null)
    every { isAdmin } returns MutableStateFlow(true)
    every { myUserId } returns "user-1"
}

/** «Atrás» vuelve a la pantalla anterior, sin cerrar la aplicación, y girar el móvil no pierde lo que había. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp") // como un móvil: en la pantalla pequeña de Robolectric se tapan los botones
class BackAndRotationTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val steps = MutableStateFlow(listOf(step("Batir los huevos", 5), step("Hornear", null)))
    private val viewModel = shellViewModel(steps)
    private var closed = 0
    private var form by mutableStateOf(0)

    @Test
    fun `desde el modo cocina se vuelve a la receta`() {
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = { closed++ }) }

        back()

        assertEquals(1, closed)
    }

    @Test
    fun `desde el chat familiar se vuelve a la aplicacion`() {
        show { ChatScreen(viewModel, onClose = { closed++ }) }

        back()

        assertEquals(1, closed)
    }

    @Test
    fun `desde un chat privado se vuelve a la lista`() {
        show { PrivateChatScreen(viewModel, mockk(relaxed = true), onClose = { closed++ }) }

        back()

        assertEquals(1, closed)
    }

    @Test
    fun `desde la lista de chats se vuelve a la aplicacion`() {
        show { ConversationsScreen(viewModel, onClose = { closed++ }) }

        back()

        assertEquals(1, closed)
    }

    @Test
    fun `desde una receta se vuelve a la lista de recetas`() {
        show { RecipeList(listOf(recipe()), Modifier, viewModel, onRefresh = {}, openRecipeId = "r1") }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Nueva receta").assertDoesNotExist()

        back()

        compose.onNodeWithContentDescription("Nueva receta").assertIsDisplayed()
    }

    @Test
    fun `desde un producto de la despensa se vuelve a la lista`() {
        val item = mockk<StockItemEntity>(relaxed = true) {
            every { id } returns "s1"
            every { name } returns "Harina"
            every { quantity } returns null
            every { expiresAt } returns null
            every { lowStockThreshold } returns null
        }
        show { StockList(listOf(item), Modifier, viewModel) }
        compose.onNodeWithText("Harina").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertDoesNotExist()

        back()

        compose.onNodeWithText("Buscar en la despensa").assertIsDisplayed()
    }

    @Test
    fun `desde una nota se vuelve a las notas`() {
        val note = mockk<FamilyNoteEntity>(relaxed = true) {
            every { id } returns "n1"
            every { title } returns "Secreto de la abuela"
            every { body } returns "Más canela"
        }
        show { NotesScreen(listOf(note), Modifier, viewModel) }
        compose.onNodeWithText("Secreto de la abuela").performClick()
        compose.onNodeWithText("Buscar notas").assertDoesNotExist()

        back()

        compose.onNodeWithText("Buscar notas").assertIsDisplayed()
    }

    @Test
    fun `un formulario sin cambios se cierra sin preguntar`() {
        show { NoteForm("Título", "Texto", false, onSave = { _, _, _, _ -> }, onCancel = { closed++ }) }

        back()

        assertEquals(1, closed)
    }

    @Test
    fun `una nota a medias pregunta antes de perderla`() {
        show { NoteForm("", "", false, onSave = { _, _, _, _ -> }, onCancel = { closed++ }) }

        asksBeforeLosing("Título")
    }

    @Test
    fun `un producto a medias pregunta antes de perderlo`() {
        show { StockForm(null, onSave = { _, _, _, _, _, _, _ -> }, onCancel = { closed++ }) }

        asksBeforeLosing("Nombre *")
    }

    @Test
    fun `tambien cuenta lo escrito en los demas campos`() {
        show { NoteForm("Título", "", false, onSave = { _, _, _, _ -> }, onCancel = { closed++ }) }

        asksBeforeLosing("Contenido")
    }

    @Test
    fun `tambien cuenta la nota de un producto`() {
        show { StockForm(null, onSave = { _, _, _, _, _, _, _ -> }, onCancel = { closed++ }) }
        compose.onNodeWithText("Más opciones").performClick()

        asksBeforeLosing("Notas")
    }

    @Test
    fun `una receta a medias pregunta antes de perderla`() {
        show { RecipeForm(null, emptyList(), emptyList(), viewModel, onSaved = {}, onCancel = { closed++ }) }

        asksBeforeLosing("Título *")
    }

    @Test
    fun `un ingrediente o un paso a medias tambien pregunta`() {
        for (field in listOf("Nombre", "Cant.", "Ud.", "Instrucción", "Min.")) {
            if (field == "Nombre") show {
                key(form) { RecipeForm(null, emptyList(), emptyList(), viewModel, onSaved = {}, onCancel = { closed++ }) }
            }
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(field))
            compose.onNode(hasText(field) and hasSetTextAction()).performTextInput("1")

            back()

            compose.onNodeWithText("Seguir editando").performClick()
            assertEquals(field, 0, closed)
            form++
            compose.waitForIdle()
        }
    }

    /** Aún no se sabe si se ha guardado: ni se pregunta ni se cierra. */
    @Test
    fun `mientras se guarda una receta no se sale`() {
        show { RecipeForm(null, emptyList(), emptyList(), viewModel, onSaved = {}, onCancel = { closed++ }) }
        compose.onNode(hasText("Título *") and hasSetTextAction()).performTextInput("Tarta")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar receta"))
        compose.onNodeWithText("Guardar receta").performClick()
        verify(exactly = 1) { viewModel.createRecipe(any(), any(), any(), any()) }

        back()

        compose.onNodeWithText("Seguir editando").assertDoesNotExist()
        assertEquals(0, closed)
    }

    @Test
    fun `desde la busqueda se vuelve a la aplicacion`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar recetas, productos y notas").performTextInput("ta")

        back()

        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
        compose.onNodeWithText("Buscar en la despensa").assertExists()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar recetas, productos y notas").assertExists()
    }

    @Test
    fun `desde otro apartado se vuelve a las recetas`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithText("Buscar en la despensa").assertExists()

        back()

        compose.onNodeWithText("Buscar en la despensa").assertDoesNotExist()
        compose.onNodeWithText("Recetario").assertExists()
    }

    /** «Atrás» no es la única salida: cualquiera que quite el formulario pregunta antes. */
    @Test
    fun `un formulario a medias pregunta tambien al irse por otro camino`() {
        val exits = listOf<Pair<String, () -> Unit>>(
            "Buscar en la despensa" to { compose.onNodeWithText("Despensa").performClick() },
            "Los de casa" to { compose.onNodeWithContentDescription("Mi perfil", useUnmergedTree = true).performClick() },
            "Buscar recetas, productos y notas" to { compose.onNodeWithContentDescription("Buscar en todo").performClick() },
            "Escribe un mensaje…" to { compose.onNodeWithText("Chat familiar").performClick() }
        )
        every { viewModel.email } returns MutableStateFlow("yo@example.test")
        every { viewModel.serverBaseUrl } returns MutableStateFlow("https://recetas.test/")
        every { viewModel.emailVerified } returns MutableStateFlow(true)
        every { viewModel.familyMembers } returns MutableStateFlow(emptyList())
        every { viewModel.userRecipeRankings } returns MutableStateFlow(emptyList())
        every { viewModel.familyInfo } returns MutableStateFlow(FamilyDto("fam-1", "Los de casa", role = "OWNER"))
        every { viewModel.familyStats } returns MutableStateFlow(null)
        show { key(form) { MainShell(viewModel) } }
        for ((arrives, leave) in exits) {
            compose.onNodeWithText("Familia").performClick()
            compose.onNodeWithContentDescription("Nueva nota").performClick()
            compose.onNode(hasText("Título") and hasSetTextAction()).performTextInput("Canela")

            leave()
            compose.onNodeWithText("Seguir editando").performClick()
            compose.onNode(hasText("Canela") and hasSetTextAction()).assertExists()

            leave()
            compose.onNodeWithText("Salir sin guardar").performClick()
            compose.waitForIdle()
            compose.onNode(hasText("Canela") and hasSetTextAction()).assertDoesNotExist()
            assertTrue(arrives, compose.onAllNodes(hasText(arrives)).fetchSemanticsNodes().isNotEmpty())
            form++
            compose.waitForIdle()
        }
    }

    @Test
    fun `un formulario sin tocar deja irse sin preguntar`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithContentDescription("Nueva nota").performClick()

        compose.onNodeWithText("Despensa").performClick()

        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    /** Lo escrito ya no está: volver a preguntar por ello confundiría. */
    @Test
    fun `un formulario ya cerrado no vuelve a preguntar`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithContentDescription("Nueva nota").performClick()
        compose.onNode(hasText("Título") and hasSetTextAction()).performTextInput("Canela")
        back()
        compose.onNodeWithText("Salir sin guardar").performClick()

        compose.onNodeWithText("Despensa").performClick()

        compose.onNodeWithText("Buscar en la despensa").assertExists()
    }

    @Test
    fun `mientras se guarda una receta tampoco se sale por la barra`() {
        show { MainShell(viewModel) }
        compose.onNodeWithContentDescription("Nueva receta").performClick()
        compose.onNode(hasText("Título *") and hasSetTextAction()).performTextInput("Tarta")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar receta"))
        compose.onNodeWithText("Guardar receta").performClick()

        compose.onNodeWithText("Despensa").performClick()

        compose.onNodeWithText("Guardar receta", substring = true).assertExists()
        compose.onNodeWithText("Seguir editando").assertDoesNotExist()
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w411dp-h891dp")
    fun `planificar desde la pizarra de hoy abre el menu aunque antes se viera la compra`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Compra").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Compra").assertIsSelected()
        compose.onNodeWithText("Recetas").performClick()

        compose.onAllNodes(hasContentDescription("sin planificar", substring = true))[0].performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Menú").assertIsSelected()
    }

    /** Sincronizar vuelve a leer los pasos: si el tiempo del paso no cambia, la cuenta atrás sigue. */
    @Test
    fun `sincronizar no reinicia el temporizador en marcha`() {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(10_500)
        compose.onNodeWithText("05:00").assertDoesNotExist()

        steps.value = listOf(step("Batir bien los huevos", 5), step("Hornear", null))
        compose.mainClock.advanceTimeBy(500)

        compose.onNodeWithText("Batir bien los huevos").assertExists()
        compose.onNodeWithText("04:", substring = true).assertExists()
    }

    /** Otra persona cambia los minutos del paso que se está cocinando: se cuenta el tiempo nuevo. */
    @Test
    fun `si cambian los minutos del paso el temporizador sigue con los nuevos`() {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)

        steps.value = listOf(step("Batir los huevos", 8), step("Hornear", null))
        compose.mainClock.advanceTimeBy(10_500)

        compose.onNodeWithText("08:00").assertDoesNotExist()
        compose.onNodeWithText("07:", substring = true).assertExists()
        compose.onNodeWithText("Pausa").assertExists()
    }

    /** La pantalla se adapta sola: si Android la creara de nuevo, se perderían el paso, el temporizador y lo escrito. */
    @Test
    fun `girar el movil no vuelve a crear la pantalla`() {
        val handled = compose.activity.packageManager
            .getActivityInfo(ComponentName(compose.activity, MainActivity::class.java), PackageManager.GET_META_DATA)
            .configChanges

        for (change in listOf(
            ActivityInfo.CONFIG_ORIENTATION, ActivityInfo.CONFIG_SCREEN_SIZE,
            ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE, ActivityInfo.CONFIG_SCREEN_LAYOUT,
            ActivityInfo.CONFIG_UI_MODE, ActivityInfo.CONFIG_DENSITY, ActivityInfo.CONFIG_KEYBOARD,
            ActivityInfo.CONFIG_KEYBOARD_HIDDEN, ActivityInfo.CONFIG_NAVIGATION
        )) assertEquals(change, handled and change)
    }

    private fun asksBeforeLosing(field: String) {
        val input = hasText(field) and hasSetTextAction()
        compose.onNode(input).performTextInput("Canela")

        back()

        assertEquals("No se sale sin preguntar", 0, closed)
        compose.onNodeWithText("Seguir editando").performClick()
        compose.onNode(hasText("Canela") and hasSetTextAction()).assertExists()
        assertEquals(0, closed)

        back()
        compose.onNodeWithText("Salir sin guardar").performClick()
        assertEquals(1, closed)
    }

    private fun show(screen: @Composable () -> Unit) = compose.setContent { screen() }

    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertFalse("«Atrás» no debe cerrar la aplicación", compose.activity.isFinishing)
    }

    private fun recipe() = mockk<RecipeEntity>(relaxed = true) {
        every { id } returns "r1"
        every { title } returns "Tarta"
    }

    private fun step(text: String, minutes: Int?) = RecipeStepEntity("paso-$minutes", "r1", 1, text, minutes, "", "", 1L, false)
}
