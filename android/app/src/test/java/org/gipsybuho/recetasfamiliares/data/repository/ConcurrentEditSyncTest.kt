package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FavoriteRecipeDto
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
    private val sessionStore = mockk<SessionStore>()
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var stock: StockRepository
    private lateinit var recipes: RecipeRepository
    private lateinit var notes: FamilyNoteRepository
    private lateinit var favorites: FavoriteRepository
    private var cursor: String? = T0
    private val pushed = mutableListOf<SyncPushRequestDto>()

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
        sync = SyncRepository(api, database, sessionStore, transactor)
        stock = StockRepository(api, database.stockDao(), sessionStore, transactor)
        recipes = RecipeRepository(api, database, sessionStore, transactor)
        notes = FamilyNoteRepository(api, database, sessionStore, transactor)
        favorites = FavoriteRepository(database, sessionStore, transactor)
        coEvery { api.createStockItem(any(), any()) } throws IOException("sin red")
        coEvery { api.updateStockItem(any(), any(), any()) } throws IOException("sin red")
        coEvery { api.updateNote(any(), any(), any()) } throws IOException("sin red")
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
        val shopping = ShoppingListRepository(database, sessionStore, RoomTransactor(database))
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

    /** Otro lo borró mientras la ficha seguía abierta: guardar no lo devuelve. */
    @Test
    fun `editar algo que ya consta como borrado no lo recupera`() = runTest {
        val onScreen = stockItem(syncVersion = 3L)
        database.stockDao().upsertAll(listOf(onScreen.copy(deleted = true, syncVersion = 4L)))

        editStock(onScreen, 7.0)

        assertEquals(emptyList<String>(), database.stockDao().findPendingIds(FAMILY_ID))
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
            coEvery { api.updateStockItem(any(), any(), any()) } returns stockDto(7.0, 5L)
            editStock(stockItem(syncVersion = -3L), 7.0)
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
        const val T2 = "2026-12-22T10:00:00Z"
    }
}
