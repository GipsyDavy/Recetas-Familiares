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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.gipsybuho.recetasfamiliares.ui.theme.AppTheme
import org.gipsybuho.recetasfamiliares.ui.theme.ThemeMode
import org.gipsybuho.recetasfamiliares.core.SoundLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight

/** Lo que la pantalla principal lee al abrirse. */
internal fun shellViewModel(steps: Flow<List<RecipeStepEntity>> = flowOf(emptyList())) = mockk<RecetasViewModel>(relaxed = true) {
    every { isRefreshing } returns MutableStateFlow(false)
    every { hapticsEnabled } returns MutableStateFlow(false)
    every { formOwner() } returns FormOwner("fam-1", "user-1", 0)
    every { stepsFor(any()) } returns steps
    every { ingredientsFor(any()) } returns flowOf(emptyList())
    every { isFavorite(any()) } returns flowOf(false)
    every { conversations } returns MutableStateFlow(emptyList())
    every { privateChatUnread } returns MutableStateFlow(emptyMap())
    every { userMessage } returns MutableSharedFlow()
    every { familyMessage } returns MutableSharedFlow()
    every { recipeHasMore } returns MutableStateFlow(false)
    every { recipeCovers } returns MutableStateFlow(emptyMap())
    every { photosFor(any()) } returns flowOf(emptyList())
    every { recipeRatings } returns MutableStateFlow(emptyList())
    every { families } returns MutableStateFlow(emptyList())
    every { activeFamilyId } returns MutableStateFlow("fam-1")
    every { chatMessages } returns MutableStateFlow(emptyList())
    every { chatConnected } returns MutableStateFlow(true)
    every { chatLoading } returns MutableStateFlow(false)
    every { chatHasMoreOlder } returns MutableStateFlow(false)
    every { privateMessages } returns MutableStateFlow(emptyList())
    every { privateChatConnected } returns MutableStateFlow(true)
    every { privateChatLoading } returns MutableStateFlow(false)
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
    every { noFamily } returns MutableStateFlow(false)
    every { chatsClosed } returns MutableStateFlow(0)
    every { favoriteIds } returns MutableStateFlow(emptySet())
    every { ingredientNames } returns MutableStateFlow(emptyMap())
    every { household } returns MutableStateFlow(null)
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

    private var saves = 0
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
    fun `un mensaje a medias en el chat familiar pregunta antes de perderlo`() {
        show { ChatScreen(viewModel, onClose = { closed++ }) }

        asksBeforeLosing("Escribe un mensaje…", leave = "Salir del chat", stay = "Seguir escribiendo")
    }

    @Test
    fun `un mensaje a medias en un chat privado pregunta antes de perderlo`() {
        show { PrivateChatScreen(viewModel, mockk(relaxed = true), onClose = { closed++ }) }

        asksBeforeLosing("Escribe un mensaje…", leave = "Salir del chat", stay = "Seguir escribiendo")
    }

    @Test
    fun `la flecha del chat tambien pregunta`() {
        show { ChatScreen(viewModel, onClose = { closed++ }) }
        compose.onNode(hasSetTextAction()).performTextInput("Canela")

        compose.onNodeWithContentDescription("Cerrar chat").performClick()

        assertEquals(0, closed)
        compose.onNodeWithText("Salir del chat").performClick()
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

    /** R393: si se salía antes de saberlo, el motivo no lo decía nadie, y lo añadido entretanto se perdía al cerrarse. */
    @Test
    fun `mientras una nota o un producto se guardan no se sale ni se cambian`() {
        var fail: (String) -> Unit = {}
        var form by mutableStateOf("nota")
        show {
            if (form == "nota") NoteForm("Pan", "Texto", false, onSave = { _, _, _, onProblem -> fail = onProblem }, onCancel = { closed++ })
            else StockForm(null, onSave = { _, _, _, _, _, _, onProblem -> fail = onProblem }, onCancel = { closed++ })
        }
        for ((name, first) in listOf("nota" to "Título", "producto" to "Nombre *")) {
            form = name
            compose.waitForIdle()
            compose.onNodeWithText(first).performTextReplacement("Harina")
            if (name == "producto") compose.onNodeWithText("Más opciones").performClick()
            compose.onNodeWithText("Guardar").performClick()

            compose.onNodeWithText("Guardando…").assertExists()
            val blocked = if (name == "nota") listOf(first, "Contenido", "Guardar", "Cancelar")
                else listOf(first, "Cantidad", "Unidad", "Fecha de caducidad", "Seleccionar", "Avisar cuando queden", "Notas", "Guardar", "Cancelar")
            for (text in blocked) compose.onNodeWithText(text).assertIsNotEnabled()
            if (name == "nota") compose.onNode(isToggleable()).assertIsNotEnabled()
            back()
            compose.onNodeWithText("¿Salir sin guardar?").assertDoesNotExist()
            assertEquals(0, closed)

            compose.runOnUiThread { fail("No vale") }
            compose.onNodeWithText("No vale").assertExists()
            compose.onNodeWithText("Guardando…").assertDoesNotExist()
            compose.onNodeWithText("Harina").assertExists()
            for (text in blocked) compose.onNodeWithText(text).assertIsEnabled()
            back()
            compose.onNodeWithText("¿Salir sin guardar?").assertExists()
            compose.onNodeWithText("Seguir editando").performClick()
        }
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
        compose.onNodeWithText("Cancelar").assertIsNotEnabled()

        back()

        compose.onNodeWithText("Seguir editando").assertDoesNotExist()
        assertEquals(0, closed)
    }

    @Test
    fun `desde la busqueda se vuelve a la aplicacion`() {
        show { MainShell(viewModel) }
        compose.onNodeWithText("Despensa").performClick()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar en recetas, despensa y notas").performTextInput("ta")

        back()

        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
        compose.onNodeWithText("Buscar en la despensa").assertExists()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar en recetas, despensa y notas").assertExists()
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

    /** Sincronizar vuelve a leer los pasos: si el tiempo del paso no cambia, la cuenta atrás sigue. */
    @Test
    fun `sincronizar no reinicia el temporizador en marcha`() {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(10_500)
        compose.onNodeWithContentDescription("Quedan 5 minutos y 0 segundos").assertDoesNotExist()

        steps.value = listOf(step("Batir bien los huevos", 5), step("Hornear", null))
        compose.mainClock.advanceTimeBy(500)

        compose.onNodeWithText("Batir bien los huevos").assertExists()
        compose.onNodeWithContentDescription("Quedan 4 minutos", substring = true).assertExists()
    }

    /** Al sincronizar los pasos pueden faltar unos segundos: el reloj de cocina no se detiene. */
    @Test
    fun `si los pasos faltan un momento la cuenta sigue corriendo`() {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)
        val same = steps.value

        steps.value = emptyList()
        compose.mainClock.advanceTimeBy(70_000)
        steps.value = same
        compose.mainClock.advanceTimeBy(500)

        compose.onNodeWithContentDescription("Quedan 3 minutos", substring = true).assertExists()
        compose.onNodeWithText("Pausa").assertExists()
    }

    /** Cada gesto parte del paso en el que se está, también si se ha llegado a él con los botones o se lo han movido. */
    @Test
    fun `deslizar cambia de paso una y otra vez`() {
        steps.value = listOf(step("Batir", null), step("Mezclar", null), step("Hornear", null))
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        fun swipe(left: Boolean, now: String) {
            compose.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }
            compose.onNodeWithText(now).assertExists()
        }

        swipe(left = true, now = "Mezclar")
        swipe(left = true, now = "Hornear")
        swipe(left = false, now = "Mezclar")
        swipe(left = false, now = "Batir")

        steps.value = listOf(step("Mezclar", null), step("Hornear", null), step("Batir", null))
        compose.onNodeWithText("Batir").assertExists()
        swipe(left = false, now = "Hornear")

        compose.onNodeWithText("Siguiente").performClick()
        swipe(left = true, now = "¡Buen provecho!")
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

        compose.onNodeWithContentDescription("Quedan 8 minutos y 0 segundos").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quedan 7 minutos", substring = true).assertExists()
        compose.onNodeWithText("Pausa").assertExists()
    }

    /** La barra de papel sale al pasar la foto, y lo que mide la foto cambia con el tamaño de la pantalla. */
    @Test
    fun `si cambia la densidad la barra de la receta se decide con la nueva`() {
        steps.value = List(20) { step("Paso número $it", it + 1) } // larga, para que se pueda desplazar
        var density by mutableStateOf(1f)
        show {
            CompositionLocalProvider(LocalDensity provides Density(density)) {
                RecipeDetail(recipe(), viewModel, Preparation(recipe()), Modifier, {}, { _, _ -> }, {}, {})
            }
        }
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 200f) }
        compose.onAllNodesWithText("Tarta").assertCountEquals(1)

        density = 0.8f

        compose.onAllNodesWithText("Tarta").assertCountEquals(2)
    }

    /** Se quita el primer paso y otro ocupa su sitio: nadie ha puesto en marcha su temporizador. */
    @Test
    fun `otro paso en el mismo sitio no arranca solo`() = stopsWith(listOf(step("Hornear", 8)))

    @Test
    fun `si el temporizador se quita y se vuelve a poner no arranca solo`() =
        stopsWith(listOf(step("Batir los huevos", null)), listOf(step("Batir los huevos", 8)))

    /** Primero cambia solo el texto; después, solo los minutos. El que se empezó era ya el del texto nuevo. */
    @Test
    fun `con el texto corregido antes de empezar tambien sigue al cambiar los minutos`() {
        startsAfter(step("Batir bien los huevos", 5))

        steps.value = listOf(step("Batir bien los huevos", 8))
        compose.mainClock.advanceTimeBy(10_500)

        compose.onNodeWithContentDescription("Quedan 7 minutos", substring = true).assertExists()
        compose.onNodeWithText("Pausa").assertExists()
    }

    /** Se empezó el que había puesto otra persona en ese sitio, no el de antes. */
    @Test
    fun `si vuelve el paso de antes no arranca con la marcha del otro`() {
        startsAfter(step("Hornear", 5))

        steps.value = listOf(step("Batir los huevos", 8))
        compose.mainClock.advanceTimeBy(3_500)

        compose.onNodeWithContentDescription("Quedan 8 minutos y 0 segundos").assertExists()
        compose.onNodeWithText("Empezar").assertExists()
    }

    /** Se reordena la receta con el primer paso en marcha: la pantalla sigue en él, y el otro no arranca aunque le cambien los minutos. */
    @Test
    fun `al reordenar los pasos se sigue en el que se cocina`() {
        steps.value = listOf(step("Batir los huevos", 5), step("Hornear", 5))
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)

        for (minutes in listOf(5, 8)) {
            steps.value = listOf(step("Hornear", minutes), step("Batir los huevos", 5))
            compose.mainClock.advanceTimeBy(2_500)
            compose.onNodeWithText("Batir los huevos").assertExists()
            compose.onNodeWithText("Pausa").assertExists()
            compose.onNodeWithContentDescription("Quedan 4 minutos", substring = true).assertExists()
        }

        compose.onNodeWithText("Anterior").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)
        compose.onNodeWithContentDescription("Quedan 8 minutos y 0 segundos").assertExists()
        compose.onNodeWithText("Empezar").assertExists()
    }

    private fun startsAfter(change: RecipeStepEntity) {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        steps.value = listOf(change)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)
    }

    private fun stopsWith(vararg changes: List<RecipeStepEntity>) {
        compose.mainClock.autoAdvance = false
        show { CookingScreen(recipe(), viewModel, Preparation(recipe()), onExit = {}) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Empezar").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(2_500)

        for (change in changes) {
            steps.value = change
            compose.mainClock.advanceTimeBy(3_500)
        }

        compose.onNodeWithContentDescription("Quedan 8 minutos y 0 segundos").assertExists()
        compose.onNodeWithText("Empezar").assertExists()
    }

    /** La pantalla se adapta sola: si Android la creara de nuevo, se perderían el paso, el temporizador y lo escrito. */
    @Test
    fun `la pantalla declara que se adapta sola a girar`() {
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

    private fun asksBeforeLosing(field: String, leave: String = "Salir sin guardar", stay: String = "Seguir editando") {
        val input = hasText(field) and hasSetTextAction()
        compose.onNode(input).performTextInput("Canela")

        back()

        assertEquals("No se sale sin preguntar", 0, closed)
        compose.onNodeWithText(stay).performClick()
        compose.onNode(hasText("Canela") and hasSetTextAction()).assertExists()
        assertEquals(0, closed)

        back()
        compose.onNodeWithText(leave).performClick()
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

    /** Con un identificador nuevo cada vez, como al guardar la receta en el escritorio. */
    private fun step(text: String, minutes: Int?) = RecipeStepEntity("paso-${saves++}", "r1", 1, text, minutes, "", "", 1L, false)
}
