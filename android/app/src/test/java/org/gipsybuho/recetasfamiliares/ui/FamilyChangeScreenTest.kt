package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import android.content.ClipboardManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.work.WorkManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PlatformReleaseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageHistoryDto
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.test.performTextReplacement
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatHistoryDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatMessageDto

private const val NOW = "2026-12-25T10:00:00Z"

/** Lo que se tenía abierto sobre una familia se cierra si la activa pasa a ser otra. */
@RunWith(RobolectricTestRunner::class)
class FamilyChangeScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ana = FamilyMemberDto("ana", "Ana", "ana@example.test", null, "MEMBER")
    private val api = mockk<RecetasApi>(relaxed = true) {
        coEvery { families() } returns listOf(FamilyDto("fam-a", "Los de A", role = "OWNER"), FamilyDto("fam-b", "Los de B", role = "OWNER"))
        coEvery { familyMembers(any()) } returns listOf(ana)
    }
    private val activeFamily = MutableStateFlow<String?>("fam-a")
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRole } returns "OWNER"
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
        every { userId } returns "yo"
        every { displayName } returns "Yo"
        every { email } returns "yo@example.test"
        every { avatarUrl } returns null
        every { setActiveFamily(any(), any()) } answers { activeFamily.value = firstArg() }
    }
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { recipeRepository.recipes } returns emptyFlow()
        every { stockRepository.stockItems } returns emptyFlow()
        every { authRepository.isLoggedIn } returns true
        every { onboardingPreference.onboardingDone } returns true
        every { serverUrlStore.baseUrl } returns "https://recetas.test/"
        every { familyMemberRepository } returns FamilyMemberRepository(api, session)
        coEvery { privateChatRepository.listConversations("fam-b") } returns listOf(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))
    }

    /** RecetasApp programa la sincronización al entrar. Con el WorkManager de verdad, sus hilos seguían en la prueba siguiente. */
    @Before
    fun withoutWorkManager() {
        mockkObject(WorkManager.Companion)
        every { WorkManager.getInstance(any()) } returns mockk(relaxed = true)
    }

    @After
    fun restoreWorkManager() = unmockkObject(WorkManager.Companion)

    @Test
    fun alCambiarLaFamiliaSeCierraLoAbiertoSobreUnaPersona() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }

        for ((option, title) in listOf("Editar" to "Editar miembro", "Hacer administrador" to "Cambiar rol", "Expulsar" to "Expulsar miembro")) {
            activeFamily.value = "fam-a"
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
            compose.onNodeWithText(option).performClick()
            compose.onNodeWithText(title).assertExists()

            activeFamily.value = "fam-b"
            compose.waitForIdle()

            compose.onAllNodesWithText(title).assertCountEquals(0)
        }
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLaInvitacion() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithText("Invitar miembro a la familia").performScrollTo().performClick()
        compose.onNodeWithText("Email del miembro").assertExists()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithText("Email del miembro").assertDoesNotExist()
    }

    @Test
    fun expulsarVaALaFamiliaQueSeVe() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
        compose.onNodeWithText("Expulsar").performClick()
        compose.onNodeWithText("Expulsar").performClick()
        compose.waitForIdle()

        coVerify(exactly = 1) { api.removeMember("fam-a", "ana") }
    }

    private val recipe = RecipeEntity("r-1", "fam-a", "Lentejas de Ana", null, 4, null, null, null, NOW, NOW, 1, false)

    /** Cambia la familia y comprueba que ya no se ve [text]. */
    private fun assertGoneInFamilyB(text: String) {
        compose.onNodeWithText(text).assertExists()
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText(text).assertDoesNotExist()
    }

    private fun openRecipe() {
        val step = RecipeStepEntity("p-1", "r-1", 1, "Remojar las lentejas", null, NOW, NOW, 1, false)
        every { container.database.recipeStepDao().observeSteps("r-1", any()) } returns flowOf(listOf(step))
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecipeList(listOf(recipe), Modifier, viewModel, onRefresh = {}) }
        compose.onNodeWithText("Lentejas de Ana").performClick()
        compose.onNodeWithContentDescription("Cocinar").assertExists()
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLaRecetaAbierta() {
        openRecipe()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Cocinar").assertDoesNotExist()
    }

    @Test
    fun alCambiarLaFamiliaSeSaleDelModoCocina() {
        openRecipe()
        compose.onNodeWithContentDescription("Cocinar").performClick()
        compose.onNodeWithContentDescription("Salir del modo cocina").assertExists()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Salir del modo cocina").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cocinar").assertDoesNotExist()

        compose.onNodeWithText("Lentejas de Ana").performClick() // la siguiente se abre para leerla, no cocinando
        compose.onNodeWithContentDescription("Salir del modo cocina").assertDoesNotExist()
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLaNotaAbierta() {
        val viewModel = RecetasViewModel(container)
        val note = FamilyNoteEntity("n-1", "fam-a", null, null, "Truco de la abuela", "Un secreto", false, NOW, NOW, 1, false)
        compose.setContent { NotesScreen(listOf(note), Modifier, viewModel) }
        compose.onNodeWithText("Truco de la abuela").performClick()

        assertGoneInFamilyB("Editar")
    }

    @Test
    fun alCambiarLaFamiliaSeCierraElProductoAbierto() {
        val viewModel = RecetasViewModel(container)
        val item = StockItemEntity("s-1", "fam-a", "Harina", 1.0, "kg", null, null, null, NOW, NOW, 1, false)
        compose.setContent { StockList(listOf(item), Modifier, viewModel) }
        compose.onNodeWithText("Harina").performClick()

        assertGoneInFamilyB("Editar")
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLaPreguntaDeBorrar() {
        every { container.shoppingListRepository.itemsFor(any()) } returns flowOf(emptyList()) // se pregunta cuando se sabe qué lleva
        val viewModel = RecetasViewModel(container)
        val item = StockItemEntity("s-1", "fam-a", "Harina", 1.0, "kg", null, null, null, NOW, NOW, 1, false)
        val note = FamilyNoteEntity("n-1", "fam-a", null, null, "Truco de la abuela", "Un secreto", false, NOW, NOW, 1, false)
        val list = ShoppingListEntity("l-1", "fam-a", "Compra de Ana", null, null, null, false, NOW, NOW, 1, false)
        var screen by mutableStateOf(0)
        compose.setContent {
            when (screen) {
                0 -> StockList(listOf(item), Modifier, viewModel)
                1 -> NotesScreen(listOf(note), Modifier, viewModel)
                else -> ShoppingListScreen(listOf(list), Modifier, viewModel, SnackbarHostState())
            }
        }
        compose.onNodeWithText("Harina").performTouchInput { swipeLeft() }
        assertGoneInFamilyB("¿Quitar de la despensa?")

        activeFamily.value = "fam-a"; screen = 1
        compose.onNodeWithText("Truco de la abuela").performTouchInput { swipeLeft() }
        assertGoneInFamilyB("¿Eliminar nota?")

        activeFamily.value = "fam-a"; screen = 2
        compose.onNodeWithContentDescription("Opciones de Compra de Ana").performClick()
        compose.onNodeWithText("Borrar").performClick()
        assertGoneInFamilyB("¿Borrar «Compra de Ana»?")

        activeFamily.value = "fam-a"
        compose.onNodeWithContentDescription("Opciones de Compra de Ana").performClick()
        compose.onNodeWithText("Renombrar").performClick()
        assertGoneInFamilyB("Cancelar")
    }

    @Test
    fun alCambiarLaFamiliaSeCierraElPlatoDelMenu() {
        val dish = MenuItemEntity("m-1", "fam-a", null, "Cocido de Ana", java.time.LocalDate.now().toString(), "LUNCH", null, NOW, NOW, 1, false)
        every { container.database.menuItemDao().observeMenuItems("fam-a") } returns flowOf(listOf(dish))
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithContentDescription("Cocido de Ana", substring = true).performScrollTo().performClick()

        assertGoneInFamilyB("Quitar del menú")
    }

    @Test
    fun enElMenuTodoSePuedeTocarConElDedo() {
        val today = java.time.LocalDate.now().toString()
        val names = listOf("Cocido", "Ensalada")
        val dishes = names.map { MenuItemEntity("m-$it", "fam-a", null, it, today, "LUNCH", null, NOW, NOW, 1, false) }
        every { container.database.menuItemDao().observeMenuItems("fam-a") } returns flowOf(dishes)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Planificar").performClick()

        for (name in names) compose.onNodeWithContentDescription(name, substring = true).performScrollTo().assertHeightIsAtLeast(48.dp)
        compose.onAllNodesWithContentDescription("desayuno y merienda", substring = true)[0].performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun alCambiarLaFamiliaSeCierranLosChats() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithContentDescription("Cerrar chat").assertExists()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Cerrar chat").assertDoesNotExist()
        compose.onNodeWithText("Chat familiar").assertExists()

        compose.onNodeWithText("Chat privado").performClick()
        compose.onNodeWithText("Ana").performClick()
        compose.onNodeWithContentDescription("Cerrar conversación").assertExists()
        activeFamily.value = "fam-a"
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
        compose.onNodeWithText("Chat familiar").assertExists()
    }

    @Test
    fun siLaFamiliaCambiaSolaConElChatAbiertoSeExplicaAlVolver() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithContentDescription("Cerrar chat").assertExists()
        coEvery { api.families() } returns listOf(FamilyDto("fam-b", "Los de B", role = "MEMBER"))

        viewModel.loadFamilyInfo()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Cerrar chat").assertDoesNotExist()
        compose.onNodeWithText("Ya no estás en la familia que veías. Ahora ves Los de B").assertExists()
    }

    /** El de versión nueva no se quita solo: si no cede el sitio, no se sabe por qué ha cambiado la familia. */
    /** Al quedarse sin familia el identificador no cambia: el chat se cierra igual, y no se vuelve a abrir. */
    @Test
    fun alQuedarseSinFamiliaSeCierraElChatYNoSeVuelveAAbrir() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(emptyList(), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithText("Buscar notas").assertDoesNotExist()

        coEvery { api.families() } returns emptyList()
        compose.runOnUiThread { viewModel.loadFamilyInfo() }
        compose.waitUntil(5_000) { viewModel.noFamily.value }
        compose.onNodeWithText("Buscar notas").assertExists()
        compose.onNodeWithText("Ya no estás en ninguna familia").assertExists()

        for (chat in listOf("Chat familiar", "Chat privado")) {
            compose.onNodeWithText(chat).performClick()
            compose.onNodeWithText("Buscar notas").assertExists()
        }
    }

    /** R421: la familia cambia sola mientras se escribe. El texto no va a la familia nueva: se enseña para copiarlo. */
    @Test
    fun loQueSeEscribiaEnElChatNoSePierdeSiLaFamiliaCambiaSola() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(emptyList(), false)
        for (left in listOf(listOf(FamilyDto("fam-b", "Los de B", role = "OWNER")), emptyList())) {
            val viewModel = RecetasViewModel(container)
            activeFamily.value = "fam-a"
            if (left.isEmpty()) compose.activity.runOnUiThread { compose.activity.setContent { RecetasApp(viewModel) } }
            else compose.setContent { RecetasApp(viewModel) }
            compose.waitForIdle()
            compose.onNodeWithText("Familia").performClick()
            compose.onNodeWithText("Chat familiar").performClick()
            compose.onNode(hasSetTextAction()).performTextInput("¿Quién trae el pan?")
            coEvery { api.families() } returns left
            compose.runOnUiThread { viewModel.loadFamilyInfo() }
            compose.waitForIdle()

            compose.onNodeWithText("Tenías algo a medio escribir").assertExists()
            compose.onNodeWithText("¿Quién trae el pan?").assertExists()
            compose.onNodeWithText("Copiar").performClick()
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            assertEquals("¿Quién trae el pan?", clipboard.primaryClip?.getItemAt(0)?.text.toString())
            compose.onNodeWithText("Cerrar").performClick()
            compose.onNodeWithText("¿Quién trae el pan?").assertDoesNotExist()
            coEvery { api.families() } returns listOf(FamilyDto("fam-a", "Los de A", role = "OWNER"))
        }
    }

    @Test
    fun loQueSeEscribiaEnUnaConversacionPrivadaTampocoSePierde() {
        coEvery { container.privateChatRepository.listConversations("fam-a") } returns listOf(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))
        coEvery { container.privateChatRepository.loadHistory(any(), any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat privado").performClick()
        compose.onNodeWithText("Ana").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Solo para Ana")
        coEvery { api.families() } returns emptyList()
        compose.runOnUiThread { viewModel.loadFamilyInfo() }
        compose.waitForIdle()
        compose.onNodeWithText("Tenías algo a medio escribir").assertExists()
        compose.onNodeWithText("Solo para Ana").assertExists()
    }

    /** Lo echan y vuelve antes de que la pantalla se pinte: nada de lo que mira ha cambiado, pero su conexión se cerró. */
    @Test
    fun siVuelveEnseguidaALaMismaFamiliaNoQuedaUnChatSinConexion() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(emptyList(), false)
        coEvery { container.privateChatRepository.listConversations("fam-a") } returns listOf(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))
        coEvery { container.privateChatRepository.loadHistory(any(), any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        for (chat in listOf("Chat familiar", "Chat privado")) {
            compose.onNodeWithText(chat).performClick()
            if (chat == "Chat privado") compose.onNodeWithText("Ana").performClick()
            compose.onNode(hasSetTextAction()).performTextInput("Escrito en $chat")
            compose.runOnUiThread {
                coEvery { api.families() } returns emptyList()
                viewModel.loadFamilyInfo()
                assertTrue(viewModel.noFamily.value)
                coEvery { api.families() } returns listOf(FamilyDto("fam-a", "Los de A", role = "OWNER"))
                viewModel.loadFamilyInfo()
                assertEquals(false, viewModel.noFamily.value)
            }
            compose.waitForIdle()

            compose.onNodeWithText("Escrito en $chat").assertExists()
            compose.onNodeWithText("Cerrar").performClick()
            compose.onNodeWithText("Buscar notas").assertExists()
        }
    }

    private val mine = ChatMessageDto("m-1", "fam-a", "yo", "Yo", "Pan y leche", emptyList(), NOW, NOW, 1)

    private fun startEditing(text: String) {
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan y leche")).performTextReplacement(text)
    }

    @Test
    fun elMensajeQueSeEstabaCambiandoTampocoSePierde() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(listOf(mine), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        startEditing("Pan, leche y huevos")
        coEvery { api.families() } returns emptyList()
        compose.runOnUiThread { viewModel.loadFamilyInfo() }
        compose.waitForIdle()
        compose.onNodeWithText("Editar mensaje").assertDoesNotExist()
        compose.onNodeWithText("Pan, leche y huevos").assertExists()
    }

    @Test
    fun conUnMensajeNuevoYOtroCambiadoSeDiceCualEsCual() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(listOf(mine), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Voy yo")
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan y leche")).performTextReplacement("Pan")
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText("Mensaje nuevo\nVoy yo\n\nMensaje que cambiabas\nPan").assertExists()
    }

    @Test
    fun unMensajeAbiertoParaCambiarloSinCambiarNadaNoSeEnsena() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(listOf(mine), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        startEditing("Pan y leche ")
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText("Tenías algo a medio escribir").assertDoesNotExist()
    }

    /** El aviso dura unos segundos: debajo del texto recuperado nadie lo vería. */
    @Test
    fun porQueSeHaCerradoSeDiceDespuesDeCerrarLoRecuperado() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(emptyList(), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("¿Quién trae el pan?")
        coEvery { api.families() } returns emptyList()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { viewModel.loadFamilyInfo() }
        repeat(30) { // ni un fotograma
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("Ya no estás en ninguna familia").assertDoesNotExist()
        }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(15_000)
        assertEquals("Ya no estás en ninguna familia", viewModel.familyNotice.value)

        compose.onNodeWithText("Cerrar").performClick()
        compose.onNodeWithText("Ya no estás en ninguna familia").assertExists()
    }

    @Test
    fun conElChatVacioNoSeEnsenaNadaAlCambiarLaFamilia() {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(emptyList(), false)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText("Tenías algo a medio escribir").assertDoesNotExist()
    }

    /** Un formulario no se cierra al cambiar: guarda de qué familia era, y el texto sigue donde estaba. */
    @Test
    fun laNotaQueSeEscribiaSigueAbiertaSiLaFamiliaCambiaSola() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithContentDescription("Nueva nota").performClick()
        compose.onNodeWithText("Título").performTextInput("El truco del arroz")
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText("El truco del arroz").assertExists()
        compose.onNodeWithText("Tenías algo a medio escribir").assertDoesNotExist()
    }

    @Test
    fun elCambioDeFamiliaSeExplicaAunqueHayaAvisoDeVersionNueva() {
        val update = "Hay una versión nueva: 9.9.9"
        coEvery { container.updateRepository.latestAndroidRelease() } returns PlatformReleaseDto("9.9.9", "https://recetas.test/app")
        coEvery { container.syncRepository.syncUntilComplete() } returns true // sin su aviso de por medio
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        viewModel.checkForUpdate("1.0.0") // la de depuración acaba en -debug y no se compara
        compose.onNodeWithText(update).assertExists()
        coEvery { api.families() } returns listOf(FamilyDto("fam-b", "Los de B", role = "MEMBER"))

        compose.mainClock.autoAdvance = false
        viewModel.loadFamilyInfo()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Ya no estás en la familia que veías. Ahora ves Los de B").assertExists()

        compose.mainClock.advanceTimeBy(15_000)
        compose.onNodeWithText(update).assertExists()
    }

    /** La consulta de la familia nueva tarda: hasta que contesta, las listas siguen siendo las de la anterior. */
    @Test
    @Config(qualifiers = "w400dp-h1600dp") // con todo a la vista: lo que queda por debajo no se compone
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // sin él, tocar «Compra» no cambia de vista
    fun mientrasLlegaLoDeLaFamiliaNuevaNoSeVeLoDeLaAnterior() {
        val today = java.time.LocalDate.now()
        fun recipeOf(family: String, title: String) = recipe.copy(id = "r-$family", familyId = family, title = title)
        fun dish(family: String, meal: String) = MenuItemEntity("m-$family-$meal", family, "r-$family", null, today.toString(), meal, null, NOW, NOW, 1, false)
        val recipes = MutableStateFlow(listOf(recipeOf("fam-a", "Lentejas de Ana")))
        val stock = MutableStateFlow(listOf(StockItemEntity("s-1", "fam-a", "Nata de Ana", 1.0, null, null, null, null, NOW, NOW, 1, false).copy(expiresAt = today.plusDays(1).toString())))
        val notes = MutableStateFlow(listOf(FamilyNoteEntity("n-1", "fam-a", null, null, "Truco de Ana", "Un secreto", false, NOW, NOW, 1, false)))
        val lists = MutableStateFlow(listOf(ShoppingListEntity("l-1", "fam-a", "Compra de Ana", null, null, null, false, NOW, NOW, 1, false)))
        val menuOfB = MutableSharedFlow<List<MenuItemEntity>>()
        val step = RecipeStepEntity("p-1", "r-fam-b", 1, "Picar la verdura", null, NOW, NOW, 1, false)
        every { container.database.recipeStepDao().observeSteps("r-fam-b", any()) } returns flowOf(listOf(step))
        every { container.recipeRepository.recipes } returns recipes
        every { container.stockRepository.stockItems } returns stock
        every { container.familyNoteRepository.notes } returns notes
        every { container.database.recipeIngredientDao().observeAllIngredients(any()) } returns flowOf(emptyList())
        every { container.shoppingListRepository.shoppingLists } returns lists
        every { container.database.menuItemDao().observeMenuItems("fam-a") } returns
            flowOf(listOf(dish("fam-a", "LUNCH"), dish("fam-a", "DINNER").copy(recipeId = null, recipeTitle = "Flan de Ana")))
        every { container.database.menuItemDao().observeMenuItems("fam-b") } returns menuOfB
        coEvery { api.familyStats(any()) } throws java.io.IOException("sin red") // Perfil cuenta entonces las recetas de aquí
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        fun assertNothingOfAna(where: String) {
            val seen = compose.onAllNodesWithText("de Ana", substring = true).fetchSemanticsNodes() +
                compose.onAllNodesWithContentDescription("de Ana", substring = true).fetchSemanticsNodes()
            assertTrue("$where: ${seen.map { it.config }}", seen.isEmpty())
        }
        // Primero se comprueba que todo esto se vería
        compose.onAllNodesWithText("Lentejas de Ana", substring = true).assertCountEquals(2) // en la pizarra y su ficha
        for (seen in listOf("Flan de Ana", "Nata de Ana")) compose.onNodeWithText(seen, substring = true).assertExists()
        for ((tab, seen) in listOf("Planificar" to "", "Compra" to "Compra de Ana", "Despensa" to "Nata de Ana", "Familia" to "Truco de Ana", "Perfil" to "receta")) { // «1 receta»
            compose.onNodeWithText(tab).performClick()
            if (seen.isNotEmpty()) compose.onNodeWithText(seen).assertExists()
        }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Menú").performClick()
        compose.onNodeWithContentDescription("Flan de Ana", substring = true).assertExists()
        compose.onNodeWithText("Recetas").performClick()
        compose.waitForIdle()

        activeFamily.value = "fam-b" // y ninguna de sus consultas ha contestado
        compose.waitForIdle()

        assertNothingOfAna("Recetas")
        for (tab in listOf("Planificar", "Compra", "Despensa", "Familia", "Perfil")) {
            compose.onNodeWithText(tab).performClick()
            compose.waitForIdle()
            if (tab == "Compra") compose.onNodeWithText("Sin listas de la compra").assertExists() // se ha llegado a la lista
            if (tab == "Perfil") compose.onNodeWithText("receta").assertDoesNotExist()
            assertNothingOfAna(tab)
        }

        recipes.value = listOf(recipeOf("fam-b", "Sopa de Bea"))
        runBlocking { menuOfB.emit(listOf(dish("fam-b", "LUNCH"), dish("fam-b", "DINNER"))) }
        compose.onNodeWithText("Recetas").performClick()
        compose.onAllNodesWithText("Sopa de Bea")[0].performClick()
        compose.onNodeWithContentDescription("Cocinar").assertExists()
    }

    /** Desvanecerse es para cambiar de pantalla; lo de otra familia se quita sin esperar. */
    @Test
    fun alCambiarLaFamiliaLaRecetaNoSeDesvanece() {
        val viewModel = RecetasViewModel(container)
        compose.setContent {
            val family by viewModel.activeFamilyId.collectAsState()
            RecipeList(listOf(recipe).filter { it.familyId == family }, Modifier, viewModel, onRefresh = {})
        }
        compose.onNodeWithText("Lentejas de Ana").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        activeFamily.value = "fam-b"
        repeat(3) { compose.mainClock.advanceTimeByFrame() }

        compose.onAllNodesWithText("Lentejas de Ana", useUnmergedTree = true).assertCountEquals(0)
    }

    /** Un borrador, una foto a medio elegir o «¿Borrar?» son de la conversación en la que se empezaron. */
    @Test
    fun alCambiarDeConversacionNoPasaNadaDeLaAnterior() {
        coEvery { container.privateChatRepository.loadHistory(any(), any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        val ana = PrivateConversationDto("c-1", "ana", "Ana", null, null, null)
        var open by mutableStateOf(ana)
        val viewModel = RecetasViewModel(container)
        compose.setContent { ConversationsScreen(viewModel, open) {} }
        compose.onNode(hasSetTextAction()).performTextInput("Solo para Ana")
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Borrar chat para mí").performClick()
        compose.onNodeWithText("Borrar chat para ti").assertExists()

        open = ana.copy(conversationId = "c-2", otherUserId = "luis", otherUserDisplayName = "Luis")

        compose.onNodeWithText("Luis").assertExists()
        compose.onNodeWithText("Borrar chat para ti").assertDoesNotExist()
        compose.onNodeWithText("Solo para Ana").assertDoesNotExist()
    }

    @Test
    fun unChatQueTardaEnAbrirseNoTapaOtroApartado() {
        coEvery { container.privateChatRepository.loadHistory(any(), any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        val answers = List(2) { CompletableDeferred<PrivateConversationDto>() }
        coEvery { container.privateChatRepository.createOrGetConversation("fam-a", "ana") } coAnswers { answers[0].await() } coAndThen { answers[1].await() }
        val conversation = PrivateConversationDto("c-1", "ana", "Ana", null, null, null)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        fun ask() {
            compose.onNodeWithText("Perfil").performClick()
            compose.onNodeWithContentDescription("Enviar mensaje privado a Ana").performScrollTo().performClick()
        }
        ask()
        compose.onNodeWithText("Despensa").performClick()
        answers[0].complete(conversation)
        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()

        ask()
        answers[1].complete(conversation)
        compose.onNodeWithContentDescription("Cerrar conversación").assertExists()
    }

    @Test
    fun unChatQueTardaEnAbrirseNoCierraLoQueSeEstaEscribiendoEnPerfil() {
        val answer = CompletableDeferred<PrivateConversationDto>()
        coEvery { container.privateChatRepository.createOrGetConversation("fam-a", "ana") } coAnswers { answer.await() }
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Enviar mensaje privado a Ana").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()

        answer.complete(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))

        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
        compose.onNodeWithText("Guardar").assertExists()
    }

    /** Al volver, el perfil es otra pantalla: la que pidió el chat no sabe lo que se escribe en esta (R376). */
    @Test
    fun unChatQueTardaEnAbrirseNoValeSiSeHaSalidoDelPerfil() {
        val answer = CompletableDeferred<PrivateConversationDto>()
        coEvery { container.privateChatRepository.createOrGetConversation("fam-a", "ana") } coAnswers { answer.await() }
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Enviar mensaje privado a Ana").performScrollTo().performClick()
        compose.onNodeWithText("Despensa").performClick()
        compose.waitForIdle() // termina la animación, y con ella el primer perfil
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Editar nombre").performScrollTo().performClick()

        answer.complete(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))

        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
        compose.onNodeWithText("Guardar").assertExists()
    }

    /** Dos ventanas de la aplicación: cerrar el formulario de una no deja sin pregunta el de la otra (R378). */
    @Test
    @Config(qualifiers = "w411dp-h1600dp")
    fun cadaVentanaPreguntaPorSuFormulario() {
        val viewModel = RecetasViewModel(container)
        compose.setContent {
            Column { repeat(2) { Box(Modifier.weight(1f)) { RecetasApp(viewModel) } } }
        }
        for (window in 0..1) {
            compose.onAllNodes(hasText("Familia") and hasClickAction())[window].performClick()
            compose.onAllNodesWithContentDescription("Nueva nota")[0].performSemanticsAction(SemanticsActions.OnClick) // un aviso puede estar encima
            compose.onAllNodes(hasSetTextAction() and hasText("Título"))[window].performTextInput("Nota $window")
        }
        compose.onAllNodesWithText("Cancelar")[1].performClick()
        compose.onNodeWithText("Nota 1").assertDoesNotExist()

        compose.onAllNodesWithText("Despensa")[0].performClick()

        compose.onNodeWithText("Seguir editando").assertExists()
        compose.onNodeWithText("Nota 0").assertExists()
    }

    @Test
    fun unChatQueTardaEnAbrirseNoTapaLaBusquedaNiLaApariencia() {
        val answers = List(2) { CompletableDeferred<PrivateConversationDto>() }
        coEvery { container.privateChatRepository.createOrGetConversation("fam-a", "ana") } coAnswers { answers[0].await() } coAndThen { answers[1].await() }
        val conversation = PrivateConversationDto("c-1", "ana", "Ana", null, null, null)
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        fun ask() = compose.onNodeWithContentDescription("Enviar mensaje privado a Ana").performScrollTo().performClick()

        ask()
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        answers[0].complete(conversation)
        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cerrar búsqueda").performClick()

        ask()
        compose.onNodeWithText("Tema, sonido y hápticos").performScrollTo().performClick()
        answers[1].complete(conversation)
        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
    }

    /** Con la letra grande los chats ocupan dos filas y el formulario no cabía entero. */
    @Test
    @Config(qualifiers = "w320dp-h568dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conLetraGrandeSePuedeLlegarAGuardarUnaNota() {
        val viewModel = RecetasViewModel(container)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NotesScreen(emptyList(), Modifier, viewModel) { FamilyChats(0, 0, {}, {}) }
            }
        }
        compose.onNodeWithContentDescription("Nueva nota").performClick()

        compose.onNodeWithText("Guardar").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performScrollTo().assertIsDisplayed()
    }

    /** Entre las dos barras, lo que va encima de cada lista no dejaba sitio para verla. Se aparta también si el gesto empieza en la lista. */
    @Test
    @Config(qualifiers = "w568dp-h320dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conElMovilGiradoYLetraGrandeSeLlegaACadaLista() {
        longLists()
        compose.setContent { RecetasApp(RecetasViewModel(container)) }

        fun reach(top: String, item: String) {
            compose.onNodeWithText(top).assertIsDisplayed().performTouchInput { swipeUp(startY = 0f, endY = -900f) }
            val name = compose.onNodeWithText(item, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
            assertTrue("$item se ve cortado", name.boundsInRoot.height >= name.size.height)
        }
        compose.onNodeWithText("Familia").performClick()
        reach("Chat familiar", "Truco 0")
        compose.onNodeWithText("Despensa").performClick()
        reach("Buscar en la despensa", "Harina 0")
        openMarket()
        reach("Quedan 12 por comprar", "Pan 0")
    }

    /** La lista entera pasaba por la franja que dejaba libre la cabecera, y para volver a ella «actualizar» se quedaba el gesto. */
    @Test
    @Config(qualifiers = "w640dp-h360dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conElMovilGiradoLaCabeceraSeApartaYVuelveDesdeLaLista() {
        longLists()
        compose.setContent { RecetasApp(RecetasViewModel(container)) }

        fun awayAndBack(top: String, item: String, reach: Dp = 0.dp) {
            fun drag(by: Dp) = compose.onNodeWithText(item).performTouchInput { swipe(center, center + Offset(0f, by.toPx()), 400) }
            compose.onNodeWithText(top).assertIsDisplayed().performTouchInput { if (reach > 0.dp) swipe(center, center - Offset(0f, reach.toPx()), 400) }
            drag((-60).dp)
            compose.onNodeWithText(item).assertIsDisplayed() // se ha movido la cabecera, no la lista
            drag((-60).dp)
            drag((-60).dp)
            compose.onNodeWithText(top).assertIsNotDisplayed()
            repeat(6) { compose.onNode(hasScrollToIndexAction()).performTouchInput { swipe(center, center + Offset(0f, 60.dp.toPx()), 400) } }
            compose.onNodeWithText(top).assertIsDisplayed()
        }
        compose.onNodeWithText("Familia").performClick()
        awayAndBack("Chat familiar", "Truco 0")
        compose.onNodeWithText("Despensa").performClick()
        awayAndBack("Buscar en la despensa", "Harina 0")
        openMarket()
        awayAndBack("Quedan 12 por comprar", "Pan 0", reach = 120.dp) // su cabecera es más alta: la lista empieza fuera de la vista
    }

    /** Al subir, primero la cabecera y luego la lista; al bajar, la lista, la cabecera y, solo entonces, «actualizar». */
    @Test
    fun laCabeceraSeMueveAntesQueLaListaYVuelveAntesDeActualizar() {
        val list = LazyListState()
        var refreshed = 0
        var height by mutableStateOf(200.dp)
        compose.setContent {
            PullToRefreshBox(false, { refreshed++ }, Modifier.requiredHeight(height)) {
                HeaderAndList(header = { Text("Cabecera", Modifier.height(100.dp)) }) {
                    LazyColumn(Modifier.fillMaxSize(), list) { items(500) { Text("Fila $it", Modifier.fillMaxWidth().height(48.dp)) } }
                }
            }
        }
        fun drag(by: Dp, millis: Long = 400) {
            compose.onNode(hasScrollToIndexAction()).performTouchInput { swipe(topCenter + Offset(0f, 20f), topCenter + Offset(0f, 20f + by.toPx()), millis) }
            compose.waitForIdle()
        }
        fun position() = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset

        drag((-60).dp)
        assertEquals("La lista se ha movido con la cabecera a la vista", 0 to 0, position())
        compose.onNodeWithText("Cabecera").assertIsDisplayed()

        drag((-30).dp, millis = 48) // de un tirón corto: el dedo se levanta con la cabecera a la vista, y la inercia llega a la lista
        assertTrue("La inercia se ha quedado en la cabecera", list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset > 0)

        drag((-300).dp, millis = 60)
        compose.onNodeWithText("Cabecera").assertIsNotDisplayed()
        assertTrue("La lista no se ha movido", list.firstVisibleItemIndex > 5)

        val reading = position()
        for (turned in listOf(600.dp, 200.dp)) {
            height = turned
            compose.waitForIdle()
            assertEquals("Al girar se pierde por dónde se iba", reading, position())
        }

        compose.runOnIdle { list.requestScrollToItem(0) }
        repeat(3) { drag(60.dp) }
        compose.onNodeWithText("Cabecera").assertIsDisplayed()
        assertEquals("Ha actualizado antes de enseñar la cabecera", 0, refreshed)
        drag(400.dp)
        assertEquals(1, refreshed)
    }

    /** Planificar recuerda si se estaba en la compra, pero planificar una comida de hoy es ir al menú. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun planificarDesdeHoyAbreElMenuAunqueSeEstuvieraEnLaCompra() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithContentDescription("Semana siguiente").assertDoesNotExist()
        compose.onNodeWithText("Recetas").performClick()

        compose.onAllNodesWithContentDescription("sin planificar. Planificar", substring = true)[0].performClick()

        compose.onNodeWithContentDescription("Semana siguiente").assertExists()
    }

    private fun longLists() {
        every { container.familyNoteRepository.notes } returns
            MutableStateFlow(List(12) { FamilyNoteEntity("n-$it", "fam-a", null, null, "Truco $it", "Un secreto", false, NOW, NOW, 1, false) })
        every { container.stockRepository.stockItems } returns
            MutableStateFlow(List(12) { StockItemEntity("s-$it", "fam-a", "Harina $it", null, null, null, null, null, NOW, NOW, 1, false) })
        every { container.shoppingListRepository.shoppingLists } returns
            MutableStateFlow(listOf(ShoppingListEntity("l-1", "fam-a", "Mercado", null, null, null, false, NOW, NOW, 1, false)))
        every { container.shoppingListRepository.itemsFor("l-1") } returns
            flowOf(List(12) { ShoppingListItemEntity("i-$it", "l-1", it, "Pan $it", null, null, false, null, NOW, NOW, 1, false) })
    }

    private fun openMarket() {
        compose.onNodeWithText("Planificar").performClick()
        compose.onNodeWithText("Compra").performClick()
        compose.onNodeWithText("Mercado").performClick()
    }

    /** Al girar o al salir el teclado cambia el sitio de lo que va encima, y no puede perderse lo que se escribe ni dejar de verse. */
    @Test
    fun alCambiarElAltoNoSePierdeLoQueSeEscribe() {
        val viewModel = RecetasViewModel(container)
        var height by mutableStateOf(600.dp)
        var created = 0
        compose.setContent {
            HeaderAndList(Modifier.requiredHeight(height), header = { ShoppingAddBar("l-1", viewModel) {} }) {
                remember { created++ }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("Croquetas")

        for (turned in listOf(200.dp, 600.dp)) {
            height = turned
            compose.onNode(hasText("Croquetas") and hasSetTextAction()).assertIsFocused().assertIsDisplayed()
        }
        assertEquals("La lista se ha creado de nuevo", 1, created)
    }

    /** Al escribir o leer una nota, los chats no le quitan sitio. */
    @Test
    fun conUnaNotaAbiertaNoEstanLosChats() {
        compose.setContent { NotesScreen(emptyList(), Modifier, RecetasViewModel(container)) { FamilyChats(0, 0, {}, {}) } }
        compose.onNodeWithText("Chat familiar").assertExists()

        compose.onNodeWithContentDescription("Nueva nota").performClick()

        compose.onNodeWithText("Chat familiar").assertDoesNotExist()
    }

    /** Con la búsqueda delante, el apartado que se toca no se vería y su novedad se daría por vista. */
    @Test
    fun alCambiarDeApartadoSeCierraLaBusqueda() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar en recetas, despensa y notas").performTextInput("zz")
        compose.onNodeWithText("Chat familiar").assertDoesNotExist()

        compose.onNodeWithText("Familia").performClick()

        compose.onNodeWithText("Chat familiar").assertExists()
        compose.onNodeWithContentDescription("Cerrar búsqueda").assertDoesNotExist()
    }

    /** «Harina, en la lista «Compra de Ana»» nombra algo de una familia: ni a la vista ni esperando turno pasa a la siguiente. */
    @Test
    fun loApuntadoEnUnaFamiliaNoSeAnunciaEnLaSiguiente() {
        coEvery { container.updateRepository.latestAndroidRelease() } returns PlatformReleaseDto("9.9.9", "https://recetas.test/app")
        coEvery { container.syncRepository.syncUntilComplete() } returns true
        val list = ShoppingListEntity("l-1", "fam-a", "Compra de Ana", null, null, null, false, NOW, NOW, 1, false)
        every { container.shoppingListRepository.shoppingLists } returns flowOf(listOf(list))
        every { container.shoppingListRepository.itemsFor(any()) } returns flowOf(emptyList())
        coEvery { container.shoppingListRepository.addToListOrNew(any(), any(), any(), any(), any(), any(), any()) } returns true
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.waitForIdle()
        fun added(name: String) = compose.onNodeWithText("$name, en la lista «Compra de Ana»")

        viewModel.checkForUpdate("1.0.0")
        compose.onNodeWithText("Hay una versión nueva: 9.9.9").assertExists()
        viewModel.addMissingToShopping("fam-a", "Harina", null, null)
        compose.waitForIdle()
        added("Harina").assertDoesNotExist() // espera a que se quite el otro
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        viewModel.dismissUpdate()
        compose.waitForIdle()
        added("Harina").assertDoesNotExist()

        activeFamily.value = "fam-a"
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        viewModel.addMissingToShopping("fam-a", "Leche", null, null)
        compose.mainClock.advanceTimeBy(500)
        added("Leche").assertExists()
        activeFamily.value = "fam-b"
        compose.mainClock.advanceTimeBy(500)
        added("Leche").assertDoesNotExist()
    }

    /** El buscador del recetario solo mira las recetas, y la aplicación se abre ahí. */
    @Test
    fun desdeRecetasTambienSeBuscaEnTodo() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithContentDescription("Buscar en todo").performClick()
        compose.onNodeWithText("Buscar en recetas, despensa y notas").assertExists()
    }

    /** Android puede cerrar la aplicación mientras se elige la foto: al volver hay que seguir en Perfil, que es quien la recibe. */
    @Test
    fun alVolverSeSigueEnLaMismaPestana() {
        val viewModel = RecetasViewModel(container)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithText("Invitar miembro a la familia").assertExists()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Invitar miembro a la familia").assertExists()
    }

    /** Android puede cerrar la aplicación con lo recuperado a la vista. [next]: quién entra después, y en qué servidor; null si la sesión sigue. */
    private fun restoreWithSomethingRecovered(next: String?, server: String = "https://recetas.test/") {
        coEvery { container.chatRepository.loadHistory(any(), any()) } returns ChatHistoryDto(listOf(mine), false)
        var viewModel = RecetasViewModel(container)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { RecetasApp(viewModel) }
        startEditing("Pan, leche y huevos")
        activeFamily.value = "fam-b"
        compose.waitForIdle()
        compose.onNodeWithText("Pan, leche y huevos").assertExists()

        every { container.authRepository.isLoggedIn } returns (next == null)
        every { container.serverUrlStore.baseUrl } returns server
        viewModel = RecetasViewModel(container)
        restoration.emulateSavedInstanceStateRestore()
        if (next != null) {
            compose.onNodeWithText("Pan, leche y huevos").assertDoesNotExist()
            every { session.userId } returns next
            every { container.authRepository.isLoggedIn } returns true
            compose.runOnUiThread { viewModel.login("a@example.test", "clave") {} }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Planificar").assertExists()
    }

    @Test
    fun loRecuperadoSigueAlVolverALaAplicacion() {
        restoreWithSomethingRecovered(next = null)
        compose.onNodeWithText("Pan, leche y huevos").assertExists()
    }

    /** Otro servidor puede haber dado el mismo identificador a otra persona. */
    @Test
    fun loRecuperadoNoLoVeElMismoIdentificadorEnOtroServidor() {
        restoreWithSomethingRecovered(next = session.userId, server = "https://otro.example.test/")
        compose.onNodeWithText("Pan, leche y huevos").assertDoesNotExist()
        compose.onNodeWithText("Tenías algo a medio escribir").assertDoesNotExist()
    }

    @Test
    fun loRecuperadoNoLoVeQuienEntreDespues() {
        restoreWithSomethingRecovered(next = "otra")
        compose.onNodeWithText("Pan, leche y huevos").assertDoesNotExist()
        compose.onNodeWithText("Tenías algo a medio escribir").assertDoesNotExist()
    }
}
