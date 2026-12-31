package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteDao
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeDao
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.MenuItemDao
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientDao
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto
import org.gipsybuho.recetasfamiliares.data.local.StockDao
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FavoriteRecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncRepositoryTest {

    private val api = mockk<RecetasApi>()
    private val database = mockk<RecetasDatabase>()
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }

    private val recipeDao = mockk<RecipeDao>()
    private val ingredientDao = mockk<RecipeIngredientDao>()
    private val stepDao = mockk<RecipeStepDao>()
    private val stockDao = mockk<StockDao>()
    private val menuItemDao = mockk<MenuItemDao>()
    private val shoppingListDao = mockk<ShoppingListDao>()
    private val shoppingListItemDao = mockk<ShoppingListItemDao>()
    private val favoriteDao = mockk<FavoriteRecipeDao>()
    private val noteDao = mockk<FamilyNoteDao>()
    private val photoDao = mockk<RecipePhotoDao>()

    private lateinit var repository: SyncRepository
    private var savedLastSyncTime: String? = null
    private val transactor = RecordingTransactor()

    @Before
    fun setUp() {
        every { database.recipeDao() } returns recipeDao
        every { database.recipeIngredientDao() } returns ingredientDao
        every { database.recipeStepDao() } returns stepDao
        every { database.stockDao() } returns stockDao
        every { database.menuItemDao() } returns menuItemDao
        every { database.shoppingListDao() } returns shoppingListDao
        every { database.shoppingListItemDao() } returns shoppingListItemDao
        every { database.favoriteRecipeDao() } returns favoriteDao
        every { database.familyNoteDao() } returns noteDao
        every { database.recipePhotoDao() } returns photoDao
        every { database.legacyCopyDao() } returns mockk { coEvery { exist(any(), any()) } returns false }

        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        every { database.discardedChangeDao() } returns mockk(relaxUnitFun = true) {
            coEvery { findById(any()) } returns null
            coEvery { findByItemsOf(any()) } returns emptyList()
        }
        coEvery { ingredientDao.findPending(FAMILY_ID) } returns emptyList()
        coEvery { ingredientDao.findUnconfirmed(FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { stockDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { favoriteDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { noteDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { noteDao.detachFromDeletedRecipes(any()) } just Runs
        coEvery { ingredientDao.forgetUnsentOfRecipe(any()) } just Runs
        coEvery { ingredientDao.markDeletedWithRecipe(any()) } just Runs
        coEvery { stepDao.forgetUnsentOfRecipe(any()) } just Runs
        coEvery { stepDao.markDeletedWithRecipe(any()) } just Runs
        every { database.sentChangeDao() } returns mockk(relaxUnitFun = true) {
            coEvery { findAll(any()) } returns emptyList()
            coEvery { insertAll(any()) } returns emptyList()
        }
        coEvery { ingredientDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { stepDao.forgetUnsentDeletes(any()) } just Runs
        coEvery { stepDao.findPending(FAMILY_ID) } returns emptyList()
        coEvery { stepDao.findUnconfirmed(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListItemDao.findPendingIds(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListDao.findPendingIds(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListItemDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingDelete(FAMILY_ID) } returns emptyList()

        coEvery { recipeDao.findByIds(any()) } returns emptyList()
        coEvery { ingredientDao.findByIds(any()) } returns emptyList()
        coEvery { stepDao.findByIds(any()) } returns emptyList()
        coEvery { stockDao.findByIds(any()) } returns emptyList()
        coEvery { shoppingListDao.findByIds(any()) } returns emptyList()
        coEvery { shoppingListItemDao.findByIds(any()) } returns emptyList()
        coEvery { favoriteDao.findByIds(any()) } returns emptyList()
        coEvery { favoriteDao.findAllByRecipeId(any(), any()) } returns emptyList()
        coEvery { favoriteDao.findRemoved(any(), any()) } returns emptyList()
        coEvery { noteDao.findByIds(any()) } returns emptyList()
        coEvery { recipeDao.upsertAll(any()) } just Runs
        coEvery { ingredientDao.upsertAll(any()) } just Runs
        coEvery { stepDao.upsertAll(any()) } just Runs
        coEvery { stockDao.upsertAll(any()) } just Runs
        coEvery { menuItemDao.upsertAll(any()) } just Runs
        coEvery { shoppingListDao.upsertAll(any()) } just Runs
        coEvery { shoppingListItemDao.upsertAll(any()) } just Runs
        coEvery { favoriteDao.upsertAll(any()) } just Runs
        coEvery { noteDao.upsertAll(any()) } just Runs
        coEvery { photoDao.upsertAll(any()) } just Runs

        savedLastSyncTime = null
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.userId } returns USER_ID
        every { sessionStore.cacheGeneration } returns 0
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } returns null
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { savedLastSyncTime = secondArg() }

        repository = SyncRepository(api, database, sessionStore, transactor)
    }

    @Test
    fun `pullOnce con una sola pagina avanza lastSyncTime al serverTime`() = runTest {
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "2026-07-05T10:00:00Z")

        repository.pullOnce()

        assertEquals("2026-07-05T10:00:00Z", savedLastSyncTime)
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
    }

    /**
     * El cursor es la hora de la primera página: la descarga puede durar más que el margen del
     * servidor, y la hora de la última dejaría atrás lo que se confirmó mientras tanto.
     */
    @Test
    fun `pullOnce multipagina encadena nextSince y guarda la hora de la primera pagina`() = runTest {
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "S1")
        coEvery { api.pullSync(FAMILY_ID, "S1", any()) } returns
            emptyPull(serverTime = "2026-07-05T10:05:00Z", hasMore = false)

        repository.pullOnce()

        assertEquals("2026-07-05T10:00:00Z", savedLastSyncTime)
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, "S1", any()) }
    }

    @Test
    fun `pullOnce cortado en el tope de paginas guarda el avance y avisa`() = runTest {
        // Servidor patologico: siempre hasMore=true con nextSince nuevo
        var call = 9
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            call++
            emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "2026-07-04T10:00:$call.5Z")
        }

        val error = runCatching { repository.pullOnce() }.exceptionOrNull()

        assertTrue("el worker debe reintentar y seguir desde el avance", error is IncompletePullException)
        assertEquals("2026-07-04T10:00:59.5Z", savedLastSyncTime)
        coVerify(exactly = 50) { api.pullSync(FAMILY_ID, any(), any()) }
    }

    /** El avance tampoco puede pasar de la hora de la primera página, por la misma razón. */
    @Test
    fun `pullOnce cortado en el tope no guarda un avance posterior a la primera pagina`() = runTest {
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "2026-07-05T10:00:00.5Z")

        val error = runCatching { repository.pullOnce() }.exceptionOrNull()

        assertTrue(error is IncompletePullException)
        assertEquals("2026-07-05T10:00:00Z", savedLastSyncTime)
    }

    @Test
    fun `pullOnce cortado con pendientes en conflicto no guarda el avance`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-1")) } returns listOf(shoppingListEntity("l-1", -1L))
        var call = 0
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            call++
            emptyPull(serverTime = "T$call", hasMore = true, nextSince = "S$call",
                shoppingLists = listOf(shoppingListDto("l-1").copy(syncVersion = 2L)))
        }

        val error = runCatching { repository.pullOnce() }.exceptionOrNull()

        assertTrue(error is IncompletePullException)
        assertNull(savedLastSyncTime)
    }

    @Test
    fun `pull en vuelo no aplica datos si la sesion del usuario murio`() = runTest {
        // Primera lectura de userId captura el dueño del sync; la segunda
        // (guard post-respuesta) simula un logout en vuelo devolviendo null.
        var reads = 0
        every { sessionStore.userId } answers { if (reads++ == 0) USER_ID else null }
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(
            serverTime = "T1",
            recipes = listOf(recipeDto("r-1"))
        )

        repository.pullOnce()

        coVerify(exactly = 0) { recipeDao.upsertAll(any()) }
        assertNull("el cursor no debe avanzar tras un logout en vuelo", savedLastSyncTime)
    }

    @Test
    fun `pullOnce no pisa filas locales pendientes de sincronizar`() = runTest {
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns listOf(recipeEntity("r-dirty", -1L))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(
            serverTime = "T1",
            recipes = listOf(recipeDto("r-dirty"), recipeDto("r-clean"))
        )
        val upserted = slot<List<RecipeEntity>>()
        coEvery { recipeDao.upsertAll(capture(upserted)) } just Runs

        repository.pullOnce()

        assertEquals(listOf("r-clean"), upserted.captured.map { it.id })
    }

    @Test
    fun `pushThenPull envia baseSyncVersion segun la convencion de syncVersion`() = runTest {
        // syncVersion=0 creado offline; syncVersion=-3 editado offline (base 3);
        // syncVersion=-2 + deleted borrado offline (base 2)
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns listOf(
            recipeEntity("r-new", syncVersion = 0L),
            recipeEntity("r-edited", syncVersion = -3L)
        )
        coEvery { recipeDao.findPendingDelete(FAMILY_ID) } returns listOf(
            recipeEntity("r-deleted", syncVersion = -2L, deleted = true)
        )
        coEvery { ingredientDao.findPending(any()) } returns emptyList()
        coEvery { ingredientDao.findUnconfirmed(any()) } returns emptyList()
        coEvery { stepDao.findPending(any()) } returns emptyList()
        coEvery { stepDao.findUnconfirmed(any()) } returns emptyList()
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } returns emptyList()

        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns
            emptyPull(serverTime = "T-PUSH")
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "T-PULL")

        repository.pushThenPull()

        val byId = pushed.captured.recipes.associateBy { it.id }
        assertEquals("lo creado aqui choca si el servidor ya lo tiene", 0L, byId.getValue("r-new").baseSyncVersion)
        assertEquals(3L, byId.getValue("r-edited").baseSyncVersion)
        assertEquals(false, byId.getValue("r-edited").deleted)
        assertEquals(2L, byId.getValue("r-deleted").baseSyncVersion)
        assertEquals(true, byId.getValue("r-deleted").deleted)
        assertTrue(pushed.captured.ingredients.isEmpty())
        // El cursor NO debe avanzar con el serverTime del push (solo trae ACKs de lo
        // empujado); avanza con el pull posterior, que si trae cambios de otros miembros.
        assertEquals("T-PULL", savedLastSyncTime)
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
    }

    @Test
    fun `pushThenPull envia colas offline de stock notas favoritos y compra`() = runTest {
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } returns listOf(stockEntity("s-new", syncVersion = 0L))
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } returns listOf(stockEntity("s-deleted", syncVersion = -8L, deleted = true))
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } returns listOf(noteEntity("n-edited", syncVersion = -3L))
        coEvery { noteDao.findPendingDelete(FAMILY_ID) } returns listOf(noteEntity("n-deleted", syncVersion = -4L, deleted = true))
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns listOf(shoppingItemEntity("li-checked", syncVersion = -5L))
        coEvery { favoriteDao.findPendingCreate(FAMILY_ID) } returns listOf(favoriteEntity("f-new", syncVersion = 0L))
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } returns listOf(favoriteEntity("f-deleted", syncVersion = -6L, deleted = true))

        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL")

        repository.pushThenPull()

        val stockById = pushed.captured.stockItems!!.associateBy { it.id }
        assertEquals(0L, stockById.getValue("s-new").baseSyncVersion)
        assertEquals(false, stockById.getValue("s-new").deleted)
        assertEquals(8L, stockById.getValue("s-deleted").baseSyncVersion)
        assertEquals(true, stockById.getValue("s-deleted").deleted)

        val notesById = pushed.captured.familyNotes!!.associateBy { it.id }
        assertEquals(3L, notesById.getValue("n-edited").baseSyncVersion)
        assertEquals("Nota", notesById.getValue("n-edited").title)
        assertEquals(false, notesById.getValue("n-edited").deleted)
        assertEquals(4L, notesById.getValue("n-deleted").baseSyncVersion)
        assertEquals(true, notesById.getValue("n-deleted").deleted)

        val shoppingItem = pushed.captured.shoppingListItems!!.single()
        assertEquals("li-checked", shoppingItem.id)
        assertEquals(5L, shoppingItem.baseSyncVersion)
        assertEquals(true, shoppingItem.checked)

        val favoritesById = pushed.captured.favoriteRecipes!!.associateBy { it.id }
        assertEquals(0L, favoritesById.getValue("f-new").baseSyncVersion)
        assertEquals("r-fav", favoritesById.getValue("f-new").recipeId)
        assertEquals(false, favoritesById.getValue("f-new").deleted)
        assertEquals(6L, favoritesById.getValue("f-deleted").baseSyncVersion)
        assertEquals(true, favoritesById.getValue("f-deleted").deleted)
        assertEquals("T-PULL", savedLastSyncTime)
    }

    private fun stubNoOtherPending() {
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { noteDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingCreate(FAMILY_ID) } returns emptyList()
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } returns emptyList()
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL")
    }

    /**
     * Renombrar lleva su versión base: sin ella el servidor resucitaría una lista que otro miembro
     * borró. Si la versión quedó vieja, el 409 trae el estado del servidor y se pierde el cambio de nombre.
     */
    @Test
    fun `push incluye listas pendientes nuevas y borradas`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(
            shoppingListEntity("l-new", 0L), shoppingListEntity("l-renamed", -5L).copy(name = "Fiesta")
        )
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } returns
            listOf(shoppingListEntity("l-deleted", -3L, deleted = true))
        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")

        repository.pushThenPull()

        val byId = pushed.captured.shoppingLists!!.associateBy { it.id }
        assertEquals(0L, byId.getValue("l-new").baseSyncVersion)
        assertEquals(5L, byId.getValue("l-renamed").baseSyncVersion)
        assertEquals("Fiesta", byId.getValue("l-renamed").name)
        assertEquals("Semana", byId.getValue("l-new").name)
        assertEquals(false, byId.getValue("l-new").deleted)
        assertEquals(3L, byId.getValue("l-deleted").baseSyncVersion)
        assertEquals(true, byId.getValue("l-deleted").deleted)
    }

    @Test
    fun `push incluye productos pendientes nuevos editados y borrados`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns
            listOf(shoppingItemEntity("i-new", 0L), shoppingItemEntity("i-edited", -2L))
        coEvery { shoppingListItemDao.findPendingDelete(FAMILY_ID) } returns
            listOf(shoppingItemEntity("i-deleted", -4L).copy(deleted = true, position = 7))
        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")

        repository.pushThenPull()

        val byId = pushed.captured.shoppingListItems!!.associateBy { it.id }
        assertEquals(0L, byId.getValue("i-new").baseSyncVersion)
        assertEquals(2L, byId.getValue("i-edited").baseSyncVersion)
        val deleted = byId.getValue("i-deleted")
        assertEquals(true, deleted.deleted)
        assertEquals(4L, deleted.baseSyncVersion)
        assertEquals("list-1", deleted.shoppingListId)
        assertEquals(7, deleted.position)
    }

    @Test
    fun `push sin pendientes de compra manda shoppingLists y shoppingListItems null`() = runTest {
        stubNoOtherPending()
        // Algo pendiente fuera de la compra: sin nada pendiente ya no hay push
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } returns listOf(stockEntity("s-new", syncVersion = 0L))
        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")

        repository.pushThenPull()

        assertNull(pushed.captured.shoppingLists)
        assertNull(pushed.captured.shoppingListItems)
    }

    @Test
    fun `push rechazado con 400 trae el estado del servidor sin descartar pendientes y relanza`() = runTest {
        stubNoOtherPending()
        val edited = shoppingItemEntity("i-edit", -2L)
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns listOf(edited)
        val body = """{"message":"bad"}""".toResponseBody("application/json".toMediaType())
        coEvery { api.pushSync(FAMILY_ID, any()) } throws HttpException(Response.error<Any>(400, body))
        coEvery { shoppingListItemDao.findByIds(listOf("i-edit")) } returns listOf(edited)
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL")
            .copy(shoppingListItems = listOf(shoppingItemDto("i-edit").copy(syncVersion = 3L)))
        val upserts = mutableListOf<List<ShoppingListItemEntity>>()
        coEvery { shoppingListItemDao.upsertAll(capture(upserts)) } just Runs

        val thrown = runCatching { repository.pushThenPull() }.exceptionOrNull()

        assertTrue("el error se relanza para que el worker reintente", thrown is HttpException)
        coVerify(exactly = 1) { api.pushSync(any(), any()) } // el mismo lote volvería a rechazarse
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
        assertTrue("el pull protegido no pisa lo pendiente", upserts.flatten().none { it.id == "i-edit" })
    }

    @Test
    fun `pull protegido no pisa una lista pendiente`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-pending", "l-clean")) } returns listOf(shoppingListEntity("l-pending", -1L))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(
            serverTime = "T1",
            shoppingLists = listOf(shoppingListDto("l-pending"), shoppingListDto("l-clean"))
        )
        val upserted = slot<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserted)) } just Runs

        repository.pullOnce()

        assertEquals(listOf("l-clean"), upserted.captured.map { it.id })
    }

    /** Un MEMBER no puede escribir: sin pendientes no hay push que dé 403 y le impida traer cambios. */
    @Test
    fun `sin pendientes no hace push y trae cambios`() = runTest {
        stubNoOtherPending()

        repository.pushThenPull()

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
        assertEquals("T-PULL", savedLastSyncTime)
    }

    @Test
    fun `push rechazado con 403 trae cambios y relanza`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(shoppingListEntity("l-new", 0L))
        coEvery { api.pushSync(FAMILY_ID, any()) } throws httpError(403)

        val error = runCatching { repository.pushThenPull() }.exceptionOrNull()

        assertTrue(error is retrofit2.HttpException)
        assertEquals("T-PULL", savedLastSyncTime)
    }

    /** Lo normal: la fila que chocó llega desde el cursor y no hace falta descargarlo todo otra vez. */
    @Test
    fun `un 409 trae los cambios desde el cursor sin ir al principio`() = runTest {
        stubNoOtherPending()
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } returns "T-OLD"
        val pending = shoppingListEntity("l-del", -3L, deleted = true)
        coEvery { api.pullSync(FAMILY_ID, "T-OLD", any()) } returns emptyPull(
            serverTime = "T-PULL", shoppingLists = listOf(shoppingListDto("l-del").copy(syncVersion = 4L))
        )
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } returns listOf(pending)
        coEvery { shoppingListDao.findByIds(listOf("l-del")) } returns listOf(pending)
        coEvery { shoppingListItemDao.findByList("l-del") } returns emptyList()
        coEvery { api.pushSync(FAMILY_ID, any()) } throws httpError(409)

        repository.pushThenPull()

        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, "T-OLD", any()) }
        coVerify(exactly = 0) { api.pullSync(FAMILY_ID, null, any()) }
    }

    /**
     * Si la fila que chocó quedó detrás del cursor, la descarga desde él no la trae y cada push
     * volvería a dar 409 para siempre: hay que buscarla desde el principio.
     */
    @Test
    fun `un 409 cuya fila quedo detras del cursor la busca desde el principio`() = runTest {
        stubNoOtherPending()
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } returns "T-OLD"
        val pending = shoppingItemEntity("i-1", -3L)
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns listOf(pending)
        coEvery { shoppingListItemDao.findByIds(listOf("i-1")) } returns listOf(pending)
        coEvery { api.pushSync(FAMILY_ID, any()) } throws httpError(409)
        coEvery { api.pullSync(FAMILY_ID, "T-OLD", any()) } returns emptyPull(serverTime = "T-CURSOR")
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-FULL")
            .copy(shoppingListItems = listOf(shoppingItemDto("i-1").copy(name = "Pan integral", syncVersion = 4L)))
        val upserts = mutableListOf<List<ShoppingListItemEntity>>()
        coEvery { shoppingListItemDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        val written = upserts.flatten().single()
        assertEquals("Pan integral", written.name)
        assertEquals(4L, written.syncVersion)
        assertEquals("T-FULL", savedLastSyncTime)
    }

    /** Volver a recibir filas ya vistas no puede costar cambios sin subir que nadie más tocó. */
    @Test
    fun `un 409 conserva recetas despensa favoritos y notas pendientes que el servidor no cambio`() = runTest {
        stubNoOtherPending()
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } returns listOf(recipeEntity("r-mine", -2L), recipeEntity("r-clash", -2L))
        coEvery { ingredientDao.findPending(any()) } returns emptyList()
        coEvery { ingredientDao.findUnconfirmed(any()) } returns emptyList()
        coEvery { stepDao.findPending(any()) } returns emptyList()
        coEvery { stepDao.findUnconfirmed(any()) } returns emptyList()
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } returns listOf(stockEntity("s-mine", -2L, deleted = true))
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } returns listOf(favoriteEntity("f-mine", -2L, deleted = true))
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } returns listOf(noteEntity("n-mine", -2L))
        coEvery { api.pushSync(FAMILY_ID, any()) } throws httpError(409)
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(
            serverTime = "T-PULL",
            recipes = listOf(recipeDto("r-mine").copy(syncVersion = 2L), recipeDto("r-clash").copy(syncVersion = 3L))
        ).copy(
            stockItems = listOf(StockItemDto("s-mine", FAMILY_ID, "Harina", 1.0, "kg", null, null, null, "t", "t", 2L, false)),
            favoriteRecipes = listOf(FavoriteRecipeDto("f-mine", FAMILY_ID, "r-fav", "Tarta", "t", "t", 2L, false)),
            familyNotes = listOf(FamilyNoteDto("n-mine", FAMILY_ID, null, null, "Nota", "Vieja", true, "t", "t", 2L, false))
        )
        val recipes = mutableListOf<List<RecipeEntity>>()
        val stock = mutableListOf<List<StockItemEntity>>()
        val favorites = mutableListOf<List<FavoriteRecipeEntity>>()
        val notes = mutableListOf<List<FamilyNoteEntity>>()
        coEvery { recipeDao.upsertAll(capture(recipes)) } just Runs
        coEvery { stockDao.upsertAll(capture(stock)) } just Runs
        coEvery { favoriteDao.upsertAll(capture(favorites)) } just Runs
        coEvery { noteDao.upsertAll(capture(notes)) } just Runs

        repository.pushThenPull()

        assertEquals(listOf("r-clash"), recipes.flatten().map { it.id })
        assertTrue(stock.flatten().isEmpty())
        assertTrue(favorites.flatten().isEmpty())
        assertTrue(notes.flatten().isEmpty())
    }

    /** Una lista pendiente que el servidor también cambió es un conflicto: el cursor espera al 409. */
    @Test
    fun `un pull protegido que omite un pendiente en conflicto no adelanta el cursor`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-1")) } returns listOf(shoppingListEntity("l-1", -1L))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(
            serverTime = "T-PULL", shoppingLists = listOf(shoppingListDto("l-1").copy(syncVersion = 2L))
        )

        repository.pullOnce()

        assertNull(savedLastSyncTime)
    }

    /** El servidor sigue en la versión base de lo pendiente: no hay conflicto que esperar. */
    @Test
    fun `un pull protegido no retiene el cursor por un pendiente que el servidor no cambio`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-1")) } returns listOf(shoppingListEntity("l-1", -1L))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "T-PULL", shoppingLists = listOf(shoppingListDto("l-1")))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pullOnce()

        assertEquals("T-PULL", savedLastSyncTime)
        assertTrue(upserts.flatten().none { it.id == "l-1" })
    }

    /**
     * Tras un 409 solo gana el servidor donde hubo conflicto: B (pendiente sobre la versión que el
     * servidor aún tiene) se conserva aunque el cursor retenido vuelva a traerla.
     */
    @Test
    fun `un 409 conserva lo pendiente que el servidor no cambio y aplica solo lo que choca`() = runTest {
        stubNoOtherPending()
        val a = shoppingListEntity("l-a", -3L).copy(name = "Mía A")
        val b = shoppingListEntity("l-b", -5L).copy(name = "Mía B")
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(a, b)
        coEvery { api.pushSync(FAMILY_ID, any()) } throws httpError(409)
        coEvery { shoppingListDao.findByIds(listOf("l-a", "l-b")) } returns listOf(a, b)
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL", shoppingLists = listOf(
            shoppingListDto("l-a").copy(name = "Servidor A", syncVersion = 7L),
            shoppingListDto("l-b").copy(name = "Servidor B", syncVersion = 5L)
        ))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        val written = upserts.flatten().associateBy { it.id }
        assertEquals("Servidor A", written.getValue("l-a").name)
        assertEquals(7L, written.getValue("l-a").syncVersion)
        assertTrue("B no estaba en conflicto y sigue pendiente", "l-b" !in written)
    }

    /** El push llegó al servidor pero se perdió su respuesta: lo escrito aquí sigue pendiente sobre esa versión. */
    @Test
    fun `una lista nueva cuyo ACK se perdio se reasienta sobre la version del servidor`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } returns
            listOf(shoppingListEntity("l-new", 0L).copy(name = "Fiesta"))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "T-PULL", shoppingLists = listOf(shoppingListDto("l-new")))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pullOnce()

        val rebased = upserts.flatten().single { it.id == "l-new" }
        assertEquals("Fiesta", rebased.name)
        assertEquals(-1L, rebased.syncVersion)
        assertEquals("T-PULL", savedLastSyncTime)
    }

    /** Otro dispositivo borró la lista: sus productos pendientes de aquí dejan de estarlo y el cursor avanza. */
    @Test
    fun `el borrado remoto de una lista liquida sus productos pendientes`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("list-1")) } returns listOf(shoppingListEntity("list-1", 2L))
        coEvery { shoppingListItemDao.findByList("list-1") } returns listOf(
            shoppingItemEntity("i-new", 0L), shoppingItemEntity("i-edit", -4L)
        )
        coEvery { shoppingListItemDao.deleteById(any()) } just Runs
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL",
            shoppingLists = listOf(shoppingListDto("list-1").copy(deleted = true, syncVersion = 3L)))
        val upserts = mutableListOf<List<ShoppingListItemEntity>>()
        coEvery { shoppingListItemDao.upsertAll(capture(upserts)) } just Runs

        repository.pullOnce()

        coVerify { shoppingListItemDao.deleteById("i-new") }
        val settled = upserts.flatten().single { it.id == "i-edit" }
        assertTrue(settled.deleted)
        assertEquals(4L, settled.syncVersion)
        assertEquals("T-PULL", savedLastSyncTime)
    }

    @Test
    fun `el pull protegido lee pendientes y aplica en la misma transaccion`() = runTest {
        val seen = mutableListOf<Boolean>()
        coEvery { shoppingListDao.findByIds(listOf("l-1")) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { shoppingListDao.upsertAll(any()) } answers { seen += transactor.inTransaction }
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns
            emptyPull(serverTime = "T-PULL", shoppingLists = listOf(shoppingListDto("l-1")))

        repository.pullOnce()

        assertEquals(listOf(true, true), seen)
    }

    /** Todas las colas salen de una misma foto de Room: un cambio entre ellas no mezcla estados. */
    @Test
    fun `el lote que se sube se lee en una sola transaccion`() = runTest {
        stubNoOtherPending()
        val seen = mutableListOf<Boolean>()
        coEvery { recipeDao.findPendingCreate(FAMILY_ID) } answers { seen += transactor.inTransaction; listOf(recipeEntity("r-1", 0L)) }
        coEvery { recipeDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { ingredientDao.findPending(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { ingredientDao.findUnconfirmed(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { stepDao.findPending(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { stepDao.findUnconfirmed(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { stockDao.findPendingCreate(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { stockDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { noteDao.findPendingCreate(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { noteDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { favoriteDao.findPendingCreate(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { favoriteDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { shoppingListItemDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } answers { seen += transactor.inTransaction; emptyList() }
        // Solo interesa la lectura del lote: el rechazo evita los ACK y sus propias transacciones
        coEvery { api.pushSync(FAMILY_ID, any()) } answers { throw IllegalStateException("fin") }

        runCatching { repository.pushThenPull() }

        assertEquals(List(14) { true }, seen)
    }

    /** El servidor borra en cascada: confirmado el borrado de la lista, sus productos dejan de estar pendientes. */
    @Test
    fun `el ACK del borrado de una lista liquida sus productos`() = runTest {
        stubNoOtherPending()
        val sent = shoppingListEntity("l-del", -3L, deleted = true)
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } returns listOf(sent)
        coEvery { shoppingListDao.findByIds(listOf("l-del")) } returns listOf(sent)
        coEvery { shoppingListItemDao.findByList("l-del") } returns listOf(
            shoppingItemEntity("i-new", 0L), shoppingItemEntity("i-edit", -4L)
        )
        coEvery { shoppingListItemDao.deleteById(any()) } just Runs
        coEvery { api.pushSync(FAMILY_ID, any()) } returns emptyPull(serverTime = "T-PUSH",
            shoppingLists = listOf(shoppingListDto("l-del").copy(deleted = true, syncVersion = 4L)))
        val upserts = mutableListOf<List<ShoppingListItemEntity>>()
        coEvery { shoppingListItemDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        coVerify { shoppingListItemDao.deleteById("i-new") }
        val settled = upserts.flatten().single { it.id == "i-edit" }
        assertTrue(settled.deleted)
        assertEquals(4L, settled.syncVersion)
    }

    @Test
    fun `los ACK se leen y se aplican en la misma transaccion`() = runTest {
        stubNoOtherPending()
        val sent = shoppingListEntity("l-new", 0L)
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(sent)
        val seen = mutableListOf<Boolean>()
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } answers { seen += transactor.inTransaction; listOf(sent) }
        coEvery { api.pushSync(FAMILY_ID, any()) } returns
            emptyPull(serverTime = "T-PUSH", shoppingLists = listOf(shoppingListDto("l-new")))
        coEvery { shoppingListDao.upsertAll(match { l -> l.any { it.id == "l-new" } }) } answers { seen += transactor.inTransaction }

        repository.pushThenPull()

        assertEquals(listOf(true, true), seen)
    }

    @Test
    fun `el ACK no pisa una lista renombrada mientras subia`() = runTest {
        stubNoOtherPending()
        val sent = shoppingListEntity("l-new", 0L)
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(sent)
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } returns
            listOf(sent.copy(name = "Fiesta", updatedAt = "2026-01-02T00:00:00Z"))
        coEvery { api.pushSync(FAMILY_ID, any()) } returns
            emptyPull(serverTime = "T-PUSH", shoppingLists = listOf(shoppingListDto("l-new")))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        val acked = upserts.flatten().single { it.id == "l-new" }
        assertEquals("Fiesta", acked.name)
        assertEquals(-1L, acked.syncVersion)
    }

    @Test
    fun `el ACK de una lista borrada mientras subia queda como borrado pendiente`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(shoppingListEntity("l-new", 0L))
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } returns
            listOf(shoppingListEntity("l-new", 0L).copy(deleted = true, updatedAt = "2026-01-02T00:00:00Z"))
        coEvery { api.pushSync(FAMILY_ID, any()) } returns
            emptyPull(serverTime = "T-PUSH", shoppingLists = listOf(shoppingListDto("l-new")))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        val acked = upserts.flatten().single { it.id == "l-new" }
        assertTrue(acked.deleted)
        assertEquals(-1L, acked.syncVersion)
    }

    @Test
    fun `el ACK sin cambios locales se aplica tal cual`() = runTest {
        stubNoOtherPending()
        val sent = shoppingListEntity("l-new", 0L)
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(sent)
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } returns listOf(sent)
        coEvery { api.pushSync(FAMILY_ID, any()) } returns
            emptyPull(serverTime = "T-PUSH", shoppingLists = listOf(shoppingListDto("l-new")))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        assertEquals(1L, upserts.flatten().single { it.id == "l-new" }.syncVersion)
    }

    @Test
    fun `el ACK no pisa un producto marcado mientras subia`() = runTest {
        stubNoOtherPending()
        val sent = shoppingItemEntity("li-1", 0L).copy(checked = false)
        coEvery { shoppingListItemDao.findPendingUpsert(FAMILY_ID) } returns listOf(sent)
        coEvery { shoppingListItemDao.findByIds(listOf("li-1")) } returns listOf(sent.copy(checked = true))
        coEvery { api.pushSync(FAMILY_ID, any()) } returns emptyPull(serverTime = "T-PUSH").copy(
            shoppingListItems = listOf(shoppingItemDto("li-1"))
        )
        val upserts = mutableListOf<List<ShoppingListItemEntity>>()
        coEvery { shoppingListItemDao.upsertAll(capture(upserts)) } just Runs

        repository.pushThenPull()

        val acked = upserts.flatten().single { it.id == "li-1" }
        assertTrue(acked.checked)
        assertEquals(-1L, acked.syncVersion)
    }

    /** Un alta llegó al servidor, se perdió su respuesta y otro dispositivo la borró: el reenvío no la resucita. */
    @Test
    fun `el reenvio de un alta con el ACK perdido aplica el borrado remoto aunque cambiara mientras subia`() = runTest {
        stubNoOtherPending()
        val sent = shoppingListEntity("l-new", 0L)
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(sent)
        coEvery { shoppingListDao.findByIds(listOf("l-new")) } returns listOf(sent.copy(name = "Fiesta"))
        coEvery { shoppingListItemDao.findByList("l-new") } returns emptyList()
        var pushes = 0
        coEvery { api.pushSync(FAMILY_ID, any()) } answers {
            if (++pushes == 1) throw java.io.IOException("corte tras guardar")
            emptyPull(serverTime = "T-PUSH",
                shoppingLists = listOf(shoppingListDto("l-new").copy(deleted = true, syncVersion = 2L)))
        }
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        runCatching { repository.pushThenPull() }
        repository.pushThenPull()

        val acked = upserts.flatten().single { it.id == "l-new" }
        assertTrue(acked.deleted)
        assertEquals(2L, acked.syncVersion)
    }

    @Test
    fun `una copia antigua sin version fiable sube sin version base`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns
            listOf(shoppingListEntity("l-old", -LEGACY_SYNC_VERSION))
        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")

        repository.pushThenPull()

        assertNull(pushed.captured.shoppingLists!!.single().baseSyncVersion)
    }

    @Test
    fun `una copia antigua editada se reasienta sobre la version del servidor`() = runTest {
        coEvery { shoppingListDao.findByIds(listOf("l-old")) } returns
            listOf(shoppingListEntity("l-old", -LEGACY_SYNC_VERSION).copy(name = "Fiesta"))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns emptyPull(serverTime = "T-PULL",
            shoppingLists = listOf(shoppingListDto("l-old").copy(syncVersion = 7L)))
        val upserts = mutableListOf<List<ShoppingListEntity>>()
        coEvery { shoppingListDao.upsertAll(capture(upserts)) } just Runs

        repository.pullOnce()

        val rebased = upserts.flatten().single { it.id == "l-old" }
        assertEquals("Fiesta", rebased.name)
        assertEquals(-7L, rebased.syncVersion)
        assertEquals("T-PULL", savedLastSyncTime)
    }

    /** Quizá llegó al servidor con el ACK perdido: se manda el borrado y, si el servidor no lo tenía, se borra del todo. */
    @Test
    fun `un borrado de algo que el servidor no tenia se borra del todo`() = runTest {
        stubNoOtherPending()
        val sentList = shoppingListEntity("l-gone", 0L, deleted = true)
        val sentItem = shoppingItemEntity("i-gone", 0L).copy(deleted = true)
        coEvery { shoppingListDao.findPendingDelete(FAMILY_ID) } returns listOf(sentList)
        coEvery { shoppingListItemDao.findPendingDelete(FAMILY_ID) } returns listOf(sentItem)
        coEvery { shoppingListDao.findByIds(listOf("l-gone")) } returns listOf(sentList)
        coEvery { shoppingListItemDao.findByIds(listOf("i-gone")) } returns listOf(sentItem)
        coEvery { shoppingListDao.deleteById(any()) } just Runs
        coEvery { shoppingListItemDao.deleteById(any()) } just Runs
        coEvery { shoppingListItemDao.deleteByListId(any()) } just Runs
        val pushed = slot<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns emptyPull(serverTime = "T-PUSH")

        repository.pushThenPull()

        assertEquals(0L, pushed.captured.shoppingLists!!.single().baseSyncVersion)
        assertEquals(true, pushed.captured.shoppingLists!!.single().deleted)
        coVerify { shoppingListDao.deleteById("l-gone") }
        coVerify { shoppingListItemDao.deleteByListId("l-gone") }
        coVerify { shoppingListItemDao.deleteById("i-gone") }
    }

    @Test
    fun `sincronizar hasta completar sigue desde el avance tras un corte`() = runTest {
        stubNoOtherPending()
        var call = 0
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            call++
            if (call <= 50) emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "2026-07-04T10:00:00Z")
            else emptyPull(serverTime = "T-FIN")
        }

        assertTrue(repository.syncUntilComplete())
        assertEquals("T-FIN", savedLastSyncTime)
    }

    @Test
    fun `sincronizar hasta completar avisa si tras varios cortes aun falta`() = runTest {
        stubNoOtherPending()
        var call = 0
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            call++
            emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "2026-07-04T10:00:00Z")
        }

        assertFalse(repository.syncUntilComplete())
        coVerify(exactly = 150) { api.pullSync(FAMILY_ID, any(), any()) }
    }

    /** R401: quien decide algo con lo descargado necesita que sea de su familia, aunque se cambie al esperar turno o entre rondas. */
    @Test
    fun `sincronizar hasta completar una familia no se va a la que se ponga entretanto`() = runTest {
        stubNoOtherPending()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val asked = mutableListOf<String>()
        every { sessionStore.lastSyncTimeFor("fam-2") } returns null
        every { sessionStore.setLastSyncTime("fam-2", any(), any()) } returns Unit
        coEvery { api.pullSync(any(), any(), any()) } coAnswers {
            if (asked.isEmpty()) gate.await()
            asked += firstArg<String>()
            if (asked.size == 1) emptyPull(serverTime = "T-OTRA") // la que estaba en marcha
            else if (asked.size <= 51) emptyPull(serverTime = "2026-07-05T10:00:00Z", hasMore = true, nextSince = "2026-07-04T10:00:00Z")
            else emptyPull(serverTime = "T-FIN")
        }

        val running = launch { repository.pushThenPull() }
        testScheduler.advanceUntilIdle()
        val whole = async { repository.syncUntilComplete(FAMILY_ID) }
        testScheduler.advanceUntilIdle()
        every { sessionStore.familyId } returns "fam-2"
        gate.complete(Unit)

        assertTrue(whole.await())
        running.join()
        assertEquals("tras esperar turno y entre rondas", setOf(FAMILY_ID), asked.toSet())
        assertEquals("con las dos rondas", 52, asked.size)
        assertEquals("T-FIN", savedLastSyncTime)
    }

    /** El worker y «Actualizar» pueden coincidir: dos push con la misma cola duplicarían o pisarían ACKs. */
    @Test
    fun `dos sincronizaciones a la vez no se solapan`() = runTest {
        stubNoOtherPending()
        coEvery { shoppingListDao.findPendingUpsert(FAMILY_ID) } returns listOf(shoppingListEntity("l-new", 0L))
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        var inFlight = 0
        var maxInFlight = 0
        coEvery { api.pushSync(FAMILY_ID, any()) } coAnswers {
            inFlight++
            maxInFlight = maxOf(maxInFlight, inFlight)
            gate.await()
            inFlight--
            emptyPull(serverTime = "T-PUSH")
        }

        val first = launch { repository.pushThenPull() }
        val second = launch { repository.pushThenPull() }
        testScheduler.advanceUntilIdle()
        gate.complete(Unit)
        first.join()
        second.join()

        assertEquals(1, maxInFlight)
    }

    private fun httpError(code: Int) = retrofit2.HttpException(
        retrofit2.Response.error<Any>(code, okhttp3.ResponseBody.Companion.run { "{}".toResponseBody(null) })
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val USER_ID = "user-1"

        fun emptyPull(
            serverTime: String,
            hasMore: Boolean? = null,
            nextSince: String? = null,
            recipes: List<RecipeDto> = emptyList(),
            shoppingLists: List<ShoppingListDto>? = null
        ) = SyncPullDto(
            serverTime = serverTime, recipes = recipes, ingredients = null, steps = null,
            stockItems = null, menuItems = null, shoppingLists = shoppingLists, shoppingListItems = null,
            favoriteRecipes = null, familyNotes = null, recipePhotos = null,
            hasMore = hasMore, nextSince = nextSince
        )

        fun recipeDto(id: String) = RecipeDto(
            id = id, familyId = FAMILY_ID, title = "t", description = null, servings = null,
            prepMinutes = null, cookMinutes = null, difficulty = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = 1L, deleted = false
        )

        fun recipeEntity(id: String, syncVersion: Long, deleted: Boolean = false) = RecipeEntity(
            id = id, familyId = FAMILY_ID, title = "t", description = null, servings = null,
            prepMinutes = null, cookMinutes = null, difficulty = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = deleted
        )

        fun stockEntity(id: String, syncVersion: Long, deleted: Boolean = false) = StockItemEntity(
            id = id, familyId = FAMILY_ID, name = "Harina", quantity = 1.0, unit = "kg",
            lowStockThreshold = null, expiresAt = null, note = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = deleted
        )

        fun noteEntity(id: String, syncVersion: Long, deleted: Boolean = false) = FamilyNoteEntity(
            id = id, familyId = FAMILY_ID, recipeId = null, recipeTitle = null,
            title = "Nota", body = "Cuerpo", pinned = true,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = deleted
        )

        fun shoppingItemEntity(id: String, syncVersion: Long) = ShoppingListItemEntity(
            id = id, shoppingListId = "list-1", position = 1, name = "Pan",
            quantity = 1.0, unit = "ud", checked = true, note = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = false
        )

        fun shoppingListEntity(id: String, syncVersion: Long, deleted: Boolean = false) = ShoppingListEntity(
            id = id, familyId = FAMILY_ID, name = "Semana", plannedFrom = null, plannedTo = null,
            note = null, completed = false,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = deleted
        )

        fun shoppingListDto(id: String) = ShoppingListDto(
            id = id, familyId = FAMILY_ID, name = "Semana", plannedFrom = null, plannedTo = null,
            note = null, completed = false,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = 1L, deleted = false
        )

        fun shoppingItemDto(id: String) = org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListItemDto(
            id = id, shoppingListId = "list-1", position = 1, name = "Pan",
            quantity = 1.0, unit = "ud", checked = false, note = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = 1L, deleted = false
        )

        fun favoriteEntity(id: String, syncVersion: Long, deleted: Boolean = false) = FavoriteRecipeEntity(
            id = id, familyId = FAMILY_ID, recipeId = "r-fav", recipeTitle = "Tarta",
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = deleted
        )
    }
}
