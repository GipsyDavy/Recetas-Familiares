package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.SentChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FavoriteRecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Lo que la persona cambia mientras una sincronización está en curso: ni la respuesta de la subida ni
 * la copia que conserva la pantalla pueden pisarlo ni hacerlo desaparecer.
 */
@RunWith(RobolectricTestRunner::class)
class ConcurrentEditSyncTest {

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var stock: StockRepository
    private lateinit var recipes: RecipeRepository
    private lateinit var notes: FamilyNoteRepository
    private lateinit var favorites: FavoriteRepository
    private var cursor: String? = T0
    private val pushed = mutableListOf<SyncPushRequestDto>()
    private var beforeTransaction: suspend () -> Unit = {}

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
        ).build()
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } answers { cursor }
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { cursor = secondArg() }
        val transactor = RoomTransactor(database)
        sync = SyncRepository(api, database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R {
                beforeTransaction()
                return transactor.run(block)
            }
        })
        stock = StockRepository(api, database, sessionStore, transactor)
        recipes = RecipeRepository(api, database, sessionStore, transactor)
        notes = FamilyNoteRepository(database, sessionStore, transactor)
        favorites = FavoriteRepository(database, sessionStore, transactor)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page()
    }

    @After
    fun tearDown() = database.close()

    // La copia que conserva la pantalla

    /** La ficha se abrió con la marca de la migración y la descarga ya trajo la versión del servidor. */
    @Test
    fun `borrar desde una ficha abierta antes de resolver la copia llega al servidor`() = runTest {
        val onScreen = stockItem(syncVersion = UNRESOLVED_SYNC_VERSION)
        database.stockDao().upsertAll(listOf(onScreen))
        duringTheFullPull(page(stockItems = listOf(stockDto(1.0, 3L)))) { stock.delete(onScreen) }
        whilePushing { page(stockItems = listOf(stockDto(1.0, 4L, deleted = true))) }

        sync.pushThenPull()

        assertEquals(listOf(Triple("s-1", 3L, true)), pushed.single().stockItems.orEmpty().map { Triple(it.id, it.baseSyncVersion, it.deleted) })
        assertEquals(emptyList<StockItemEntity>(), database.stockDao().observeStock(FAMILY_ID).first())
    }

    @Test
    fun `editar desde una ficha abierta antes de resolver la copia sube con la version del servidor`() = runTest {
        val onScreen = stockItem(syncVersion = UNRESOLVED_SYNC_VERSION)
        database.stockDao().upsertAll(listOf(onScreen))
        duringTheFullPull(page(stockItems = listOf(stockDto(1.0, 3L)))) { editStock(onScreen, 7.0) }
        whilePushing { page(stockItems = listOf(stockDto(7.0, 4L))) }

        sync.pushThenPull()

        assertEquals(listOf(7.0 to 3L), pushed.single().stockItems.orEmpty().map { it.quantity to it.baseSyncVersion })
    }

    @Test
    fun `receta y nota cambiadas desde una copia vieja conservan la version actual`() = runTest {
        val oldRecipe = recipe(syncVersion = UNRESOLVED_SYNC_VERSION)
        val oldNote = note(syncVersion = UNRESOLVED_SYNC_VERSION)
        database.recipeDao().upsertAll(listOf(oldRecipe.copy(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(oldNote.copy(syncVersion = 5L)))

        recipes.update(oldRecipe, emptyList(), emptyList(), RecipeInput("Nueva"))
        notes.update(oldNote, "Nota", "Nueva", false)
        assertEquals(-3L, database.recipeDao().findPendingCreate(FAMILY_ID).single().syncVersion)
        assertEquals(-5L, database.familyNoteDao().findPendingCreate(FAMILY_ID).single().syncVersion)

        recipes.delete(oldRecipe)
        notes.delete(oldNote)
        assertEquals(-3L, database.recipeDao().findPendingDelete(FAMILY_ID).single().syncVersion)
        assertEquals(-5L, database.familyNoteDao().findPendingDelete(FAMILY_ID).single().syncVersion)
    }

    /** La ficha es de cuando el alta no había subido; ya subió, así que olvidarla aquí no la borra allí. */
    @Test
    fun `borrar desde una ficha de antes de subir el alta no se queda solo aqui`() = runTest {
        val onScreen = stockItem(syncVersion = 0L)
        database.stockDao().upsertAll(listOf(onScreen.copy(syncVersion = 1L)))

        stock.delete(onScreen)

        assertEquals(-1L, database.stockDao().findPendingDelete(FAMILY_ID).single().syncVersion)
    }

    /** Aquí constan como nunca subidos; pudieron llegar con la respuesta perdida, así que el borrado también sube. */
    @Test
    fun `borrar lo creado aqui tras una respuesta perdida llega al servidor`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(syncVersion = 0L)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 0L)))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }

        stock.delete(stockItem(syncVersion = 0L))
        notes.delete(note(syncVersion = 0L))
        pushed.clear()
        whilePushing { page(stockItems = listOf(stockDto(1.0, 2L, deleted = true)), familyNotes = listOf(noteDto("Texto", 2L).copy(deleted = true))) }
        sync.pushThenPull()

        assertEquals(listOf("s-1" to true), pushed.single().stockItems.orEmpty().map { it.id to it.deleted })
        assertEquals(listOf("n-1" to true), pushed.single().familyNotes.orEmpty().map { it.id to it.deleted })
        assertEquals(false, sync.hasPending())
    }

    /** Si el servidor no los tenía no contesta por ellos: se olvidan, o volverían a subir siempre. */
    @Test
    fun `borrar lo creado aqui que nunca llego no deja nada`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(syncVersion = 0L)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 0L)))
        stock.delete(stockItem(syncVersion = 0L))
        notes.delete(note(syncVersion = 0L))
        whilePushing { page() }

        sync.pushThenPull()

        assertEquals(emptyList<Any>(), database.stockDao().findByIds(listOf("s-1")) + database.familyNoteDao().findByIds(listOf("n-1")))
        assertEquals(false, sync.hasPending())
    }

    /** La subida llegó y su respuesta no; lo editado después parte de lo subido, así que no es un choque con nadie. */
    @Test
    fun `lo editado en despensa y notas tras una respuesta perdida no se pierde`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Primera", syncVersion = -3L)))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        editStock(stockItem(syncVersion = -3L), 7.0)
        notes.update(note(syncVersion = -3L), "Nota", "Segunda", false)

        var first = true
        whilePushing {
            if (first) { first = false; throw FakeRecipeServer.http(409) }
            page(stockItems = listOf(stockDto(7.0, 5L)), familyNotes = listOf(noteDto("Segunda", 5L)))
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            page(stockItems = listOf(stockDto(5.0, 4L)), familyNotes = listOf(noteDto("Primera", 4L))) andThen page()
        sync.pushThenPull()

        assertEquals(listOf(7.0 to 4L), pushed.last().stockItems.orEmpty().map { it.quantity to it.baseSyncVersion })
        assertEquals(listOf("Segunda" to 4L), pushed.last().familyNotes.orEmpty().map { it.body to it.baseSyncVersion })
        assertEquals(false, sync.hasPending())
    }

    /** El servidor guarda tres decimales y sin espacios en los extremos: así vuelve lo que se subió. */
    @Test
    fun `lo cambiado en la compra tras una respuesta perdida no se pierde`() = runTest {
        val shopping = ShoppingListRepository(database, sessionStore, RoomTransactor(database), api)
        val list = ShoppingListEntity("l-1", FAMILY_ID, "Primera ", null, null, null, false, T0, T1, -3L, false)
        val item = ShoppingListItemEntity("i-1", "l-1", 1, "Pan", 1.23456, null, true, " ", T0, T1, -3L, false)
        database.shoppingListDao().upsertAll(listOf(list))
        database.shoppingListItemDao().upsertAll(listOf(item))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        shopping.renameList(list, "Segunda")
        shopping.checkItem(item, false)

        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page().copy(
            shoppingLists = listOf(ShoppingListDto("l-1", FAMILY_ID, "Primera", null, null, null, false, T0, T1, 4L, false)),
            shoppingListItems = listOf(ShoppingListItemDto("i-1", "l-1", 1, "Pan", 1.235, null, true, null, T0, T1, 4L, false))
        )
        sync.pullOnce()

        assertEquals(listOf("Segunda" to -4L), database.shoppingListDao().findByIds(listOf("l-1")).map { it.name to it.syncVersion })
        assertEquals(listOf(false to -4L), database.shoppingListItemDao().findByIds(listOf("i-1")).map { it.checked to it.syncVersion })
    }

    /** Lo que se envió y el servidor no aceptó no sirve para reconocer como propio, más tarde, un cambio de otra persona. */
    @Test
    fun `lo enviado se olvida cuando ya no queda nada pendiente`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing { throw IOException("sin respuesta") }
        runCatching { sync.pushThenPull() }
        assertEquals(1, database.sentChangeDao().findAll(FAMILY_ID).size)
        whilePushing { page(stockItems = listOf(stockDto(5.0, 4L))) }

        sync.pushThenPull()

        assertEquals(emptyList<Any>(), database.sentChangeDao().findAll(FAMILY_ID))
    }

    /** Lo mismo si no hubo respuesta y quien lo dice es la descarga. */
    @Test
    fun `lo enviado se olvida cuando la descarga trae lo mismo`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing { throw FakeRecipeServer.http(409) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(stockItems = listOf(stockDto(5.0, 4L)))

        sync.pushThenPull()

        assertEquals(false, sync.hasPending())
        assertEquals(emptyList<Any>(), database.sentChangeDao().findAll(FAMILY_ID))
    }

    /** Confirmado lo enviado, si después otra persona deja ese mismo contenido, el cambio ya es suyo. */
    @Test
    fun `lo confirmado no se confunde con un cambio posterior de otra persona`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing {
            editStock(stockItem(quantity = 5.0, syncVersion = -3L), 7.0)
            page(stockItems = listOf(stockDto(5.0, 4L)))
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(stockItems = listOf(stockDto(5.0, 6L)))
        sync.pushThenPull()

        whilePushing { throw FakeRecipeServer.http(409) }
        sync.pushThenPull()

        assertEquals(listOf(5.0 to 6L), database.stockDao().findByIds(listOf("s-1")).map { it.quantity to it.syncVersion })
    }

    /** El servidor rechazó la subida: lo que trae la descarga, aunque diga lo mismo que se envió, lo hizo otra persona. */
    @Test
    fun `un envio rechazado no hace pasar por propio el cambio de otra persona`() = runTest {
        for (code in listOf(409, 400)) {
            pushed.clear()
            val item = pendingItem()
            whilePushing {
                if (pushed.size == 1) shopping.checkItem(item, false)
                throw FakeRecipeServer.http(code)
            }
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page().copy(shoppingListItems = listOf(itemDto(checked = true, version = 4L)))

            runCatching { sync.pushThenPull() }

            assertEquals("$code", emptyList<Long>(), pushed.drop(1).flatMap { it.shoppingListItems.orEmpty() }.mapNotNull { it.baseSyncVersion } - 3L)
            assertEquals("$code", emptyList<Any>(), database.sentChangeDao().findAll(FAMILY_ID))
            whilePushing { throw FakeRecipeServer.http(409) }
            sync.pushThenPull()
            assertEquals("$code", listOf(true to 4L), database.shoppingListItemDao().findByIds(listOf("i-1")).map { it.checked to it.syncVersion })
        }
    }

    /** El rechazo solo aclara qué fue de ese envío; el anterior, sin respuesta, pudo llegar. */
    @Test
    fun `un rechazo no olvida el envio anterior del que no hubo respuesta`() = runTest {
        val item = pendingItem()
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing {
            if (pushed.size > 2) return@whilePushing page().copy(shoppingListItems = listOf(itemDto(checked = false, version = 5L)))
            shopping.checkItem(item, false)
            throw FakeRecipeServer.http(409)
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            page().copy(shoppingListItems = listOf(itemDto(checked = true, version = 4L))) andThen page()

        sync.pushThenPull()

        assertEquals(listOf(false to 4L), pushed.last().shoppingListItems.orEmpty().map { it.checked to it.baseSyncVersion })
        assertEquals(false, sync.hasPending())
    }

    /** Lo enviado desde la versión 3 solo pudo dar la 4: si en la 6 vuelve a poner lo mismo, lo puso otra persona. */
    @Test
    fun `lo enviado sin respuesta no se confunde con una version posterior igual`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        editStock(stockItem(syncVersion = -3L), 7.0)
        whilePushing { throw FakeRecipeServer.http(409) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(stockItems = listOf(stockDto(5.0, 6L)))

        sync.pushThenPull()

        assertEquals(listOf(5.0 to 6L), database.stockDao().findByIds(listOf("s-1")).map { it.quantity to it.syncVersion })
    }

    /** Despensa y notas: el servidor ya tiene la primera edición, y de la segunda tampoco se supo qué contestó. */
    @Test
    fun `lo editado dos veces sin respuesta y borrado despues no reaparece`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 3L)))
        whilePushing { throw IOException("respuesta perdida") }
        for ((quantity, body) in listOf(5.0 to "Primera", 7.0 to "Segunda")) {
            editStock(stockItem(syncVersion = 3L), quantity)
            notes.update(note(syncVersion = 3L), "Nota", body, false)
            runCatching { sync.pushThenPull() }
        }
        stock.delete(stockItem(syncVersion = 3L))
        notes.delete(note(syncVersion = 3L))
        pushed.clear()
        whilePushing {
            if (pushed.size == 1) throw FakeRecipeServer.http(409)
            page(stockItems = listOf(stockDto(5.0, 5L, deleted = true)), familyNotes = listOf(noteDto("Primera", 5L).copy(deleted = true)))
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            page(stockItems = listOf(stockDto(5.0, 4L)), familyNotes = listOf(noteDto("Primera", 4L))) andThen page()

        sync.pushThenPull()

        assertEquals(listOf(4L to true), pushed.last().stockItems.orEmpty().map { it.baseSyncVersion to it.deleted })
        assertEquals(listOf(4L to true), pushed.last().familyNotes.orEmpty().map { it.baseSyncVersion to it.deleted })
        assertEquals(false, sync.hasPending())
    }

    /** También si quien sincroniza se cancela mientras el servidor contesta que no: lo que se sabe rechazado se olvida igual. */
    @Test
    fun `un envio rechazado se olvida aunque se cancele entretanto`() = runTest {
        for (code in listOf(409, 400, 403)) {
            val item = pendingItem()
            val earlier = SentChangeEntity("i-1", 3L, "de otro envío", FAMILY_ID)
            database.sentChangeDao().insertAll(listOf(earlier))
            lateinit var upload: Job
            whilePushing {
                shopping.checkItem(item, false)
                upload.cancel()
                throw FakeRecipeServer.http(code)
            }

            upload = launch { sync.pushThenPull() }
            upload.join()

            assertEquals("$code", listOf(earlier), database.sentChangeDao().findAll(FAMILY_ID))
        }
    }

    /** Apuntarlo sin llegar a enviarlo haría pasar por propio lo que otra persona escribiera después. */
    @Test
    fun `si se cancela antes de enviar no queda apuntado nada que no se envio`() = runTest {
        pendingItem()
        lateinit var upload: Job
        val transactor = object : Transactor {
            override suspend fun <T> run(block: suspend () -> T): T = RoomTransactor(database).run(block).also {
                if (database.sentChangeDao().findAll(FAMILY_ID).isNotEmpty()) upload.cancel()
            }
        }
        whilePushing { throw FakeRecipeServer.http(400) }

        upload = launch { SyncRepository(api, database, sessionStore, transactor).pushThenPull() }
        upload.join()

        assertEquals(emptyList<Any>(), database.sentChangeDao().findAll(FAMILY_ID))
    }

    /** Mismo título y mismo texto, pero en otra receta o en ninguna: lo cambió otra persona. */
    @Test
    fun `una nota que otra persona pasa a otra receta no se confunde con la enviada`() = runTest {
        for (recipeId in listOf("r-2", null)) {
            database.familyNoteDao().upsertAll(listOf(note(body = "Primera", syncVersion = -3L).copy(recipeId = "r-1")))
            whilePushing { throw IOException("respuesta perdida") }
            runCatching { sync.pushThenPull() }
            notes.update(note(syncVersion = -3L), "Nota", "Segunda", false)
            whilePushing { throw FakeRecipeServer.http(409) }
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(familyNotes = listOf(noteDto("Primera", 4L).copy(recipeId = recipeId)))

            sync.pushThenPull()

            val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
            assertEquals(Triple("Primera", recipeId, 4L), Triple(shown.body, shown.recipeId, shown.syncVersion))
        }
    }

    /** Editar una nota no la separa de su receta. */
    @Test
    fun `una nota editada sube con su receta`() = runTest {
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 3L).copy(recipeId = "r-1")))
        notes.update(note(syncVersion = 3L), "Nota", "Segunda", false)
        whilePushing { page(familyNotes = listOf(noteDto("Segunda", 4L).copy(recipeId = "r-1"))) }

        sync.pushThenPull()

        assertEquals(listOf("Segunda" to "r-1"), pushed.single().familyNotes.orEmpty().map { it.body to it.recipeId })
    }

    /** El servidor rechaza el lote entero si una nota es de una receta borrada, la borrara quien la borrara. */
    @Test
    fun `una nota de una receta borrada sube sin ella`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1")))
        whilePushing {
            if (pushed.last().familyNotes.orEmpty().any { it.recipeId != null }) throw FakeRecipeServer.http(400)
            page(familyNotes = listOf(noteDto("Segunda", 4L)))
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(recipes = listOf(recipeDto("Tarta", 4L).copy(deleted = true))) andThen page()

        sync.pushThenPull()

        assertEquals(listOf("Segunda" to null), pushed.last().familyNotes.orEmpty().map { it.body to it.recipeId })
        assertEquals(false, sync.hasPending())
    }

    /** Lo enviado va sin receta, pero aquí no se separa hasta saber que el borrado valió. */
    @Test
    fun `una nota conserva su receta si el servidor rechaza borrarla`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        notes.update(database.familyNoteDao().findByIds(listOf("n-1")).single(), "Nota", "Segunda", false)
        recipes.delete(recipe(syncVersion = 3L))
        whilePushing {
            if (pushed.last().recipes.any { it.baseSyncVersion != 4L }) throw FakeRecipeServer.http(409)
            page(familyNotes = listOf(noteDto("Segunda", 4L).copy(recipeId = pushed.last().familyNotes.orEmpty().single().recipeId)))
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(recipes = listOf(recipeDto("Tarta de Lola", 4L))) andThen page()

        sync.pushThenPull()

        assertEquals(listOf(null, "r-1"), pushed.map { it.familyNotes.orEmpty().single().recipeId })
        val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
        assertEquals(Triple("Segunda", "r-1", 4L), Triple(shown.body, shown.recipeId, shown.syncVersion))
        assertEquals(false, sync.hasPending())
    }

    @Test
    fun `una nota se separa de su receta cuando el servidor confirma el borrado`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        recipes.delete(recipe(syncVersion = 3L))
        whilePushing { page(recipes = listOf(recipeDto("Tarta", 4L).copy(deleted = true)), familyNotes = listOf(noteDto("Segunda", 4L))) }

        sync.pushThenPull()

        assertEquals(1, pushed.size)
        assertEquals(listOf(null), pushed.single().familyNotes.orEmpty().map { it.recipeId })
        val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
        assertEquals(listOf(null, null, 4L), listOf(shown.recipeId, shown.recipeTitle, shown.syncVersion))
        assertEquals(false, sync.hasPending())
    }

    /** El borrado y la nota llegaron, pero aquí no se supo. */
    @Test
    fun `una nota se separa de su receta borrada aunque se pierda la respuesta`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        recipes.delete(recipe(syncVersion = 3L))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing {
            val request = pushed.last()
            if (request.recipes.any { it.baseSyncVersion != 4L } || request.familyNotes.orEmpty().any { it.baseSyncVersion != 4L }) throw FakeRecipeServer.http(409)
            if (request.familyNotes.orEmpty().any { it.recipeId != null }) throw FakeRecipeServer.http(400)
            page(familyNotes = request.familyNotes.orEmpty().map { noteDto(it.body!!, 5L) })
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            page(recipes = listOf(recipeDto("Tarta", 4L).copy(deleted = true)), familyNotes = listOf(noteDto("Segunda", 4L))) andThen page()

        repeat(2) { sync.pushThenPull() }

        val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
        assertEquals("Segunda" to null, shown.body to shown.recipeId)
        assertEquals("lo que ya está en el servidor no se repite", 2 to 4L, pushed.size to shown.syncVersion)
        assertEquals(false, sync.hasPending())
    }

    /** La nota y el borrado de su receta llegan en páginas distintas. */
    @Test
    fun `una nota ya subida no se repite si llega antes que el borrado de su receta`() = runTest {
        for (repeated in listOf(false, true)) for (syncVersion in listOf(-3L, 0L)) {
            pushed.clear()
            cursor = T0
            val stored = if (syncVersion == 0L) 1L else 4L
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = syncVersion).copy(recipeId = "r-1", recipeTitle = "Tarta")))
            recipes.delete(recipe(syncVersion = 3L))
            whilePushing { throw IOException("respuesta perdida") }
            runCatching { sync.pushThenPull() }
            whilePushing { throw FakeRecipeServer.http(409) }
            val note = noteDto("Segunda", stored)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
                page(familyNotes = listOf(note)).copy(hasMore = true, nextSince = T1) andThen
                page(recipes = listOf(recipeDto("Tarta", 4L).copy(deleted = true)), familyNotes = if (repeated) listOf(note) else emptyList()) andThen page()

            sync.pushThenPull()

            val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
            assertEquals(Triple("Segunda", null, stored), Triple(shown.body, shown.recipeId, shown.syncVersion))
            assertEquals(2, pushed.size)
            assertEquals(false, sync.hasPending())
        }
    }

    @Test
    fun `una nota ya subida no se repite si llega despues que el borrado de su receta`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        recipes.delete(recipe(syncVersion = 3L))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing { throw FakeRecipeServer.http(409) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
            page(recipes = listOf(recipeDto("Tarta", 4L).copy(deleted = true))).copy(hasMore = true, nextSince = T1) andThen
            page(familyNotes = listOf(noteDto("Segunda", 4L))) andThen page()

        sync.pushThenPull()

        val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
        assertEquals(Triple("Segunda", null, 4L), Triple(shown.body, shown.recipeId, shown.syncVersion))
        assertEquals(2, pushed.size)
        assertEquals(false, sync.hasPending())
    }

    /** Con mucho por descargar, marcar una receta espera a tenerlo todo, pero sube en la misma sincronización. */
    @Test
    fun `una marca nueva sube aunque falten muchas paginas por descargar`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        favorites.toggle("r-1")
        val marked = shownFavorites().single().first
        var pages = 0
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            if (++pages <= 60) page().copy(hasMore = true, nextSince = T1) else page()
        }
        whilePushing { page(favoriteRecipes = listOf(favoriteDto(1L).copy(id = marked))) }

        sync.pushThenPull()

        assertEquals(1, pushed.size)
        assertEquals(listOf(marked to 1L), shownFavorites())
    }

    /** Otra persona cambió la receta que aquí se borraba: sigue viva, y la nota ya estaba como se envió. */
    @Test
    fun `una nota ya subida no se repite si se rechaza el borrado de su receta`() = runTest {
        val note = noteDto("Segunda", 4L).copy(recipeId = "r-1", recipeTitle = "Tarta")
        val renamed = recipeDto("Tarta de Ana", 4L)
        val inOnePage = listOf(page(recipes = listOf(renamed), familyNotes = listOf(note)))
        val noteFirst = listOf(page(familyNotes = listOf(note)).copy(hasMore = true, nextSince = T1), page(recipes = listOf(renamed)))
        for (pages in listOf(inOnePage, noteFirst)) {
            pushed.clear()
            cursor = T0
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
            whilePushing { throw IOException("respuesta perdida") }
            runCatching { sync.pushThenPull() }
            recipes.delete(recipe(syncVersion = 3L))
            whilePushing { throw FakeRecipeServer.http(409) }
            var pulls = 0
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { pages.getOrElse(pulls++) { page() } }

            sync.pushThenPull()

            assertEquals("tras el rechazo no se descarga otra vez", pages.size, pulls)
            val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
            assertEquals(Triple("Segunda", "r-1", 4L), Triple(shown.body, shown.recipeId, shown.syncVersion))
            assertEquals("la nota no sube otra vez", 2, pushed.size)
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /** Lo que se escribió después de enviarla sigue pendiente, con su receta hasta que se sepa si se borró. */
    @Test
    fun `una nota editada tras enviarla conserva su receta hasta que llega el borrado`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Segunda", syncVersion = -3L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        recipes.delete(recipe(syncVersion = 3L))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        notes.update(database.familyNoteDao().findByIds(listOf("n-1")).single(), "Nota", "Tercera", false)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(familyNotes = listOf(noteDto("Segunda", 4L)))

        sync.pullOnce()

        val shown = database.familyNoteDao().findByIds(listOf("n-1")).single()
        assertEquals(Triple("Tercera", "r-1", -4L), Triple(shown.body, shown.recipeId, shown.syncVersion))
    }

    /** Con la nota abierta, la receta desaparece antes de guardarla: el servidor rechazaría el lote entero. */
    @Test
    fun `una nota guardada sobre una receta que ya no esta sube sin ella`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 4L).copy(deleted = true)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 0L).copy(recipeId = "r-1", recipeTitle = "Tarta")))
        whilePushing { page(familyNotes = listOf(noteDto("Texto", 1L))) }

        sync.pushThenPull()

        assertEquals(listOf(null), pushed.single().familyNotes.orEmpty().map { it.recipeId })
    }

    // Altas cuya respuesta se perdió

    /** Quien la creó no ha vuelto a tocarla o sí, pero lo que otra persona guardó llegó antes. */
    @Test
    fun `un alta sin respuesta no pisa lo que otra persona cambio despues`() = runTest {
        for (change in listOf<suspend () -> Unit>({ }, { editCreated() }, { deleteCreated() })) for (pullFirst in listOf(false, true)) {
            val server = createWithoutResponse()
            server.item = server.item!!.copy(quantity = 9.0, updatedAt = LATER, syncVersion = 2L)
            server.note = server.note!!.copy(body = "Leche y pan", updatedAt = LATER, syncVersion = 2L)
            change()

            if (pullFirst) sync.pullOnce()
            sync.pushThenPull()

            assertEquals(9.0 to 2L, server.item!!.let { it.quantity to it.syncVersion })
            assertEquals("Leche y pan" to 2L, server.note!!.let { it.body to it.syncVersion })
            assertEquals(listOf(9.0), database.stockDao().observeStock(FAMILY_ID).first().map { it.quantity })
            assertEquals(listOf("Leche y pan"), database.familyNoteDao().observeNotes(FAMILY_ID).first().map { it.body })
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    @Test
    fun `lo cambiado o borrado tras un alta sin respuesta llega al servidor`() = runTest {
        for (pullFirst in listOf(false, true)) {
            val edited = createWithoutResponse()
            editCreated()
            if (pullFirst) sync.pullOnce()
            sync.pushThenPull()
            assertEquals(listOf(5.0, "Pan"), listOf(edited.item!!.quantity, edited.note!!.body))
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }

            val deleted = createWithoutResponse()
            deleteCreated()
            if (pullFirst) sync.pullOnce()
            sync.pushThenPull()
            assertEquals(listOf(true, true), listOf(deleted.item!!.deleted, deleted.note!!.deleted))
            assertEquals(emptyList<StockItemEntity>(), database.stockDao().observeStock(FAMILY_ID).first())
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /** Así el servidor avisa si ya lo tenía. */
    @Test
    fun `todo lo creado aqui sube con version base cero`() = runTest {
        for (deleted in listOf(false, true)) {
            pushed.clear()
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 0L), recipe(syncVersion = 0L).copy(id = "r-2", deleted = deleted)))
            database.recipeIngredientDao().upsertAll(listOf(RecipeIngredientEntity("i-1", "r-1", 1, "Harina", null, null, null, T0, T0, 0L, deleted)))
            database.recipeStepDao().upsertAll(listOf(RecipeStepEntity("p-1", "r-1", 1, "Mezclar", null, T0, T0, 0L, deleted)))
            database.stockDao().upsertAll(listOf(stockItem(syncVersion = 0L).copy(deleted = deleted)))
            database.familyNoteDao().upsertAll(listOf(note(syncVersion = 0L).copy(deleted = deleted)))
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L).copy(deleted = deleted)))
            database.shoppingListDao().upsertAll(listOf(
                ShoppingListEntity("l-1", FAMILY_ID, "Compra", null, null, null, false, T0, T0, 0L, false),
                ShoppingListEntity("l-2", FAMILY_ID, "Otra", null, null, null, false, T0, T0, 0L, deleted)))
            database.shoppingListItemDao().upsertAll(listOf(ShoppingListItemEntity("c-1", "l-1", 1, "Pan", null, null, false, null, T0, T0, 0L, deleted)))
            whilePushing { throw IOException("sin red") }

            runCatching { sync.pushThenPull() }

            val request = pushed.single()
            assertEquals(List(10) { 0L }, request.recipes.map { it.baseSyncVersion } + request.ingredients.map { it.baseSyncVersion } +
                request.steps.map { it.baseSyncVersion } + request.stockItems.orEmpty().map { it.baseSyncVersion } +
                request.familyNotes.orEmpty().map { it.baseSyncVersion } + request.shoppingLists.orEmpty().map { it.baseSyncVersion } +
                request.shoppingListItems.orEmpty().map { it.baseSyncVersion } + request.favoriteRecipes.orEmpty().map { it.baseSyncVersion })
        }
    }

    /** Con el alta ya en el servidor y otra persona que la borró, no vuelve. */
    @Test
    fun `un alta sin respuesta que otra persona borro no vuelve`() = runTest {
        val server = createWithoutResponse()
        server.item = server.item!!.copy(deleted = true, syncVersion = 2L)
        server.note = server.note!!.copy(deleted = true, syncVersion = 2L)

        sync.pushThenPull()

        assertEquals(listOf(true, true), listOf(server.item!!.deleted, server.note!!.deleted))
        assertEquals(emptyList<FamilyNoteEntity>(), database.familyNoteDao().observeNotes(FAMILY_ID).first())
        assertEquals(false, sync.hasPending())
    }

    /** Subirlo otra vez cambiaría su versión, y lo que otra persona hiciera sin red sobre la primera se descartaría. */
    @Test
    fun `un alta de la compra sin respuesta que nadie toca no vuelve a subir`() = runTest {
        shopping.createList("Compra")
        val list = database.shoppingListDao().findPendingUpsert(FAMILY_ID).single()
        shopping.addItem(list.id, " Leche ", 1.0, null, null)
        val item = database.shoppingListItemDao().findPendingUpsert(FAMILY_ID).single()
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing { throw FakeRecipeServer.http(409) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page().copy(
            shoppingLists = listOf(ShoppingListDto(list.id, FAMILY_ID, "Compra", null, null, null, false, T0, T1, 1L, false)),
            shoppingListItems = listOf(ShoppingListItemDto(item.id, list.id, item.position, "Leche", 1.0, null, false, null, T0, T1, 1L, false)))

        sync.pushThenPull()

        assertEquals(2, pushed.size)
        assertEquals(listOf(1L, 1L), listOf(database.shoppingListDao().findByIds(listOf(list.id)).single().syncVersion,
            database.shoppingListItemDao().findByIds(listOf(item.id)).single().syncVersion))
        assertEquals(false, sync.hasPending())
    }

    /** Otra escritura tiene ocupada la base de datos y, mientras se espera, quien apuntaba deja de administrar. */
    @Test
    fun `lo que se apunta desde una receta mira el permiso cuando ya puede escribir`() = runTest {
        var admin = true
        val entered = CompletableDeferred<Unit>()
        val leave = CompletableDeferred<Unit>()
        launch { RoomTransactor(database).run { entered.complete(Unit); leave.await() } }
        entered.await()
        val adding = async { shopping.addToListOrNew(FAMILY_ID, null, "Compra", "Harina", 1.0, "kg") { admin } }
        runCurrent()
        admin = false
        leave.complete(Unit)

        assertEquals(false, adding.await())
        assertEquals(emptyList<ShoppingListEntity>(), database.shoppingListDao().findPendingUpsert(FAMILY_ID))
    }

    /** Cambiar de familia no espera a la base de datos: puede pasar con la escritura ya autorizada y a medias. */
    @Test
    fun `si la familia cambia escribiendo no se apunta en ninguna de las dos`() = runTest {
        suspend fun pending() = listOf(FAMILY_ID, "fam-2").flatMap {
            database.shoppingListDao().findPendingUpsert(it) + database.shoppingListItemDao().findPendingUpsert(it)
        }
        fun changing() = (sessionStore.familyId == FAMILY_ID).also { every { sessionStore.familyId } returns "fam-2" }

        assertTrue(runCatching { shopping.addToListOrNew(FAMILY_ID, null, "Compra", "Harina", 1.0, "kg", ::changing) }.isFailure)
        assertEquals(emptyList<Any>(), pending())

        // Y lo que se escribe es de quien lo pidió, diga lo que diga la sesión
        assertEquals(true, shopping.addToListOrNew(FAMILY_ID, null, "Compra", "Harina", 1.0, "kg") { true })
        assertEquals(FAMILY_ID, database.shoppingListDao().findPendingUpsert(FAMILY_ID).single().familyId)
        assertEquals("Harina", database.shoppingListItemDao().findPendingUpsert(FAMILY_ID).single().name)
        assertEquals(emptyList<Any>(), database.shoppingListDao().findPendingUpsert("fam-2"))
    }

    @Test
    fun `la lista nueva y su primer producto se guardan juntos o no se guardan`() = runTest {
        runCatching { shopping.addToListOrNew(FAMILY_ID, null, "Compra", " ", null, null) { true } }
        assertEquals(emptyList<ShoppingListEntity>(), database.shoppingListDao().findPendingUpsert(FAMILY_ID))

        assertEquals(true, shopping.addToListOrNew(FAMILY_ID, null, "Compra", "Harina", 1.0, "kg") { true })
        val list = database.shoppingListDao().findPendingUpsert(FAMILY_ID).single()
        assertEquals(true, shopping.addToListOrNew(FAMILY_ID, list.id, "Otra", "Sal", null, null) { true })
        assertEquals("Compra", database.shoppingListDao().findPendingUpsert(FAMILY_ID).single().name)
        assertEquals(listOf(list.id to "Harina", list.id to "Sal"),
            database.shoppingListItemDao().findPendingUpsert(FAMILY_ID).sortedBy { it.position }.map { it.shoppingListId to it.name })
    }

    private suspend fun createWithoutResponse(): FakeStockAndNotes {
        val server = FakeStockAndNotes()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { server.everything() }
        stock.create("Arroz", 2.0, null, null, null, null, sessionStore.formOwner())
        notes.create("Compra", "Leche", false, sessionStore.formOwner())
        whilePushing { server.receive(pushed.last()); throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        whilePushing { server.receive(pushed.last()) }
        return server
    }

    private suspend fun editCreated() {
        editStock(database.stockDao().observeStock(FAMILY_ID).first().single(), 5.0)
        notes.update(database.familyNoteDao().observeNotes(FAMILY_ID).first().single(), "Compra", "Pan", false)
    }

    private suspend fun deleteCreated() {
        stock.delete(database.stockDao().observeStock(FAMILY_ID).first().single())
        notes.delete(database.familyNoteDao().observeNotes(FAMILY_ID).first().single())
    }

    /** Un artículo y una nota con las reglas de SyncService: sin versión base gana lo último; con otra, choca el lote entero. */
    private inner class FakeStockAndNotes {
        var item: StockItemDto? = null
        var note: FamilyNoteDto? = null

        fun everything() = page(stockItems = listOfNotNull(item), familyNotes = listOfNotNull(note))

        fun receive(request: SyncPushRequestDto): SyncPullDto {
            val pushedItem = request.stockItems.orEmpty().singleOrNull()
            val pushedNote = request.familyNotes.orEmpty().singleOrNull()
            val conflicts = listOf(pushedItem?.baseSyncVersion to item?.syncVersion, pushedNote?.baseSyncVersion to note?.syncVersion)
                .any { (base, version) -> base != null && version != null && base != version }
            if (conflicts) throw FakeRecipeServer.http(409)
            if (pushedItem != null) item = when {
                pushedItem.deleted -> item?.copy(deleted = true, syncVersion = item!!.syncVersion + 1)
                item?.deleted == true && pushedItem.baseSyncVersion == null -> item
                else -> StockItemDto(pushedItem.id, FAMILY_ID, pushedItem.name!!, pushedItem.quantity, pushedItem.unit,
                    pushedItem.lowStockThreshold, pushedItem.expiresAt, pushedItem.note, T0, T1, (item?.syncVersion ?: 0L) + 1, false)
            }
            if (pushedNote != null) note = when {
                pushedNote.deleted -> note?.copy(deleted = true, syncVersion = note!!.syncVersion + 1)
                note?.deleted == true && pushedNote.baseSyncVersion == null -> note
                else -> FamilyNoteDto(pushedNote.id, FAMILY_ID, pushedNote.recipeId, null, pushedNote.title!!, pushedNote.body!!,
                    pushedNote.pinned, T0, T1, (note?.syncVersion ?: 0L) + 1, false)
            }
            return page(stockItems = listOfNotNull(item.takeIf { pushedItem != null }), familyNotes = listOfNotNull(note.takeIf { pushedNote != null }))
        }
    }

    // Formularios abiertos mientras llega un cambio

    /** Solo se guarda lo que se ha tocado en el formulario. */
    @Test
    fun `guardar un formulario antiguo conserva lo que otra persona cambio en otros campos`() = runTest {
        val shownItem = stockItem(syncVersion = 3L)
        val shownNote = note(syncVersion = 3L)
        database.stockDao().upsertAll(listOf(shownItem.copy(expiresAt = "2026-12-31", syncVersion = 4L)))
        database.familyNoteDao().upsertAll(listOf(shownNote.copy(body = "De Lola", syncVersion = 4L)))

        editStock(shownItem, 7.0)
        notes.update(shownNote, shownNote.title, shownNote.body, true)

        assertEquals(listOf(Triple(7.0, "2026-12-31", -4L)),
            database.stockDao().findPendingCreate(FAMILY_ID).map { Triple(it.quantity, it.expiresAt, it.syncVersion) })
        assertEquals(listOf(Triple("De Lola", true, -4L)),
            database.familyNoteDao().findPendingCreate(FAMILY_ID).map { Triple(it.body, it.pinned, it.syncVersion) })
    }

    @Test
    fun `editar solo la nota de un articulo conserva todo lo demas`() = runTest {
        val shown = stockItem(syncVersion = 3L)
        database.stockDao().upsertAll(listOf(
            shown.copy(name = "Leche de Lola", quantity = 6.0, unit = "l", lowStockThreshold = 2.0, expiresAt = "2026-12-31", syncVersion = 4L)))

        stock.update(shown, shown.name, shown.quantity, shown.unit, shown.lowStockThreshold, shown.expiresAt, "Sin abrir")

        val saved = database.stockDao().findPendingCreate(FAMILY_ID).single()
        assertEquals(listOf("Leche de Lola", 6.0, "l", 2.0, "2026-12-31", "Sin abrir", -4L),
            listOf(saved.name, saved.quantity, saved.unit, saved.lowStockThreshold, saved.expiresAt, saved.note, saved.syncVersion))
    }

    @Test
    fun `editar un producto de la compra solo cambia lo que se ha tocado`() = runTest {
        val shown = pendingItem().copy(quantity = 1.0)
        database.shoppingListItemDao().upsertAll(listOf(shown.copy(quantity = 6.0, note = "De Lola", syncVersion = 4L)))

        shopping.updateItem(shown, shown.name, shown.quantity, shown.unit, shown.note)
        assertEquals(emptyList<ShoppingListItemEntity>(), database.shoppingListItemDao().findPendingUpsert(FAMILY_ID).filter { it.id == shown.id })

        shopping.updateItem(shown, "Otro", shown.quantity, " kg ", shown.note)

        val saved = database.shoppingListItemDao().findByIds(listOf(shown.id)).single()
        assertEquals(listOf("Otro", 6.0, "kg", "De Lola", -4L), listOf(saved.name, saved.quantity, saved.unit, saved.note, saved.syncVersion))
    }

    @Test
    fun `guardar el nombre de una lista sin cambiarlo conserva el que puso otra persona`() = runTest {
        val shown = ShoppingListEntity("l-1", FAMILY_ID, "Compra", null, null, null, false, T0, T0, 3L, false)
        database.shoppingListDao().upsertAll(listOf(shown.copy(name = "Compra del sábado", syncVersion = 4L)))

        assertEquals(true, shopping.renameList(shown, "Compra"))
        assertEquals("Compra del sábado" to 4L, database.shoppingListDao().findByIds(listOf("l-1")).single().let { it.name to it.syncVersion })

        shopping.renameList(shown, "Fiesta")
        assertEquals("Fiesta" to -4L, database.shoppingListDao().findByIds(listOf("l-1")).single().let { it.name to it.syncVersion })
    }

    /** El formulario quita espacios que el servidor conserva, como el irrompible. Eso no es tocar el campo. */
    @Test
    fun `los espacios que quita el formulario no cuentan como un cambio`() = runTest {
        val shownItem = stockItem(syncVersion = 3L).copy(name = "Leche\u00A0", unit = "\u00A0")
        val shownNote = note(body = "Pan\u00A0", syncVersion = 3L)
        val shownRecipe = recipe("Tarta\u00A0", syncVersion = 3L)
        val shownIngredient = RecipeIngredientEntity("i-1", "r-1", 1, "Harina\u00A0", null, "kg\u00A0", null, T0, T0, 3L, false)
        val shownStep = RecipeStepEntity("p-1", "r-1", 1, "Mezclar\u00A0", null, T0, T0, 3L, false)
        database.stockDao().upsertAll(listOf(shownItem.copy(name = "Leche de Lola", unit = "l", syncVersion = 4L)))
        database.familyNoteDao().upsertAll(listOf(shownNote.copy(body = "Pan integral", syncVersion = 4L)))
        database.recipeDao().upsertAll(listOf(shownRecipe.copy(title = "Tarta de Lola", syncVersion = 4L)))
        database.recipeIngredientDao().upsertAll(listOf(shownIngredient.copy(name = "Maicena", unit = "g", syncVersion = 4L)))
        database.recipeStepDao().upsertAll(listOf(shownStep.copy(instruction = "Batir", syncVersion = 4L)))

        stock.update(shownItem, "Leche", 7.0, null, null, null, null)
        notes.update(shownNote, "Nota", "Pan", true)
        recipes.update(shownRecipe, listOf(shownIngredient), listOf(shownStep), RecipeInput("Tarta", servings = 4,
            ingredients = listOf(IngredientInput("Harina", null, "kg", null, shownIngredient)), steps = listOf(StepInput("Mezclar", null, shownStep))))

        assertEquals(listOf("Leche de Lola", "l", 7.0), database.stockDao().findPendingCreate(FAMILY_ID).single().let { listOf(it.name, it.unit, it.quantity) })
        assertEquals("Pan integral" to true, database.familyNoteDao().findPendingCreate(FAMILY_ID).single().let { it.body to it.pinned })
        assertEquals("Tarta de Lola" to 4, database.recipeDao().findPendingCreate(FAMILY_ID).single().let { it.title to it.servings })
        assertEquals(listOf(Triple("Maicena", "g", 4L)), database.recipeIngredientDao().findByRecipeIds(listOf("r-1")).map { Triple(it.name, it.unit, it.syncVersion) })
        assertEquals(listOf("Batir" to 4L), database.recipeStepDao().findByRecipeIds(listOf("r-1")).map { it.instruction to it.syncVersion })
    }

    /** Con espacios de más pasarían del límite del servidor, que rechazaría el lote entero. */
    @Test
    fun `despensa y notas se guardan sin espacios en los extremos`() = runTest {
        stock.create(" Arroz ", 2.0, " ", null, null, " Integral ", sessionStore.formOwner())
        notes.create(" Compra ", " Leche ", false, sessionStore.formOwner())
        val item = database.stockDao().observeStock(FAMILY_ID).first().single()
        val note = database.familyNoteDao().observeNotes(FAMILY_ID).first().single()
        assertEquals(listOf("Arroz", null, "Integral"), listOf(item.name, item.unit, item.note))
        assertEquals("Compra" to "Leche", note.title to note.body)

        stock.update(item, " Pasta ", 2.0, " kg ", null, null, " ")
        notes.update(note, " Lista ", " Pan ", false)
        val editedItem = database.stockDao().observeStock(FAMILY_ID).first().single()
        val editedNote = database.familyNoteDao().observeNotes(FAMILY_ID).first().single()
        assertEquals(listOf("Pasta", "kg", null), listOf(editedItem.name, editedItem.unit, editedItem.note))
        assertEquals("Lista" to "Pan", editedNote.title to editedNote.body)
    }

    @Test
    fun `guardar un formulario sin cambios no deja nada pendiente`() = runTest {
        val shownItem = stockItem(syncVersion = 3L)
        val shownNote = note(syncVersion = 3L)
        database.stockDao().upsertAll(listOf(shownItem))
        database.familyNoteDao().upsertAll(listOf(shownNote))

        assertEquals(null, stock.update(shownItem, shownItem.name, shownItem.quantity, shownItem.unit, shownItem.lowStockThreshold, shownItem.expiresAt, shownItem.note))
        assertEquals(null, notes.update(shownNote, shownNote.title, shownNote.body, shownNote.pinned))

        assertEquals(false, sync.hasPending())
    }

    /** El servidor solo quita los espacios corrientes: con uno irrompible detrás, el texto es otro y lo escribió otra persona. */
    @Test
    fun `un texto que solo se distingue por un espacio irrompible no pasa por el enviado`() = runTest {
        database.familyNoteDao().upsertAll(listOf(note(body = "Primera", syncVersion = -3L)))
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        notes.update(note(syncVersion = -3L), "Nota", "Segunda", false)
        whilePushing { throw FakeRecipeServer.http(409) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(familyNotes = listOf(noteDto("Primera\u00A0", 4L)))

        sync.pushThenPull()

        assertEquals(listOf("Primera\u00A0" to 4L), database.familyNoteDao().observeNotes(FAMILY_ID).first().map { it.body to it.syncVersion })
    }

    /** Al tirar para actualizar, la lista pudo salir del servidor antes de lo que ya se confirmó aquí. */
    @Test
    fun `actualizar la pantalla no devuelve una version anterior`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 7.0, syncVersion = 5L).copy(deleted = true)))
        database.recipeDao().upsertAll(listOf(recipe("Nueva", syncVersion = 5L)))
        coEvery { api.stockItems(FAMILY_ID, any(), any()) } returns PageDto(listOf(stockDto(1.0, 4L)), 0, 30, 1L, 1)
        coEvery { api.recipes(FAMILY_ID, any(), any()) } returns PageDto(listOf(recipeDto("Vieja", 4L)), 0, 30, 1L, 1)

        stock.refresh()
        recipes.refresh()

        assertEquals(emptyList<StockItemEntity>(), database.stockDao().observeStock(FAMILY_ID).first())
        assertEquals(listOf("Nueva" to 5L), database.recipeDao().observeRecipes(FAMILY_ID).first().map { it.title to it.syncVersion })
    }

    @Test
    fun `actualizar la pantalla trae lo nuevo y las copias de la app anterior`() = runTest {
        for (known in listOf(4L, 3L, LEGACY_SYNC_VERSION)) {
            database.stockDao().upsertAll(listOf(stockItem(syncVersion = known)))
            coEvery { api.stockItems(FAMILY_ID, any(), any()) } returns PageDto(listOf(stockDto(9.0, 4L)), 0, 30, 1L, 1)

            stock.refresh()

            assertEquals(listOf(9.0 to 4L), database.stockDao().observeStock(FAMILY_ID).first().map { it.quantity to it.syncVersion })
        }
    }

    @Test
    fun `actualizar la pantalla no pisa lo que espera para subir`() = runTest {
        for (pending in listOf(-3L, 0L, UNRESOLVED_SYNC_VERSION)) {
            database.stockDao().upsertAll(listOf(stockItem(quantity = 7.0, syncVersion = pending)))
            database.recipeDao().upsertAll(listOf(recipe("Mía", syncVersion = pending)))
            coEvery { api.stockItems(FAMILY_ID, any(), any()) } returns PageDto(listOf(stockDto(1.0, 4L)), 0, 30, 1L, 1)
            coEvery { api.recipes(FAMILY_ID, any(), any()) } returns PageDto(listOf(recipeDto("Suya", 4L)), 0, 30, 1L, 1)

            stock.refresh()
            recipes.refresh()

            assertEquals(listOf(7.0 to pending), database.stockDao().observeStock(FAMILY_ID).first().map { it.quantity to it.syncVersion })
            assertEquals(listOf("Mía" to pending), database.recipeDao().observeRecipes(FAMILY_ID).first().map { it.title to it.syncVersion })
        }
    }

    private val shopping get() = ShoppingListRepository(database, sessionStore, RoomTransactor(database), api)

    /** Un producto que el servidor tiene sin marcar en la versión 3 y que aquí se acaba de marcar. */
    private suspend fun pendingItem(): ShoppingListItemEntity {
        val item = ShoppingListItemEntity("i-1", "l-1", 1, "Pan", null, null, true, null, T0, T1, -3L, false)
        database.shoppingListDao().upsertAll(listOf(ShoppingListEntity("l-1", FAMILY_ID, "Compra", null, null, null, false, T0, T0, 1L, false)))
        database.shoppingListItemDao().upsertAll(listOf(item))
        return item
    }

    private fun itemDto(checked: Boolean, version: Long) =
        ShoppingListItemDto("i-1", "l-1", 1, "Pan", null, null, checked, null, T0, T1, version, false)

    /** Otro lo borró mientras la ficha seguía abierta: guardar no lo devuelve. */
    @Test
    fun `editar algo que ya consta como borrado no lo recupera`() = runTest {
        val onScreen = stockItem(syncVersion = 3L)
        database.stockDao().upsertAll(listOf(onScreen.copy(deleted = true, syncVersion = 4L)))

        editStock(onScreen, 7.0)

        assertEquals(emptyList<StockItemEntity>(), database.stockDao().findPendingCreate(FAMILY_ID))
        assertEquals(emptyList<StockItemEntity>(), database.stockDao().observeStock(FAMILY_ID).first())
    }

    // La fecha de los borrados

    @Test
    fun `borrar sin red cambia la fecha en todo lo que se borra`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(syncVersion = 3L)))
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.familyNoteDao().upsertAll(listOf(note(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))

        favorites.toggle("r-1")
        stock.delete(stockItem(syncVersion = 3L))
        notes.delete(note(syncVersion = 3L))
        recipes.delete(recipe(syncVersion = 3L))

        val dates = listOf(
            database.stockDao().findPendingDelete(FAMILY_ID).single().updatedAt,
            database.recipeDao().findPendingDelete(FAMILY_ID).single().updatedAt,
            database.familyNoteDao().findPendingDelete(FAMILY_ID).single().updatedAt,
            database.favoriteRecipeDao().findPendingDelete(FAMILY_ID).single().updatedAt
        )
        assertTrue("$dates", dates.none { it == T0 })
    }

    /** Gana la última escritura: el borrado de aquí es posterior al cambio del otro. */
    @Test
    fun `un borrado sin red posterior al cambio de otro se conserva al resolver la copia`() = runTest {
        val copy = stockItem(syncVersion = UNRESOLVED_SYNC_VERSION)
        database.stockDao().upsertAll(listOf(copy))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns page(stockItems = listOf(stockDto(5.0, 3L, updatedAt = T1)))
        whilePushing { page(stockItems = listOf(stockDto(5.0, 4L, deleted = true))) }

        stock.delete(copy)
        sync.pushThenPull()

        assertEquals(listOf(3L to true), pushed.single().stockItems.orEmpty().map { it.baseSyncVersion to it.deleted })
    }

    // Lo cambiado mientras la subida está en vuelo

    @Test
    fun `lo editado durante la subida se conserva y sube despues`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        database.recipeDao().upsertAll(listOf(recipe(title = "Primera", syncVersion = -3L)))
        database.familyNoteDao().upsertAll(listOf(note(body = "Primera", syncVersion = -3L)))
        whilePushing {
            editStock(stockItem(syncVersion = -3L), 7.0)
            recipes.update(recipe(syncVersion = -3L), emptyList(), emptyList(), RecipeInput("Segunda"))
            notes.update(note(syncVersion = -3L), "Nota", "Segunda", false)
            page(
                stockItems = listOf(stockDto(5.0, 4L)),
                recipes = listOf(recipeDto("Primera", 4L)),
                familyNotes = listOf(noteDto("Primera", 4L))
            )
        }
        sync.pushThenPull()
        whilePushing { page() }
        sync.pushThenPull()

        val second = pushed.last()
        assertEquals(listOf(7.0 to 4L), second.stockItems.orEmpty().map { it.quantity to it.baseSyncVersion })
        assertEquals(listOf("Segunda" to 4L), second.recipes.map { it.title to it.baseSyncVersion })
        assertEquals(listOf("Segunda" to 4L), second.familyNotes.orEmpty().map { it.body to it.baseSyncVersion })
    }

    @Test
    fun `lo borrado durante la subida sigue borrado y sube despues`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(syncVersion = -3L)))
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L)))
        whilePushing {
            stock.delete(stockItem(syncVersion = -3L))
            favorites.toggle("r-1")
            page(stockItems = listOf(stockDto(1.0, 4L)), favoriteRecipes = listOf(favoriteDto(1L)))
        }
        sync.pushThenPull()
        whilePushing { page() }
        sync.pushThenPull()

        val second = pushed.last()
        assertEquals(listOf(4L to true), second.stockItems.orEmpty().map { it.baseSyncVersion to it.deleted })
        assertEquals(listOf(1L to true), second.favoriteRecipes.orEmpty().map { it.baseSyncVersion to it.deleted })
    }

    /** Se creó sin red y se borró mientras subía: aquí ya no está, pero el servidor acaba de guardarla. */
    @Test
    fun `una receta nueva borrada durante la subida no reaparece`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 0L)))
        database.recipeIngredientDao().upsertAll(listOf(
            RecipeIngredientEntity("i-1", "r-1", 1, "Harina", null, null, null, T0, T0, 0L, false)))
        whilePushing {
            recipes.delete(recipe(syncVersion = 0L))
            page(
                recipes = listOf(recipeDto("Tarta", 1L)),
                ingredients = listOf(RecipeIngredientDto("i-1", "r-1", 1, "Harina", null, null, null, T0, T1, 1L, false))
            )
        }
        sync.pushThenPull()
        whilePushing { page() }
        sync.pushThenPull()

        assertEquals(emptyList<RecipeEntity>(), database.recipeDao().observeRecipes(FAMILY_ID).first())
        assertEquals(listOf(1L to true), pushed.last().recipes.map { it.baseSyncVersion to it.deleted })
    }

    /** Se guardó con red mientras subía lo anterior: la respuesta de la subida ya es vieja. */
    @Test
    fun `una respuesta de la subida no pisa una version mas nueva`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing {
            database.stockDao().upsertAll(listOf(stockItem(quantity = 7.0, syncVersion = 5L)))
            page(stockItems = listOf(stockDto(5.0, 4L)))
        }

        sync.pushThenPull()

        val shown = database.stockDao().observeStock(FAMILY_ID).first().single()
        assertEquals(7.0 to 5L, shown.quantity to shown.syncVersion)
    }

    /** Se guardó con red (versión 5) y se volvió a cambiar sin red: la respuesta de la versión 4 no rebaja la base. */
    @Test
    fun `una respuesta vieja no rebaja la version base de un cambio posterior`() = runTest {
        for (deleted in listOf(false, true)) {
            pushed.clear()
            database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
            whilePushing {
                database.stockDao().upsertAll(listOf(stockItem(quantity = 9.0, syncVersion = -5L).copy(deleted = deleted)))
                page(stockItems = listOf(stockDto(5.0, 4L)))
            }
            sync.pushThenPull()
            whilePushing { page() }
            sync.pushThenPull()

            assertEquals(listOf(5L to deleted), pushed.last().stockItems.orEmpty().map { it.baseSyncVersion to it.deleted })
        }
    }

    /** Las marcas de la app anterior no son versiones: ninguna cuenta como posterior a la respuesta. */
    @Test
    fun `una marca de la app anterior no pasa por version posterior`() = runTest {
        for ((mark, expected) in listOf(LEGACY_SYNC_VERSION to 4L, UNRESOLVED_SYNC_VERSION to -4L)) {
            database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
            whilePushing {
                database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = mark)))
                page(stockItems = listOf(stockDto(5.0, 4L)))
            }
            sync.pushThenPull()

            assertEquals(expected, database.stockDao().observeStock(FAMILY_ID).first().single().syncVersion)
        }
    }

    // Un solo favorito por receta

    /** Su versión puede haber cambiado sin saberlo aquí: se crea otro y el servidor lo une al que ya tiene. */
    @Test
    fun `volver a marcar sin red no parte de la version del favorito quitado`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        for (removed in listOf(4L, -4L)) {
            database.openHelper.writableDatabase.execSQL("DELETE FROM favorite_recipes")
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = removed).copy(deleted = true)))

            favorites.toggle("r-1")

            assertEquals(listOf(0L), shownFavorites().map { it.second })
            assertEquals(emptyList<String>(), shownFavorites().map { it.first }.filter { it == "f-1" })
        }
    }

    @Test
    fun `volver a marcar sin red mientras se sube el borrado no se pierde con su respuesta`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = -3L).copy(deleted = true)))
        whilePushing {
            favorites.toggle("r-1")
            page(favoriteRecipes = listOf(favoriteDto(4L).copy(deleted = true)))
        }

        sync.pushThenPull()

        assertEquals(1, shownFavorites().size)
        assertEquals(listOf("r-1"), database.favoriteRecipeDao().findPendingCreate(FAMILY_ID).map { it.recipeId })
    }

    /** Aquí conviven el creado sin red y el que trajo el servidor: quitarlo quita los dos. */
    @Test
    fun `quitar el favorito alcanza a todas sus copias`() = runTest {
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L), favorite(syncVersion = 0L).copy(id = "f-2")))

        favorites.toggle("r-1")

        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        assertEquals(setOf("f-1" to -3L, "f-2" to 0L), database.favoriteRecipeDao().findPendingDelete(FAMILY_ID).map { it.id to it.syncVersion }.toSet())
    }

    /** El servidor no conoce esa receta: responde que descarta su favorito, y aquí no puede quedar en cola. */
    @Test
    fun `borrar una receta que nunca subio no deja pendiente su favorito`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 0L)))
        favorites.toggle("r-1")
        val id = shownFavorites().single().first
        whilePushing { page(favoriteRecipes = listOf(favoriteDto(1L).copy(id = id, deleted = true))) }

        recipes.delete(recipe(syncVersion = 0L))
        sync.pushThenPull()

        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    /**
     * Se quitó antes de que la subida llegara al servidor, y su respuesta se perdió: allí consta como marcado después.
     * También si una descarga anterior no lo trae todavía.
     */
    @Test
    fun `un favorito quitado antes de que llegara su subida no se queda marcado`() = runTest {
        remarkedAndRemovedWhilePushing()
        sync.pullOnce()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(3L).copy(updatedAt = LATER)))

        sync.pullOnce()

        assertEquals(listOf("f-1" to -3L), database.favoriteRecipeDao().findPendingDelete(FAMILY_ID).filter { it.syncVersion != 0L }.map { it.id to it.syncVersion })
    }

    /** La subida solo pudo dejar la versión 3: la 5 es de otra persona, que lo quitó y lo volvió a marcar. */
    @Test
    fun `un favorito que otra persona marca despues de una respuesta perdida se conserva`() = runTest {
        remarkedAndRemovedWhilePushing()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(5L).copy(updatedAt = LATER)))

        sync.pullOnce()

        assertEquals(listOf("f-1" to 5L), database.favoriteRecipeDao().findAllByRecipeId("r-1", FAMILY_ID).map { it.id to it.syncVersion })
    }

    /** Lo mismo con el reloj del móvil adelantado: si se sabe la versión, la hora no cuenta. */
    @Test
    fun `un reloj adelantado no quita el favorito que otra persona volvio a marcar`() = runTest {
        remarkedAndRemovedWhilePushing()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(5L).copy(updatedAt = T1)))

        sync.pullOnce()

        assertEquals(listOf("f-1" to 5L), database.favoriteRecipeDao().findAllByRecipeId("r-1", FAMILY_ID).map { it.id to it.syncVersion })
    }

    /** Y tampoco si antes se marcó y se quitó otra vez, sin llegar a subir. */
    @Test
    fun `una marca anterior sin subir no hace que cuente la hora`() = runTest {
        remarkedAndRemovedWhilePushing(before = { repeat(2) { favorites.toggle("r-1") } })
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(5L).copy(updatedAt = T1)))

        sync.pullOnce()

        assertEquals(listOf("f-1" to 5L), database.favoriteRecipeDao().findAllByRecipeId("r-1", FAMILY_ID).map { it.id to it.syncVersion })
    }

    /** El servidor tiene f-1 quitado en la versión 2; aquí se marca de nuevo y se quita con la subida en camino. */
    private suspend fun remarkedAndRemovedWhilePushing(before: suspend () -> Unit = {}) {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 1L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
        before()
        favorites.toggle("r-1")
        whilePushing {
            favorites.toggle("r-1")
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }
    }

    /** Aquí no se sabía que el servidor lo tuvo quitado, así que no hay versión con la que reconocerlo: decide la hora. */
    @Test
    fun `quitar un favorito que el servidor recupero sin que se supiera lo quita tambien alli`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 1L)))
        favorites.toggle("r-1")
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        favorites.toggle("r-1")
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(3L).copy(updatedAt = T1)))

        sync.pullOnce()

        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        assertEquals(true, "f-1" to -3L in database.favoriteRecipeDao().findPendingDelete(FAMILY_ID).map { it.id to it.syncVersion })
    }

    @Test
    fun `quitar un favorito que nunca subio no quita el de otra receta`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L), recipe(syncVersion = 3L).copy(id = "r-2")))
        repeat(2) { favorites.toggle("r-2") }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(1L)))

        sync.pullOnce()

        assertEquals(listOf("f-1" to 1L), database.favoriteRecipeDao().findAllByRecipeId("r-1", FAMILY_ID).map { it.id to it.syncVersion })
    }

    /** Se marcó aquí y llegó sin que se supiera. Quitarlo no se pierde porque otra cosa choque al subir. */
    @Test
    fun `quitar un favorito creado aqui se conserva tras un conflicto`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L).copy(deleted = true)))
        whilePushing { if (pushed.size == 1) throw FakeRecipeServer.http(409) else page() }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(1L)))

        sync.pushThenPull()

        assertEquals(listOf(Triple("f-1", 1L, true)),
            pushed.last().favoriteRecipes.orEmpty().map { Triple(it.id, it.baseSyncVersion, it.deleted) })
        assertEquals(emptyList<FavoriteRecipeEntity>(), database.favoriteRecipeDao().findAllByRecipeId("r-1", FAMILY_ID))
    }

    /** La versión 1 es la marca de aquí. La 3 es de otra persona, que lo quitó y lo volvió a marcar, diga lo que diga la hora. */
    @Test
    fun `quitar un favorito creado aqui no quita el que otra persona volvio a marcar`() = runTest {
        for (updatedAt in listOf(T1, LATER)) for (pullFirst in listOf(false, true)) {
            pushed.clear()
            database.openHelper.writableDatabase.execSQL("DELETE FROM favorite_recipes")
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L)))
            favorites.toggle("r-1")
            var server = favoriteDto(3L).copy(updatedAt = updatedAt)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
            whilePushing {
                val removed = pushed.last().favoriteRecipes.orEmpty().single()
                if (removed.baseSyncVersion != null && removed.baseSyncVersion != server.syncVersion) throw FakeRecipeServer.http(409)
                server = server.copy(deleted = true, syncVersion = server.syncVersion + 1)
                page(favoriteRecipes = listOf(server))
            }

            if (pullFirst) sync.pullOnce()
            sync.pushThenPull()

            assertEquals(false to 3L, server.deleted to server.syncVersion)
            assertEquals(listOf("f-1" to 3L), shownFavorites())
            assertEquals(false, sync.hasPending())
        }
    }

    /**
     * Otra persona lo había quitado dos veces y aquí solo se conocía la primera. La marca de aquí no llegó: aunque el servidor
     * vaya por delante de lo que se conocía, no la ha quitado nadie y tiene que subir.
     */
    @Test
    fun `una marca que no llego se repite aunque aqui se conociera un favorito viejo`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        // Y otra marca de aquí que el servidor ya había descartado: no dice en qué versión está el favorito
        val discarded = favorite(syncVersion = 1L).copy(id = "f-0", deleted = true)
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true), discarded))
        favorites.toggle("r-1")
        val marked = shownFavorites().single().first
        var server = favoriteDto(4L).copy(deleted = true)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
        whilePushing { throw IOException("no llegó") }
        runCatching { sync.pushThenPull() }
        whilePushing {
            server = favoriteDto(5L)
            page(favoriteRecipes = listOf(server, favoriteDto(1L).copy(id = marked, deleted = true)))
        }

        sync.pushThenPull()

        assertEquals(listOf("f-1" to 5L), shownFavorites())
        assertEquals(listOf(marked, marked), pushed.flatMap { it.favoriteRecipes.orEmpty() }.map { it.id })
        assertEquals(false, sync.hasPending())
    }

    @Test
    fun `una marca que llego y nadie ha tocado no se repite`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
        favorites.toggle("r-1")
        whilePushing {
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(3L)))
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }

        sync.pushThenPull()

        assertEquals("No se envía otra vez", 1, pushed.size)
        assertEquals(listOf("f-1" to 3L), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    @Test
    fun `el favorito de otra receta no da por subida una marca`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
        favorites.toggle("r-1")
        whilePushing { throw IOException("no llegó") }
        runCatching { sync.pushThenPull() }
        val marked = shownFavorites().single().first
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(
            favoriteDto(9L).copy(id = "f-2", recipeId = "r-2"), favoriteDto(9L).copy(id = "f-3", recipeId = "r-3", deleted = true)))

        runCatching { sync.pushThenPull() }

        assertEquals(listOf(marked, marked), pushed.flatMap { it.favoriteRecipes.orEmpty() }.map { it.id })
        assertEquals(marked, shownFavorites().single { it.first != "f-2" }.first)
    }

    /** El servidor guardó la marca con el identificador de aquí, y otra persona la quitó y la volvió a poner. */
    @Test
    fun `una marca guardada con su identificador no se descarta`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 1L).copy(deleted = true)))
        favorites.toggle("r-1")
        val marked = shownFavorites().single().first
        whilePushing {
            // Una sola vez, como en una descarga incremental
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returnsMany
                listOf(page(favoriteRecipes = listOf(favoriteDto(3L).copy(id = marked))), page())
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }
        whilePushing { page() }

        sync.pushThenPull()

        assertEquals(listOf(marked to 3L), shownFavorites())
    }

    @Test
    fun `si otra persona quito una marca guardada con su identificador consta la version del servidor`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 1L).copy(deleted = true)))
        favorites.toggle("r-1")
        val marked = shownFavorites().single().first
        whilePushing {
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(2L).copy(id = marked, deleted = true)))
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }
        whilePushing { page() }

        sync.pushThenPull()

        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        assertEquals(2L, database.favoriteRecipeDao().findRemoved("r-1", FAMILY_ID).single { it.id == marked }.syncVersion)
    }

    /** Marcar por REST lo que ya está marcado también suma una versión: quitarlo después deja justo la que esperaba la marca de aquí. */
    @Test
    fun `una marca que no llego no deshace que otra persona la quite despues con la misma version`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))
        repeat(2) { favorites.toggle("r-1") }
        whilePushing { throw IOException("no llega") }
        assertTrue(runCatching { sync.pushThenPull() }.exceptionOrNull() is IOException)
        val mark = database.favoriteRecipeDao().findPendingCreate(FAMILY_ID).single().id
        assertEquals(5L, database.sentChangeDao().findAll(FAMILY_ID).single { it.id == mark }.resultVersion)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(5L).copy(deleted = true)))
        whilePushing { page() }

        sync.pushThenPull()

        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        assertEquals(emptyList<Any>(), database.favoriteRecipeDao().findPendingCreate(FAMILY_ID))
    }

    /** Otra persona ya la había marcado: no queda nada que subir y, si después la quita, se queda quitada. */
    @Test
    fun `marcar una receta que otra persona ya habia marcado no deshace que luego la quite`() = runTest {
        for (known in listOf(null, 2L)) {
            pushed.clear()
            cursor = T0
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            known?.let { database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = it).copy(deleted = true))) }
            favorites.toggle("r-1")
            val theirs = (known ?: 0L) + 1
            var pulls = 0
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { pulls++; page(favoriteRecipes = listOf(favoriteDto(theirs))) }
            whilePushing { throw IOException("respuesta perdida") }
            runCatching { sync.pushThenPull() }

            assertEquals("se descarga una sola vez", 1, pulls)
            assertEquals(listOf("f-1" to theirs), shownFavorites())
            assertEquals(false, sync.hasPending())

            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(theirs + 1).copy(deleted = true)))
            sync.pushThenPull()

            assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
            assertEquals("no había nada que subir", emptyList<SyncPushRequestDto>(), pushed)
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /** Aunque el servidor la siga teniendo marcada: aquí no se sabe si la retirada llegó a salir. Suben las dos, traiga o no la descarga el favorito. */
    @Test
    fun `volver a marcar sin haber subido la retirada conserva la marca nueva`() = runTest {
        for (pulled in listOf(emptyList(), listOf(favoriteDto(3L)))) {
            pushed.clear()
            cursor = T0
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))
            repeat(2) { favorites.toggle("r-1") }
            val marked = shownFavorites().single().first
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returnsMany listOf(page(favoriteRecipes = pulled), page())
            whilePushing { page(favoriteRecipes = listOf(favoriteDto(5L), favoriteDto(1L).copy(id = marked, deleted = true))) }

            sync.pushThenPull()

            assertEquals(setOf("f-1" to true, marked to false), pushed.single().favoriteRecipes.orEmpty().map { it.id to it.deleted }.toSet())
            assertEquals(listOf("f-1" to 5L), shownFavorites())
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /** La conexión se corta y el servidor acaba de procesar la retirada después de la descarga siguiente, que aún trae el favorito. */
    @Test
    fun `volver a marcar no se pierde si la retirada anterior llega tarde`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))
        favorites.toggle("r-1")
        whilePushing {
            favorites.toggle("r-1")
            throw IOException("conexión cortada")
        }
        runCatching { sync.pushThenPull() }
        var server = favoriteDto(3L)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            page(favoriteRecipes = listOf(server)).also { if (server.syncVersion == 3L) server = favoriteDto(4L).copy(deleted = true) }
        }
        whilePushing {
            val sent = pushed.last().favoriteRecipes.orEmpty()
            if (sent.any { it.id == "f-1" && it.baseSyncVersion != server.syncVersion }) throw FakeRecipeServer.http(409)
            if (sent.any { !it.deleted }) server = favoriteDto(5L)
            page(favoriteRecipes = listOf(server) + sent.filter { !it.deleted }.map { favoriteDto(1L).copy(id = it.id, deleted = true) })
        }

        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("f-1" to 5L), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    /** Las dos marcas esperaban la misma versión: la que llegó es la última, y no la que aquí se quitó antes. */
    @Test
    fun `volver a marcar dos veces con la respuesta perdida no quita la ultima marca`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))
        var server = favoriteDto(3L)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
        repeat(2) { favorites.toggle("r-1") }
        whilePushing { throw IOException("no llegó") }
        runCatching { sync.pushThenPull() }
        repeat(2) { favorites.toggle("r-1") }
        whilePushing {
            server = favoriteDto(5L)
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }
        whilePushing {
            val sent = pushed.last().favoriteRecipes.orEmpty()
            if (sent.any { it.id == "f-1" && it.baseSyncVersion != server.syncVersion }) throw FakeRecipeServer.http(409)
            if (sent.any { it.id == "f-1" && it.deleted }) server = favoriteDto(6L).copy(deleted = true)
            page(favoriteRecipes = listOf(server))
        }

        repeat(2) { sync.pushThenPull() }

        assertEquals(false, server.deleted)
        assertEquals(listOf("f-1" to 5L), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    @Test
    fun `una marca que llego sin respuesta sigue en pantalla aunque se corte la sincronizacion siguiente`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 3L)))
        var server = favoriteDto(3L)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
        repeat(2) { favorites.toggle("r-1") }
        whilePushing {
            server = favoriteDto(5L)
            throw IOException("respuesta perdida")
        }
        runCatching { sync.pushThenPull() }
        whilePushing { throw IOException("sin red") }

        runCatching { sync.pushThenPull() }

        assertEquals(1, shownFavorites().size)
    }

    /**
     * Sea cual sea el momento en que se toque, una marca que no llegó sigue pendiente hasta que sube. Con otra marca ya
     * pendiente, la sincronización descarga antes y pasa por más transacciones.
     */
    @Test
    fun `una marca hecha en cualquier momento de la sincronizacion no se pierde`() = runTest {
        for ((anotherMark, moments) in listOf(false to 2, true to 4)) for (moment in 1..moments) {
            pushed.clear()
            cursor = T0
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L), recipe(syncVersion = 1L).copy(id = "r-2")))
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
            if (anotherMark) favorites.toggle("r-2")
            database.stockDao().upsertAll(listOf(stockItem(quantity = 2.0, syncVersion = -1L)))
            // Aquí no se sabe que otra persona la marcó y la quitó
            var server = favoriteDto(4L).copy(deleted = true)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
            whilePushing { throw IOException("no llegó") }
            var transactions = 0
            beforeTransaction = { if (++transactions == moment) favorites.toggle("r-1") }
            runCatching { sync.pushThenPull() }
            beforeTransaction = {}
            assertTrue("se toca dentro de la sincronización", transactions >= moment)
            if (moment == moments) assertEquals("no hay más momentos", moments, transactions)
            whilePushing {
                val marks = pushed.last().favoriteRecipes.orEmpty()
                if (marks.any { it.recipeId == "r-1" }) server = favoriteDto(5L)
                page(favoriteRecipes = listOf(server) + marks.map {
                    if (it.recipeId == "r-1") favoriteDto(1L).copy(id = it.id, deleted = true) else favoriteDto(1L).copy(id = it.id, recipeId = "r-2")
                }, stockItems = listOf(stockDto(2.0, 2L)))
            }

            repeat(2) { sync.pushThenPull() }

            val shown = database.favoriteRecipeDao().observeFavorites(FAMILY_ID).first().map { it.recipeId to it.syncVersion }.toSet()
            assertEquals("tocada antes de la transacción $moment", setOfNotNull("r-1" to 5L, ("r-2" to 1L).takeIf { anotherMark }), shown)
            assertEquals(false, sync.hasPending())
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /**
     * La respuesta ya dice que está marcada, con el favorito que hubiera o con el creado aquí: la marca hecha entretanto no
     * queda esperando, aunque falle la descarga siguiente.
     */
    @Test
    fun `quitar y volver a marcar durante la subida no deshace que otra persona la quite despues`() = runTest {
        for (known in listOf(true, false)) {
            pushed.clear()
            cursor = T0
            database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
            if (known) database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
            favorites.toggle("r-1")
            val first = shownFavorites().single().first
            val onServer = if (known) favoriteDto(3L) else favoriteDto(1L).copy(id = first)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page() andThenThrows IOException("sin red")
            whilePushing {
                repeat(2) { favorites.toggle("r-1") }
                page(favoriteRecipes = listOf(onServer) + listOfNotNull(favoriteDto(1L).copy(id = first, deleted = true).takeIf { known }))
            }
            runCatching { sync.pushThenPull() }

            assertEquals(listOf(onServer.id to onServer.syncVersion), shownFavorites())

            val removed = onServer.copy(deleted = true, syncVersion = onServer.syncVersion + 1)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(removed))
            whilePushing { page(favoriteRecipes = listOf(onServer.copy(syncVersion = onServer.syncVersion + 2))) }
            repeat(2) { sync.pushThenPull() }

            assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
            assertEquals("solo sube la primera marca", 1, pushed.count { batch -> batch.favoriteRecipes.orEmpty().any { !it.deleted } })
            withContext(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    /** La marca llegó y otra persona quitó el favorito. Si aquí se quita y se vuelve a marcar sabiéndolo, es otra marca. */
    @Test
    fun `una marca nueva sube aunque otra persona quitara la anterior`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
        favorites.toggle("r-1")
        whilePushing { throw IOException("respuesta perdida") }
        runCatching { sync.pushThenPull() }
        repeat(2) { favorites.toggle("r-1") }
        val marked = shownFavorites().single().first
        var server = favoriteDto(4L).copy(deleted = true)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { page(favoriteRecipes = listOf(server)) }
        whilePushing {
            server = favoriteDto(5L)
            page(favoriteRecipes = listOf(server, favoriteDto(1L).copy(id = marked, deleted = true)))
        }

        sync.pushThenPull()

        assertEquals(listOf("f-1" to 5L), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    /** Quien lo marcó después de que aquí se quitara no lo quitó nadie: se queda. */
    @Test
    fun `quitar un favorito que nunca subio no quita el que otra persona marco despues`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(syncVersion = 3L)))
        repeat(2) { favorites.toggle("r-1") }
        whilePushing { page() }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(favoriteRecipes = listOf(favoriteDto(1L).copy(updatedAt = "2099-01-01T00:00:00Z")))

        sync.pushThenPull()

        assertEquals(listOf("f-1" to 1L), shownFavorites())
        assertEquals(false, sync.hasPending())
    }

    /** El servidor ya tenía el favorito con otro identificador, conocido aquí o no: responde con el suyo. */
    @Test
    fun `el favorito que el servidor ya tenia sustituye al creado aqui`() = runTest {
        for (known in listOf(false, true)) {
            pushed.clear()
            database.openHelper.writableDatabase.execSQL("DELETE FROM favorite_recipes")
            if (known) database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 2L).copy(deleted = true)))
            database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L).copy(id = "f-2")))
            whilePushing { page(favoriteRecipes = listOf(favoriteDto(3L), favoriteDto(1L).copy(id = "f-2", deleted = true))) }

            repeat(2) { sync.pushThenPull() }

            assertEquals(listOf("f-1" to 3L), shownFavorites())
            assertEquals(1, pushed.size)
        }
    }

    @Test
    fun `el favorito quitado durante la subida no vuelve con el identificador del servidor`() = runTest {
        database.favoriteRecipeDao().upsertAll(listOf(favorite(syncVersion = 0L).copy(id = "f-2")))
        whilePushing {
            favorites.toggle("r-1")
            page(favoriteRecipes = listOf(favoriteDto(3L), favoriteDto(1L).copy(id = "f-2", deleted = true)))
        }
        sync.pushThenPull()
        assertEquals(emptyList<Pair<String, Long>>(), shownFavorites())
        whilePushing { page() }
        sync.pushThenPull()

        assertEquals(
            listOf(Triple("f-1", 3L, true)),
            pushed.last().favoriteRecipes.orEmpty().map { Triple(it.id, it.baseSyncVersion, it.deleted) }
        )
    }

    /** Sin cambios entretanto, lo subido queda sincronizado y no se repite. */
    @Test
    fun `lo que no cambio durante la subida queda al dia`() = runTest {
        database.stockDao().upsertAll(listOf(stockItem(quantity = 5.0, syncVersion = -3L)))
        whilePushing { page(stockItems = listOf(stockDto(5.0, 4L))) }

        repeat(2) { sync.pushThenPull() }

        assertEquals(1, pushed.size)
        assertEquals(4L, database.stockDao().observeStock(FAMILY_ID).first().single().syncVersion)
    }

    private suspend fun shownFavorites() =
        database.favoriteRecipeDao().observeFavorites(FAMILY_ID).first().map { it.id to it.syncVersion }

    private suspend fun editStock(item: StockItemEntity, quantity: Double) =
        stock.update(item, "Leche", quantity, null, null, null, null)

    /** La descarga completa tiene dos páginas; [action] ocurre cuando la primera ya está guardada. */
    private fun duringTheFullPull(first: SyncPullDto, action: suspend () -> Unit) {
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns first.copy(hasMore = true, nextSince = "p-2")
        coEvery { api.pullSync(FAMILY_ID, "p-2", any()) } coAnswers {
            action()
            page()
        }
    }

    private fun whilePushing(respond: suspend () -> SyncPullDto) {
        coEvery { api.pushSync(FAMILY_ID, capture(pushed)) } coAnswers { respond() }
    }

    private fun stockItem(quantity: Double = 1.0, syncVersion: Long) =
        StockItemEntity("s-1", FAMILY_ID, "Leche", quantity, null, null, null, null, T0, T0, syncVersion, false)

    private fun stockDto(quantity: Double, syncVersion: Long, updatedAt: String = T1, deleted: Boolean = false) =
        StockItemDto("s-1", FAMILY_ID, "Leche", quantity, null, null, null, null, T0, updatedAt, syncVersion, deleted)

    private fun recipe(title: String = "Tarta", syncVersion: Long) =
        RecipeEntity("r-1", FAMILY_ID, title, null, null, null, null, null, T0, T0, syncVersion, false)

    private fun recipeDto(title: String, syncVersion: Long) =
        RecipeDto("r-1", FAMILY_ID, title, null, null, null, null, null, T0, T1, syncVersion, false)

    private fun note(body: String = "Texto", syncVersion: Long) =
        FamilyNoteEntity("n-1", FAMILY_ID, null, null, "Nota", body, false, T0, T0, syncVersion, false)

    private fun noteDto(body: String, syncVersion: Long) =
        FamilyNoteDto("n-1", FAMILY_ID, null, null, "Nota", body, false, T0, T1, syncVersion, false)

    private fun favorite(syncVersion: Long) =
        FavoriteRecipeEntity("f-1", FAMILY_ID, "r-1", null, T0, T0, syncVersion, false)

    private fun favoriteDto(syncVersion: Long) =
        FavoriteRecipeDto("f-1", FAMILY_ID, "r-1", null, T0, T1, syncVersion, false)

    private fun page(
        recipes: List<RecipeDto> = emptyList(),
        ingredients: List<RecipeIngredientDto> = emptyList(),
        stockItems: List<StockItemDto> = emptyList(),
        favoriteRecipes: List<FavoriteRecipeDto> = emptyList(),
        familyNotes: List<FamilyNoteDto> = emptyList()
    ) = SyncPullDto(
        serverTime = T2, recipes = recipes, ingredients = ingredients, steps = emptyList(), stockItems = stockItems,
        menuItems = null, shoppingLists = null, shoppingListItems = null, favoriteRecipes = favoriteRecipes,
        familyNotes = familyNotes, recipePhotos = null, hasMore = false, nextSince = null
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val T0 = "2026-12-20T10:00:00Z"
        const val T1 = "2026-12-21T10:00:00Z"
        const val LATER = "2099-01-01T00:00:00Z"
        const val T2 = "2026-12-22T10:00:00Z"
    }
}
