package org.gipsybuho.recetasfamiliares.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Actualizar desde la 1.4.1 (base en versión 3). Allí la versión 0 podía ser una copia tal cual del
 * servidor, una edición sin subir sobre ella o un alta sin subir: ninguna copia debe acabar subiéndose
 * como si fuera un cambio propio, ni perderse lo que sí lo es.
 */
@RunWith(RobolectricTestRunner::class)
class UpgradeSyncTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }
    private var cursor: String? = T1
    private var database: RecetasDatabase? = null

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } answers { cursor }
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { cursor = secondArg() }
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE)
    }

    @Test
    fun `una copia sin tocar no se sube y se queda con lo que otro cambio o borro`() = runTest {
        val repository = upgraded(
            stock("s-changed", quantity = 1), stock("s-gone", quantity = 1), note("n-1", body = "Vieja"),
            recipe("r-1", title = "Vieja"), ingredient("i-1", name = "Viejo")
        )
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns pull(
            stockItems = listOf(stockDto("s-changed", 5.0, 1L), stockDto("s-gone", 1.0, 1L, deleted = true)),
            familyNotes = listOf(FamilyNoteDto("n-1", FAMILY_ID, null, null, "Nota", "Nueva", false, T0, T1, 1L, false)),
            recipes = listOf(RecipeDto("r-1", FAMILY_ID, "Nueva", null, null, null, null, null, T0, T1, 1L, false)),
            ingredients = listOf(RecipeIngredientDto("i-1", "r-1", 1, "Nuevo", null, null, null, T0, T1, 1L, false))
        )
        coEvery { api.pullSync(FAMILY_ID, T2, any()) } returns pull()

        repeat(2) { repository.pushThenPull() }

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
        assertEquals(listOf("s-changed" to 5.0), stockShown())
        assertEquals("Nueva", database!!.familyNoteDao().observeNotes(FAMILY_ID).first().single().body)
        assertEquals("Nueva", database!!.recipeDao().findByIdForFamily("r-1", FAMILY_ID)!!.title)
        assertEquals("Nuevo", database!!.recipeIngredientDao().findByRecipeIds(listOf("r-1")).single().name)
        assertEquals(T2, cursor)
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
    }

    /** Que allí ya la hubieran cambiado antes de copiarla no la convierte en un cambio de aquí: la fecha es la misma. */
    @Test
    fun `una copia que ya se habia cambiado en el servidor no se sube`() = runTest {
        val repository = upgraded(recipe("r-1", title = "Tarta", updatedAt = T1), ingredient("i-1", name = "Harina", updatedAt = T1))
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(
            recipes = listOf(RecipeDto("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T1, 1L, false)),
            ingredients = listOf(RecipeIngredientDto("i-1", "r-1", 1, "Harina", null, null, null, T0, T1, 1L, false))
        )

        repeat(2) { repository.pushThenPull() }

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
        assertEquals(false, repository.hasPending())
    }

    /** Se edita antes de la primera descarga y otra persona cambió después el título: el ingrediente tiene que subir. */
    @Test
    fun `lo editado antes de la primera descarga sube aunque cambie la receta`() = runTest {
        val repository = upgraded(recipe("r-1", title = "Vieja"), ingredient("i-1", name = "Harina integral", updatedAt = T1))
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(
            recipes = listOf(RecipeDto("r-1", FAMILY_ID, "Nueva", null, null, null, null, null, T0, T2, 2L, false)),
            ingredients = listOf(RecipeIngredientDto("i-1", "r-1", 1, "Harina", null, null, null, T0, T0, 1L, false))
        )
        val pushed = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } returns pull(
            ingredients = listOf(RecipeIngredientDto("i-1", "r-1", 1, "Harina integral", null, null, null, T0, T2, 2L, false)))
        coEvery { api.pullSync(FAMILY_ID, T2, any()) } returns pull()

        repeat(2) { repository.pushThenPull() }

        assertEquals(listOf(Triple("Harina integral", 1L, 0)), pushed.map { push -> push.ingredients.single().let { Triple(it.name, it.baseSyncVersion, push.recipes.size) } })
        assertEquals("Nueva", database!!.recipeDao().findByIdForFamily("r-1", FAMILY_ID)!!.title)
    }

    @Test
    fun `lo editado y lo creado sin red se conserva y sube una vez`() = runTest {
        val repository = upgraded(stock("s-edited", quantity = 9, updatedAt = T1), stock("s-new", quantity = 3))
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            pull(stockItems = listOf(stockDto("s-edited", 1.0, 1L)))
        val pushed = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } answers {
            pull(stockItems = listOf(stockDto("s-edited", 9.0, 2L), stockDto("s-new", 3.0, 1L)))
        }
        coEvery { api.pullSync(FAMILY_ID, T2, any()) } returns pull()

        repeat(2) { repository.pushThenPull() }

        assertEquals(
            setOf(Triple("s-edited", 9.0, 1L), Triple("s-new", 3.0, 0L)),
            pushed.single().stockItems.orEmpty().map { Triple(it.id, it.quantity, it.baseSyncVersion) }.toSet()
        )
        assertEquals(listOf("s-edited" to 9.0, "s-new" to 3.0), stockShown())
    }

    /** Sin saber qué es copia y qué es cambio propio no se sube nada: se resuelve al volver la red. */
    @Test
    fun `si la primera descarga falla no se sube nada y se reintenta entera`() = runTest {
        val repository = upgraded(stock("s-changed", quantity = 1))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } throws IOException("sin red") andThen
            pull(stockItems = listOf(stockDto("s-changed", 5.0, 1L)))
        coEvery { api.pullSync(FAMILY_ID, T2, any()) } returns pull()

        assertTrue(runCatching { repository.pushThenPull() }.exceptionOrNull() is IOException)
        repository.pushThenPull()

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
        assertEquals(listOf("s-changed" to 5.0), stockShown())
    }

    /** Borrar algo que nunca llegó al servidor no deja un borrado que suba siempre sin respuesta. */
    @Test
    fun `lo borrado que el servidor no conoce se olvida`() = runTest {
        val repository = upgraded(stock("s-ghost", quantity = 1, deleted = true))
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull()

        repeat(2) { repository.pushThenPull() }

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
    }

    /** Los dos lo cambiaron: gana la última escritura, y un borrado del servidor gana siempre. */
    @Test
    fun `si otro lo cambio despues que aqui o lo borro gana el servidor`() = runTest {
        val repository = upgraded(stock("s-later", quantity = 9, updatedAt = T1), stock("s-gone", quantity = 9, updatedAt = T1))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns pull(
            stockItems = listOf(
                stockDto("s-later", 5.0, 4L).copy(updatedAt = T2), stockDto("s-gone", 1.0, 2L, deleted = true)))
        coEvery { api.pullSync(FAMILY_ID, T2, any()) } returns pull()

        repository.pushThenPull()

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
        assertEquals(listOf("s-later" to 5.0), stockShown())
    }

    /** La descarga completa no se reanuda: con el tope normal, una familia grande nunca la acabaría. */
    @Test
    fun `una familia con mas de 50 paginas tambien se resuelve`() = runTest {
        val repository = upgraded(stock("s-changed", quantity = 1))
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            val page = secondArg<String?>()?.takeIf { it.startsWith("2026-12-01") }?.substring(14, 16)?.toInt() ?: 0
            if (secondArg<String?>() != null && page == 0) pull()
            else if (page < 55) pull().copy(hasMore = true, nextSince = "2026-12-01T10:%02d:00Z".format(page + 1))
            else pull(stockItems = listOf(stockDto("s-changed", 5.0, 1L)))
        }

        repository.pushThenPull()

        assertEquals(listOf("s-changed" to 5.0), stockShown())
        assertEquals(T2, cursor)
    }

    /** Lo que la 1.5.0 dejó sin subir sigue ahí, y una respuesta perdida ya no hace perder lo editado después. */
    @Test
    fun `lo pendiente de la version 1_5_0 se conserva y sube`() = runTest {
        val repository = upgraded(stock("s-1", quantity = 5).replace(", 0, 0)", ", -3, 0)"), version = 4)
        coEvery { api.pushSync(FAMILY_ID, any()) } throws java.io.IOException("respuesta perdida")
        runCatching { repository.pushThenPull() }
        val dao = database!!.stockDao()
        dao.upsertAll(dao.findPendingCreate(FAMILY_ID).map { it.copy(quantity = 7.0) })
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(stockItems = listOf(stockDto("s-1", 5.0, 4L)))

        repository.pullOnce()

        assertEquals(listOf(7.0 to -4L), dao.findPendingCreate(FAMILY_ID).map { it.quantity to it.syncVersion })
    }

    private suspend fun stockShown() =
        database!!.stockDao().observeStock(FAMILY_ID).first().map { it.id to it.quantity }

    /** La base de la 1.4.1 ([version] 3) o de la 1.5.0 (4) con estas filas, abierta por la aplicación nueva. */
    private fun upgraded(vararg inserts: String, version: Int = 3): SyncRepository {
        val schema = JSONObject(File("schemas/${RecetasDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(DATABASE).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            inserts.forEach(old::execSQL)
            old.version = version
        }
        val opened = AppContainer.openDatabase(context).also { database = it }
        return SyncRepository(api, opened, sessionStore, RoomTransactor(opened))
    }

    private fun stock(id: String, quantity: Int, updatedAt: String = T0, deleted: Boolean = false) =
        "INSERT INTO stock_items (id, familyId, name, quantity, createdAt, updatedAt, syncVersion, deleted) " +
            "VALUES ('$id', '$FAMILY_ID', '$id', $quantity, '$T0', '$updatedAt', 0, ${if (deleted) 1 else 0})"

    private fun note(id: String, body: String) =
        "INSERT INTO family_notes (id, familyId, title, body, pinned, createdAt, updatedAt, syncVersion, deleted) " +
            "VALUES ('$id', '$FAMILY_ID', 'Nota', '$body', 0, '$T0', '$T0', 0, 0)"

    private fun recipe(id: String, title: String, updatedAt: String = T0) =
        "INSERT INTO recipes (id, familyId, title, createdAt, updatedAt, syncVersion, deleted) " +
            "VALUES ('$id', '$FAMILY_ID', '$title', '$T0', '$updatedAt', 0, 0)"

    private fun ingredient(id: String, name: String, updatedAt: String = T0) =
        "INSERT INTO recipe_ingredients (id, recipeId, position, name, createdAt, updatedAt, syncVersion, deleted) " +
            "VALUES ('$id', 'r-1', 1, '$name', '$T0', '$updatedAt', 0, 0)"

    private fun stockDto(id: String, quantity: Double, syncVersion: Long, deleted: Boolean = false) =
        StockItemDto(id, FAMILY_ID, id, quantity, null, null, null, null, T0, if (syncVersion > 1 || deleted) T1 else T0, syncVersion, deleted)

    private fun pull(
        stockItems: List<StockItemDto> = emptyList(),
        familyNotes: List<FamilyNoteDto> = emptyList(),
        recipes: List<RecipeDto> = emptyList(),
        ingredients: List<RecipeIngredientDto> = emptyList()
    ) = SyncPullDto(
        serverTime = T2, recipes = recipes, ingredients = ingredients, steps = emptyList(), stockItems = stockItems,
        menuItems = null, shoppingLists = null, shoppingListItems = null, favoriteRecipes = null,
        familyNotes = familyNotes, recipePhotos = null, hasMore = false, nextSince = null
    )

    private companion object {
        const val DATABASE = "recetas-familiares.db"
        const val FAMILY_ID = "fam-1"
        const val T0 = "2026-12-20T10:00:00Z"
        const val T1 = "2026-12-21T10:00:00Z"
        const val T2 = "2026-12-22T10:00:00Z"
    }
}
