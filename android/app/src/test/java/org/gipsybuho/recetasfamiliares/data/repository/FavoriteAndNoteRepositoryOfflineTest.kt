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
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteDao
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeDao
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FavoriteAndNoteRepositoryOfflineTest {

    private val database = mockk<RecetasDatabase>()
    private val sessionStore = mockk<SessionStore>()
    private val recipeDao = mockk<RecipeDao>()
    private val favoriteDao = mockk<FavoriteRecipeDao>()
    private val noteDao = mockk<FamilyNoteDao>()

    private lateinit var favoriteRepository: FavoriteRepository
    private lateinit var noteRepository: FamilyNoteRepository

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { database.recipeDao() } returns recipeDao
        every { database.favoriteRecipeDao() } returns favoriteDao
        every { database.familyNoteDao() } returns noteDao
        every { favoriteDao.observeFavorites(FAMILY_ID) } returns emptyFlow()
        every { noteDao.observeNotes(FAMILY_ID) } returns emptyFlow()

        coEvery { favoriteDao.upsertAll(any()) } just Runs
        coEvery { noteDao.upsertAll(any()) } just Runs

        favoriteRepository = FavoriteRepository(database, sessionStore, PassThroughTransactor)
        noteRepository = FamilyNoteRepository(database, sessionStore, PassThroughTransactor)
    }

    @Test
    fun `toggle favorite offline crea favorito pendiente con syncVersion 0`() = runTest {
        coEvery { favoriteDao.findAllByRecipeId("r1", FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.findByIdForFamily("r1", FAMILY_ID) } returns recipe("r1")
        val saved = slot<List<FavoriteRecipeEntity>>()
        coEvery { favoriteDao.upsertAll(capture(saved)) } just Runs

        favoriteRepository.toggle("r1")

        val favorite = saved.captured.single()
        assertEquals(FAMILY_ID, favorite.familyId)
        assertEquals("r1", favorite.recipeId)
        assertEquals(0L, favorite.syncVersion)
        assertFalse(favorite.deleted)
    }

    /** El servidor rechazaría siempre el favorito de una receta que ya no existe. */
    @Test
    fun `toggle favorite de una receta borrada no guarda nada`() = runTest {
        coEvery { favoriteDao.findAllByRecipeId("r1", FAMILY_ID) } returns emptyList()
        coEvery { recipeDao.findByIdForFamily("r1", FAMILY_ID) } returns null

        favoriteRepository.toggle("r1")

        coVerify(exactly = 0) { favoriteDao.upsertAll(any()) }
    }

    /** Pudo llegar al servidor con la respuesta perdida: el borrado también se sube. */
    @Test
    fun `toggle favorite sin confirmar queda como borrado pendiente`() = runTest {
        coEvery { favoriteDao.findAllByRecipeId("r1", FAMILY_ID) } returns listOf(favorite("f1", "r1", syncVersion = 0L))
        val saved = slot<List<FavoriteRecipeEntity>>()
        coEvery { favoriteDao.upsertAll(capture(saved)) } just Runs

        favoriteRepository.toggle("r1")

        assertEquals(true to 0L, saved.captured.single().let { it.deleted to it.syncVersion })
    }

    @Test
    fun `toggle favorite sincronizado offline marca deleted con version dirty`() = runTest {
        coEvery { favoriteDao.findAllByRecipeId("r1", FAMILY_ID) } returns listOf(favorite("f1", "r1", syncVersion = 4L))
        val saved = slot<List<FavoriteRecipeEntity>>()
        coEvery { favoriteDao.upsertAll(capture(saved)) } just Runs

        favoriteRepository.toggle("r1")

        assertTrue(saved.captured.single().deleted)
        assertEquals(-4L, saved.captured.single().syncVersion)
    }

    @Test
    fun `create note offline guarda nota pendiente con syncVersion 0`() = runTest {
        val saved = slot<List<FamilyNoteEntity>>()
        coEvery { noteDao.upsertAll(capture(saved)) } just Runs

        noteRepository.create("Comprar", "Pan y leche", pinned = true, OWNER)

        val note = saved.captured.single()
        assertEquals(FAMILY_ID, note.familyId)
        assertEquals("Comprar", note.title)
        assertEquals("Pan y leche", note.body)
        assertTrue(note.pinned)
        assertEquals(0L, note.syncVersion)
        assertFalse(note.deleted)
    }

    @Test
    fun `update note offline conserva version base en negativo`() = runTest {
        val saved = slot<List<FamilyNoteEntity>>()
        coEvery { noteDao.upsertAll(capture(saved)) } just Runs

        coEvery { noteDao.findByIds(listOf("n1")) } returns listOf(note("n1", syncVersion = 6L))
        noteRepository.update(note("n1", syncVersion = 6L), "Nuevo", "Texto", pinned = true)

        assertEquals("Nuevo", saved.captured.single().title)
        assertEquals("Texto", saved.captured.single().body)
        assertTrue(saved.captured.single().pinned)
        assertEquals(-6L, saved.captured.single().syncVersion)
    }

    @Test
    fun `delete note sin confirmar queda como borrado pendiente`() = runTest {
        coEvery { noteDao.findByIds(listOf("n1")) } returns listOf(note("n1", syncVersion = 0L))
        val saved = slot<List<FamilyNoteEntity>>()
        coEvery { noteDao.upsertAll(capture(saved)) } just Runs

        noteRepository.delete(note("n1", syncVersion = 0L))

        assertEquals(true to 0L, saved.captured.single().let { it.deleted to it.syncVersion })
    }

    @Test
    fun `delete note sincronizada offline marca tombstone dirty`() = runTest {
        val saved = slot<List<FamilyNoteEntity>>()
        coEvery { noteDao.upsertAll(capture(saved)) } just Runs

        coEvery { noteDao.findByIds(listOf("n1")) } returns listOf(note("n1", syncVersion = 8L))
        noteRepository.delete(note("n1", syncVersion = 8L))

        assertTrue(saved.captured.single().deleted)
        assertEquals(-8L, saved.captured.single().syncVersion)
    }

    /** Una nota solo con título se guardaba aquí y bloqueaba la subida de todo lo demás. */
    @Test
    fun `una nota que el servidor no admite no se guarda y se dice`() = runTest {
        coEvery { noteDao.findByIds(listOf("n1")) } returns listOf(note("n1", syncVersion = 6L))
        val invalid = listOf<suspend () -> Any?>(
            { noteRepository.create("Comprar", " ", pinned = false, OWNER) },
            { noteRepository.create(" ", "Pan", pinned = false, OWNER) },
            { noteRepository.create("a".repeat(181), "Pan", pinned = false, OWNER) },
            { noteRepository.update(note("n1", syncVersion = 6L), "Nota", "a".repeat(4001), pinned = false) }
        )

        assertEquals(List(invalid.size) { INVALID_NOTE }, invalid.map { it() })
        assertEquals(null, noteRepository.create("a".repeat(180), "a".repeat(4000), pinned = false, OWNER))
        coVerify(exactly = 1) { noteDao.upsertAll(any()) }
    }

    @Test
    fun `editar una nota que otra persona ha borrado lo dice`() = runTest {
        coEvery { noteDao.findByIds(listOf("n1")) } returns listOf(note("n1", syncVersion = 7L).copy(deleted = true))

        assertEquals(DELETED_MEANWHILE, noteRepository.update(note("n1", syncVersion = 6L), "Nota", "Texto", pinned = false))
        coVerify(exactly = 0) { noteDao.upsertAll(any()) }
    }

    private companion object {
        const val FAMILY_ID = "fam-1"
        val OWNER = FormOwner(FAMILY_ID, "user-1", 0)

        fun favorite(id: String, recipeId: String, syncVersion: Long) = FavoriteRecipeEntity(
            id = id,
            familyId = FAMILY_ID,
            recipeId = recipeId,
            recipeTitle = null,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion,
            deleted = false
        )

        fun note(id: String, syncVersion: Long) = FamilyNoteEntity(
            id = id,
            familyId = FAMILY_ID,
            recipeId = null,
            recipeTitle = null,
            title = "Nota",
            body = "Texto",
            pinned = false,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion,
            deleted = false
        )

        fun recipe(id: String) = RecipeEntity(
            id = id,
            familyId = FAMILY_ID,
            title = "Receta",
            description = null,
            servings = null,
            prepMinutes = null,
            cookMinutes = null,
            difficulty = null,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = 1L,
            deleted = false
        )
    }
}
