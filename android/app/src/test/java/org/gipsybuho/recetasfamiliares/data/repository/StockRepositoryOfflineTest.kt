package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.Called
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.StockDao
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Convencion offline (COD-3):
 *  - syncVersion > 0  -> sincronizada (version del servidor).
 *  - syncVersion = 0  -> creada offline, aun sin servidor.
 *  - syncVersion < 0  -> editada/borrada offline; el absoluto conserva la version base.
 */
class StockRepositoryOfflineTest {

    private val api = mockk<RecetasApi>()
    private val stockDao = mockk<StockDao>()
    private val sessionStore = mockk<SessionStore>()

    private lateinit var repository: StockRepository

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { stockDao.observeStock(FAMILY_ID) } returns emptyFlow()
        coEvery { stockDao.upsertAll(any()) } just Runs
        val database = mockk<org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase>()
        every { database.stockDao() } returns stockDao
        repository = StockRepository(api, database, sessionStore, PassThroughTransactor)
    }

    @Test
    fun `create offline guarda localmente con syncVersion 0`() = runTest {
        val saved = slot<List<StockItemEntity>>()
        coEvery { stockDao.upsertAll(capture(saved)) } just Runs

        repository.create("Harina", 1.0, "kg", null, null, null, OWNER)

        val item = saved.captured.single()
        assertEquals(0L, item.syncVersion)
        assertEquals("Harina", item.name)
        assertEquals(false, item.deleted)
    }

    @Test
    fun `update offline marca dirty conservando la version base del servidor`() = runTest {
        val saved = slot<List<StockItemEntity>>()
        coEvery { stockDao.upsertAll(capture(saved)) } just Runs

        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 5L))
        repository.update(stockItem("s1", syncVersion = 5L), "Sal", 2.0, "kg", null, null, null)

        assertEquals(-5L, saved.captured.single().syncVersion)
        assertEquals("Sal", saved.captured.single().name)
    }

    @Test
    fun `update offline repetido mantiene la version dirty existente`() = runTest {
        val saved = slot<List<StockItemEntity>>()
        coEvery { stockDao.upsertAll(capture(saved)) } just Runs

        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = -5L))
        repository.update(stockItem("s1", syncVersion = -5L), "Sal", 2.0, "kg", null, null, null)

        assertEquals(-5L, saved.captured.single().syncVersion)
    }

    /** Pudo llegar al servidor con la respuesta perdida: el borrado también se sube. */
    @Test
    fun `delete de item sin confirmar queda como borrado pendiente`() = runTest {
        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 0L))
        val saved = slot<List<StockItemEntity>>()
        coEvery { stockDao.upsertAll(capture(saved)) } just Runs

        repository.delete(stockItem("s1", syncVersion = 0L))

        assertEquals(true to 0L, saved.captured.single().let { it.deleted to it.syncVersion })
    }

    @Test
    fun `delete offline marca deleted con version dirty`() = runTest {
        val saved = slot<List<StockItemEntity>>()
        coEvery { stockDao.upsertAll(capture(saved)) } just Runs

        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 4L))
        repository.delete(stockItem("s1", syncVersion = 4L))

        val item = saved.captured.single()
        assertTrue(item.deleted)
        assertEquals(-4L, item.syncVersion)
    }

    /** Una edición enviada aparte, sin versión, perdía lo que se cambiara o borrara mientras contestaba el servidor. */
    @Test
    fun `crear y editar no llaman al servidor`() = runTest {
        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 5L))

        repository.create("Harina", 1.0, "kg", null, null, null, OWNER)
        repository.update(stockItem("s1", syncVersion = 5L), "Sal", 2.0, "kg", null, null, null)

        coVerify(exactly = 2) { stockDao.upsertAll(any()) }
        verify { api wasNot Called }
    }

    /** El servidor lo rechazaría, y con ello todo lo demás que espera para subir. */
    @Test
    fun `lo que el servidor no admite no se guarda y se dice`() = runTest {
        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 5L))
        val long = "a".repeat(256)
        val invalid = listOf<suspend () -> Any?>(
            { repository.create(" ", null, null, null, null, null, OWNER) },
            { repository.create("a".repeat(181), null, null, null, null, null, OWNER) },
            { repository.create("Sal", -1.0, null, null, null, null, OWNER) },
            { repository.create("Sal", null, "a".repeat(41), null, null, null, OWNER) },
            { repository.create("Sal", null, null, Double.NaN, null, null, OWNER) },
            { repository.create("Sal", null, null, null, null, long, OWNER) },
            { repository.update(stockItem("s1", syncVersion = 5L), "Sal", 99999999.0, null, null, null, null) }
        )

        assertEquals(List(invalid.size) { INVALID_STOCK }, invalid.map { it() })
        assertEquals(null, repository.create("a".repeat(180), 9999999.999, "a".repeat(40), 0.0, "2027-01-31", "a".repeat(255), OWNER))
        coVerify(exactly = 1) { stockDao.upsertAll(any()) }
    }

    @Test
    fun `editar algo que otra persona ha borrado lo dice`() = runTest {
        coEvery { stockDao.findByIds(listOf("s1")) } returns listOf(stockItem("s1", syncVersion = 6L).copy(deleted = true))

        assertEquals(DELETED_MEANWHILE, repository.update(stockItem("s1", syncVersion = 5L), "Sal", 2.0, null, null, null, null))
        coVerify(exactly = 0) { stockDao.upsertAll(any()) }
    }

    private companion object {
        const val FAMILY_ID = "fam-1"
        val OWNER = FormOwner(FAMILY_ID, "user-1", 0)

        fun stockItem(id: String, syncVersion: Long) = StockItemEntity(
            id = id, familyId = FAMILY_ID, name = "Harina", quantity = 1.0, unit = "kg",
            lowStockThreshold = null, expiresAt = null, note = null,
            createdAt = "2026-01-01T00:00:00Z", updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion, deleted = false
        )
    }
}
