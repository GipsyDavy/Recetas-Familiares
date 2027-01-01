package org.gipsybuho.recetasfamiliares.ui

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.GenerateShoppingListRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.RequestSession
import org.gipsybuho.recetasfamiliares.data.remote.SessionCallFactory
import org.gipsybuho.recetasfamiliares.data.repository.MenuItemRepository
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate

/** Hacer la lista de la compra con el menú de una semana. */
@OptIn(ExperimentalCoroutinesApi::class)
class MenuShoppingListTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monday = LocalDate.of(2026, 12, 21)
    private val activeFamily = MutableStateFlow<String?>("fam-a")
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
    }
    private val api = mockk<RecetasApi>(relaxed = true) {
        coEvery { generateShoppingList(any(), any()) } returns mockk(relaxed = true) { every { id } returns "nueva" }
    }
    private var saved = listOf<ShoppingListEntity>()
    private var planned = listOf(meal(monday, "r1"))
    private val lists = mockk<ShoppingListDao>(relaxed = true) {
        every { observeShoppingLists("fam-a") } answers { flowOf(saved) }
    }
    private val shopping =
        ShoppingListRepository(mockk { every { shoppingListDao() } returns lists }, session, mockk(), api)
    private val menu = MenuItemRepository(
        api, mockk { every { menuItemDao() } returns mockk { every { observeMenuItems("fam-a") } answers { flowOf(planned) } } }, session
    )
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { menuItemRepository } returns menu
        every { recipeRepository.recipes } returns emptyFlow()
        every { stockRepository.stockItems } returns emptyFlow()
        every { shoppingListRepository } returns shopping
        coEvery { syncRepository.syncUntilComplete("fam-a") } returns true
    }
    private val viewModel by lazy { RecetasViewModel(container) }
    private val messages = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val existing = mutableListOf<String>()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.dispatcher) {
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        runCurrent()
        body()
    }

    private fun make(another: Boolean = false) =
        viewModel.makeShoppingListFromMenu(monday, another, onExisting = { existing += it.id }) { opened += it }

    @Test
    fun `el nombre lleva las fechas de la semana`() {
        assertEquals("Menú del 21 al 27 de diciembre", menuShoppingListName(monday))
        assertEquals("Menú del 28 de diciembre al 3 de enero", menuShoppingListName(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun `sube lo pendiente, la pide y la descarga antes de abrirla`() = test {
        make()
        runCurrent()

        val request = GenerateShoppingListRequestDto("Menú del 21 al 27 de diciembre", "2026-12-21", "2026-12-27")
        coVerifyOrder {
            container.syncRepository.syncUntilComplete("fam-a")
            api.generateShoppingList("fam-a", request)
            container.syncRepository.syncUntilComplete("fam-a")
        }
        assertEquals(listOf("nueva"), opened)
        assertEquals(emptyList<String>(), messages)
        assertEquals(false, viewModel.makingShoppingList.value)
    }

    @Test
    fun `si la semana ya tiene lista, tambien la que acaba de llegar, se pregunta antes`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } answers {
            saved = listOf(
                list("otra-semana", "2026-12-14", "2026-12-20"), list("a-mano", null, null),
                list("solo-empieza-igual", "2026-12-21", "2026-12-23"), list("solo-acaba-igual", "2026-12-25", "2026-12-27"),
                list("hecha", "2026-12-21", "2026-12-27")
            )
            true
        }

        make()
        runCurrent()
        assertEquals(listOf("hecha"), existing)
        assertEquals(emptyList<String>(), opened)
        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }
        assertEquals(false, viewModel.makingShoppingList.value)

        make(another = true)
        runCurrent()
        assertEquals(listOf("nueva"), opened)
        assertEquals(listOf("hecha"), existing)
    }

    @Test
    fun `tocar dos veces no hace dos listas`() = test {
        val sync = CompletableDeferred<Boolean>()
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } coAnswers { sync.await() }
        make()
        make()
        runCurrent()
        assertEquals(true, viewModel.makingShoppingList.value)
        sync.complete(true)
        runCurrent()

        coVerify(exactly = 1) { api.generateShoppingList(any(), any()) }
    }

    @Test
    fun `cada fallo se explica y deja volver a probar`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } throws IOException("sin red")
        make()
        runCurrent()
        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }

        coEvery { container.syncRepository.syncUntilComplete("fam-a") } returns true
        coEvery { api.generateShoppingList(any(), any()) } throws HttpException(Response.error<Any>(403, "".toResponseBody()))
        make()
        runCurrent()
        coEvery { api.generateShoppingList(any(), any()) } throws HttpException(Response.error<Any>(500, "".toResponseBody()))
        make()
        runCurrent()

        assertEquals(listOf(MENU_LIST_NEEDS_NETWORK, FORBIDDEN_SHOPPING, MENU_LIST_FAILED), messages)
        assertEquals(emptyList<String>(), opened)
        assertEquals(false, viewModel.makingShoppingList.value)
    }

    @Test
    fun `si se corta despues de hacerla no se dice que ha fallado`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } returns true andThenThrows IOException("sin red")

        make()
        runCurrent()

        assertEquals(listOf(MENU_LIST_ON_ITS_WAY), messages)
        assertEquals(emptyList<String>(), opened)
    }

    /** Con mucho por descargar, la lista de esa semana puede no haber llegado aún: pedir otra la duplicaría. */
    @Test
    fun `si queda algo por descargar no se hace otra lista`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } returns false

        make()
        runCurrent()

        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }
        assertEquals(listOf(MENU_LIST_INCOMPLETE), messages)
        assertEquals(false, viewModel.makingShoppingList.value)
    }

    @Test
    fun `si queda algo por subir no se hace, pero la que ya hay se ofrece`() = test {
        coEvery { container.syncRepository.hasPending("fam-a") } returns true
        make()
        runCurrent()
        assertEquals(listOf(MENU_LIST_PENDING), messages)
        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }

        saved = listOf(list("hecha", "2026-12-21", "2026-12-27"))
        make()
        runCurrent()
        assertEquals(listOf("hecha"), existing)

        make(another = true)
        runCurrent()
        assertEquals(listOf(MENU_LIST_PENDING, MENU_LIST_PENDING), messages)
        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }
        assertEquals(emptyList<String>(), opened)
        assertEquals(false, viewModel.makingShoppingList.value)
    }

    /** Alguien la ha vaciado, y se sabe al descargar: el servidor haría una lista sin nada. */
    @Test
    fun `si la semana se ha quedado sin recetas no se hace`() = test {
        for (week in listOf(
            emptyList(), listOf(meal(monday, null)),
            listOf(meal(monday.minusDays(1), "r1"), meal(monday.plusDays(7), "r1"))
        )) for (another in listOf(false, true)) {
            planned = listOf(meal(monday, "r1"))
            messages.clear()
            coEvery { container.syncRepository.syncUntilComplete("fam-a") } answers { planned = week; true }
            make(another)
            runCurrent()
            assertEquals(listOf(MENU_LIST_EMPTY_WEEK), messages)
        }
        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }

        for (day in listOf(monday, monday.plusDays(6))) {
            coEvery { container.syncRepository.syncUntilComplete("fam-a") } answers { planned = listOf(meal(day, "r1")); true }
            make()
            runCurrent()
        }
        coVerify(exactly = 2) { api.generateShoppingList(any(), any()) }
    }

    /** Un aviso que nadie ha cerrado hace esperar a los siguientes, pero no al botón. */
    @Test
    fun `si falla con otros avisos pendientes el boton se suelta igual`() = runTest(mainDispatcherRule.dispatcher) {
        val shown = CompletableDeferred<Unit>()
        backgroundScope.launch { viewModel.userMessage.collect { shown.await() } }
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } throws IOException("sin red")
        runCurrent()
        repeat(4) {
            make()
            runCurrent()
            assertEquals("a la ${it + 1}", false, viewModel.makingShoppingList.value)
        }
    }

    @Test
    fun `si la lista hecha aun no ha llegado no se intenta abrir`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } returnsMany listOf(true, false)

        make()
        runCurrent()

        assertEquals("Hay conexión: no se dice que falte", listOf(MENU_LIST_DOWNLOADING), messages)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun `si entretanto cambia la familia se hace en la que se veia y no se abre en la otra`() = test {
        coEvery { api.generateShoppingList(any(), any()) } coAnswers {
            activeFamily.value = "fam-b"
            mockk(relaxed = true) { every { id } returns "nueva" }
        }

        make()
        runCurrent()

        coVerify(exactly = 1) { api.generateShoppingList("fam-a", any()) }
        assertEquals(emptyList<String>(), opened)
        assertEquals(emptyList<String>(), messages)
    }

    /** R401: lo que se descarga para saber si ya hay una es de la familia en la que se pidió. */
    @Test
    fun `si se cambia de familia mientras se descarga se mira en la que se pidio`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } answers {
            activeFamily.value = "fam-b"
            saved = listOf(list("hecha", "2026-12-21", "2026-12-27"))
            true
        }

        make()
        runCurrent()

        coVerify(exactly = 0) { api.generateShoppingList(any(), any()) }
        assertEquals("No se pregunta en la otra", emptyList<String>(), existing)
    }

    @Test
    fun `de una receta borrada no se dice que ha cambiado`() = test {
        val kept = mockk<RecipeEntity> { every { deleted } returns false }
        val gone = mockk<RecipeEntity> { every { deleted } returns true }
        for ((now, told) in listOf(gone to emptyList(), null to emptyList(), kept to listOf(CHANGED_MEANWHILE))) {
            every { container.recipeRepository.recipe("r1") } returns flowOf(now)
            viewModel.tellRecipeChanged("r1")
            runCurrent()
            assertEquals(told, messages)
        }
    }

    @Test
    fun `si falla despues de cambiar de familia no se dice en la otra`() = test {
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } answers {
            activeFamily.value = "fam-b"
            throw IOException("sin red")
        }

        make()
        runCurrent()

        assertEquals(emptyList<String>(), messages)
        assertEquals(false, viewModel.makingShoppingList.value)
    }

    /** Con la misma familia para las dos, el servidor la aceptaría: la haría quien no la ha pedido. */
    @Test
    fun `si a medias entra otra persona, la lista no sale con su sesion`() = test {
        val ana = Any()
        every { session.session } returns ana
        coEvery { container.syncRepository.syncUntilComplete("fam-a") } coAnswers {
            every { session.session } returns "otra persona"
            true
        }
        val sent = slot<Request>()
        val client = mockk<OkHttpClient> { every { newCall(capture(sent)) } returns mockk() }
        coEvery { api.generateShoppingList(any(), any()) } coAnswers {
            SessionCallFactory(client, session).newCall(Request.Builder().url("https://example.test/").build())
            mockk(relaxed = true) { every { id } returns "nueva" }
        }

        make()
        runCurrent()

        assertSame(ana, sent.captured.tag(RequestSession::class.java)?.session)
    }

    private fun meal(date: LocalDate, recipe: String?) = MenuItemEntity(
        "m-$date", "fam-a", recipe, null, date.toString(), "LUNCH", null, "2026-12-20T10:00:00Z", "2026-12-20T10:00:00Z", 1, false
    )

    private fun list(id: String, from: String?, to: String?) =
        ShoppingListEntity(id, "fam-a", id, from, to, null, false, "2026-12-20T10:00:00Z", "2026-12-20T10:00:00Z", 1, false)
}
