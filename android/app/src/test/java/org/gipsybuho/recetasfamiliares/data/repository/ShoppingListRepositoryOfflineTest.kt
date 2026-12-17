package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.CreateShoppingListItemRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Convención offline: syncVersion > 0 sincronizado, 0 creado sin red, < 0 editado o borrado sin red. */
class ShoppingListRepositoryOfflineTest {

    private val api = mockk<RecetasApi>()
    private val database = mockk<RecetasDatabase>()
    private val sessionStore = mockk<SessionStore>()
    private val listDao = mockk<ShoppingListDao>()
    private val itemDao = mockk<ShoppingListItemDao>()

    private lateinit var repository: ShoppingListRepository

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { database.shoppingListDao() } returns listDao
        every { database.shoppingListItemDao() } returns itemDao
        every { listDao.observeShoppingLists(any()) } returns emptyFlow()
        coEvery { listDao.upsertAll(any()) } just Runs
        coEvery { listDao.deleteById(any()) } just Runs
        coEvery { itemDao.upsertAll(any()) } just Runs
        coEvery { itemDao.deleteById(any()) } just Runs
        coEvery { itemDao.deleteByListId(any()) } just Runs
        coEvery { itemDao.belongsToFamily(any(), FAMILY_ID) } returns true
        coEvery { itemDao.maxPosition(any()) } returns null
        repository = ShoppingListRepository(api, database, sessionStore)
    }

    @Test
    fun `createList offline guarda con syncVersion 0 y nombre recortado`() = runTest {
        coEvery { api.createShoppingList(any(), any()) } throws IOException("sin red")
        val saved = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(saved)) } just Runs

        val id = repository.createList("  Compra del 17 de diciembre ")

        val list = saved.captured.single()
        assertEquals(id, list.id)
        assertEquals("Compra del 17 de diciembre", list.name)
        assertEquals(0L, list.syncVersion)
        assertEquals(FAMILY_ID, list.familyId)
    }

    @Test
    fun `createList con nombre en blanco o de 181 caracteres no guarda ni llama a la api`() = runTest {
        assertNull(repository.createList("   "))
        assertNull(repository.createList("x".repeat(181)))

        coVerify(exactly = 0) { api.createShoppingList(any(), any()) }
        coVerify(exactly = 0) { listDao.upsertAll(any()) }
    }

    @Test
    fun `addItem online usa posicion maxima mas uno`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 2L)
        coEvery { itemDao.maxPosition(LIST_ID) } returns 3
        val request = slot<CreateShoppingListItemRequestDto>()
        coEvery { api.createShoppingListItem(FAMILY_ID, LIST_ID, capture(request)) } returns itemDto("n1", position = 4)

        assertTrue(repository.addItem(LIST_ID, " Leche ", 6.0, "bricks", "desnatada"))

        assertEquals(4, request.captured.position)
        assertEquals("Leche", request.captured.name)
        assertEquals("desnatada", request.captured.note)
    }

    @Test
    fun `addItem offline guarda con syncVersion 0`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 2L)
        coEvery { api.createShoppingListItem(any(), any(), any()) } throws IOException("sin red")
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.addItem(LIST_ID, "Pan", null, null, null))

        val item = saved.captured.single()
        assertEquals(0L, item.syncVersion)
        assertEquals(1, item.position)
        assertEquals(LIST_ID, item.shoppingListId)
    }

    @Test
    fun `addItem en una lista aun no subida guarda en local sin llamar a la api`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 0L)

        assertTrue(repository.addItem(LIST_ID, "Pan", null, null, null))

        coVerify(exactly = 0) { api.createShoppingListItem(any(), any(), any()) }
        coVerify { itemDao.upsertAll(match { it.single().syncVersion == 0L }) }
    }

    @Test
    fun `addItem con nota de 256 o unidad de 41 caracteres no guarda nada`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 2L)

        assertFalse(repository.addItem(LIST_ID, "Pan", null, null, "n".repeat(256)))
        assertFalse(repository.addItem(LIST_ID, "Pan", null, "u".repeat(41), null))
        assertFalse(repository.addItem(LIST_ID, "Pan", -1.0, null, null))

        coVerify(exactly = 0) { api.createShoppingListItem(any(), any(), any()) }
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
    }

    @Test
    fun `updateItem offline marca dirty conservando la version base`() = runTest {
        coEvery { api.updateShoppingListItem(any(), any(), any(), any()) } throws IOException("sin red")
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.updateItem(item("i1", syncVersion = 5L), "Leche", 2.0, "l", "entera"))

        assertEquals(-5L, saved.captured.single().syncVersion)
        assertEquals("entera", saved.captured.single().note)
    }

    @Test
    fun `deleteItem con syncVersion 0 borra en local sin red`() = runTest {
        repository.deleteItem(item("i1", syncVersion = 0L))

        coVerify { itemDao.deleteById("i1") }
        coVerify(exactly = 0) { api.deleteShoppingListItem(any(), any(), any()) }
    }

    @Test
    fun `deleteItem sincronizado offline marca deleted y dirty`() = runTest {
        coEvery { api.deleteShoppingListItem(any(), any(), any()) } throws IOException("sin red")
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        repository.deleteItem(item("i1", syncVersion = 4L))

        assertTrue(saved.captured.single().deleted)
        assertEquals(-4L, saved.captured.single().syncVersion)
    }

    @Test
    fun `deleteList creada offline borra la lista y sus productos en local sin red`() = runTest {
        repository.deleteList(list(syncVersion = 0L))

        coVerify { itemDao.deleteByListId(LIST_ID) }
        coVerify { listDao.deleteById(LIST_ID) }
        coVerify(exactly = 0) { api.deleteShoppingList(any(), any()) }
    }

    /**
     * Sin red no se tocan los productos sincronizados: si el servidor rechaza el borrado, la lista
     * vuelve entera. Las colas excluyen los productos de listas borradas, así que no dan 409.
     */
    @Test
    fun `deleteList sincronizada offline deja pendiente solo la lista y no toca sus productos`() = runTest {
        coEvery { api.deleteShoppingList(any(), any()) } throws IOException("sin red")
        coEvery { itemDao.findByList(LIST_ID) } returns listOf(
            item("i1", syncVersion = 3L), item("i2", syncVersion = 0L), item("i3", syncVersion = -4L)
        )
        val lists = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(lists)) } just Runs

        repository.deleteList(list(syncVersion = 7L))

        assertTrue(lists.captured.single().deleted)
        assertEquals(-7L, lists.captured.single().syncVersion)
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
        coVerify { itemDao.deleteById("i2") }
    }

    /** Con el borrado confirmado no queda nada pendiente: ni la lista ni un producto editado sin red. */
    @Test
    fun `deleteList con red deja la lista y sus productos borrados sin pendientes`() = runTest {
        coEvery { api.deleteShoppingList(any(), any()) } just Runs
        coEvery { itemDao.findByList(LIST_ID) } returns listOf(item("i1", syncVersion = 3L), item("i3", syncVersion = -4L))
        val lists = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(lists)) } just Runs
        val items = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(items)) } just Runs

        repository.deleteList(list(syncVersion = -7L))

        assertEquals(7L, lists.captured.single().syncVersion)
        assertTrue(items.captured.all { it.deleted && it.syncVersion > 0 })
    }

    @Test
    fun `deleteItem con red no deja pendiente un producto editado sin red`() = runTest {
        coEvery { api.deleteShoppingListItem(any(), any(), any()) } just Runs
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        repository.deleteItem(item("i1", syncVersion = -4L))

        assertTrue(saved.captured.single().deleted)
        assertEquals(4L, saved.captured.single().syncVersion)
    }

    /** El servidor aún no conoce un producto creado sin red: marcarlo se queda en local hasta el push. */
    @Test
    fun `checkItem de un producto sin subir solo cambia en local`() = runTest {
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        repository.checkItem(item("i1", syncVersion = 0L), true)

        assertTrue(saved.captured.single().checked)
        assertEquals(0L, saved.captured.single().syncVersion)
        coVerify(exactly = 0) { api.updateShoppingListItem(any(), any(), any(), any()) }
    }

    /** numeric(10,3): lo que al redondear a tres decimales pasa de 9.999.999,999 no cabe. */
    @Test
    fun `la cantidad se valida tras redondear a tres decimales`() {
        assertTrue(validItemFields(null, null, 9_999_999.999))
        assertFalse(validItemFields(null, null, 9_999_999.9996))
    }

    @Test
    fun `un rechazo del servidor no se guarda como pendiente y se avisa`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 2L)
        coEvery { api.createShoppingList(any(), any()) } throws forbidden()
        coEvery { api.createShoppingListItem(any(), any(), any()) } throws forbidden()

        assertTrue(runCatching { repository.createList("Semana") }.exceptionOrNull() is retrofit2.HttpException)
        assertTrue(runCatching { repository.addItem(LIST_ID, "Pan", null, null, null) }.exceptionOrNull() is retrofit2.HttpException)
        coEvery { api.updateShoppingListItem(any(), any(), any(), any()) } throws forbidden()
        assertTrue(runCatching { repository.checkItem(item("i1", syncVersion = 3L), true) }.exceptionOrNull() is retrofit2.HttpException)

        coVerify(exactly = 0) { listDao.upsertAll(any()) }
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
    }

    @Test
    fun `una cantidad que no cabe en el servidor no se guarda`() = runTest {
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns list(syncVersion = 2L)

        assertFalse(repository.addItem(LIST_ID, "Arroz", 10_000_000.0, null, null))

        coVerify(exactly = 0) { api.createShoppingListItem(any(), any(), any()) }
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
    }

    private fun forbidden() = retrofit2.HttpException(
        retrofit2.Response.error<Any>(403, okhttp3.ResponseBody.Companion.run { "{}".toResponseBody(null) })
    )

    @Test
    fun `operaciones sobre una lista de otra familia no hacen nada`() = runTest {
        val ajena = list(syncVersion = 2L).copy(familyId = "otra")
        coEvery { listDao.findByIdForFamily(LIST_ID, FAMILY_ID) } returns null

        assertFalse(repository.renameList(ajena, "Nombre"))
        repository.deleteList(ajena)
        assertFalse(repository.addItem(LIST_ID, "Pan", null, null, null))

        coVerify(exactly = 0) { listDao.upsertAll(any()) }
        coVerify(exactly = 0) { listDao.deleteById(any()) }
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
    }

    @Test
    fun `createList online devuelve el id del servidor`() = runTest {
        coEvery { api.createShoppingList(FAMILY_ID, any()) } returns
            org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto(
                "srv", FAMILY_ID, "Semana", null, null, null, false, "t", "t", 1L, false
            )

        assertNotNull(repository.createList("Semana"))
        assertEquals("srv", repository.createList("Semana"))
    }

    private fun list(syncVersion: Long) =
        ShoppingListEntity(LIST_ID, FAMILY_ID, "Semana", null, null, null, false, "t", "t", syncVersion, false)

    private fun item(id: String, syncVersion: Long) =
        ShoppingListItemEntity(id, LIST_ID, 1, "Leche", 1.0, "l", false, null, "t", "t", syncVersion, false)

    private fun itemDto(id: String, position: Int) =
        ShoppingListItemDto(id, LIST_ID, position, "Leche", 6.0, "bricks", false, "desnatada", "t", "t", 1L, false)

    private companion object {
        const val FAMILY_ID = "familia-1"
        const val LIST_ID = "lista-1"
    }
}
