package org.gipsybuho.recetasfamiliares.ui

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
        every { sessionStore.familyId } answers { familyIdFlow.value }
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

    /** Lo que llega o se abre mientras se pregunta al servidor no lo sabe su respuesta. */
    @Test
    fun `la respuesta de las novedades no borra lo que llega ni devuelve lo ya visto`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val answer = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        coEvery { live.members.familyActivity() } coAnswers { answer.await() }
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        viewModel.loadFamilyActivity()
        runCurrent()

        live.activity("""{"section":"RECIPE","actorUserId":"otra"}""")
        live.activity("""{"section":"NOTE","actorUserId":"otra"}""")
        runCurrent()
        viewModel.markSectionSeen("NOTE")
        answer.complete(com.google.gson.Gson().fromJson("""{"recipe":false,"note":true,"stock":true}""", org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto::class.java))
        advanceUntilIdle()

        assertEquals(setOf("RECIPE", "STOCK"), viewModel.sectionsWithUnseenActivity.value)
        coVerify(exactly = 1) { live.members.markSectionSeen("NOTE") }
    }

    private fun news(json: String) =
        com.google.gson.Gson().fromJson(json, org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto::class.java)

    @Test
    fun `lo que se abre mientras se pregunta no se vuelve a encender`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val second = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        var first = true
        coEvery { live.members.familyActivity() } coAnswers { if (first) news("""{"note":true}""").also { first = false } else second.await() }
        val viewModel = buildViewModel()
        viewModel.loadFamilyActivity()
        runCurrent()
        assertEquals(setOf("NOTE"), viewModel.sectionsWithUnseenActivity.value)
        viewModel.loadFamilyActivity()
        runCurrent()

        viewModel.markSectionSeen("NOTE")
        second.complete(news("""{"note":true}""")) // el servidor contestó antes de saber que se había abierto
        advanceUntilIdle()

        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
        coVerify(exactly = 1) { live.members.markSectionSeen("NOTE") }
    }

    /** El servidor da por visto todo lo que haya al decírselo: decirlo por una pregunta antigua taparía lo publicado entretanto. */
    @Test
    fun `abrir sin aviso a la vista no confirma despues lo que nadie ha visto`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val late = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        coEvery { live.members.familyActivity() } coAnswers { late.await() }
        val viewModel = buildViewModel()
        viewModel.loadFamilyActivity()
        runCurrent()
        viewModel.markSectionSeen("NOTE") // aún no se sabe que hay algo; después se publica otra, sin que llegue su aviso
        late.complete(news("""{"note":true}"""))
        advanceUntilIdle()

        coVerify(exactly = 0) { live.members.markSectionSeen(any()) }
        assertEquals(setOf("NOTE"), viewModel.sectionsWithUnseenActivity.value) // sigue pendiente hasta que se entre

        viewModel.markSectionSeen("NOTE")
        advanceUntilIdle()
        coVerify(exactly = 1) { live.members.markSectionSeen("NOTE") }
        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
    }

    /** Decir que se ha visto borra lo último para el servidor: solo se dice si alguien lo ha abierto aquí. */
    @Test
    fun `una respuesta atrasada no da por vistas las novedades que nadie ha abierto`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val late = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        var asked = 0
        coEvery { live.members.familyActivity() } coAnswers { if (asked++ == 0) late.await() else news("{}") }
        val viewModel = buildViewModel()
        viewModel.loadFamilyActivity()
        viewModel.loadFamilyActivity() // entre medias se han abierto en otro dispositivo
        runCurrent()

        late.complete(news("""{"note":true}"""))
        advanceUntilIdle()

        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
        coVerify(exactly = 0) { live.members.markSectionSeen(any()) }
    }

    @Test
    fun `lo que llega mientras se pregunta no se da por visto sin abrirlo`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val late = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        coEvery { live.members.familyActivity() } coAnswers { late.await() }
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        viewModel.loadFamilyActivity()
        live.activity("""{"section":"NOTE","actorUserId":"otra"}""")
        runCurrent()
        late.complete(news("""{"note":true}"""))
        advanceUntilIdle()

        assertEquals(setOf("NOTE"), viewModel.sectionsWithUnseenActivity.value)
        coVerify(exactly = 0) { live.members.markSectionSeen(any()) }
    }

    /** Si al abrirlo ya se le dijo, repetirlo taparía lo que haya llegado después. */
    @Test
    fun `lo que ya se dijo que se ha visto no se repite`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val late = kotlinx.coroutines.CompletableDeferred<org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto>()
        coEvery { live.members.familyActivity() } coAnswers { late.await() }
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        viewModel.loadFamilyActivity()
        live.activity("""{"section":"NOTE","actorUserId":"otra"}""")
        runCurrent()
        viewModel.markSectionSeen("NOTE")
        viewModel.markSectionSeen("NOTE") // otra vez, ya sin novedades a la vista
        late.complete(news("""{"note":true}"""))
        advanceUntilIdle()

        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
        coVerify(exactly = 1) { live.members.markSectionSeen("NOTE") }
    }

    @Test
    fun `lo visto en otro dispositivo se apaga al volver a preguntar`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        coEvery { live.members.familyActivity() } returns
            com.google.gson.Gson().fromJson("{}", org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto::class.java)
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        live.activity("""{"section":"RECIPE","actorUserId":"otra"}""")
        runCurrent()

        viewModel.loadFamilyActivity()
        advanceUntilIdle()

        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
    }

    /** El aviso llega a la persona, esté en la familia que esté, y no dice de cuál es la conversación. */
    @Test
    fun `los privados de otra familia no cuentan en esta`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        coEvery { live.privates.listConversations(FAMILY_A) } returns listOf(conversation("aqui"))
        val viewModel = buildViewModel()
        viewModel.startChatBadge()

        live.inbox("alli")
        live.inbox("aqui")
        advanceUntilIdle()
        live.inbox("alli")
        live.inbox("aqui")
        advanceUntilIdle()

        assertEquals(mapOf("aqui" to 2), viewModel.privateChatUnread.value)
        coVerify(exactly = 2) { live.privates.listConversations(any()) } // las conocidas no se vuelven a preguntar
    }

    @Test
    fun `sin saber de quien es un privado se avisa y la lista lo aclara`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        coEvery { live.privates.listConversations(any()) } throws java.io.IOException("sin red")
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        live.inbox("alli")
        advanceUntilIdle()
        assertEquals(mapOf("alli" to 1), viewModel.privateChatUnread.value)

        coEvery { live.privates.listConversations(any()) } returns listOf(conversation("aqui"))
        viewModel.loadConversations()
        advanceUntilIdle()

        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)
    }

    @Test
    fun `mientras se pregunta de quien es un privado no cuenta y una lista anterior no lo adelanta`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val first = kotlinx.coroutines.CompletableDeferred<List<org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto>>()
        val second = kotlinx.coroutines.CompletableDeferred<List<org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto>>()
        val answers = ArrayDeque(listOf(first, second))
        coEvery { live.privates.listConversations(any()) } coAnswers { answers.removeFirst().await() }
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        viewModel.loadConversations()
        runCurrent()
        live.inbox("alli")
        runCurrent()
        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)

        first.complete(listOf(conversation("aqui")))
        runCurrent()
        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)

        second.complete(listOf(conversation("aqui")))
        runCurrent()
        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)
    }

    @Test
    fun `una lista de conversaciones pedida antes no quita la que se acaba de abrir`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val first = kotlinx.coroutines.CompletableDeferred<List<org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto>>()
        val answers = ArrayDeque(listOf(first, kotlinx.coroutines.CompletableDeferred(listOf(conversation("aqui"), conversation("nueva")))))
        coEvery { live.privates.listConversations(any()) } coAnswers { answers.removeFirst().await() }
        val viewModel = buildViewModel()
        viewModel.loadConversations()
        viewModel.loadConversations()
        runCurrent()

        first.complete(listOf(conversation("aqui")))
        runCurrent()

        assertEquals(listOf("aqui", "nueva"), viewModel.conversations.value.map { it.conversationId })
    }

    @Test
    fun `un privado que se aclara tarde no cuenta en la familia siguiente`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        val answer = kotlinx.coroutines.CompletableDeferred<List<org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto>>()
        coEvery { live.privates.listConversations(any()) } coAnswers { answer.await() }
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        live.inbox("aqui")
        runCurrent()

        viewModel.stopChatBadge()
        familyIdFlow.value = FAMILY_B
        viewModel.startChatBadge()
        answer.complete(listOf(conversation("aqui")))
        advanceUntilIdle()

        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)
    }

    @Test
    fun `lo que una persona tenia sin leer no cuenta para otra que entra en la misma familia`() = runTest(mainDispatcherRule.dispatcher) {
        val live = Live()
        coEvery { live.privates.listConversations(any()) } returns listOf(conversation("aqui"))
        val viewModel = buildViewModel()
        viewModel.startChatBadge()
        live.inbox("aqui")
        advanceUntilIdle()
        assertEquals(mapOf("aqui" to 1), viewModel.privateChatUnread.value)

        viewModel.stopChatBadge()
        every { sessionStore.userId } returns "otra"
        viewModel.startChatBadge()
        viewModel.loadConversations()
        advanceUntilIdle()

        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)
    }

    /** Primero se cierra la sesión: su token no puede salir hacia el servidor nuevo. */
    @Test
    fun `elegir otro servidor cierra la sesion antes de cambiar de direccion`() = runTest(mainDispatcherRule.dispatcher) {
        val home = "https://casa.example.test/"
        for (choose in listOf<(RecetasViewModel) -> Unit>({ it.saveServerBaseUrl("https://otro.example.test") {} }, { it.resetServerBaseUrl() })) {
            val steps = mutableListOf<String>()
            val viewModel = buildViewModel()
            every { container.serverUrlStore.baseUrl } returns home
            every { container.serverUrlStore.baseUrl = any() } answers { steps += "dirección" }
            every { container.serverUrlStore.reset() } answers { steps += "dirección" }
            every { sessionStore.clear() } answers { steps += "sesión" }

            viewModel.saveServerBaseUrl(home) {}
            assertEquals("con el mismo no se cierra", listOf("dirección"), steps)
            choose(viewModel)

            assertEquals(listOf("dirección", "sesión", "dirección"), steps)
            assertFalse(viewModel.isLoggedIn.value)
        }
    }

    private fun conversation(id: String) = com.google.gson.Gson().fromJson(
        """{"conversationId":"$id","otherUserId":"otra","otherUserDisplayName":"Otra"}""",
        org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto::class.java
    )

    /** La conexión de avisos, para mandar los que hagan falta. */
    private inner class Live {
        val members = mockk<org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository>(relaxed = true)
        val privates = mockk<org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository>(relaxed = true)
        private val onInbox = io.mockk.slot<(org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateInboxPingDto) -> Unit>()
        private val onActivity = io.mockk.slot<(org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto) -> Unit>()

        init {
            val chat = mockk<org.gipsybuho.recetasfamiliares.data.repository.ChatRepository>(relaxed = true)
            every { container.chatRepository } returns chat
            every { container.familyMemberRepository } returns members
            every { container.privateChatRepository } returns privates
            every { chat.openRealtime(any(), any(), any(), any(), any(), capture(onInbox), any(), capture(onActivity), any()) } returns mockk(relaxed = true)
            every { sessionStore.userId } returns "yo"
        }

        fun activity(json: String) = onActivity.captured(com.google.gson.Gson().fromJson(json, org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto::class.java))

        fun inbox(conversation: String) = onInbox.captured(com.google.gson.Gson().fromJson("""{"conversationId":"$conversation","senderUserId":"otra"}""", org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateInboxPingDto::class.java))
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
            "No se ha podido invitar. Revisa el correo y la conexión. Solo puede invitar quien administra la familia." to { viewModel.inviteMember("fam-1", "leo@example.test", "MEMBER", onDone, onError) },
            "No se pudo actualizar el miembro" to { viewModel.updateMember("fam-1", "ana", "Ana", "ana@example.test", null, null, onDone, onError) },
            "Error al actualizar el nombre" to { viewModel.updateDisplayName("Yo", onDone, onError) },
            "El código no es válido o ha caducado" to { viewModel.confirmEmailVerification("ABC", onDone, onError) },
            "No se pudo guardar la valoración" to { viewModel.submitRating("r1", 4, null, null, onDone, onError) },
            "No se pudo eliminar la valoración" to { viewModel.deleteRating("r1", "v1", onDone, onError) }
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
        coEvery { ratings.delete(any(), any()) } throws IllegalStateException("HTTP 500")
        asked.forEach { (_, ask) -> ask() }
        advanceUntilIdle()
        runCurrent()
        assertEquals(asked.map { it.first }.sorted(), errors.sorted())
        assertEquals(asked.size, done)
        assertEquals(emptyList<String>(), messages)

        // Si entretanto se ha quedado sin familia, el formulario tampoco se queda enviando
        familyIdFlow.value = null
        asked.first { it.first == "No se pudo guardar la valoración" }.second()
        assertEquals(asked.size + 1, errors.size)

        // Y si ya no hay formulario, se dice en el aviso de siempre; pero no a otra persona que haya entrado después
        val tell = viewModel.teller()
        tell("No ha podido ser")
        advanceUntilIdle()
        runCurrent()
        assertEquals(listOf("No ha podido ser"), messages)
        every { sessionStore.userId } returns "luis"
        tell("Tampoco")
        advanceUntilIdle()
        runCurrent()
        assertEquals(listOf("No ha podido ser"), messages)
    }

    @Test
    fun `lo que borra una persona no se le dice a la siguiente`() = runTest(mainDispatcherRule.dispatcher) {
        val ratings = mockk<org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository>(relaxed = true)
        every { container.recipeRatingRepository } returns ratings
        coEvery { ratings.delete(any(), any()) } coAnswers { kotlinx.coroutines.delay(50) }
        every { sessionStore.userId } returns "ana"
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        var done = 0
        viewModel.deleteRating("r1", "v1", { done++ }) {}
        kotlinx.coroutines.delay(10)
        every { sessionStore.userId } returns "luis"
        advanceUntilIdle()
        runCurrent()
        assertEquals(0, done)
        assertEquals(emptyList<String>(), messages)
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

        viewModel.createStockItem("Sal", null, null, null, null, null, null, noProblem) { closed++ }
        val refused = mutableListOf<String>()
        viewModel.createStockItem("Sal", null, null, null, null, null, null, { refused += it }) { throw AssertionError("se cerró") }
        assertEquals("se contesta: si no, su formulario no dejaría salir", listOf("No se ha podido guardar. Prueba de nuevo."), refused)
        advanceUntilIdle()
        written.complete(null)
        advanceUntilIdle()
        assertEquals(1, closed)
        coVerify(exactly = 1) { stockRepository.create(any(), any(), any(), any(), any(), any(), any()) }

        viewModel.createStockItem("Pan", null, null, null, null, null, null, noProblem) { closed++ }
        advanceUntilIdle()
        assertEquals("el siguiente sí se guarda", 2, closed)
    }

    /** La ficha de la receta espera a que acabe para saber qué fotos acaba de añadir otra persona. */
    @Test
    fun `la descarga de fotos avisa al acabar aunque falle`() = runTest(mainDispatcherRule.dispatcher) {
        val photo = org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity("f1", "r1", 0, "/f1.jpg", null, null, null, null, "", "", 1L, false)
        coEvery { container.recipePhotoRepository.loadPhotos("r1") } returns listOf(photo) andThenThrows java.io.IOException()
        val viewModel = buildViewModel()
        val ended = mutableListOf<List<org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity>>()

        repeat(2) { viewModel.loadPhotos("r1") { ended += it } }
        advanceUntilIdle()

        assertEquals(listOf(listOf(photo), emptyList()), ended)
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
        coEvery { recipeRepository.create(any(), any()) } throws RecipeNotSavedException("Las raciones deben estar entre 1 y 100.")
        coEvery { recipeRepository.update(any(), any(), any(), any()) } throws IllegalStateException("database is locked")
        val viewModel = buildViewModel()
        val errors = mutableListOf<String>()
        var closed = 0

        viewModel.createRecipe(RecipeInput("Tarta", servings = 0), null, { closed++ }) { errors += it }
        viewModel.updateRecipe(mockk(), emptyList(), emptyList(), RecipeInput("Tarta"), { closed++ }) { errors += it }
        advanceUntilIdle()

        assertEquals(0, closed)
        assertEquals(listOf("Las raciones deben estar entre 1 y 100.", "No se ha podido guardar. Prueba de nuevo."), errors)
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
        coEvery { shopping.addToListOrNew(any(), any(), any(), any(), any(), any(), any()) } returns true
        every { sessionStore.userId } returns "ana"
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.familyMessage.collect { messages += it } }

        viewModel.addMissingToShopping(FAMILY_A, "Mantequilla", 66.66666, "g")
        viewModel.addMissingToShopping(FAMILY_A, "pan", 1.0, "ud")
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.addToListOrNew(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { shopping.addToListOrNew(FAMILY_A, "l1", any(), "Mantequilla", 66.667, "g", any()) }
        assertEquals(listOf("Mantequilla, en la lista «Lista l1»", "pan ya está en la lista «Lista l1»"), messages)
    }

    /** Con menos raciones puede salir menos de lo que guarda el servidor: apuntar cero no diría nada. */
    @Test
    fun `una cantidad muy pequena no se apunta como cero`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        every { shopping.shoppingLists } returns flowOf(listOf(shoppingList("l1")))
        every { shopping.itemsFor("l1") } returns flowOf(emptyList())
        every { sessionStore.userId } returns "ana"
        val viewModel = buildViewModel()

        viewModel.addMissingToShopping(FAMILY_A, "Azafrán", 0.001 / 4, "kg")
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.addToListOrNew(FAMILY_A, "l1", any(), "Azafrán", 0.001, "kg", any()) }
    }

    @Test
    fun `sin lista abierta se crea una sola aunque se toque dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        val lists = MutableStateFlow(emptyList<ShoppingListEntity>())
        every { shopping.shoppingLists } returns lists
        every { shopping.itemsFor(any()) } returns flowOf(emptyList())
        coEvery { shopping.addToListOrNew(any(), any(), any(), any(), any(), any(), any()) } coAnswers { kotlinx.coroutines.delay(50); lists.value = listOf(shoppingList("nueva")); true }
        val viewModel = buildViewModel()

        viewModel.addMissingToShopping(FAMILY_A, "Harina", null, null)
        viewModel.addMissingToShopping(FAMILY_A, "Leche", 1.0, "l")
        advanceUntilIdle()

        coVerify(exactly = 1) { shopping.addToListOrNew(FAMILY_A, null, any(), "Harina", null, null, any()) }
        coVerify(exactly = 1) { shopping.addToListOrNew(FAMILY_A, "nueva", any(), "Leche", 1.0, "l", any()) }
    }

    private class Missing(
        val shopping: ShoppingListRepository, val viewModel: RecetasViewModel, val messages: List<String>,
        val items: MutableStateFlow<List<ShoppingListItemEntity>>
    )

    /** Con una lista abierta. [looking], lo que se tarda en mirar qué lleva ya; [writing], lo que se espera a poder escribir. */
    private fun kotlinx.coroutines.test.TestScope.missing(looking: Long = 0, writing: Long = 0): Missing {
        val shopping = mockk<ShoppingListRepository>(relaxed = true)
        every { container.shoppingListRepository } returns shopping
        every { shopping.shoppingLists } returns flowOf(listOf(shoppingList("l1")))
        val items = MutableStateFlow(emptyList<ShoppingListItemEntity>())
        every { shopping.itemsFor("l1") } returns kotlinx.coroutines.flow.flow { kotlinx.coroutines.delay(looking); emit(items.value) }
        coEvery { shopping.addToListOrNew(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            kotlinx.coroutines.delay(writing)
            arg<() -> Boolean>(6)().also { if (it) items.value += shoppingItem("i${items.value.size}", "l1", arg(3)) }
        }
        every { sessionStore.userId } returns "ana"
        val viewModel = buildViewModel()
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.familyMessage.collect { messages += it } }
        return Missing(shopping, viewModel, messages, items)
    }

    private fun Missing.added(times: Int) = assertEquals(times, items.value.size)

    @Test
    fun `dos toques seguidos en lo mismo lo apuntan una vez`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(looking = 50)
        repeat(2) { test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg") }
        advanceUntilIdle()

        test.added(1)
        assertEquals(listOf("Harina, en la lista «Lista l1»", "Harina ya está en la lista «Lista l1»"), test.messages)
    }

    /** La receta que se va tarda un instante en desaparecer: tocarla entonces no apunta lo de A en B. */
    @Test
    fun `lo de una receta de otra familia no se apunta en la activa`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing()
        test.viewModel.addMissingToShopping(FAMILY_B, "Harina", 1.0, "kg")
        advanceUntilIdle()

        test.added(0)
        assertEquals(emptyList<String>(), test.messages)
    }

    @Test
    fun `si entra otra persona en la misma familia lo que esperaba no se apunta ni se cuenta`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(looking = 50)
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg") // espera su turno
        kotlinx.coroutines.delay(10)
        every { sessionStore.userId } returns "luis"
        advanceUntilIdle()

        test.added(0)
        assertEquals(emptyList<String>(), test.messages)
    }

    /** Lo repetido se dice con el nombre de la lista: si la familia ya es otra, tampoco. */
    @Test
    fun `lo repetido no se cuenta si la familia ha cambiado`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(looking = 50)
        every { test.shopping.itemsFor("l1") } returns kotlinx.coroutines.flow.flow { kotlinx.coroutines.delay(50); emit(listOf(shoppingItem("i1", "l1", "Harina"))) }
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
        kotlinx.coroutines.delay(10)
        every { sessionStore.familyId } returns FAMILY_B
        advanceUntilIdle()

        assertEquals(emptyList<String>(), test.messages)
    }

    @Test
    fun `solo quien administra apunta desde una receta`() = runTest(mainDispatcherRule.dispatcher) {
        for ((role, times) in listOf("MEMBER" to 0, null to 0, "ADMIN" to 1, "OWNER" to 1)) {
            val test = missing()
            every { sessionStore.familyRoleFlow } returns MutableStateFlow(role)
            test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
            advanceUntilIdle()

            test.added(times)
            assertEquals(role, if (times == 0) listOf(FORBIDDEN_SHOPPING) else listOf("Harina, en la lista «Lista l1»"), test.messages)
        }
    }

    @Test
    fun `si se deja de administrar mientras espera no se apunta`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(looking = 50)
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
        kotlinx.coroutines.delay(10)
        every { sessionStore.familyRoleFlow } returns MutableStateFlow("MEMBER")
        advanceUntilIdle()

        test.added(0)
        assertEquals(listOf(FORBIDDEN_SHOPPING), test.messages)
    }

    /** La escritura puede esperar a la base de datos: vale lo que se pueda hacer entonces, no al tocar. */
    @Test
    fun `si se deja de administrar esperando a escribir no se apunta ni se confirma`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(writing = 50)
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
        kotlinx.coroutines.delay(10)
        every { sessionStore.familyRoleFlow } returns MutableStateFlow("MEMBER")
        advanceUntilIdle()

        test.added(0)
        assertEquals(listOf(FORBIDDEN_SHOPPING), test.messages)
    }

    @Test
    fun `si la familia cambia esperando a escribir no se apunta ni se dice nada`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(writing = 50)
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", 1.0, "kg")
        kotlinx.coroutines.delay(10)
        every { sessionStore.familyId } returns FAMILY_B
        advanceUntilIdle()

        test.added(0)
        assertEquals(emptyList<String>(), test.messages)
    }

    /** Lo guardado de la última vez puede ser de otra familia: lleva de cuál es, y lo que se lee va siempre con la suya. */
    @Test
    fun `la despensa y la lista de una receta llevan su familia`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = buildViewModel()
        every { database.stockDao().observeStock(FAMILY_A) } returns flowOf(listOf(stockItem("s1", "Harina")))
        every { database.stockDao().observeStock(FAMILY_B) } returns kotlinx.coroutines.flow.flow { kotlinx.coroutines.delay(100); emit(emptyList()) }
        every { database.shoppingListDao().observeShoppingLists(any()) } answers { flowOf(if (firstArg<String>() == FAMILY_A) listOf(shoppingList("l1")) else emptyList()) }
        every { database.shoppingListItemDao().observeItems("l1", FAMILY_A) } returns flowOf(
            listOf(shoppingItem("i1", "l1", "Azúcar"), shoppingItem("i2", "l1", "Sal").copy(checked = true))
        )
        assertEquals(null, viewModel.household.value) // sin leer no es lo mismo que vacía

        val looking = backgroundScope.launch { viewModel.household.collect {} }
        runCurrent()
        assertEquals(Household(FAMILY_A, listOf(stockItem("s1", "Harina")), setOf("azucar")), viewModel.household.value)
        looking.cancel()
        kotlinx.coroutines.delay(6_000) // ya nadie lo mira

        familyIdFlow.value = FAMILY_B
        backgroundScope.launch { viewModel.household.collect {} }
        runCurrent()
        assertEquals(FAMILY_A, viewModel.household.value?.familyId) // aún es lo de antes, y lo dice
        kotlinx.coroutines.delay(200)
        assertEquals(Household(FAMILY_B, emptyList(), emptySet()), viewModel.household.value)
    }

    @Test
    fun `una valoracion que se guarda tarde no sale en otra receta`() = runTest(mainDispatcherRule.dispatcher) {
        val ratings = mockk<org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository>(relaxed = true)
        every { container.recipeRatingRepository } returns ratings
        coEvery { ratings.loadRatings(any()) } returns emptyList()
        coEvery { ratings.create(any(), any(), any()) } coAnswers { kotlinx.coroutines.delay(50); mockk(relaxed = true) }
        val viewModel = buildViewModel()
        viewModel.loadRatings("r1")
        viewModel.submitRating("r1", 5, null, null, {}) {}
        kotlinx.coroutines.delay(10)
        viewModel.loadRatings("r2")
        advanceUntilIdle()
        assertEquals(emptyList<Any>(), viewModel.recipeRatings.value)

        viewModel.submitRating("r2", 5, null, null, {}) {}
        advanceUntilIdle()
        assertEquals(1, viewModel.recipeRatings.value.size)

        // Ni si entre medias cambia la familia o la cuenta
        for (change in listOf({ every { sessionStore.familyId } returns FAMILY_B }, { every { sessionStore.userId } returns "luis" })) {
            every { sessionStore.familyId } returns FAMILY_A
            every { sessionStore.userId } returns "ana"
            viewModel.loadRatings("r2")
            viewModel.loadRatings("r1")
            viewModel.submitRating("r1", 5, null, null, {}) {}
            kotlinx.coroutines.delay(10)
            change()
            advanceUntilIdle()
            assertEquals(emptyList<Any>(), viewModel.recipeRatings.value)
        }
    }

    @Test
    fun `las valoraciones son las de la receta abierta`() = runTest(mainDispatcherRule.dispatcher) {
        val ratings = mockk<org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository>(relaxed = true)
        every { container.recipeRatingRepository } returns ratings
        val first = mockk<org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto>(relaxed = true)
        val second = mockk<org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto>(relaxed = true)
        coEvery { ratings.loadRatings("r1") } returns listOf(first)
        coEvery { ratings.loadRatings("r2") } coAnswers { kotlinx.coroutines.delay(50); listOf(second) }
        val viewModel = buildViewModel()
        viewModel.loadRatings("r1")
        advanceUntilIdle()
        assertEquals(listOf(first), viewModel.recipeRatings.value)

        viewModel.loadRatings("r2")
        assertEquals(emptyList<Any>(), viewModel.recipeRatings.value) // mientras llegan, no las de la otra
        viewModel.loadRatings("r1")
        advanceUntilIdle()
        assertEquals(listOf(first), viewModel.recipeRatings.value) // las de r2 llegan tarde
    }

    @Test
    fun `si la familia cambia mientras se mira la lista no se apunta en la otra`() = runTest(mainDispatcherRule.dispatcher) {
        val test = missing(looking = 50)
        test.viewModel.addMissingToShopping(FAMILY_A, "Harina", null, null)
        kotlinx.coroutines.delay(10)
        every { sessionStore.familyId } returns FAMILY_B
        advanceUntilIdle()

        test.added(0)
        assertEquals(emptyList<String>(), test.messages)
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
            coEvery { authRepository.login(any(), any(), "https://casa.example.test/") } answers {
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
        ShoppingListEntity(id, FAMILY_A, "Lista $id", null, null, null, completed, "", "", 1L, false)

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
