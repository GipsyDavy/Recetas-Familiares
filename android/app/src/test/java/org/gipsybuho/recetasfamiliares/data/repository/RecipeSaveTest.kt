package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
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
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncRecipePushItemDto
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
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }
    private val server = FakeRecipeServer()
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var recipes: RecipeRepository
    private var cursor: String? = null
    private var familyId = FAMILY_ID
    private var userId = "user-1"
    private var cacheGeneration = 0
    private var beforeWriting: () -> Unit = {}

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
        ).build()
        every { sessionStore.familyId } answers { familyId }
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.userId } answers { userId }
        every { sessionStore.cacheGeneration } answers { cacheGeneration }
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } answers { cursor }
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { cursor = secondArg() }
        coEvery { api.pushSync(FAMILY_ID, any()) } answers { server.push(secondArg()) }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers { server.pull(secondArg()) }
        buildRepositories()
    }

    private fun buildRepositories() {
        val transactor = RoomTransactor(database)
        sync = SyncRepository(api, database, sessionStore, transactor)
        recipes = RecipeRepository(api, database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R {
                beforeWriting()
                return transactor.run(block)
            }
        })
    }

    @After
    fun tearDown() {
        database.close()
        ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase("cierre.db")
    }

    private fun reopenDatabaseFile() {
        database.close()
        database = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java, "cierre.db").build()
        buildRepositories()
    }

    // Crear

    @Test
    fun `crear sin red sube una sola receta con su contenido`() = runTest {
        server.offline = true
        create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina")), steps = listOf(StepInput("Mezclar", 5))))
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
        create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina"))))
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
        create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina"), ingredient("Sal"))))
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        openForm().save { it.copy(ingredients = it.ingredients.take(1)) }
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Tarta" to listOf("Harina")), onPhone())
    }

    /** Aquí consta como nunca subida, pero el servidor la tiene: el borrado tiene que llegar allí. */
    @Test
    fun `borrar una receta tras una respuesta perdida la borra tambien en el servidor`() = runTest {
        create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina")), steps = listOf(StepInput("Mezclar", 5))))
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        recipes.delete(openForm().recipe)
        assertEquals("deja de verse enseguida", emptyList<Any>(), onPhone())
        repeat(2) { sync.pushThenPull() }

        assertEquals(emptyList<Any>(), server.contents())
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    @Test
    fun `borrar una receta que nunca subio no deja nada en el telefono`() = runTest {
        create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina")), steps = listOf(StepInput("Mezclar", 5))))
        val recipe = openForm().recipe

        recipes.delete(recipe)
        sync.pushThenPull()

        assertEquals(emptyList<Any>(), server.recipes.values.toList())
        assertEquals(emptyList<Any>(), database.recipeDao().findByIds(listOf(recipe.id)))
        assertEquals(emptyList<Any>(), activeContent(recipe.id))
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** La subida llegó y su respuesta no: lo que se edita después parte de lo que ya se subió, no de un cambio ajeno. */
    @Test
    fun `lo editado tras una respuesta perdida no se pierde`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(title = "Tarta de manzana", ingredients = listOf(ingredient("Manzana").copy(from = it.ingredients[0].from)) + it.ingredients.drop(1),
            steps = listOf(it.steps[0].copy(instruction = "Batir"), it.steps[1])) }
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        openForm().save { it.copy(title = "Tarta de pera", ingredients = listOf(ingredient("Pera").copy(from = it.ingredients[0].from)) + it.ingredients.drop(1),
            steps = listOf(it.steps[0].copy(instruction = "Batir mucho"), it.steps[1])) }
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta de pera" to listOf("Pera", "Huevos")), server.contents())
        assertEquals(listOf("Batir mucho", "Hornear"), server.liveSteps("r-1"))
        assertEquals(listOf("Tarta de pera" to listOf("Pera", "Huevos")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** El alta llegó sin que aquí se supiera: volver a enviarla no puede deshacer lo que otra persona cambió después. */
    @Test
    fun `una receta creada sin respuesta no pisa lo que otra persona cambio en ella`() = runTest {
        create(RecipeInput("Pan", ingredients = listOf(ingredient("Harina"), ingredient("Agua"))))
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }
        val recipe = server.recipes.values.single { it.title == "Pan" }
        server.rename(recipe.id, "Pan de Lola")
        server.changeIngredient(server.liveIngredients(recipe.id).first().id, "Harina integral")

        sync.pushThenPull()

        assertEquals(listOf("Pan de Lola" to listOf("Harina integral", "Agua")), server.contents())
        assertEquals(listOf("Pan de Lola" to listOf("Harina integral", "Agua")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** Lo mismo si la aplicación se cerró entre medias: la base se cierra y se vuelve a abrir desde el archivo. */
    @Test
    fun `lo editado tras una respuesta perdida no se pierde aunque se cierre la aplicacion`() = runTest {
        reopenDatabaseFile()
        givenSyncedRecipe()
        openForm().save { it.copy(title = "Tarta de manzana") }
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        reopenDatabaseFile()
        openForm().save { it.copy(title = "Tarta de pera") }
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta de pera" to listOf("Harina", "Huevos")), server.contents())
    }

    @Test
    fun `borrar lo que se edito tras una respuesta perdida lo borra tambien en el servidor`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(title = "Tarta de manzana") }
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }

        recipes.delete(openForm().recipe)
        repeat(2) { sync.pushThenPull() }

        assertEquals(emptyList<Any>(), server.contents())
        assertEquals(emptyList<Any>(), onPhone())
    }

    /** Si además la cambió otra persona, ya no es lo que se subió desde aquí: decide el servidor, como en cualquier choque. */
    @Test
    fun `tras una respuesta perdida el cambio de otra persona sigue ganando`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(title = "Tarta de manzana") }
        server.loseNextResponse = true
        runCatching { sync.pushThenPull() }
        server.rename("r-1", "Tarta de Lola")

        openForm().save { it.copy(title = "Tarta de pera") }
        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos")), server.contents())
        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos")), onPhone())
    }

    /** Al abrir la aplicación, la respuesta del servidor puede cambiar la familia activa con el formulario ya abierto. */
    @Test
    fun `si cambia la familia o la persona la receta nueva no se guarda`() = runTest {
        val changes = listOf({ familyId = "fam-2" }, { userId = "user-2" }, { cacheGeneration = 1 })
        for (change in changes) for (alreadyWriting in listOf(false, true)) {
            familyId = FAMILY_ID; userId = "user-1"; cacheGeneration = 0
            val owner = sessionStore.formOwner()
            if (alreadyWriting) beforeWriting = change else change()

            val error = runCatching { recipes.create(RecipeInput("Tarta", ingredients = listOf(ingredient("Harina"))), owner) }.exceptionOrNull()

            beforeWriting = {}
            assertEquals("Ya no estás en la familia en la que empezaste esta receta, así que no se ha guardado. " +
                "Cancela y vuelve a crearla en la familia actual.", error?.message)
            assertEquals(emptyList<Any>(), database.recipeDao().findAll(FAMILY_ID) + database.recipeDao().findAll("fam-2"))
        }
    }

    // Editar

    /** La 1.5.0 dejaba guardar cantidad 0 o minutos negativos: quitarlos no puede impedir que suba todo lo demás. */
    @Test
    fun `quitar un ingrediente o un paso no valido de la version anterior deja subir la receta`() = runTest {
        database.recipeDao().upsertAll(listOf(RecipeEntity("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T0, 0L, false)))
        database.recipeIngredientDao().upsertAll(listOf(
            RecipeIngredientEntity("i-1", "r-1", 1, "Harina", null, null, null, T0, T0, 0L, false),
            RecipeIngredientEntity("i-2", "r-1", 2, "Sal", 0.0, "a".repeat(41), null, T0, T0, 0L, false)))
        database.recipeStepDao().upsertAll(listOf(
            RecipeStepEntity("s-1", "r-1", 1, "Mezclar", null, T0, T0, 0L, false),
            RecipeStepEntity("s-2", "r-1", 2, "Hornear", -5, T0, T0, 0L, false)))
        assertThrows(HttpException::class.java) { runBlocking { sync.pushThenPull() } }

        openForm().save { it.copy(ingredients = it.ingredients.take(1), steps = it.steps.take(1)) }
        sync.pushThenPull()

        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps("r-1"))
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** El servidor no los conocía y no contesta por ellos: no pueden quedarse aquí y volver a subir siempre. */
    @Test
    fun `lo añadido y quitado antes de subir no deja restos`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar"), steps = it.steps + StepInput("Decorar", null)) }
        val added = openForm().run { ingredients.last().id to steps.last().id }
        openForm().save { it.copy(ingredients = it.ingredients.dropLast(1), steps = it.steps.dropLast(1)) }

        sync.pushThenPull()

        assertEquals(emptyList<Any>(), database.recipeIngredientDao().findByIds(listOf(added.first)))
        assertEquals(emptyList<Any>(), database.recipeStepDao().findByIds(listOf(added.second)))
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    @Test
    fun `guardar sin cambiar nada no sube nada`() = runTest {
        givenSyncedRecipe()

        openForm().save { it }
        assertEquals(false, sync.hasPending())
        sync.pushThenPull()

        assertEquals(emptyList<Any>(), server.pushes)
    }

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
        recipes.delete(openForm().recipe)
        assertEquals("sugerencias de la compra", emptyList<Any>(), suggestedIngredients())

        sync.pushThenPull()

        assertEquals(emptyList<Any>(), server.contents())
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals("nada activo de la receta borrada", emptyList<Any>(), activeContent("r-1"))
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

    /** Lo mismo en el otro orden: aquí se sube antes, y la otra persona partía de la misma versión de la receta. */
    @Test
    fun `cambiar solo los ingredientes no hace perder el titulo que otra persona cambio sin red`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar"), steps = it.steps.take(1)) }
        assertEquals("hay algo que subir", true, sync.hasPending())
        sync.pushThenPull()
        assertEquals("nada queda pendiente", false, sync.hasPending())

        server.push(SyncPushRequestDto(
            recipes = listOf(SyncRecipePushItemDto("r-1", baseSyncVersion = 1L, title = "Tarta de Lola")), ingredients = emptyList(), steps = emptyList()))
        sync.pushThenPull()

        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos", "Azúcar")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps("r-1"))
        assertEquals(listOf("Tarta de Lola" to listOf("Harina", "Huevos", "Azúcar")), onPhone())
    }

    /** El servidor rechaza el borrado porque otra persona cambió el título. Lo editado dentro no lo tocó nadie más. */
    @Test
    fun `si no se puede borrar una receta lo editado dentro se conserva`() = runTest {
        for (paged in listOf(false, true)) for (fromTheStart in listOf(false, true)) {
            server.onePagePerInstant = paged
            givenSyncedRecipe()
            openForm().save { form ->
                form.copy(ingredients = form.ingredients.map { it.copy(name = it.name + " de aquí") }, steps = form.steps.map { it.copy(instruction = it.instruction + " bien") })
            }
            recipes.delete(openForm().recipe)
            server.rename("r-1", "Tarta de Lola")
            if (fromTheStart) cursor = null // la descarga trae también el contenido, que en el servidor sigue igual

            repeat(2) { sync.pushThenPull() }

            assertEquals(listOf("Tarta de Lola" to listOf("Harina de aquí", "Huevos de aquí")), server.contents())
            assertEquals(listOf("Mezclar bien", "Hornear bien"), server.liveSteps("r-1"))
            assertEquals(server.contents(), onPhone())
            assertEquals(false, sync.hasPending())
            assertEquals(listOf("Tarta de Lola" to DiscardedChange.DELETE), discarded())
            clearEverything()
        }
    }

    // Avisar de lo que se pierde

    @Test
    fun `se avisa si gana el titulo o el ingrediente de otra persona`() = runTest {
        givenSyncedRecipe()
        val lostIngredient = { form: RecipeInput -> form.copy(ingredients = form.ingredients.map { if (it.name == "Harina") it.copy(name = "Maicena") else it }) }
        openForm().save { it.copy(title = "Bizcocho") }
        server.rename("r-1", "Tarta de Lola")
        sync.pushThenPull()
        assertEquals(listOf("Tarta de Lola" to DiscardedChange.EDIT), discarded())
        database.discardedChangeDao().forget(database.discardedChangeDao().observe(FAMILY_ID).first().map { it.occurrence })

        openForm().save(lostIngredient)
        server.changeIngredient("i-1", "Harina de fuerza")
        sync.pushThenPull()

        assertEquals("lo del ingrediente se cuenta como de su receta", listOf("Tarta de Lola" to DiscardedChange.EDIT), discarded())
        database.discardedChangeDao().forget(database.discardedChangeDao().observe(FAMILY_ID).first().map { it.occurrence })

        openForm().save { form -> form.copy(steps = form.steps.map { it.copy(instruction = it.instruction + " bien") }) }
        server.changeStep("s-1", "Mezclar despacio")
        sync.pushThenPull()

        assertEquals("y lo del paso", listOf("Tarta de Lola" to DiscardedChange.EDIT), discarded())
    }

    /** Quitar algo de ella no se cuenta: ya no está, que es lo que se quería. */
    @Test
    fun `se avisa si otra persona borro la receta que se estaba cambiando`() = runTest {
        val changes = listOf<Pair<(RecipeInput) -> RecipeInput, Boolean>>(
            { it: RecipeInput -> it.copy(title = "Bizcocho") } to true,
            { it: RecipeInput -> it.copy(ingredients = it.ingredients.map { i -> i.copy(name = "${i.name} fina") }) } to true,
            { it: RecipeInput -> it.copy(steps = it.steps.map { s -> s.copy(timerMinutes = 7) }) } to true,
            { it: RecipeInput -> it.copy(ingredients = it.ingredients.take(1)) } to false,
            { it: RecipeInput -> it.copy(steps = it.steps.take(1)) } to false
        )
        for ((change, lost) in changes) {
            givenSyncedRecipe()
            openForm().save(change)
            server.removeRecipe("r-1")

            repeat(2) { sync.pushThenPull() }

            assertEquals(if (lost) listOf(DiscardedChange.EDIT_OF_DELETED) else emptyList(), discarded().map { it.second })
            clearEverything()
        }
    }

    /** Sin nada propio perdido no hay nada que contar. */
    @Test
    fun `no se avisa de los cambios de otras personas ni de lo que no se pierde`() = runTest {
        givenSyncedRecipe()
        server.rename("r-1", "Tarta de Lola")
        sync.pushThenPull()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar")) }
        server.describe("r-1", "Receta de la abuela")
        repeat(2) { sync.pushThenPull() }
        openForm().save { it.copy(title = "Igual") }
        server.rename("r-1", "Igual")
        server.describe("r-1", "Receta de la abuela")
        val own = openForm()
        assertEquals("Igual", own.recipe.title)
        own.save { form -> form.copy(ingredients = form.ingredients.map { it.copy(name = it.name + " de aquí") }) }
        recipes.delete(openForm().recipe)
        server.removeRecipe("r-1")

        repeat(2) { sync.pushThenPull() }

        assertEquals(emptyList<Any>(), discarded())
    }

    /** El servidor rechaza el lote entero: lo demás tiene que subir, y lo de la receta borrada no puede quedar en cola. */
    @Test
    fun `si otra persona borra la receta sus ingredientes pendientes no bloquean lo demas`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(ingredients = it.ingredients + ingredient("Azúcar"), steps = it.steps + StepInput("Decorar", null)) }
        create(RecipeInput("Flan", ingredients = listOf(ingredient("Leche"))))
        server.removeRecipe("r-1")

        repeat(2) { runCatching { sync.pushThenPull() } }

        assertEquals(listOf("Flan" to listOf("Leche")), server.contents())
        assertEquals(listOf("Flan" to listOf("Leche")), onPhone())
        assertEquals("sugerencias de la compra", listOf("Leche"), suggestedIngredients())
        assertEquals("nada activo de la receta borrada", emptyList<Any>(), activeContent("r-1"))
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /**
     * Choque real en el título, con contenido pendiente, y la receta en una página posterior a la de su contenido. Al revés
     * no puede ser: cambiar el contenido cambia también la fecha de la receta.
     */
    @Test
    fun `si chocan los titulos el contenido pendiente sube en el reintento`() = runTest {
        givenSyncedRecipe()
        openForm().save { it.copy(title = "Tarta mía", ingredients = it.ingredients + ingredient("Azúcar"), steps = it.steps.take(1)) }
        server.changeIngredient("i-1", "Harina integral")
        server.rename("r-1", "Tarta de Lola")
        server.onePagePerInstant = true
        server.pushes.clear()
        server.pages = 0

        sync.pushThenPull()

        assertEquals("un choque y un reintento", listOf(1, 2), listOf(server.rejected, server.pushes.size))
        assertEquals("varias páginas", true, server.pages > 2)
        val (first, retry) = server.pushes
        assertEquals(listOf("r-1" to 1L), first.recipes.map { it.id to it.baseSyncVersion })
        assertEquals(emptyList<Any>(), retry.recipes)
        assertEquals(first.ingredients to first.steps, retry.ingredients to retry.steps)
        assertEquals(listOf(Triple("s-2", 1L, true)), retry.steps.map { Triple(it.id, it.baseSyncVersion, it.deleted) })
        assertEquals(listOf("Tarta de Lola" to listOf("Harina integral", "Huevos", "Azúcar")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps("r-1"))
        assertEquals(listOf("Tarta de Lola" to listOf("Harina integral", "Huevos", "Azúcar")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** Hasta la 1.5.0, guardar con red dejaba aquí activas las filas que el servidor había sustituido. */
    @Test
    fun `lo que el servidor sustituyo se retira del telefono al sincronizar`() = runTest {
        givenSyncedRecipe()
        server.removeIngredient("i-1")
        server.addIngredient("i-3", "r-1", 1, "Harina integral")
        database.recipeIngredientDao().upsertAll(listOf(
            RecipeIngredientEntity("i-3", "r-1", 1, "Harina integral", null, null, null, T0, T0, 1L, false)))
        openForm().save { it.copy(ingredients = it.ingredients.map { i -> if (i.name == "Harina") i.copy(name = "Harina vieja") else i }) }

        repeat(2) { sync.pushThenPull() }

        assertEquals(listOf("Tarta" to listOf("Harina integral", "Huevos")), onPhone())
        assertEquals("nada queda pendiente", false, sync.hasPending())
    }

    /** Sin la receta pendiente, son ellos los que tienen que despertar la subida. */
    @Test
    fun `cambiar solo un ingrediente o solo un paso queda pendiente de subir`() = runTest {
        givenSyncedRecipe()

        openForm().save { it.copy(ingredients = it.ingredients.take(1)) }
        assertEquals("ingredientes", true, sync.hasPending())
        sync.pushThenPull()
        assertEquals("nada queda pendiente", false, sync.hasPending())

        openForm().save { it.copy(steps = it.steps.take(1)) }
        assertEquals("pasos", true, sync.hasPending())
        sync.pushThenPull()
        assertEquals(listOf("Tarta" to listOf("Harina")), server.contents())
        assertEquals(listOf("Mezclar"), server.liveSteps("r-1"))
    }

    /** Renumerarlos subiría lo que nadie tocó, y chocaría con los cambios de otra persona. */
    @Test
    fun `cambiar solo el titulo no sube los ingredientes aunque falte uno en medio`() = runTest {
        givenSyncedRecipe()
        server.addIngredient("i-3", "r-1", 3, "Leche")
        server.removeIngredient("i-2")
        sync.pushThenPull()

        openForm().save { it.copy(title = "Tarta de abuela") }
        sync.pushThenPull()

        assertEquals(0, server.pushes.single().run { ingredients.size + steps.size })
        assertEquals(listOf("Tarta de abuela" to listOf("Harina", "Leche")), server.contents())
    }

    @Test
    fun `cambiar solo el titulo respeta el orden que puso otra persona`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.reorder("i-2", "i-1", "s-2", "s-1")
        sync.pushThenPull()

        form.save { it.copy(title = "Tarta de abuela") }
        sync.pushThenPull()

        assertEquals(listOf("Tarta de abuela" to listOf("Huevos", "Harina")), server.contents())
        assertEquals(listOf("Hornear", "Mezclar"), server.liveSteps("r-1"))
        assertEquals(listOf("Tarta de abuela" to listOf("Huevos", "Harina")), onPhone())
        assertEquals("no sube lo que no se tocó", 0, server.pushes.single().run { ingredients.size + steps.size })
    }

    @Test
    fun `añadir o cambiar algo respeta el orden que puso otra persona`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.reorder("i-2", "i-1")
        sync.pushThenPull()

        form.save { it.copy(ingredients = listOf(ingredient("Agua"), it.ingredients[0].copy(name = "Harina integral"), it.ingredients[1], ingredient("Miel"))) }
        sync.pushThenPull()

        assertEquals(listOf("Tarta" to listOf("Huevos", "Agua", "Harina integral", "Miel")), server.contents())
        assertEquals(listOf(1, 2, 3, 4), server.liveIngredients("r-1").map { it.position })
    }

    @Test
    fun `el orden que cambia la persona manda sobre el que puso otra`() = runTest {
        givenSyncedRecipe()
        server.addIngredient("i-3", "r-1", 3, "Leche")
        sync.pushThenPull()
        val form = openForm()
        server.reorder("i-2", "i-1", "i-3")
        server.addIngredient("i-9", "r-1", 4, "Canela")
        sync.pushThenPull()

        form.save { it.copy(ingredients = listOf(it.ingredients[2], it.ingredients[0], it.ingredients[1])) }
        sync.pushThenPull()

        assertEquals(listOf("Tarta" to listOf("Leche", "Harina", "Huevos", "Canela")), server.contents())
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

        assertEquals(listOf("Tarta de abuela" to listOf("Harina de fuerza", "Canela", "Azúcar", "Miel")), server.contents())
        assertEquals(listOf("Tarta de abuela" to listOf("Harina de fuerza", "Canela", "Azúcar", "Miel")), onPhone())
        assertEquals("lo añadido al final va detrás de lo que llegó entretanto", listOf(1, 2, 3, 4), server.liveIngredients("r-1").map { it.position })
    }

    /** Lo mismo dentro de un ingrediente o un paso: solo se cambia el dato que la persona tocó. */
    @Test
    fun `cambiar un dato de un ingrediente o un paso no pisa los que cambio otra persona`() = runTest {
        givenSyncedRecipe()
        val form = openForm()
        server.changeIngredient("i-1") { it.copy(quantity = 300.0, unit = "g", note = "cernida") }
        server.changeIngredient("i-2") { it.copy(name = "Huevos grandes", note = "a temperatura ambiente") }
        server.changeStep("s-1", "Mezclar despacio")
        server.changeStep("s-2") { it.copy(timerMinutes = 40) }
        sync.pushThenPull()

        form.save {
            it.copy(
                ingredients = listOf(it.ingredients[0].copy(name = "Harina integral"), it.ingredients[1].copy(quantity = 4.0)),
                steps = listOf(it.steps[0].copy(timerMinutes = 5), it.steps[1].copy(instruction = "Hornear bien"))
            )
        }
        sync.pushThenPull()

        assertEquals(
            listOf(listOf("Harina integral", 300.0, "g", "cernida"), listOf("Huevos grandes", 4.0, null, "a temperatura ambiente")),
            server.liveIngredients("r-1").map { listOf(it.name, it.quantity, it.unit, it.note) }
        )
        assertEquals(
            listOf("Mezclar despacio" to 5, "Hornear bien" to 40),
            listOf("s-1", "s-2").map { id -> server.steps.getValue(id).let { it.instruction to it.timerMinutes } }
        )
    }

    /** 200 g que una persona pasa a kilos y otra a 300 no son 300 kilos: la cantidad y su unidad van juntas. */
    @Test
    fun `la cantidad de una persona no se mezcla con la unidad de otra`() = runTest {
        givenSyncedRecipe()
        server.changeIngredient("i-1") { it.copy(quantity = 200.0, unit = "g") }
        sync.pushThenPull()
        val form = openForm()
        server.changeIngredient("i-1") { it.copy(quantity = 300.0, note = "cernida") }
        sync.pushThenPull()

        form.save { it.copy(ingredients = listOf(it.ingredients[0].copy(quantity = 200.0, unit = "gramos"), it.ingredients[1])) }
        sync.pushThenPull()

        assertEquals(listOf(200.0, "gramos", "cernida"), server.ingredients.getValue("i-1").let { listOf(it.quantity, it.unit, it.note) })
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
            assertThrows(input.toString().take(80), RecipeNotSavedException::class.java) { runBlocking { create(input) } }
        }
        assertEquals(emptyList<Any>(), onPhone())
        assertEquals(false, sync.hasPending())
    }

    private suspend fun discarded() = database.discardedChangeDao().observe(FAMILY_ID).first().map { it.name to it.change }

    private fun clearEverything() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        cursor = null
        listOf(server.recipes, server.ingredients, server.steps).forEach { it.clear() }
    }

    private suspend fun givenSyncedRecipe() {
        server.addRecipe("r-1", "Tarta")
        server.addIngredient("i-1", "r-1", 1, "Harina", "tamizada")
        server.addIngredient("i-2", "r-1", 2, "Huevos")
        server.addStep("s-1", "r-1", 1, "Mezclar")
        server.addStep("s-2", "r-1", 2, "Hornear")
        sync.pushThenPull()
    }

    private suspend fun create(input: RecipeInput) = recipes.create(input, sessionStore.formOwner())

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

    private suspend fun suggestedIngredients() = database.recipeIngredientDao().observeAllIngredients(FAMILY_ID).first().map { it.name }

    private suspend fun activeContent(recipeId: String) = database.recipeIngredientDao().findByRecipeIds(listOf(recipeId)).map { it.name } +
        database.recipeStepDao().findByRecipeIds(listOf(recipeId)).map { it.instruction }

    private companion object {
        const val FAMILY_ID = FakeRecipeServer.FAMILY_ID
        const val T0 = "2026-12-20T10:00:00Z"
    }
}

/**
 * Las reglas del servidor que importan aquí: límites, versión base, borrados en cascada, reenvíos y todo o nada en cada
 * subida. No comprueba que los identificadores sean UUID, y solo reparte la descarga en páginas con [onePagePerInstant].
 */
internal class FakeRecipeServer {
    val recipes = linkedMapOf<String, RecipeDto>()
    val ingredients = linkedMapOf<String, RecipeIngredientDto>()
    val steps = linkedMapOf<String, RecipeStepDto>()
    var offline = false
    var loseNextResponse = false
    var onePagePerInstant = false
    private var clock = 0L
    val pushes = mutableListOf<SyncPushRequestDto>()
    var rejected = 0
    var pages = 0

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
        removeContents(id)
        recipes.computeIfPresent(id) { _, it -> it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun addIngredient(id: String, recipeId: String, position: Int, name: String, note: String? = null) = byOthers {
        ingredients[id] = RecipeIngredientDto(id, recipeId, position, name, null, null, note, now(), now(), 1L, false)
        touch(recipeId)
    }

    fun changeIngredient(id: String, name: String) = changeIngredient(id) { it.copy(name = name) }

    fun changeIngredient(id: String, change: (RecipeIngredientDto) -> RecipeIngredientDto) = byOthers {
        ingredients.computeIfPresent(id) { _, it -> touch(it.recipeId); change(it).copy(updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun removeIngredient(id: String) = byOthers {
        ingredients.computeIfPresent(id) { _, it -> touch(it.recipeId); it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun changeStep(id: String, instruction: String) = changeStep(id) { it.copy(instruction = instruction) }

    fun changeStep(id: String, change: (RecipeStepDto) -> RecipeStepDto) = byOthers {
        steps.computeIfPresent(id) { _, it -> touch(it.recipeId); change(it).copy(updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    fun addStep(id: String, recipeId: String, position: Int, instruction: String) = byOthers {
        steps[id] = RecipeStepDto(id, recipeId, position, instruction, null, now(), now(), 1L, false)
        touch(recipeId)
    }

    /** Pone estos ingredientes y pasos, por orden, en las posiciones 1, 2… de los suyos. */
    fun reorder(vararg ids: String) = byOthers {
        ids.filter { it in ingredients }.forEachIndexed { i, id ->
            ingredients.computeIfPresent(id) { _, it -> touch(it.recipeId); it.copy(position = i + 1, updatedAt = now(), syncVersion = it.syncVersion + 1) }
        }
        ids.filter { it in steps }.forEachIndexed { i, id ->
            steps.computeIfPresent(id) { _, it -> touch(it.recipeId); it.copy(position = i + 1, updatedAt = now(), syncVersion = it.syncVersion + 1) }
        }
    }

    private fun removeContents(recipeId: String) {
        liveIngredients(recipeId).forEach { ingredients[it.id] = it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
        steps.values.filter { it.recipeId == recipeId && !it.deleted }.forEach { steps[it.id] = it.copy(deleted = true, updatedAt = now(), syncVersion = it.syncVersion + 1) }
    }

    /** Los límites de los DTO se comprueban antes que nada, también en los borrados. */
    private fun SyncPushRequestDto.withinLimits() =
        recipes.all { (it.title?.length ?: 0) <= 180 && (it.description?.length ?: 0) <= 1000 && (it.servings ?: 1) in 1..100 } &&
            ingredients.all {
                it.position >= 1 && (it.name?.length ?: 0) <= 180 && (it.quantity ?: 1.0) >= 0.001 &&
                    (it.unit?.length ?: 0) <= 40 && (it.note?.length ?: 0) <= 255
            } && steps.all { it.position >= 1 && (it.instruction?.length ?: 0) <= 2000 && (it.timerMinutes ?: 0) >= 0 }

    private fun byOthers(change: () -> Unit) { clock++; change() }

    fun push(request: SyncPushRequestDto): SyncPullDto = answering {
        pushes += request
        if (!request.withinLimits()) throw http(400)
        val versions = recipes.mapValues { it.value.syncVersion } + ingredients.mapValues { it.value.syncVersion } + steps.mapValues { it.value.syncVersion }
        val bases = request.recipes.map { it.id to it.baseSyncVersion } + request.ingredients.map { it.id to it.baseSyncVersion } +
            request.steps.map { it.id to it.baseSyncVersion }
        if (bases.any { (id, base) -> base != null && versions[id]?.let { it != base } == true }) { rejected++; throw http(409) }
        val deletedAfter = recipes.filterValues { it.deleted }.keys + request.recipes.filter { it.deleted }.map { it.id }
        if (request.ingredients.any { !it.deleted && it.recipeId in deletedAfter } || request.steps.any { !it.deleted && it.recipeId in deletedAfter }) throw http(400)
        val ackRecipes = request.recipes.mapNotNull { item ->
            val old = recipes[item.id]
            if (old == null && item.deleted) return@mapNotNull null
            if (old?.deleted == true && item.baseSyncVersion == null && !item.deleted) return@mapNotNull old
            if (item.deleted) removeContents(item.id)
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
        pages++
        val pending = (recipes.values.map { it.updatedAt } + ingredients.values.map { it.updatedAt } + steps.values.map { it.updatedAt })
            .distinct().filter { since == null || Instant.parse(it) > Instant.parse(since) }.sortedBy { Instant.parse(it) }
        val until = if (onePagePerInstant) pending.firstOrNull() else pending.lastOrNull()
        fun changed(updatedAt: String) = updatedAt in pending && Instant.parse(updatedAt) <= Instant.parse(until!!)
        page(recipes.values.filter { changed(it.updatedAt) }, ingredients.values.filter { changed(it.updatedAt) }, steps.values.filter { changed(it.updatedAt) })
            .copy(hasMore = pending.lastOrNull() != until, nextSince = until)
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
