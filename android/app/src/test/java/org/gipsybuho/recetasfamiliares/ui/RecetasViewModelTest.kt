package org.gipsybuho.recetasfamiliares.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.gipsybuho.recetasfamiliares.core.ServerUrlConfig
import org.gipsybuho.recetasfamiliares.core.ServerUrlStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientDao
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoDao
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository
import kotlinx.coroutines.flow.first
import org.gipsybuho.recetasfamiliares.data.remote.dto.UserResponseDto
import org.gipsybuho.recetasfamiliares.data.repository.AuthRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipeInput
import org.gipsybuho.recetasfamiliares.data.repository.RecipeNotSavedException
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.gipsybuho.recetasfamiliares.data.repository.RecipeRepository
import org.gipsybuho.recetasfamiliares.data.repository.StockRepository
import org.gipsybuho.recetasfamiliares.data.repository.UserRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Estado observable del ViewModel: aislamiento entre familias, filtro por stock,
 * paginacion y sesion invalidada. Todo en JVM, con dobles del contenedor.
 *
 * Los StateFlow usan SharingStarted.WhileSubscribed, asi que cada test tiene que
 * suscribirse (backgroundScope) antes de leer .value: sin suscriptor el flujo
 * upstream no se colecta y el valor se queda en el inicial.
 */
class RecetasViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val container = mockk<AppContainer>(relaxed = true)
    private val sessionStore = mockk<SessionStore>(relaxed = true)
    private val database = mockk<RecetasDatabase>(relaxed = true)
    private val recipeRepository = mockk<RecipeRepository>(relaxed = true)
    private val stockRepository = mockk<StockRepository>(relaxed = true)
    private val familyNoteRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.FamilyNoteRepository>(relaxed = true)
    private val authRepository = mockk<AuthRepository>(relaxed = true)
    private val userRepository = mockk<UserRepository>(relaxed = true)
    private val photoDao = mockk<RecipePhotoDao>(relaxed = true)
    private val ingredientDao = mockk<RecipeIngredientDao>(relaxed = true)

    private val familyIdFlow = MutableStateFlow<String?>(FAMILY_A)

    private fun buildViewModel(
        recipes: List<RecipeEntity> = emptyList(),
        stock: List<StockItemEntity> = emptyList(),
        ingredients: List<RecipeIngredientEntity> = emptyList(),
        loggedIn: Boolean = true
    ): RecetasViewModel {
        every { container.sessionStore } returns sessionStore
        every { container.database } returns database
        every { container.recipeRepository } returns recipeRepository
        every { container.stockRepository } returns stockRepository
        every { container.familyNoteRepository } returns familyNoteRepository
        every { container.authRepository } returns authRepository

        every { sessionStore.familyIdFlow } returns familyIdFlow
        every { sessionStore.familyId } returns familyIdFlow.value
        every { sessionStore.familyRoleFlow } returns MutableStateFlow("OWNER")

        every { database.recipePhotoDao() } returns photoDao
        every { database.recipeIngredientDao() } returns ingredientDao
        every { photoDao.observeCovers(any()) } returns emptyFlow()
        every { ingredientDao.observeAllIngredients(any()) } returns flowOf(ingredients)

        every { recipeRepository.recipes } returns flowOf(recipes)
        every { stockRepository.stockItems } returns flowOf(stock)
        every { authRepository.isLoggedIn } returns loggedIn

        return RecetasViewModel(container)
    }

    // --- Respuestas que llegan tarde ---

    @Test
    fun `cerrar la sesion invalida las respuestas pendientes antes de vaciar Room`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = buildViewModel()

            viewModel.logout()

            verify(timeout = 5_000) { database.clearAllTables() }
            verifyOrder {
                authRepository.logout()
                sessionStore.invalidateCache()
                database.clearAllTables()
            }
        }

    // --- Aislamiento entre familias ---

    @Test
    fun `las portadas se rehacen al cambiar de familia y no arrastran las anteriores`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = buildViewModel()
            // Despues de construir: buildViewModel deja un stub por defecto con
            // any(), y en MockK gana el ultimo registrado. observeCovers no se
            // invoca hasta que alguien colecta, asi que llegamos a tiempo.
            every { photoDao.observeCovers(FAMILY_A) } returns
                flowOf(listOf(photo("p1", "receta-a")))
            every { photoDao.observeCovers(FAMILY_B) } returns
                flowOf(listOf(photo("p2", "receta-b")))

            backgroundScope.launch { viewModel.recipeCovers.collect {} }
            advanceUntilIdle()

            assertEquals(setOf("receta-a"), viewModel.recipeCovers.value.keys)

            familyIdFlow.value = FAMILY_B
            advanceUntilIdle()

            assertEquals(
                "Las portadas de la familia anterior no pueden sobrevivir al cambio",
                setOf("receta-b"),
                viewModel.recipeCovers.value.keys
            )
        }

    @Test
    fun `sin familia activa no hay portadas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()
        every { photoDao.observeCovers(FAMILY_A) } returns flowOf(listOf(photo("p1", "receta-a")))

        backgroundScope.launch { viewModel.recipeCovers.collect {} }
        advanceUntilIdle()
        assertEquals(setOf("receta-a"), viewModel.recipeCovers.value.keys)

        familyIdFlow.value = null
        advanceUntilIdle()

        assertTrue(viewModel.recipeCovers.value.isEmpty())
    }

    // --- Filtro por stock ---

    @Test
    fun `con el filtro apagado se ven todas las recetas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel(recipes = listOf(recipe("r1", "Cocido"), recipe("r2", "Flan")))
        backgroundScope.launch { viewModel.filteredRecipes.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("r1", "r2"), viewModel.filteredRecipes.value.map { it.id })
    }

    @Test
    fun `el filtro deja solo las recetas cuyos ingredientes estan en stock`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = buildViewModel(
                recipes = listOf(recipe("r1", "Cocido"), recipe("r2", "Flan")),
                stock = listOf(stockItem("s1", "Garbanzos")),
                ingredients = listOf(ingredient("i1", "r1", "Garbanzos"), ingredient("i2", "r2", "Huevos"))
            )
            backgroundScope.launch { viewModel.filteredRecipes.collect {} }
            advanceUntilIdle()

            viewModel.toggleStockFilter()
            advanceUntilIdle()

            assertEquals(listOf("r1"), viewModel.filteredRecipes.value.map { it.id })
        }

    @Test
    fun `el filtro compara ignorando mayusculas y espacios`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel(
            recipes = listOf(recipe("r1", "Cocido")),
            stock = listOf(stockItem("s1", "  GARBANZOS  ")),
            ingredients = listOf(ingredient("i1", "r1", "garbanzos"))
        )
        backgroundScope.launch { viewModel.filteredRecipes.collect {} }
        advanceUntilIdle()

        viewModel.toggleStockFilter()
        advanceUntilIdle()

        assertEquals(listOf("r1"), viewModel.filteredRecipes.value.map { it.id })
    }

    @Test
    fun `con el stock vacio el filtro no esconde nada`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel(
            recipes = listOf(recipe("r1", "Cocido")),
            stock = emptyList(),
            ingredients = listOf(ingredient("i1", "r1", "Garbanzos"))
        )
        backgroundScope.launch { viewModel.filteredRecipes.collect {} }
        advanceUntilIdle()

        viewModel.toggleStockFilter()
        advanceUntilIdle()

        assertEquals(
            "Filtrar con la despensa vacia dejaria la pantalla en blanco sin explicacion",
            listOf("r1"),
            viewModel.filteredRecipes.value.map { it.id }
        )
    }

    // --- Paginacion ---

    @Test
    fun `no pide otra pagina cuando no quedan mas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()

        viewModel.loadNextRecipePage()
        advanceUntilIdle()

        coVerify(exactly = 0) { recipeRepository.loadPage(any()) }
    }

    @Test
    fun `tras refrescar con varias paginas se puede pedir la siguiente`() =
        runTest(mainDispatcherRule.dispatcher) {
            every { recipeRepository.totalPages } returns 3
            coEvery { recipeRepository.refresh() } returns Unit

            val viewModel = buildViewModel()
            backgroundScope.launch { viewModel.recipeHasMore.collect {} }

            viewModel.refresh()
            advanceUntilIdle()
            assertTrue(viewModel.recipeHasMore.value)

            viewModel.loadNextRecipePage()
            advanceUntilIdle()

            coVerify(exactly = 1) { recipeRepository.loadPage(1) }
        }

    /** La señal en vivo llega a toda la familia, también a quien hizo el cambio. */
    @Test
    fun `un cambio propio no enciende el aviso de novedades y el de otra persona si`() = runTest(mainDispatcherRule.dispatcher) {
        val chat = mockk<org.gipsybuho.recetasfamiliares.data.repository.ChatRepository>(relaxed = true)
        val onPing = io.mockk.slot<(org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto) -> Unit>()
        every { container.chatRepository } returns chat
        every { chat.openRealtime(any(), any(), any(), any(), any(), any(), any(), capture(onPing), any()) } returns mockk(relaxed = true)
        every { sessionStore.userId } returns "yo"
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        fun ping(json: String) = onPing.captured(com.google.gson.Gson().fromJson(json, org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto::class.java))

        ping("""{"section":"RECIPE","actorUserId":"yo"}""")
        runCurrent()
        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)

        ping("""{"section":"STOCK","actorUserId":"otra"}""")
        ping("""{"section":"NOTE"}""") // un servidor anterior no dice quién fue
        runCurrent()
        assertEquals(setOf("STOCK", "NOTE"), viewModel.sectionsWithUnseenActivity.value)
    }

    /** El servidor solo deja escribir a quien administra la familia: el rechazo se explica, no se calla. */
    @Test
    fun `si el servidor rechaza lo guardado se avisa en lenguaje claro`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        coEvery { shopping.createList(any()) } returns "l-1"
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws retrofit2.HttpException(
            retrofit2.Response.error<Any>(403, okhttp3.ResponseBody.Companion.run { "{}".toResponseBody(null) })
        )
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        var created: String? = null

        viewModel.createShoppingList { created = it }
        advanceUntilIdle()

        assertEquals("l-1", created)
        assertEquals(listOf("Solo quien administra la familia puede cambiar las listas de la compra"), messages)
    }

    /** Se guarda en el teléfono y se sube enseguida; sin red lo sube el worker más tarde. */
    @Test
    fun `guardar en la lista sube enseguida y sin red no molesta`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        coEvery { shopping.addItem(any(), any(), any(), any(), any()) } returns true
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws java.io.IOException("sin red")
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.addShoppingItem("l1", "Pan", "", null, null)
        advanceUntilIdle()

        coVerify(exactly = 1) { syncRepository.syncUntilComplete() }
        assertTrue(messages.isEmpty())
    }

    /** Se guarda en el teléfono: el formulario se cierra ya y la subida va aparte, también sin red. */
    @Test
    fun `una receta guardada cierra el formulario y sube enseguida`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws java.io.IOException("sin red")
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        val input = RecipeInput("Tarta")
        val owner = FormOwner("fam-1", "user-1", 0)
        var closed = 0

        viewModel.createRecipe(input, owner, onSaved = { closed++ }, onError = { throw AssertionError(it) })
        advanceUntilIdle()

        assertEquals(1, closed)
        coVerify(exactly = 1) { recipeRepository.create(input, owner) }
        coVerify(exactly = 1) { syncRepository.syncUntilComplete() }
        assertEquals(listOf("Receta creada"), messages)
    }

    @Test
    fun `un articulo y una nota se guardan para quien abrio el formulario`() = runTest(mainDispatcherRule.dispatcher) {
        every { container.syncRepository } returns mockk(relaxed = true)
        givenStockAndNotesAnswer(null)
        val viewModel = buildViewModel()
        val owner = FormOwner("otra-familia", "otra-persona", 7)

        viewModel.createStockItem("Sal", null, null, null, null, null, owner, noProblem) {}
        advanceUntilIdle()
        viewModel.createNote("Nota", "Texto", false, owner, noProblem) {}
        advanceUntilIdle()

        coVerify(exactly = 1) { stockRepository.create("Sal", null, null, null, null, null, owner) }
        coVerify(exactly = 1) { familyNoteRepository.create("Nota", "Texto", false, owner) }
    }

    /** Con red no puede quedarse esperando al worker: cerrar la sesión entretanto lo perdería. */
    @Test
    fun `marcar un favorito y borrar suben enseguida y el rechazo se explica`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws retrofit2.HttpException(
            retrofit2.Response.error<Unit>(403, okhttp3.ResponseBody.Companion.run { "".toResponseBody(null) })
        )
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        val actions = listOf<Pair<String, () -> Unit>>(
            FORBIDDEN_FAVORITE to { viewModel.toggleFavorite("r-1") },
            FORBIDDEN_DELETE to { viewModel.deleteRecipe(mockk(relaxed = true)) },
            FORBIDDEN_DELETE to { viewModel.deleteStockItem(mockk(relaxed = true)) },
            FORBIDDEN_DELETE to { viewModel.deleteNote(mockk(relaxed = true)) }
        )
        actions.forEachIndexed { index, (message, action) ->
            messages.clear()
            action()
            advanceUntilIdle()
            runCurrent()
            coVerify(exactly = index + 1) { syncRepository.syncUntilComplete() }
            assertEquals(message, messages.last())
        }
    }

    @Test
    fun `guardar en despensa y notas sube enseguida y el rechazo se explica`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws retrofit2.HttpException(
            retrofit2.Response.error<Unit>(403, okhttp3.ResponseBody.Companion.run { "".toResponseBody(null) })
        )
        givenStockAndNotesAnswer(null)
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        var closed = 0

        saveStockAndNotes(viewModel) { closed++ }.forEachIndexed { index, (message, action) ->
            messages.clear()
            action()
            advanceUntilIdle()
            runCurrent()
            coVerify(exactly = index + 1) { syncRepository.syncUntilComplete() }
            assertEquals(message, messages.last())
            assertEquals(index + 1, closed)
        }
    }

    /** Cada petición del perfil avisa a su formulario: solo se cierra si ha salido. */
    @Test
    fun `lo pedido desde un formulario dice si ha salido o por que no`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        val members = mockk<org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository>(relaxed = true)
        val ratings = mockk<org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository>(relaxed = true)
        val auth = container.authRepository
        val users = mockk<org.gipsybuho.recetasfamiliares.data.repository.UserRepository>(relaxed = true)
        every { container.familyMemberRepository } returns members
        every { container.recipeRatingRepository } returns ratings
        every { container.userRepository } returns users
        var done = 0
        val errors = mutableListOf<String>()
        val onDone: () -> Unit = { done++ }
        val onError: (String) -> Unit = { errors += it }
        val asked = listOf<Pair<String, () -> Unit>>(
            "No se pudo crear la familia" to { viewModel.createFamily("Los López", onDone, onError) },
            "No se pudo invitar: usuario no encontrado o sin permisos" to { viewModel.inviteMember("fam-1", "leo@example.test", "MEMBER", onDone, onError) },
            "No se pudo actualizar el miembro" to { viewModel.updateMember("fam-1", "ana", "Ana", "ana@example.test", null, null, onDone, onError) },
            "Error al actualizar el nombre" to { viewModel.updateDisplayName("Yo", onDone, onError) },
            "El código no es válido o ha caducado" to { viewModel.confirmEmailVerification("ABC", onDone, onError) },
            "No se pudo guardar la valoración" to { viewModel.submitRating("r1", 4, null, null, onDone, onError) }
        )

        asked.forEachIndexed { index, (_, ask) ->
            ask()
            advanceUntilIdle()
            assertEquals(index + 1, done)
        }
        runCurrent()
        assertEquals(emptyList<String>(), errors)
        assertEquals("Cada una dice que ha salido", asked.size, messages.size)

        messages.clear()
        coEvery { members.createFamily(any()) } throws IllegalStateException("HTTP 500")
        coEvery { members.invite(any(), any(), any()) } throws IllegalStateException("HTTP 500")
        coEvery { members.updateMember(any(), any(), any(), any(), any(), any()) } throws IllegalStateException("HTTP 500")
        coEvery { users.updateDisplayName(any()) } throws IllegalStateException("HTTP 500")
        coEvery { auth.confirmEmailVerification(any()) } throws IllegalStateException("HTTP 500")
        coEvery { ratings.create(any(), any(), any()) } throws IllegalStateException("HTTP 500")
        asked.forEach { (_, ask) -> ask() }
        advanceUntilIdle()
        runCurrent()
        assertEquals(asked.map { it.first }.sorted(), errors.sorted())
        assertEquals(asked.size, done)
        assertEquals(emptyList<String>(), messages)
    }

    /** Se comparten entre recetas: las de otra dejarían editar una valoración equivocada. */
    @Test
    fun `las valoraciones de una receta no se ven en otra`() = runTest(mainDispatcherRule.dispatcher) {
        val ratings = mockk<org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository>(relaxed = true)
        every { container.recipeRatingRepository } returns ratings
        fun rating(id: String, recipe: String) =
            org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto(id, recipe, "yo", "Yo", 4, null, "", "", 1L, false)
        val late = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { ratings.loadRatings("lentejas") } returns listOf(rating("v1", "lentejas"))
        coEvery { ratings.loadRatings("tarta") } throws IllegalStateException("sin red")
        coEvery { ratings.loadRatings("sopa") } coAnswers { late.await(); listOf(rating("v3", "sopa")) }
        coEvery { ratings.create("sopa", any(), any()) } coAnswers { late.await(); rating("v4", "sopa") }
        val viewModel = buildViewModel()
        fun shown() = viewModel.recipeRatings.value.map { it.id }

        viewModel.loadRatings("lentejas")
        runCurrent()
        assertEquals(listOf("v1"), shown())
        viewModel.loadRatings("tarta")
        assertEquals(emptyList<String>(), shown())
        runCurrent()
        assertEquals(emptyList<String>(), shown())

        viewModel.loadRatings("sopa")
        viewModel.submitRating("sopa", 5, null, null, {}, {})
        runCurrent()
        viewModel.loadRatings("lentejas")
        late.complete(Unit)
        advanceUntilIdle()
        assertEquals("Lo que llega tarde es de otra receta", listOf("v1"), shown())
    }

    /** El servidor no dice si ese correo tiene cuenta: la aplicación tampoco puede darlo por hecho. */
    @Test
    fun `al invitar no se afirma que la persona ya este y se vuelven a leer los miembros`() = runTest(mainDispatcherRule.dispatcher) {
        val members = mockk<org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository>(relaxed = true)
        every { container.familyMemberRepository } returns members
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        advanceUntilIdle()

        viewModel.inviteMember("fam-1", "leo@example.test", "MEMBER", {}, {})
        advanceUntilIdle()
        runCurrent()

        assertEquals(listOf("Si ese correo ya tiene cuenta, la persona está ahora en la familia"), messages)
        coVerifyOrder { members.invite("fam-1", "leo@example.test", "MEMBER"); members.members() }
    }

    /** Si no, se perdería lo escrito. */
    @Test
    fun `si despensa o notas no se guardan el formulario sigue abierto y dice por que`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        givenStockAndNotesAnswer("No vale")
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        val problems = mutableListOf<String>()
        saveStockAndNotes(viewModel, { problems += it }) { throw AssertionError("se cerró") }.forEach { (_, action) ->
            problems.clear()
            action()
            advanceUntilIdle()
            runCurrent()
            assertEquals(listOf("No vale"), problems)
        }
        assertEquals("Se dice en el formulario, no abajo", emptyList<String>(), messages)
        coVerify(exactly = 0) { syncRepository.syncUntilComplete() }
    }

    /** El formulario sigue en pantalla hasta que se guarda. */
    @Test
    fun `dos toques seguidos en guardar crean un solo articulo`() = runTest(mainDispatcherRule.dispatcher) {
        every { container.syncRepository } returns mockk(relaxed = true)
        val written = kotlinx.coroutines.CompletableDeferred<String?>()
        coEvery { stockRepository.create(any(), any(), any(), any(), any(), any(), any()) } coAnswers { written.await() }
        val viewModel = buildViewModel()
        var closed = 0

        repeat(2) { viewModel.createStockItem("Sal", null, null, null, null, null, null, noProblem) { closed++ } }
        advanceUntilIdle()
        written.complete(null)
        advanceUntilIdle()
        assertEquals(1, closed)
        coVerify(exactly = 1) { stockRepository.create(any(), any(), any(), any(), any(), any(), any()) }

        viewModel.createStockItem("Pan", null, null, null, null, null, null, noProblem) { closed++ }
        advanceUntilIdle()
        assertEquals("el siguiente sí se guarda", 2, closed)
    }

    private fun givenStockAndNotesAnswer(problem: String?) {
        coEvery { stockRepository.create(any(), any(), any(), any(), any(), any(), any()) } returns problem
        coEvery { stockRepository.update(any(), any(), any(), any(), any(), any(), any()) } returns problem
        coEvery { familyNoteRepository.create(any(), any(), any(), any()) } returns problem
        coEvery { familyNoteRepository.update(any(), any(), any(), any()) } returns problem
    }

    private val noProblem: (String) -> Unit = { throw AssertionError(it) }

    private fun saveStockAndNotes(viewModel: RecetasViewModel, onProblem: (String) -> Unit = noProblem, onSaved: () -> Unit) = listOf<Pair<String, () -> Unit>>(
        FORBIDDEN_STOCK to { viewModel.createStockItem("Sal", null, null, null, null, null, null, onProblem, onSaved) },
        FORBIDDEN_STOCK to { viewModel.updateStockItem(mockk(relaxed = true), "Sal", null, null, null, null, null, onProblem, onSaved) },
        FORBIDDEN_NOTE to { viewModel.createNote("Nota", "Texto", false, null, onProblem, onSaved) },
        FORBIDDEN_NOTE to { viewModel.updateNote(mockk(relaxed = true), "Nota", "Texto", false, onProblem, onSaved) }
    )

    @Test
    fun `los cambios descartados se muestran y al enterarse se olvidan solo los que se veian`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        fun discarded(id: String) = org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity(
            id, "family-1", org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.NOTE, "Nota",
            org.gipsybuho.recetasfamiliares.data.local.DiscardedChange.EDIT, "vez-1"
        )
        val stored = MutableStateFlow(listOf(discarded("n-1")))
        every { syncRepository.discardedChanges } returns stored
        val viewModel = buildViewModel()
        backgroundScope.launch { viewModel.discardedChanges.collect {} }
        advanceUntilIdle()
        val shown = viewModel.discardedChanges.value
        stored.value += discarded("n-2")
        advanceUntilIdle()

        viewModel.acknowledgeDiscarded(shown)
        advanceUntilIdle()

        assertEquals(listOf(discarded("n-1")), shown)
        coVerify(exactly = 1) { syncRepository.forgetDiscarded(listOf(discarded("n-1"))) }
    }

    @Test
    fun `si la receta no se guarda el formulario sigue abierto y dice por que`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { recipeRepository.create(any(), any()) } throws RecipeNotSavedException("Las porciones deben estar entre 1 y 100.")
        coEvery { recipeRepository.update(any(), any(), any(), any()) } throws IllegalStateException("database is locked")
        val viewModel = buildViewModel()
        val errors = mutableListOf<String>()
        var closed = 0

        viewModel.createRecipe(RecipeInput("Tarta", servings = 0), null, { closed++ }) { errors += it }
        viewModel.updateRecipe(mockk(), emptyList(), emptyList(), RecipeInput("Tarta"), { closed++ }) { errors += it }
        advanceUntilIdle()

        assertEquals(0, closed)
        assertEquals(listOf("Las porciones deben estar entre 1 y 100.", "No se ha podido guardar. Prueba de nuevo."), errors)
        coVerify(exactly = 0) { syncRepository.syncUntilComplete() }
    }

    @Test
    fun `si el servidor rechaza una receta se explica que se queda en el movil`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } throws retrofit2.HttpException(
            retrofit2.Response.error<Any>(403, okhttp3.ResponseBody.Companion.run { "{}".toResponseBody(null) })
        )
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.createRecipe(RecipeInput("Tarta"), null, {}, {})
        advanceUntilIdle()

        assertEquals(setOf("Receta creada", FORBIDDEN_RECIPE), messages.toSet())
    }

    @Test
    fun `el editor de un producto solo se cierra si se ha guardado`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val item = mockk<org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity>(relaxed = true)
        val viewModel = buildViewModel()
        var closed = 0

        coEvery { shopping.updateItem(any(), any(), any(), any(), any()) } returns false
        viewModel.updateShoppingItem(item, "Pan", "", null, null) { closed++ }
        advanceUntilIdle()
        coEvery { shopping.updateItem(any(), any(), any(), any(), any()) } returns true
        viewModel.updateShoppingItem(item, "Pan", "", null, null) { closed++ }
        advanceUntilIdle()

        assertEquals(1, closed)
    }

    @Test
    fun `un renombrado que no se guarda se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        coEvery { shopping.renameList(any(), any()) } returns false
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.renameShoppingList(mockk(relaxed = true), "   ")
        advanceUntilIdle()

        assertEquals(listOf("No se ha podido guardar. Prueba de nuevo."), messages)
    }

    @Test
    fun `quitar un producto solo ofrece deshacer cuando se ha quitado`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val item = mockk<org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity>(relaxed = true)
        val viewModel = buildViewModel()
        var offered = 0

        coEvery { shopping.deleteItem(item) } returns true
        viewModel.deleteShoppingItem(item) { offered++ }
        advanceUntilIdle()
        coEvery { shopping.deleteItem(item) } returns false
        viewModel.deleteShoppingItem(item) { offered++ }
        advanceUntilIdle()

        assertEquals(1, offered)
    }

    @Test
    fun `deshacer devuelve el producto quitado tal como estaba`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val item = mockk<org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity>(relaxed = true)
        coEvery { shopping.restoreItem(item) } returns true
        val viewModel = buildViewModel()

        viewModel.restoreShoppingItem(item)
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.restoreItem(item) }
        coVerify(exactly = 0) { shopping.addItem(any(), any(), any(), any(), any()) }
    }
    /** Desde una receta: va a la última lista sin terminar. */
    @Test
    fun `lo que falta de una receta va a la lista abierta`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        every { shopping.shoppingLists } returns flowOf(listOf(shoppingList("vieja", completed = true), shoppingList("l1"), shoppingList("l2")))
        every { shopping.itemsFor("l1") } returns flowOf(listOf(shoppingItem("i1", "l1", "Pan")))
        coEvery { shopping.addItem(any(), any(), any(), any(), any()) } returns true
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.addMissingToShopping("Mantequilla", 66.66666, "g")
        viewModel.addMissingToShopping("pan", 1.0, "ud")
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.addItem(any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { shopping.addItem("l1", "Mantequilla", 66.667, "g", null) }
        coVerify(exactly = 0) { shopping.createList(any()) }
        assertEquals(listOf("Mantequilla, en la lista «Lista l1»", "pan ya está en la lista «Lista l1»"), messages)
    }

    @Test
    fun `sin lista abierta se crea una sola aunque se toque dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val lists = MutableStateFlow(emptyList<ShoppingListEntity>())
        every { shopping.shoppingLists } returns lists
        every { shopping.itemsFor(any()) } returns flowOf(emptyList())
        coEvery { shopping.createList(any()) } coAnswers { kotlinx.coroutines.delay(50); lists.value = listOf(shoppingList("nueva")); "nueva" }
        coEvery { shopping.addItem(any(), any(), any(), any(), any()) } returns true
        val viewModel = buildViewModel()

        viewModel.addMissingToShopping("Harina", null, null)
        viewModel.addMissingToShopping("Leche", 1.0, "l")
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.createList(any()) }
        coVerify(exactly = 1) { shopping.addItem("nueva", "Harina", null, null, null) }
        coVerify(exactly = 1) { shopping.addItem("nueva", "Leche", 1.0, "l", null) }
    }

    @Test
    fun `una cantidad que no es un numero no se guarda y se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.addShoppingItem("l1", "Arroz", "mucho", null, null)
        advanceUntilIdle()

        coVerify(exactly = 0) { shopping.addItem(any(), any(), any(), any(), any()) }
        assertEquals(listOf("La cantidad debe ser un número, por ejemplo 1,5"), messages)
    }

    @Test
    fun `un producto que no cumple los limites se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        coEvery { shopping.addItem(any(), any(), any(), any(), any()) } returns false
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.addShoppingItem("l1", "x".repeat(181), "", null, null)
        advanceUntilIdle()

        assertEquals(listOf(INVALID_SHOPPING_ITEM), messages)
    }

    /** Deslizar para actualizar también sube lo pendiente: un pull solo dejaría el push en conflicto. */
    @Test
    fun `actualizar sube lo pendiente antes de traer cambios`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        val viewModel = buildViewModel()

        viewModel.refresh()
        advanceUntilIdle()

        coVerify(exactly = 1) { syncRepository.syncUntilComplete() }
        coVerify(exactly = 0) { syncRepository.pullOnce() }
    }

    /** El pull se cortó varias veces en el tope de páginas: se dice que faltan cambios, no se calla. */
    @Test
    fun `actualizar avisa si aun quedan cambios por descargar`() = runTest(mainDispatcherRule.dispatcher) {
        val syncRepository = mockk<org.gipsybuho.recetasfamiliares.data.repository.SyncRepository>(relaxed = true)
        every { container.syncRepository } returns syncRepository
        coEvery { syncRepository.syncUntilComplete() } returnsMany listOf(false, true)
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }

        viewModel.refresh()
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(INCOMPLETE_SYNC), messages)
    }

    @Test
    fun `al agotar las paginas deja de ofrecer mas`() = runTest(mainDispatcherRule.dispatcher) {
        every { recipeRepository.totalPages } returns 2
        coEvery { recipeRepository.refresh() } returns Unit

        val viewModel = buildViewModel()
        backgroundScope.launch { viewModel.recipeHasMore.collect {} }

        viewModel.refresh()
        advanceUntilIdle()
        viewModel.loadNextRecipePage()
        advanceUntilIdle()

        assertFalse(viewModel.recipeHasMore.value)
    }

    // --- Sesion invalidada ---

    @Test
    fun `si la sesion se limpia por debajo el ViewModel vuelve a login`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = buildViewModel(loggedIn = true)
            backgroundScope.launch { viewModel.isLoggedIn.collect {} }
            advanceUntilIdle()
            assertTrue(viewModel.isLoggedIn.value)

            // El authenticator revoca la sesion: limpia el familyId y deja de
            // estar logueado. La UI no puede quedarse mostrando datos vacios.
            every { authRepository.isLoggedIn } returns false
            familyIdFlow.value = null
            advanceUntilIdle()

            assertFalse(viewModel.isLoggedIn.value)
        }

    // --- Perfil tras iniciar sesion ---

    @Test
    fun `tras iniciar sesion el perfil muestra el usuario sin reiniciar la aplicacion`() =
        runTest(mainDispatcherRule.dispatcher) {
            // El ViewModel se construye en la pantalla de login, con la sesion aun
            // vacia: es ahi donde _displayName y _email toman su valor inicial.
            every { sessionStore.displayName } returns null
            every { sessionStore.email } returns null

            val viewModel = buildViewModel(loggedIn = false)
            assertNull(viewModel.displayName.value)
            assertNull(viewModel.email.value)

            // AuthRepository.login persiste el usuario en la sesion (Repositories.kt).
            every { container.serverUrlStore.baseUrl } returns "https://casa.example.test/"
            coEvery { authRepository.login(any(), any(), "https://casa.example.test/", any()) } answers {
                every { sessionStore.displayName } returns "Emma"
                every { sessionStore.email } returns "emma@example.test"
                Unit
            }

            viewModel.login("emma@example.test", "clave-de-prueba") {}
            advanceUntilIdle()

            assertEquals(
                "El perfil no puede quedarse vacio hasta que se reinicie la aplicacion",
                "Emma",
                viewModel.displayName.value
            )
            assertEquals("emma@example.test", viewModel.email.value)
        }

    /** Tocar dos veces «Entrar», o corregir los datos sin esperar: vale lo último. */
    @Test
    fun `un segundo acceso descarta el primero`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel(loggedIn = false)
        every { container.serverUrlStore.baseUrl } returns "https://casa.example.test/"
        val steps = mutableListOf<String>()
        coEvery { authRepository.login(any(), any(), any(), any()) } coAnswers {
            val email = firstArg<String>()
            steps += "pide $email"
            try {
                if (email == "mal@example.test") awaitCancellation()
            } catch (e: CancellationException) {
                steps += "descarta $email"
                throw e
            }
        }
        val errors = mutableListOf<String>()

        viewModel.login("mal@example.test", "x") { errors += it }
        advanceUntilIdle()
        assertFalse(viewModel.isLoggedIn.value)
        viewModel.login("emma@example.test", "x") { errors += it }
        advanceUntilIdle()

        assertEquals(listOf("pide mal@example.test", "descarta mal@example.test", "pide emma@example.test"), steps)
        assertEquals("descartarlo no es un error que enseñar", emptyList<String>(), errors)
        assertTrue(viewModel.isLoggedIn.value)
    }

    @Test
    fun `elegir otro servidor descarta el acceso a medias antes de cambiar de direccion`() = runTest(mainDispatcherRule.dispatcher) {
        for (choose in listOf<(RecetasViewModel) -> Unit>({ it.saveServerBaseUrl("https://otro.example.test") {} }, { it.resetServerBaseUrl() })) {
            val viewModel = buildViewModel(loggedIn = false)
            val steps = mutableListOf<String>()
            var discarded = false
            var url = "https://casa.example.test/"
            val servers = mockk<ServerUrlStore>()
            every { container.serverUrlStore } returns servers
            every { servers.baseUrl } answers { url }
            every { servers.baseUrl = any() } answers { steps += "dirección"; url = firstArg() }
            every { servers.reset() } answers { steps += "dirección"; url = ServerUrlConfig.DEFAULT_API_BASE_URL }
            every { sessionStore.clear() } answers { steps += "sesión" }
            coEvery { authRepository.login(any(), any(), any(), any()) } coAnswers { try { awaitCancellation() } finally { discarded = true } }
            viewModel.login("emma@example.test", "x") { steps += it }
            advanceUntilIdle()

            choose(viewModel)
            advanceUntilIdle()

            assertTrue(discarded)
            assertEquals(listOf("sesión", "dirección"), steps)
            assertFalse(viewModel.isLoggedIn.value)
            assertEquals(url, viewModel.serverBaseUrl.value)
        }
    }

    /** Primero se cierra la sesión: su token no puede salir hacia el servidor nuevo. */
    @Test
    fun `con la sesion abierta elegir otro servidor la cierra antes de cambiar de direccion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()
        every { container.serverUrlStore.baseUrl } returns "https://casa.example.test/"

        viewModel.saveServerBaseUrl("https://casa.example.test") {}
        verify(exactly = 0) { sessionStore.clear() }
        viewModel.saveServerBaseUrl("https://otro.example.test") {}

        verifyOrder {
            sessionStore.clear()
            container.serverUrlStore.baseUrl = "https://otro.example.test/"
        }
        assertFalse(viewModel.isLoggedIn.value)
    }

    @Test
    fun `el nombre que llega tras salir no se le pone a quien entra despues`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()
        every { container.userRepository } returns userRepository
        every { sessionStore.userId } returns "u1"
        val answer = CompletableDeferred<UserResponseDto>()
        coEvery { userRepository.updateDisplayName(any()) } coAnswers { answer.await() }
        var done = false

        viewModel.updateDisplayName("Emma", { done = true }) {}
        advanceUntilIdle()
        viewModel.logout()
        every { sessionStore.userId } returns "u2"
        answer.complete(UserResponseDto("u1", "emma@example.test", "Emma", null, true))
        advanceUntilIdle()

        assertNull(viewModel.displayName.value)
        assertFalse(done)
    }

    @Test
    fun `borrar la cuenta solo cierra la sesion si no ha entrado otra persona`() = runTest(mainDispatcherRule.dispatcher) {
        for (now in listOf(null, "la de otra persona")) {
            val viewModel = buildViewModel()
            every { sessionStore.session } returns now

            viewModel.deleteAccount("x") {}
            advanceUntilIdle()

            assertEquals(now != null, viewModel.isLoggedIn.value)
        }
    }

    @Test
    fun `el avatar del servidor llega al perfil aunque no se haya subido en este dispositivo`() =
        runTest(mainDispatcherRule.dispatcher) {
            // Recien iniciada la sesion, avatar_url esta vacio en la sesion local:
            // el login no lo trae (AuthUserResponse no lo incluye) y solo lo escribia
            // uploadAvatar. Quien lo sabe es /users/me.
            every { sessionStore.avatarUrl } returns null

            val viewModel = buildViewModel()
            assertNull(viewModel.avatarUrl.value)

            every { container.userRepository } returns userRepository
            coEvery { userRepository.me() } returns UserResponseDto(
                id = "u1",
                email = "emma@example.test",
                displayName = "Emma",
                avatarUrl = AVATAR_URL,
                emailVerified = true
            )

            viewModel.loadAccountStatus()
            advanceUntilIdle()

            assertEquals(
                "El perfil no puede mostrar iniciales cuando el usuario ya tiene avatar",
                AVATAR_URL,
                viewModel.avatarUrl.value
            )
        }

    @Test
    fun `un cambio de familia normal no cierra la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel(loggedIn = true)
        backgroundScope.launch { viewModel.isLoggedIn.collect {} }
        advanceUntilIdle()

        familyIdFlow.value = FAMILY_B
        advanceUntilIdle()

        assertTrue(viewModel.isLoggedIn.value)
    }

    private fun recipe(id: String, title: String) = RecipeEntity(
        id = id,
        familyId = FAMILY_A,
        title = title,
        description = null,
        servings = null,
        prepMinutes = null,
        cookMinutes = null,
        difficulty = null,
        createdAt = CREATED_AT,
        updatedAt = CREATED_AT,
        syncVersion = 1L,
        deleted = false
    )

    private fun ingredient(id: String, recipeId: String, name: String) = RecipeIngredientEntity(
        id = id,
        recipeId = recipeId,
        position = 0,
        name = name,
        quantity = null,
        unit = null,
        note = null,
        createdAt = CREATED_AT,
        updatedAt = CREATED_AT,
        syncVersion = 1L,
        deleted = false
    )

    private fun stockItem(id: String, name: String) = StockItemEntity(
        id = id,
        familyId = FAMILY_A,
        name = name,
        quantity = 1.0,
        unit = "kg",
        lowStockThreshold = null,
        expiresAt = null,
        note = null,
        createdAt = CREATED_AT,
        updatedAt = CREATED_AT,
        syncVersion = 1L,
        deleted = false
    )

    // --- Lista de la compra ---

    @Test
    fun `parseQuantity acepta coma y punto`() {
        assertEquals(1.5, parseQuantity("1,5"))
        assertEquals(2.0, parseQuantity(" 2 "))
        assertNull(parseQuantity(""))
        assertNull(parseQuantity("mucho"))
        assertNull(parseQuantity("-1"))
    }

    @Test
    fun `la lista nueva propone Compra del dia`() {
        assertEquals("Compra del 17 de diciembre", defaultShoppingListName(java.time.LocalDate.of(2026, 12, 17)))
    }

    @Test
    fun `suggestionsFor combina historial despensa y recetas sin repetir lo que ya esta en la lista`() =
        runTest(mainDispatcherRule.dispatcher) {
            val shoppingRepository = mockk<ShoppingListRepository>(relaxed = true)
            every { container.shoppingListRepository } returns shoppingRepository
            every { shoppingRepository.history } returns flowOf(listOf(
                shoppingItem("h1", "lista-vieja", "Aceitunas"),
                shoppingItem("h2", "lista-vieja", "Leche")
            ))
            every { shoppingRepository.itemsFor("abierta") } returns flowOf(listOf(
                shoppingItem("c1", "abierta", "leche")
            ))
            val viewModel = buildViewModel(
                stock = listOf(stockItem("Arroz")),
                ingredients = listOf(ingredient("Ajo"))
            )

            val found = viewModel.suggestionsFor("abierta", flowOf("a")).first()
            val withLeche = viewModel.suggestionsFor("abierta", flowOf("le")).first()

            assertEquals(listOf("Aceitunas", "Arroz", "Ajo"), found.map { it.name })
            assertTrue("lo que ya está en la lista no se sugiere", withLeche.isEmpty())
        }

    private fun shoppingList(id: String, completed: Boolean = false) =
        ShoppingListEntity(id, "f1", "Lista $id", null, null, null, completed, "", "", 1L, false)

    private fun shoppingItem(id: String, listId: String, name: String) = ShoppingListItemEntity(
        id, listId, 1, name, null, null, false, null, CREATED_AT, CREATED_AT, 1L, false
    )

    private fun stockItem(name: String) = StockItemEntity(
        "s-$name", FAMILY_A, name, null, null, null, null, null, CREATED_AT, CREATED_AT, 1L, false
    )

    private fun ingredient(name: String) = RecipeIngredientEntity(
        "i-$name", "receta", 1, name, null, null, null, CREATED_AT, CREATED_AT, 1L, false
    )

    private fun photo(id: String, recipeId: String) = RecipePhotoEntity(
        id = id,
        recipeId = recipeId,
        position = 0,
        url = "https://api.example.test/uploads/$id.jpg",
        thumbnailUrl = "https://api.example.test/uploads/thumbs/$id.jpg",
        caption = null,
        contentType = "image/jpeg",
        sizeBytes = 1_000L,
        createdAt = CREATED_AT,
        updatedAt = CREATED_AT,
        syncVersion = 1L,
        deleted = false
    )

    private companion object {
        const val FAMILY_A = "fam-a"
        const val FAMILY_B = "fam-b"
        const val CREATED_AT = "2026-08-05T10:00:00Z"
        const val AVATAR_URL = "https://api.example.test/uploads/avatar-u1.jpg"
    }
}
