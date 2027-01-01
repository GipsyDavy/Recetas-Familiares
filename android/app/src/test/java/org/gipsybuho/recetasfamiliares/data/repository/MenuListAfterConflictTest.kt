package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.gipsybuho.recetasfamiliares.ui.MENU_LIST_PENDING
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tras un conflicto, sincronizar puede acabar sin error y con algo aún sin subir. El servidor haría entonces
 * la lista del menú con los ingredientes de antes, o una segunda para una semana cuya lista se ha borrado aquí.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MenuListAfterConflictTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monday = LocalDate.of(2026, 12, 21)
    private val activeFamily = MutableStateFlow<String?>(FAMILY_ID)
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
        every { lastSyncTimeFor(any()) } returns T0
    }
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
    ).allowMainThreadQueries().build()
    private val pushed = mutableListOf<SyncPushRequestDto>()
    private var conflicts = 0
    private var onConflict: () -> Unit = {}
    private val api = mockk<RecetasApi>(relaxed = true) {
        coEvery { generateShoppingList(any(), any()) } returns mockk(relaxed = true) { every { id } returns "nueva" }
        // Otra persona ha cambiado la leche de la despensa; lo demás está como aquí se dejó
        coEvery { pullSync(any(), any(), any()) } returns page(stockItems = listOf(stockDto()))
        coEvery { pushSync(FAMILY_ID, any()) } coAnswers {
            val request = secondArg<SyncPushRequestDto>().also { pushed += it }
            if (conflicts > 0) {
                conflicts--
                onConflict()
                throw FakeRecipeServer.http(409)
            }
            page(
                ingredients = request.ingredients.map { ingredientDto() },
                shoppingLists = request.shoppingLists.orEmpty().map { listDto() }
            )
        }
    }
    private val transactor = RoomTransactor(database)
    private val sync = SyncRepository(api, database, session, transactor)
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { database } returns this@MenuListAfterConflictTest.database
        every { syncRepository } returns sync
        every { menuItemRepository } returns MenuItemRepository(api, this@MenuListAfterConflictTest.database, session)
        every { shoppingListRepository } returns
            ShoppingListRepository(this@MenuListAfterConflictTest.database, session, transactor, api)
    }
    private val viewModel by lazy { RecetasViewModel(container) }
    private val messages = mutableListOf<String>()
    private val opened = mutableListOf<String>()

    @After
    fun tearDown() = database.close()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.dispatcher) {
        database.recipeDao().upsertAll(listOf(RecipeEntity("r-1", FAMILY_ID, "Pan", null, null, null, null, null, T0, T0, 1L, false)))
        database.menuItemDao().upsertAll(listOf(
            MenuItemEntity("m-1", FAMILY_ID, "r-1", "Pan", monday.toString(), "LUNCH", null, T0, T0, 1L, false)
        ))
        // Sobre la versión 3, que el servidor ya ha dejado atrás
        database.stockDao().upsertAll(listOf(StockItemEntity("s-1", FAMILY_ID, "Leche", 2.0, null, null, null, null, T0, T1, -3L, false)))
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        runCurrent()
        body()
    }

    private suspend fun changeIngredient() = database.recipeIngredientDao().upsertAll(
        listOf(RecipeIngredientEntity("g-1", "r-1", 1, "Harina", 500.0, "g", null, T0, T1, -1L, false))
    )

    private suspend fun deleteListOfWeek() = database.shoppingListDao().upsertAll(listOf(
        ShoppingListEntity("l-1", FAMILY_ID, "Menú", monday.toString(), monday.plusDays(6).toString(), null, false, T0, T1, -1L, true)
    ))

    private suspend fun TestScope.make() {
        viewModel.makeShoppingListFromMenu(monday) { opened += it }
        viewModel.makingShoppingList.first { !it }
        runCurrent()
    }

    private fun assertRequested(times: Int) = coVerify(exactly = times) { api.generateShoppingList(any(), any()) }

    @Test
    fun `con un ingrediente sin subir porque se cambio de familia no se hace`() = test {
        changeIngredient()
        conflicts = 1
        onConflict = { activeFamily.value = "fam-2" }

        make()

        assertRequested(0)
        assertEquals("el ingrediente sigue sin subir", -1L, database.recipeIngredientDao().findByIds(listOf("g-1")).single().syncVersion)
        assertEquals(emptyList<String>(), opened + messages)
    }

    @Test
    fun `con la lista de esa semana borrada aqui y no alli no se hace otra`() = test {
        deleteListOfWeek()
        conflicts = 1
        onConflict = { activeFamily.value = "fam-2" }

        make()

        assertRequested(0)
        assertEquals(listOf("l-1"), database.shoppingListDao().findPendingDelete(FAMILY_ID).map { it.id })
    }

    @Test
    fun `si vuelve a chocar se explica, y cuando todo ha subido se hace`() = test {
        changeIngredient()
        deleteListOfWeek()
        conflicts = 2

        make()

        assertRequested(0)
        assertEquals(2, pushed.size)
        assertEquals(listOf(MENU_LIST_PENDING), messages)
        assertEquals(emptyList<String>(), opened)

        make()

        assertEquals(3, pushed.size)
        assertRequested(1)
        assertEquals(listOf("nueva"), opened)
        assertEquals(listOf(MENU_LIST_PENDING), messages)
    }

    @Test
    fun `si tras el conflicto sube lo que quedaba se hace`() = test {
        changeIngredient()
        deleteListOfWeek()
        conflicts = 1

        make()

        assertEquals(listOf("g-1"), pushed.last().ingredients.map { it.id })
        assertEquals(false, sync.hasPending())
        assertRequested(1)
        assertEquals(listOf("nueva"), opened)
        assertEquals(emptyList<String>(), messages)
    }

    private fun stockDto() = StockItemDto("s-1", FAMILY_ID, "Leche", 6.0, null, null, null, null, T0, T1, 4L, false)

    private fun ingredientDto() = RecipeIngredientDto("g-1", "r-1", 1, "Harina", 500.0, "g", null, T0, T1, 2L, false)

    private fun listDto() = ShoppingListDto(
        "l-1", FAMILY_ID, "Menú", monday.toString(), monday.plusDays(6).toString(), null, false, T0, T1, 2L, true
    )

    private fun page(
        ingredients: List<RecipeIngredientDto> = emptyList(),
        stockItems: List<StockItemDto> = emptyList(),
        shoppingLists: List<ShoppingListDto> = emptyList()
    ) = SyncPullDto(
        serverTime = T1, recipes = emptyList(), ingredients = ingredients, steps = emptyList(), stockItems = stockItems,
        menuItems = null, shoppingLists = shoppingLists, shoppingListItems = null, favoriteRecipes = null,
        familyNotes = null, recipePhotos = null, hasMore = false, nextSince = null
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val T0 = "2026-12-20T10:00:00Z"
        const val T1 = "2026-12-21T10:00:00Z"
    }
}
