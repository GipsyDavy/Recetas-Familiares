package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemDao
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Toda escritura va primero a Room y la sube la sincronización, con el id generado aquí: un corte
 * de red tras guardar en el servidor no puede duplicar nada. Convención: syncVersion > 0
 * sincronizado, 0 creado en local y sin subir, < 0 editado o borrado sin subir.
 */
class ShoppingListRepositoryOfflineTest {

    private val database = mockk<RecetasDatabase>()
    private val sessionStore = mockk<SessionStore>()
    private val listDao = mockk<ShoppingListDao>()
    private val itemDao = mockk<ShoppingListItemDao>()
    private val transactor = RecordingTransactor()

    private lateinit var repository: ShoppingListRepository

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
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
        coEvery { itemDao.findByList(any()) } returns emptyList()
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(syncVersion = 2L))
        repository = ShoppingListRepository(database, sessionStore, transactor, mockk())
    }

    @Test
    fun `createList guarda en local con id propio, syncVersion 0 y nombre recortado`() = runTest {
        val saved = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(saved)) } just Runs

        val id = repository.createList("  Compra del 17 de diciembre ")

        val list = saved.captured.single()
        assertNotNull(id)
        assertEquals(id, list.id)
        assertTrue(UUID_V4.matches(list.id))
        assertEquals("Compra del 17 de diciembre", list.name)
        assertEquals(0L, list.syncVersion)
        assertEquals(FAMILY_ID, list.familyId)
    }

    @Test
    fun `createList con nombre en blanco o de 181 caracteres no guarda`() = runTest {
        assertNull(repository.createList("   "))
        assertNull(repository.createList("x".repeat(181)))

        coVerify(exactly = 0) { listDao.upsertAll(any()) }
    }

    @Test
    fun `addItem guarda en local en la posicion maxima mas uno`() = runTest {
        coEvery { itemDao.maxPosition(LIST_ID) } returns 3
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.addItem(LIST_ID, " Leche ", 6.0, "bricks", " desnatada "))

        val item = saved.captured.single()
        assertEquals(4, item.position)
        assertEquals("Leche", item.name)
        assertEquals("desnatada", item.note)
        assertEquals(0L, item.syncVersion)
        assertTrue(UUID_V4.matches(item.id))
    }

    @Test
    fun `restoreItem devuelve el producto quitado con su marca y su posicion bajo un id nuevo`() = runTest {
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs
        val removed = ShoppingListItemEntity(
            "old-id", LIST_ID, 2, "Pan", 1.0, "barra", true, "integral", "t0", "t1", -3L, true
        )

        assertTrue(repository.restoreItem(removed))

        val restored = saved.captured.single()
        assertTrue(UUID_V4.matches(restored.id))
        assertEquals(LIST_ID, restored.shoppingListId)
        assertEquals(2, restored.position)
        assertEquals("Pan", restored.name)
        assertEquals(1.0, restored.quantity!!, 0.0)
        assertEquals("barra", restored.unit)
        assertTrue(restored.checked)
        assertEquals("integral", restored.note)
        assertEquals(0L, restored.syncVersion)
        assertFalse(restored.deleted)
    }
    @Test
    fun `addItem con nota de 256, unidad de 41, cantidad negativa o que no cabe no guarda`() = runTest {
        assertFalse(repository.addItem(LIST_ID, "Pan", null, null, "n".repeat(256)))
        assertFalse(repository.addItem(LIST_ID, "Pan", null, "u".repeat(41), null))
        assertFalse(repository.addItem(LIST_ID, "Pan", -1.0, null, null))
        assertFalse(repository.addItem(LIST_ID, "Arroz", 10_000_000.0, null, null))

        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
    }

    /** numeric(10,3): lo que al redondear a tres decimales pasa de 9.999.999,999 no cabe. */
    @Test
    fun `la cantidad se valida tras redondear a tres decimales`() {
        assertTrue(validItemFields(null, null, 9_999_999.999))
        assertFalse(validItemFields(null, null, 9_999_999.9996))
    }

    /** La copia que tiene la pantalla puede ser vieja: la sincronización pudo subirla entretanto. */
    @Test
    fun `renameList parte de la fila actual y no de la copia de la pantalla`() = runTest {
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(syncVersion = 3L))
        val saved = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.renameList(list(syncVersion = 0L), " Fiesta "))

        assertEquals("Fiesta", saved.captured.single().name)
        assertEquals(-3L, saved.captured.single().syncVersion)
    }

    @Test
    fun `updateItem parte de la fila actual y la deja pendiente con su version base`() = runTest {
        coEvery { itemDao.findByIds(listOf("i1")) } returns listOf(item("i1", syncVersion = 5L))
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.updateItem(item("i1", syncVersion = 0L), "Leche", 2.0, "l", "entera"))

        assertEquals(-5L, saved.captured.single().syncVersion)
        assertEquals("entera", saved.captured.single().note)
    }

    @Test
    fun `checkItem marca sobre la fila actual`() = runTest {
        coEvery { itemDao.findByIds(listOf("i1")) } returns listOf(item("i1", syncVersion = 4L))
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.checkItem(item("i1", syncVersion = 4L), true))

        assertTrue(saved.captured.single().checked)
        assertEquals(-4L, saved.captured.single().syncVersion)
    }

    /** Pudo llegar al servidor con la respuesta perdida: el borrado queda pendiente, sin versión base. */
    @Test
    fun `deleteItem de un producto sin confirmar queda como borrado pendiente sin version base`() = runTest {
        coEvery { itemDao.findByIds(listOf("i1")) } returns listOf(item("i1", syncVersion = 0L))
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.deleteItem(item("i1", syncVersion = 0L)))

        assertTrue(saved.captured.single().deleted)
        assertEquals(0L, saved.captured.single().syncVersion)
        coVerify(exactly = 0) { itemDao.deleteById(any()) }
    }

    @Test
    fun `deleteItem de un producto sincronizado queda como borrado pendiente`() = runTest {
        coEvery { itemDao.findByIds(listOf("i1")) } returns listOf(item("i1", syncVersion = 4L))
        val saved = slot<List<ShoppingListItemEntity>>()
        coEvery { itemDao.upsertAll(capture(saved)) } just Runs

        assertTrue(repository.deleteItem(item("i1", syncVersion = 4L)))

        assertTrue(saved.captured.single().deleted)
        assertEquals(-4L, saved.captured.single().syncVersion)
    }

    @Test
    fun `deleteList de una lista sin confirmar queda como borrado pendiente sin version base`() = runTest {
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(syncVersion = 0L))
        val lists = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(lists)) } just Runs

        assertTrue(repository.deleteList(list(syncVersion = 0L)))

        assertTrue(lists.captured.single().deleted)
        assertEquals(0L, lists.captured.single().syncVersion)
        coVerify(exactly = 0) { listDao.deleteById(any()) }
        coVerify(exactly = 0) { itemDao.deleteByListId(any()) }
    }

    /**
     * Los productos esperan a que el servidor confirme el borrado: si lo rechaza, la lista vuelve
     * entera. Mientras, las colas no suben productos de listas borradas.
     */
    @Test
    fun `deleteList de una lista sincronizada deja pendiente solo la lista`() = runTest {
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(syncVersion = 7L))
        coEvery { itemDao.findByList(LIST_ID) } returns listOf(item("i1", 3L), item("i2", 0L))
        val lists = slot<List<ShoppingListEntity>>()
        coEvery { listDao.upsertAll(capture(lists)) } just Runs

        assertTrue(repository.deleteList(list(syncVersion = 7L)))

        assertTrue(lists.captured.single().deleted)
        assertEquals(-7L, lists.captured.single().syncVersion)
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
        coVerify(exactly = 0) { itemDao.deleteById(any()) }
        coVerify(exactly = 0) { itemDao.deleteByListId(any()) }
    }

    /** Una sincronización que escribe entre la lectura y la escritura no puede perderse. */
    @Test
    fun `cada escritura lee y guarda dentro de la misma transaccion`() = runTest {
        val seen = mutableListOf<Boolean>()
        coEvery { listDao.findByIds(listOf(LIST_ID)) } answers { seen += transactor.inTransaction; listOf(list(2L)) }
        coEvery { listDao.upsertAll(any()) } answers { seen += transactor.inTransaction }
        coEvery { itemDao.findByIds(listOf("i1")) } answers { seen += transactor.inTransaction; listOf(item("i1", 4L)) }
        coEvery { itemDao.upsertAll(any()) } answers { seen += transactor.inTransaction }

        repository.renameList(list(2L), "Fiesta")
        repository.checkItem(item("i1", 4L), true)
        repository.addItem(LIST_ID, "Pan", null, null, null)

        assertTrue(seen.isNotEmpty())
        assertTrue(seen.all { it })
    }

    @Test
    fun `operaciones sobre una lista de otra familia o borrada no hacen nada`() = runTest {
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(2L).copy(familyId = "otra"))
        coEvery { itemDao.belongsToFamily("i1", FAMILY_ID) } returns false
        coEvery { itemDao.findByIds(listOf("i1")) } returns listOf(item("i1", 4L))

        assertFalse(repository.renameList(list(2L), "Nombre"))
        assertFalse(repository.deleteList(list(2L)))
        assertFalse(repository.addItem(LIST_ID, "Pan", null, null, null))
        assertFalse(repository.checkItem(item("i1", 4L), true))
        assertFalse(repository.deleteItem(item("i1", 4L)))
        assertFalse(repository.restoreItem(item("i1", 4L)))
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(2L).copy(deleted = true))
        assertFalse(repository.addItem(LIST_ID, "Pan", null, null, null))
        assertFalse(repository.restoreItem(item("i1", 4L)))
        coEvery { listDao.findByIds(listOf(LIST_ID)) } returns listOf(list(2L))
        assertFalse(repository.restoreItem(item("i1", 4L).copy(quantity = -1.0)))

        coVerify(exactly = 0) { listDao.upsertAll(any()) }
        coVerify(exactly = 0) { listDao.deleteById(any()) }
        coVerify(exactly = 0) { itemDao.upsertAll(any()) }
        coVerify(exactly = 0) { itemDao.deleteById(any()) }
    }

    private fun list(syncVersion: Long) =
        ShoppingListEntity(LIST_ID, FAMILY_ID, "Semana", null, null, null, false, "t", "t", syncVersion, false)

    private fun item(id: String, syncVersion: Long) =
        ShoppingListItemEntity(id, LIST_ID, 1, "Leche", 1.0, "l", false, null, "t", "t", syncVersion, false)

    private companion object {
        const val FAMILY_ID = "familia-1"
        const val LIST_ID = "lista-1"
        val UUID_V4 = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    }
}
