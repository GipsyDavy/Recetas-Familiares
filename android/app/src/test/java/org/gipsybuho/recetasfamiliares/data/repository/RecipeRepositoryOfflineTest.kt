package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeDao
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Amplia COD-8 sobre la convencion offline de recetas:
 * creado offline = syncVersion 0; editado/borrado offline conserva la base en negativo.
 */
class RecipeRepositoryOfflineTest {

    private val api = mockk<RecetasApi>()
    private val database = mockk<RecetasDatabase>()
    private val sessionStore = mockk<SessionStore>()
    private val recipeDao = mockk<RecipeDao>()
    private val ingredientDao = mockk<RecipeIngredientDao>()
    private val stepDao = mockk<RecipeStepDao>()
    private val favoriteDao = mockk<FavoriteRecipeDao>()

    private lateinit var repository: RecipeRepository

    @Before
    fun setUp() {
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { database.recipeDao() } returns recipeDao
        every { database.recipeIngredientDao() } returns ingredientDao
        every { database.recipeStepDao() } returns stepDao
        every { database.favoriteRecipeDao() } returns favoriteDao
        every { recipeDao.observeRecipes(FAMILY_ID) } returns emptyFlow()

        coEvery { recipeDao.upsertAll(any()) } just Runs
        coEvery { ingredientDao.upsertAll(any()) } just Runs
        coEvery { stepDao.upsertAll(any()) } just Runs
        coEvery { recipeDao.deleteById(any()) } just Runs
        coEvery { ingredientDao.deleteByRecipeId(any()) } just Runs
        coEvery { stepDao.deleteByRecipeId(any()) } just Runs
        coEvery { favoriteDao.deleteByRecipeId(any()) } just Runs

        repository = RecipeRepository(api, database, sessionStore, PassThroughTransactor)
    }

    @Test
    fun `delete de receta creada offline elimina grafo local sin llamar API`() = runTest {
        coEvery { recipeDao.findByIdForFamily("r-new", FAMILY_ID) } returns recipe("r-new", syncVersion = 0L)
        repository.delete(recipe("r-new", syncVersion = 0L))

        coVerify(exactly = 1) { ingredientDao.deleteByRecipeId("r-new") }
        coVerify(exactly = 1) { stepDao.deleteByRecipeId("r-new") }
        coVerify(exactly = 1) { recipeDao.deleteById("r-new") }
        coVerify(exactly = 0) { api.deleteRecipe(any(), any()) }
    }

    @Test
    fun `delete offline de receta sincronizada marca tombstone dirty`() = runTest {
        coEvery { api.deleteRecipe(any(), any()) } throws IOException("sin red")
        val saved = slot<List<RecipeEntity>>()
        coEvery { recipeDao.upsertAll(capture(saved)) } just Runs

        coEvery { recipeDao.findByIdForFamily("r1", FAMILY_ID) } returns recipe("r1", syncVersion = 3L)
        repository.delete(recipe("r1", syncVersion = 3L))

        assertTrue(saved.captured.single().deleted)
        assertEquals(-3L, saved.captured.single().syncVersion)
    }

    private companion object {
        const val FAMILY_ID = "fam-1"

        fun recipe(id: String, syncVersion: Long) = RecipeEntity(
            id = id,
            familyId = FAMILY_ID,
            title = "Original",
            description = null,
            servings = null,
            prepMinutes = null,
            cookMinutes = null,
            difficulty = null,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            syncVersion = syncVersion,
            deleted = false
        )
    }
}
