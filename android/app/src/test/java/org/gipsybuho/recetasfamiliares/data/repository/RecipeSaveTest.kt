package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeStepDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response

/** Guardar una receta entera: con cortes a medias, sin red y mientras otra persona la cambia. */
@RunWith(RobolectricTestRunner::class)
class RecipeSaveTest {

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore>()
    private val server = FakeRecipeServer()
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var recipes: RecipeRepository
    private var cursor: String? = null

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
        coEvery { api.pushSync(FAMILY_ID, any()) } answers { server.push(secondArg()) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { server.pull(secondArg()) }
        val transactor = RoomTransactor(database)
        sync = SyncRepository(api, database, sessionStore, transactor)
        recipes = RecipeRepository(api, database, sessionStore, transactor)
    }

    @After
    fun tearDown() = database.close()

    // Crear

    @Test
    fun `crear sin red sube una sola receta con su contenido`() = runTest {
        server.offline = true
        recipes.create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina")), steps = listOf(StepInput("Mezclar", 5))))
        runCatching { sync.pushThenPull() }
        assertEquals(listOf("Tarta" to listOf("Harina")), onPhone())

        server.offline = false
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps(server.recipes.keys.single()))
        assertEquals(listOf("Tarta" to listOf("Harina")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    @Test
    fun `si la respuesta de la subida se pierde la receta no se duplica`() = runTest {
        recipes.create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina"))))
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }
        assertEquals("llegó al servidor", 1, server.recipes.size)

        sync.pushThenPull()

        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Tarta" to listOf("Harina")), onPhone())
    }

    /** El ingrediente quitado pudo llegar con la respuesta perdida: hay que borrarlo también allí. */
    @Test
    fun `lo que se quita tras una respuesta perdida se borra tambien en el servidor`() = runTest {
        recipes.create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina"), ingredient("Sal"))))
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        openForm().save { it.copy(ingredients = it.ingredients.take(1)) }
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Tarta" to listOf("Harina")), onPhone())
    }

    // Editar

    @Test
    fun `editar sin red conserva y sube lo cambiado lo quitado y lo añadido`() = runTest {
        givenSyncedRecipe()
        server.offline = true

        openForm().save {
            it.copy(
                ingredients = listOf(it.ingredients[1], it.ingredients[0].copy(name = "Harina integral"), ingredient("Azúcar")),
                steps = listOf(it.steps[1].copy(timerMinutes = 45))
            )
        }
        val expected = listOf("Tarta" to listOf("Huevos", "Harina integral", "Azúcar"))
        assertEquals(expected, onPhone())

        server.offline = false
        sync.pushThenPull()

        assertEquals(expected, server.contents())
        assertEquals(listOf("Hornear"), server.liveSteps(server.recipes.keys.single()))
        assertEquals(listOf(45), server.steps.values.filter { !it.deleted }.map { it.timerMinutes })
        assertEquals(expected, onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    @Test
    fun `la nota de un ingrediente no se pierde al editarlo`() = runTest {
        givenSyncedRecipe()

        openForm().save { form -> form.copy(ingredients = form.ingredients.map { it.copy(quantity = 2.0) }) }
        sync.pushThenPull()

        assertEquals("tamizada", server.ingredients.getValue("i-1").note)
        assertEquals(2.0, server.ingredients.getValue("i-1").quantity)
    }

    /** Subir también lo que no se tocó cambiaría su versión y haría chocar los cambios de los demás. */
    @Test
    fun `cambiar el titulo no vuelve a subir los ingredientes ni los pasos`() = runTest {
        givenSyncedRecipe()

        openForm().save { it.copy(title = "Tarta de abuela") }
        sync.pushThenPull()

        val push = server.pushes.single()
        assertEquals(listOf("Tarta de abuela"), push.recipes.map { it.title })
        assertEquals(emptyList<String>(), push.ingredients.map { it.id } + push.steps.map { it.id })
    }

    @Test
    fun `editar mientras la receta se sube conserva las dos ediciones`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar")) }
        coEvery { api.pushSync(FAMILY_ID, any()) } coAnswers {
            val answer = server.push(secondArg())
            if (server.pushes.size == 1) openForm().save { form ->
                form.copy(ingredients = form.ingredients.filter { it.name != "Azúcar" } + ingredient("Miel"))
            }
            answer
        }

        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta" to listOf("Harina", "Huevos", "Miel")), server.contents())
        assertEquals(listOf("Tarta" to listOf("Harina", "Huevos", "Miel")), onPhone())
    }

    /** El servidor rechaza con 400 contenido activo de una receta borrada, y con él todo lo demás del lote. */
    @Test
    fun `editar sin red y despues borrar la receta solo sube el borrado`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar")) }
        coEvery { api.deleteRecipe(FAMILY_ID, any()) } throws IOException("sin red")
        recipes.delete(openForm().recipe)

        sync.pushThenPull()

        assertEquals(emptyList<Any>(), server.contents())
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    // Otra persona la cambia a la vez

    /** En el título gana el servidor, pero los ingredientes no los tocó nadie más: tienen que subir. */
    @Test
    fun `si otra persona cambia el titulo los ingredientes editados aqui suben igual`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar"), steps = it.steps.take(1)) }
        server.rename("r-1", "Tarta de Lola")

        sync.pushThenPull()

        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos", "Azúcar")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps("r-1"))
        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos", "Azúcar")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    @Test
    fun `lo que otra persona cambia con el formulario abierto no se pisa ni se borra`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.changeIngredient("i-1", "Harina de fuerza")
        server.addIngredient("i-9", "r-1", 3, "Canela")
        server.removeIngredient("i-2")
        sync.pushThenPull()

        form.save { it.copy(title = "Tarta de abuela", ingredients = it.ingredients + ingredient("Azúcar") + ingredient("Miel")) }
        sync.pushThenPull()

        assertEquals(listOf("Tarta de abuela" to listOf("Harina de fuerza", "Azúcar", "Miel", "Canela")), server.contents())
        assertEquals(listOf("Tarta de abuela" to listOf("Harina de fuerza", "Azúcar", "Miel", "Canela")), onPhone())
        assertEquals("lo que llegó entretanto va al final", listOf(1, 2, 3, 4), server.liveIngredients("r-1").map { it.position })
    }

    @Test
    fun `la descripcion que otra persona cambia con el formulario abierto no se pisa`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.describe("r-1", "La de los domingos")
        sync.pushThenPull()

        form.save { it.copy(title = "Tarta de abuela", servings = 6) }
        sync.pushThenPull()

        val saved = server.recipes.getValue("r-1")
        assertEquals(listOf("Tarta de abuela", "La de los domingos", 6), listOf(saved.title, saved.description, saved.servings))
    }

    @Test
    fun `lo escrito sobre un ingrediente que otra persona quito se guarda como nuevo`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.removeIngredient("i-1")
        sync.pushThenPull()

        form.save { it.copy(ingredients = listOf(it.ingredients[0].copy(name = "Harina integral"), it.ingredients[1])) }
        sync.pushThenPull()

        assertEquals(listOf("Tarta" to listOf("Harina integral", "Huevos")), server.contents())
    }

    @Test
    fun `si otra persona borro la receta se avisa y no se guarda nada`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.removeRecipe("r-1")
        sync.pushThenPull()

        val error = runCatching { form.save { it.copy(title = "Tarta de abuela") } }.exceptionOrNull()

        assertEquals("Alguien de tu familia ha borrado esta receta, así que no se han guardado los cambios.", error?.message)
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals(false, sync.hasPending())
    }

    /** Quien no puede subir sigue recibiendo lo que cambian los demás, sin perder lo suyo. */
    @Test
    fun `sin permiso para subir el avance no se detiene`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar")) }
        server.rename("r-1", "Tarta de Lola")
        coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(403)
        val before = cursor

        repeat(2) { runCatching { sync.pushThenPull() } }

        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos", "Azúcar")), onPhone())
        assertEquals(true, cursor!! > before!!)
    }

    // Límites

    @Test
    fun `lo que el servidor rechazaria no se guarda`() = runTest {
        val valid = RecipeInput("Tarta", "Rica", 100, 0, 4320, "EASY", listOf(IngredientInput("Sal", 0.001, "g", "fina")), listOf(StepInput("Mezclar", 0)))
        assertNull(valid.problem())
        listOf(
            valid.copy(title = " "), valid.copy(title = "a".repeat(181)), valid.copy(description = "a".repeat(1001)),
            valid.copy(servings = 0), valid.copy(servings = 101), valid.copy(prepMinutes = -1), valid.copy(cookMinutes = 4321),
            valid.copy(ingredients = listOf(ingredient(""))), valid.copy(ingredients = listOf(ingredient("a".repeat(181)))),
            valid.copy(ingredients = listOf(ingredient("Sal", 0.0))), valid.copy(ingredients = listOf(ingredient("Sal", Double.NaN))),
            valid.copy(ingredients = listOf(ingredient("Sal", 1e7))),
            valid.copy(ingredients = listOf(IngredientInput("Sal", null, "a".repeat(41), null))),
            valid.copy(ingredients = listOf(IngredientInput("Sal", null, null, "a".repeat(256)))),
            valid.copy(steps = listOf(StepInput("", null))), valid.copy(steps = listOf(StepInput("a".repeat(2001), null))),
            valid.copy(steps = listOf(StepInput("Mezclar", -1)))
        ).forEach { input ->
            assertThrows(input.toString().take(80), RecipeNotSavedException::class.java) { runBlocking { recipes.create(input) } }
        }
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals(false, sync.hasPending())
    }

    private suspend fun givenSyncedRecipe() {
        server.addRecipe("r-1", "Tarta")
        server.addIngredient("i-1", "r-1", 1, "Harina", "tamizada")
        server.addIngredient("i-2", "r-1", 2, "Huevos")
        server.addStep("s-1", "r-1", 1, "Mezclar")
        server.addStep("s-2", "r-1", 2, "Hornear")
        sync.pushThenPull()
    }

    private fun ingredient(name: String, quantity: Double? = null) = IngredientInput(name, quantity, null, null)

    /** El formulario tal como se abre: con una copia de lo que hay en el teléfono en ese momento. */
    private inner class OpenForm(
        val recipe: RecipeEntity, val ingredients: List<RecipeIngredientEntity>, val steps: List<RecipeStepEntity>
    ) {
        suspend fun save(change: (RecipeInput) -> RecipeInput) = recipes.update(recipe, ingredients, steps, change(RecipeInput(
            recipe.title, recipe.description, recipe.servings, recipe.prepMinutes, recipe.cookMinutes, recipe.difficulty,
            ingredients.map { IngredientInput(it.name, it.quantity, it.unit, it.note, it) },
            steps.map { StepInput(it.instruction, it.timerMinutes, it) }
        )))
    }

    private suspend fun openForm(): OpenForm {
        val recipe = database.recipeDao().findAll(FAMILY_ID).single()
        return OpenForm(recipe, database.recipeIngredientDao().findByRecipeIds(listOf(recipe.id)),
            database.recipeStepDao().findByRecipeIds(listOf(recipe.id)))
    }

    private suspend fun onPhone() = database.recipeDao().findAll(FAMILY_ID).map { recipe ->
        recipe.title to database.recipeIngredientDao().observeIngredients(recipe.id, FAMILY_ID).first().map { it.name }
    }

    private companion object {
        const val FAMILY_ID = FakeRecipeServer.FAMILY_ID
    }
}

/** Las reglas del servidor que importan aquí: versión base, borrados, reenvíos y todo o nada en cada subida. */
internal class FakeRecipeServer {
    val recipes = linkedMapOf<String, RecipeDto>()
    val ingredients = linkedMapOf<String, RecipeIngredientDto>()
    val steps = linkedMapOf<String, RecipeStepDto>()
    var offline = false
    var loseNextResponse = false
    private var clock = 0L
    val pushes = mutableListOf<SyncPushRequestDto>()

    fun contents() = recipes.values.filter { !it.deleted }.map { it.title to liveIngredients(it.id).map { i -> i.name } }
    fun liveIngredients(recipeId: String) = ingredients.values.filter { it.recipeId == recipeId && !it.deleted }.sortedBy { it.position }
    fun liveSteps(recipeId: String) = steps.values.filter { it.recipeId == recipeId && !it.deleted }.sortedBy { it.position }.map { it.instruction }

    // Lo que hacen otras personas de la familia

    fun addRecipe(id: String, title: String) = byOthers {
        recipes[id] = RecipeDto(id, FAMILY_ID, title, null, null, null, null, null, now(), now(), 1L, false)
    }

    fun rename(id: String, title: String) = byOthers { recipes.computeIfPresent(id) { _, it -> it.copy(title = title, updatedAt = now(), syncVersion = it.syncVersion + 1) } }

    fun describe(id: String, description: String) = byOthers {
        recipes.computeIfPresent(id) { _, it -> it.copy(description = description, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun removeRecipe(id: String) = byOthers {
        liveIngredients(id).forEach { ingredients[it.id] = it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
        recipes.computeIfPresent(id) { _, it -> it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun addIngredient(id: String, recipeId: String, position: Int, name: String, note: String? = null) = byOthers {
        ingredients[id] = RecipeIngredientDto(id, recipeId, position, name, null, null, note, now(), now(), 1L, false)
        touch(recipeId)
    }

    fun changeIngredient(id: String, name: String) = byOthers {
        ingredients.computeIfPresent(id) { _, it -> touch(it.recipeId); it.copy(name = name, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun removeIngredient(id: String) = byOthers {
        ingredients.computeIfPresent(id) { _, it -> touch(it.recipeId); it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun addStep(id: String, recipeId: String, position: Int, instruction: String) = byOthers {
        steps[id] = RecipeStepDto(id, recipeId, position, instruction, null, now(), now(), 1L, false)
        touch(recipeId)
    }

    private fun byOthers(change: () -> Unit) { clock++; change() }

    fun push(request: SyncPushRequestDto): SyncPullDto = answering {
        pushes += request
        val versions = recipes.mapValues { it.value.syncVersion } + ingredients.mapValues { it.value.syncVersion } + steps.mapValues { it.value.syncVersion }
        val bases = request.recipes.map { it.id to it.baseSyncVersion } + request.ingredients.map { it.id to it.baseSyncVersion } +
            request.steps.map { it.id to it.baseSyncVersion }
        if (bases.any { (id, base) -> base != null && versions[id]?.let { it != base } == true }) throw http(409)
        val deletedAfter = recipes.filterValues { it.deleted }.keys + request.recipes.filter { it.deleted }.map { it.id }
        if (request.ingredients.any { !it.deleted && it.recipeId in deletedAfter } || request.steps.any { !it.deleted && it.recipeId in deletedAfter }) throw http(400)
        val ackRecipes = request.recipes.mapNotNull { item ->
            val old = recipes[item.id]
            if (old == null && item.deleted) return@mapNotNull null
            if (old?.deleted == true && item.baseSyncVersion == null && !item.deleted) return@mapNotNull old
            RecipeDto(item.id, FAMILY_ID, item.title ?: old!!.title, item.description, item.servings, item.prepMinutes, item.cookMinutes,
                item.difficulty, old?.createdAt ?: now(), now(), (old?.syncVersion ?: 0L) + 1, item.deleted).also { recipes[it.id] = it }
        }
        val ackIngredients = request.ingredients.mapNotNull { item ->
            val old = ingredients[item.id]
            if (old == null && item.deleted) return@mapNotNull null
            if (old?.deleted == true && item.baseSyncVersion == null && !item.deleted) return@mapNotNull old
            touch(item.recipeId)
            (if (item.deleted) old!!.copy(deleted = true, updatedAt = now(), syncVersion = old.syncVersion + 1)
            else RecipeIngredientDto(item.id, item.recipeId, item.position, item.name!!, item.quantity, item.unit, item.note,
                old?.createdAt ?: now(), now(), (old?.syncVersion ?: 0L) + 1, false)).also { ingredients[it.id] = it }
        }
        val ackSteps = request.steps.mapNotNull { item ->
            val old = steps[item.id]
            if (old == null && item.deleted) return@mapNotNull null
            if (old?.deleted == true && item.baseSyncVersion == null && !item.deleted) return@mapNotNull old
            touch(item.recipeId)
            (if (item.deleted) old!!.copy(deleted = true, updatedAt = now(), syncVersion = old.syncVersion + 1)
            else RecipeStepDto(item.id, item.recipeId, item.position, item.instruction!!, item.timerMinutes,
                old?.createdAt ?: now(), now(), (old?.syncVersion ?: 0L) + 1, false)).also { steps[it.id] = it }
        }
        page(ackRecipes.map { recipes.getValue(it.id) }, ackIngredients, ackSteps)
    }

    fun pull(since: String?): SyncPullDto = answering {
        fun changed(updatedAt: String) = since == null || Instant.parse(updatedAt) > Instant.parse(since)
        page(recipes.values.filter { changed(it.updatedAt) }, ingredients.values.filter { changed(it.updatedAt) }, steps.values.filter { changed(it.updatedAt) })
    }

    private fun touch(recipeId: String) { recipes[recipeId] = recipes.getValue(recipeId).copy(updatedAt = now()) }

    private fun <T> answering(work: () -> T): T {
        if (offline) throw IOException("sin red")
        clock++
        val answer = work()
        if (loseNextResponse) {
            loseNextResponse = false
            throw IOException("respuesta perdida")
        }
        return answer
    }

    private fun now(): String = Instant.parse("2026-12-22T10:00:00Z").plusSeconds(clock).toString()

    private fun page(recipes: List<RecipeDto>, ingredients: List<RecipeIngredientDto>, steps: List<RecipeStepDto>) = SyncPullDto(
        serverTime = now(), recipes = recipes, ingredients = ingredients, steps = steps, stockItems = null, menuItems = null,
        shoppingLists = null, shoppingListItems = null, favoriteRecipes = null, familyNotes = null, recipePhotos = null,
        hasMore = false, nextSince = null
    )

    companion object {
        const val FAMILY_ID = "fam-1"
        fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))
    }
}
