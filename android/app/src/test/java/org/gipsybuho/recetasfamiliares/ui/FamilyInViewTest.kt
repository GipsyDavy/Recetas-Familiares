package org.gipsybuho.recetasfamiliares.ui

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModelStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.remote.ChatSocket
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatExportDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatHistoryDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatMessageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateInboxPingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageExportDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageHistoryDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UserResponseDto
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * La familia activa puede cambiar sola: si te sacan de ella, la aplicación pasa a otra al consultar tus familias.
 * Lo pedido viendo una familia no puede acabar en la otra.
 */
class FamilyInViewTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val api = mockk<RecetasApi>(relaxed = true)
    private val activeFamily = MutableStateFlow<String?>(A)
    private var user: String? = ME
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRole } returns "OWNER"
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
        every { userId } answers { user }
        every { setActiveFamily(any(), any()) } answers { activeFamily.value = firstArg() }
    }

    /** Sockets abiertos: de qué familia y conversación son, y lo que avisan. */
    private class Opened(
        val family: String,
        val message: (ChatMessageDto) -> Unit,
        val connected: (Boolean) -> Unit,
        val presence: (Set<String>) -> Unit,
        val conversation: String?,
        val inbox: (PrivateInboxPingDto) -> Unit,
        val privateMessage: (PrivateMessageDto) -> Unit,
        val activity: (FamilyActivityPingDto) -> Unit,
        val rejected: () -> Unit,
        val socket: ChatSocket
    )
    private val opened = mutableListOf<Opened>()
    private val chat = spyk(ChatRepository(api, mockk(relaxed = true), session, { "https://recetas.test/" })) {
        every { openRealtime(any(), any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            mockk<ChatSocket>(relaxed = true).also { opened += Opened(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), it) }
        }
    }
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { recipeRepository.recipes } returns emptyFlow()
        every { stockRepository.stockItems } returns emptyFlow()
        every { authRepository.isLoggedIn } answers { user != null }
        every { authRepository.logout() } answers { user = null; activeFamily.value = null }
        every { familyMemberRepository } returns FamilyMemberRepository(api, session)
        every { chatRepository } returns chat
        every { privateChatRepository } returns PrivateChatRepository(api) { "https://recetas.test/" }
    }
    private val viewModel by lazy { RecetasViewModel(container) }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.dispatcher) {
        coEvery { api.familyMembers(A) } returns listOf(ANA)
        coEvery { api.familyMembers(B) } returns listOf(ANA_IN_B)
        coEvery { api.chatMessages(any(), any(), any()) } returns ChatHistoryDto(emptyList(), false)
        coEvery { api.privateMessages(any(), any(), any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        coEvery { container.syncRepository.syncUntilComplete() } returns true
        try {
            body()
        } finally {
            viewModel.viewModelScope.cancel() // un chat abierto consulta sin parar y la prueba no acabaría
        }
    }

    @Test
    fun `lo pedido sobre una persona va a la familia en la que se veia`() = test {
        activeFamily.value = B
        viewModel.loadFamilyMembers()
        runCurrent()
        coEvery { api.updateMemberRole(A, ANA.userId, any()) } returns ANA.copy(role = "ADMIN")
        coEvery { api.updateMember(A, ANA.userId, any()) } returns ANA.copy(displayName = "Otro nombre")

        viewModel.updateMemberRole(A, ANA.userId, "ADMIN")
        viewModel.updateMember(A, ANA.userId, "Otro nombre", ANA.email, null, null, {}, {})
        viewModel.inviteMember(A, "nueva@example.test", "MEMBER", {}, {})
        viewModel.removeMember(A, ANA.userId)
        runCurrent()

        coVerify(exactly = 1) {
            api.updateMemberRole(A, ANA.userId, any())
            api.updateMember(A, ANA.userId, any())
            api.inviteMember(A, any())
            api.removeMember(A, ANA.userId)
        }
        coVerify(exactly = 0) {
            api.updateMemberRole(B, any(), any())
            api.updateMember(B, any(), any())
            api.inviteMember(B, any())
            api.removeMember(B, any())
        }
        assertEquals("La lista de la otra familia no cambia", listOf(ANA_IN_B), viewModel.familyMembers.value)
    }

    @Test
    fun `si el servidor corta el chat por una expulsion se pasa a la familia que queda`() = test {
        coEvery { api.families() } returns listOf(FamilyDto(id = B, name = "Los López", role = "MEMBER"))
        viewModel.startChatBadge()

        opened.single().rejected()
        runCurrent()

        assertEquals(B, activeFamily.value)
        assertEquals("Se escucha a la familia nueva", listOf(A, B), opened.map { it.family })
        verify { opened.first().socket.disconnect() }
        assertEquals("Ya no estás en la familia que veías. Ahora ves Los López", viewModel.familyNotice.value)
    }

    @Test
    fun `si no queda ninguna familia se cierran los chats y se avisa una vez`() = test {
        coEvery { api.families() } returns listOf(FamilyDto(id = A, name = "Los García", role = "MEMBER"))
        viewModel.loadFamilyInfo()
        viewModel.startChatBadge()
        viewModel.openChat()
        runCurrent()
        coEvery { api.families() } returns emptyList()

        opened.first().rejected()
        runCurrent()

        opened.forEach { verify { it.socket.disconnect() } }
        opened.last().connected(true)
        assertEquals("El chat ya no escucha", false, viewModel.chatConnected.value)
        assertEquals("Ya no estás en ninguna familia", viewModel.familyNotice.value)
        viewModel.familyNoticeShown("Ya no estás en ninguna familia")
        viewModel.loadFamilyInfo()
        runCurrent()
        assertNull(viewModel.familyNotice.value)
    }

    @Test
    fun `el aviso de quedarse sin familia no se pierde si se pregunta otra vez antes de verlo`() = test {
        coEvery { api.families() } returns listOf(FamilyDto(id = A, name = "Los García", role = "MEMBER"))
        viewModel.loadFamilyInfo()
        runCurrent()
        coEvery { api.families() } returns emptyList()
        repeat(2) { viewModel.loadFamilyInfo(); runCurrent() }

        assertEquals("Ya no estás en ninguna familia", viewModel.familyNotice.value)
    }

    @Test
    fun `si vuelve a la misma familia los chats se escuchan otra vez, una sola vez`() = test {
        val garcia = listOf(FamilyDto(id = A, name = "Los García", role = "MEMBER"))
        coEvery { api.families() } returns garcia
        viewModel.loadFamilyInfo()
        viewModel.startChatBadge()
        runCurrent()
        coEvery { api.families() } returns emptyList()
        opened.single().rejected()
        runCurrent()

        coEvery { api.families() } returns garcia
        viewModel.loadFamilyInfo()
        runCurrent()
        assertEquals(listOf(A, A), opened.map { it.family })
        assertEquals("Los García", viewModel.familyInfo.value?.name)
        assertNull(viewModel.familyNotice.value)

        viewModel.loadFamilyInfo()
        runCurrent()
        assertEquals("Y no se rehace más", 2, opened.size)
    }

    /** El servidor los rechazaría sin fin: no se abren hasta volver a tener familia. */
    @Test
    fun `sin familia no se abre ningun chat y al volver si`() = test {
        val garcia = listOf(FamilyDto(id = A, name = "Los García", role = "MEMBER"))
        coEvery { api.families() } returns emptyList()
        viewModel.startChatBadge()
        opened.single().rejected()
        runCurrent()
        assertEquals(true, viewModel.noFamily.value)

        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.startChatBadge()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(1, opened.size)
        coVerify(exactly = 0) { api.chatMessages(any(), any(), any()) }
        coVerify(exactly = 0) { api.privateMessages(any(), any(), any(), any()) }

        coEvery { api.families() } returns garcia
        viewModel.loadFamilyInfo()
        runCurrent()
        assertEquals(false, viewModel.noFamily.value)
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        assertEquals("El de avisos, el familiar y el privado", 4, opened.size)
    }

    /** Dos rechazos seguidos preguntan dos veces: la primera respuesta puede llegar la última, y ya no vale. */
    @Test
    fun `una respuesta anterior no cierra lo que ya se ha recuperado`() = test {
        for (staleLast in listOf(true, false)) {
            val stale = CompletableDeferred<List<FamilyDto>>()
            val fresh = CompletableDeferred<List<FamilyDto>>()
            coEvery { api.families() } coAnswers { stale.await() } coAndThen { fresh.await() }
            viewModel.startChatBadge()
            val socket = opened.last()
            viewModel.loadFamilyInfo()
            runCurrent()
            viewModel.loadFamilyInfo()
            runCurrent()

            val answers = listOf(
                { fresh.complete(listOf(FamilyDto(id = A, name = "Los García", role = "OWNER"))) },
                { stale.complete(emptyList()) }
            )
            for (answer in if (staleLast) answers else answers.reversed()) { answer(); runCurrent() }

            assertEquals("la anterior, la última: $staleLast", false, viewModel.noFamily.value)
            assertEquals("Los García", viewModel.familyInfo.value?.name)
            if (staleLast) verify(exactly = 0) { socket.socket.disconnect() }
            assertNull(viewModel.familyNotice.value)
        }
    }

    /** Sin red para la segunda, lo que dijo la primera sigue siendo lo último que se sabe. */
    @Test
    fun `si la ultima consulta falla vale la anterior`() = test {
        val first = CompletableDeferred<List<FamilyDto>>()
        coEvery { api.families() } coAnswers { first.await() } coAndThen { throw java.io.IOException("sin red") }
        viewModel.loadFamilyInfo()
        runCurrent()
        viewModel.loadFamilyInfo()
        runCurrent()

        first.complete(emptyList())
        runCurrent()

        assertEquals(true, viewModel.noFamily.value)
    }

    /** Y si entretanto la persona ha elegido otra, no se la saca de ella. */
    @Test
    fun `una respuesta anterior no deshace la familia elegida mientras tanto`() = test {
        val both = listOf(FamilyDto(id = A, name = "Los García", role = "OWNER"), FamilyDto(id = B, name = "Los López", role = "OWNER"))
        val stale = CompletableDeferred<List<FamilyDto>>()
        coEvery { api.families() } coAnswers { stale.await() } coAndThen { both }
        viewModel.loadFamilyInfo()
        runCurrent()
        viewModel.loadFamilyInfo()
        runCurrent()
        viewModel.switchActiveFamily(B)
        runCurrent()

        stale.complete(both.take(1))
        runCurrent()

        assertEquals(B, activeFamily.value)
        assertNull(viewModel.familyNotice.value)
    }

    /** Aquí no hay otra consulta que la deje atrás: la deja elegir. */
    @Test
    fun `elegir una familia deja atras lo que se habia preguntado`() = test {
        val both = listOf(FamilyDto(id = A, name = "Los García", role = "OWNER"), FamilyDto(id = B, name = "Los López", role = "OWNER"))
        for (late in listOf(both.take(1), emptyList())) {
            activeFamily.value = A
            val stale = CompletableDeferred<List<FamilyDto>>()
            coEvery { api.families() } returns both
            viewModel.loadFamilyInfo()
            runCurrent()
            coEvery { api.families() } coAnswers { stale.await() }
            viewModel.loadFamilyInfo()
            runCurrent()
            viewModel.switchActiveFamily(B)
            runCurrent()

            stale.complete(late)
            runCurrent()

            assertEquals(B, activeFamily.value)
            assertEquals(false, viewModel.noFamily.value)
            assertNull(viewModel.familyNotice.value)
        }
    }

    /** El aviso espera a que se lean otros, y entretanto se puede elegir otra familia. */
    @Test
    fun `recuperar una familia no pisa la ficha de la que se elige mientras espera su aviso`() = test {
        coEvery { api.families() } returns emptyList()
        viewModel.loadFamilyInfo()
        runCurrent()
        val reading = CompletableDeferred<Unit>()
        val reader = launch { viewModel.userMessage.collect { reading.await() } }
        repeat(2) { // uno se está leyendo y otro espera sitio
            viewModel.switchActiveFamily("otra")
            runCurrent()
        }
        coEvery { api.families() } returns
            listOf(FamilyDto(id = A, name = "Los García", role = "OWNER"), FamilyDto(id = B, name = "Los López", role = "OWNER"))
        viewModel.loadFamilyInfo()
        runCurrent()
        assertEquals(A, viewModel.familyInfo.value?.id)
        viewModel.switchActiveFamily(B)
        runCurrent()

        reading.complete(Unit)
        runCurrent()

        assertEquals(B, activeFamily.value)
        assertEquals(B, viewModel.familyInfo.value?.id)
        reader.cancel()
    }

    @Test
    fun `una conversacion que se estaba abriendo no se abre si se queda sin familia`() = test {
        val answer = CompletableDeferred<PrivateConversationDto>()
        coEvery { api.createOrGetConversation(A, any()) } coAnswers { answer.await() }
        var shown = false
        viewModel.createOrGetConversation(A, ANA.userId) { shown = true }
        runCurrent()
        coEvery { api.families() } returns emptyList()
        viewModel.loadFamilyInfo()
        runCurrent()

        answer.complete(PrivateConversationDto("c-1", ANA.userId, "Ana", null, null, null))
        runCurrent()

        assertEquals(false, shown)
    }

    /** La expulsaron con la aplicación cerrada: aún no se sabía ni el nombre de la familia. */
    @Test
    fun `quien se quedo sin familia con la aplicacion cerrada se entera al abrirla`() = test {
        coEvery { api.families() } returns emptyList()
        viewModel.loadFamilyInfo()
        runCurrent()
        assertEquals("Ya no estás en ninguna familia", viewModel.familyNotice.value)
    }

    @Test
    fun `a quien nunca ha tenido familia no se le dice que ya no la tiene`() = test {
        activeFamily.value = null
        coEvery { api.families() } returns emptyList()
        viewModel.loadFamilyInfo()
        runCurrent()
        assertNull(viewModel.familyNotice.value)
    }

    @Test
    fun `sin familia actualizar mira si ya se esta en alguna`() = test {
        val told = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { told += it } }
        coEvery { api.families() } returns emptyList()
        viewModel.loadFamilyInfo()
        runCurrent()

        val recipes = container.recipeRepository
        viewModel.refresh()
        runCurrent()
        assertEquals(listOf("Ya no estás en ninguna familia"), told)
        assertEquals(false, viewModel.isRefreshing.value)
        coVerify(exactly = 0) { recipes.refresh() }

        for (family in listOf(A, B)) {
            coEvery { api.families() } returns emptyList()
            viewModel.loadFamilyInfo()
            runCurrent()
            coEvery { api.families() } returns listOf(FamilyDto(id = family, name = "Familia $family", role = "MEMBER"))
            viewModel.refresh()
            runCurrent()
            assertEquals(family, activeFamily.value)
            assertEquals("Familia activa: Familia $family", told.last())
            assertEquals(family, opened.last().family)
            assertEquals(false, viewModel.isRefreshing.value)
        }
    }

    @Test
    fun `al destruirse no queda ninguna conexion`() = test {
        viewModel.startChatBadge()
        viewModel.openChat()
        ViewModelStore().apply { put("principal", viewModel) }.clear()
        opened.forEach { verify { it.socket.disconnect() } }
    }

    @Test
    fun `un corte de una conexion ya cerrada no consulta las familias`() = test {
        viewModel.startChatBadge()
        viewModel.stopChatBadge()

        opened.single().rejected()
        runCurrent()

        coVerify(exactly = 0) { api.families() }
    }

    @Test
    fun `lo pedido en la familia que se ve se refleja en su lista`() = test {
        viewModel.loadFamilyMembers()
        runCurrent()
        coEvery { api.updateMemberRole(A, ANA.userId, any()) } returns ANA.copy(role = "ADMIN")

        viewModel.updateMemberRole(A, ANA.userId, "ADMIN")
        runCurrent()
        assertEquals(listOf(ANA.copy(role = "ADMIN")), viewModel.familyMembers.value)

        coEvery { api.familyMembers(A) } returns emptyList()
        viewModel.removeMember(A, ANA.userId)
        runCurrent()
        assertEquals(emptyList<FamilyMemberDto>(), viewModel.familyMembers.value)
    }

    @Test
    fun `la foto del grupo va a la familia para la que se eligio`() = test {
        val families = mockk<FamilyMemberRepository> { coEvery { uploadFamilyAvatar(A, any(), any()) } returns FamilyDto(A, "Los de A") }
        every { container.familyMemberRepository } returns families
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        runCurrent() // ya se escuchan los avisos
        activeFamily.value = B

        viewModel.uploadFamilyAvatar(A, mockk(), mockk())
        repeat(500) { runCurrent(); if (messages.isEmpty()) Thread.sleep(10) } // se sube fuera del hilo de la prueba

        assertEquals(listOf("Imagen del grupo actualizada"), messages)
        assertNull("La que se ve es otra", viewModel.familyInfo.value)
    }

    @Test
    fun `si te sacan de la familia se cierran sus chats y se entra del todo en la otra`() = test {
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        viewModel.startChatBadge()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        val before = opened.toList()
        assertEquals(listOf(A to null, A to null, A to "c-1"), before.map { it.family to it.conversation })
        coEvery { api.families() } returns listOf(FamilyDto(B, "Los de B", role = "MEMBER"))

        viewModel.loadFamilyInfo()
        runCurrent()

        before.forEach { verify(atLeast = 1) { it.socket.disconnect() } }
        assertEquals("Solo queda el aviso de mensajes de la nueva", listOf(B to null), (opened - before.toSet()).map { it.family to it.conversation })
        assertEquals(B, activeFamily.value)
        assertEquals("Los de B", viewModel.familyInfo.value?.name)
        assertEquals("La gente de la nueva se ve sin salir y volver", listOf(ANA_IN_B), viewModel.familyMembers.value)
        assertEquals("Ya no estás en la familia que veías. Ahora ves Los de B", viewModel.familyNotice.value)
        assertEquals("Solo en el aviso que espera a la pantalla principal", emptyList<String>(), messages)

        viewModel.sendChat("Hola")
        viewModel.sendPrivateMessage("c-1", "Hola")
        runCurrent()
        coVerify(exactly = 0) { api.sendChatMessage(any(), any()); api.sendPrivateMessage(any(), any(), any()) }
    }

    @Test
    fun `consultar las familias sin cambio no cierra el chat ni avisa`() = test {
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        viewModel.openChat()
        coEvery { api.families() } returns listOf(FamilyDto(A, "Los de A", role = "MEMBER"))

        viewModel.loadFamilyInfo()
        runCurrent()

        verify(exactly = 0) { opened.single().socket.disconnect() }
        verify { session.setActiveFamily(A, "MEMBER") }
        assertEquals(emptyList<String>(), messages)
        assertNull(viewModel.familyNotice.value)
    }

    @Test
    fun `lo que se hace en el chat abierto va a su familia`() = test {
        val mine = message("m-1", A)
        coEvery { api.chatMessages(A, null, any()) } returns ChatHistoryDto(listOf(mine), true, "m-1")
        viewModel.openChat()
        runCurrent()
        opened.single().connected(true)
        runCurrent()
        activeFamily.value = B // aún no se ha enterado la pantalla
        coEvery { api.sendChatMessage(any(), any()) } returns message("m-2", A)

        viewModel.sendChat("Hola")
        viewModel.editChatMessage(mine, "Corregido")
        viewModel.deleteChatMessage(mine)
        viewModel.loadOlderChat()
        viewModel.exportChat {}
        viewModel.clearChat()
        runCurrent()

        coVerify(exactly = 1) {
            api.sendChatMessage(A, any())
            api.editChatMessage(A, "m-1", any())
            api.deleteChatMessage(A, "m-1")
            api.chatMessages(A, "m-1", any())
            api.exportChat(A)
            api.clearChat(A)
        }
        coVerify(exactly = 0) {
            api.sendChatMessage(B, any())
            api.editChatMessage(B, any(), any())
            api.deleteChatMessage(B, any())
            api.chatMessages(B, any(), any())
            api.exportChat(B)
            api.clearChat(B)
        }
    }

    /** El formulario espera la respuesta: si no llegara, «Guardar» se quedaría apagado. */
    @Test
    fun `editar un mensaje dice siempre si se ha guardado`() = test {
        val ends = mutableListOf<Boolean>()
        val mine = message("m-1", A)
        val private = privateMessage("p-1", "c-1")
        viewModel.editChatMessage(mine, "Corregido", ends::add) // sin chat abierto
        viewModel.editPrivateMessage(private, "Corregido", ends::add)
        assertEquals(listOf(false, false), ends)
        ends.clear()

        viewModel.openChat()
        runCurrent()
        coEvery { api.editChatMessage(A, "m-1", any()) } throws java.io.IOException("sin red") andThen mine
        viewModel.editChatMessage(mine, "Corregido", ends::add)
        runCurrent()
        viewModel.editChatMessage(mine, "Corregido", ends::add)
        runCurrent()
        viewModel.editChatMessage(mine, " ", ends::add)
        viewModel.editChatMessage(mine, "a".repeat(5000), ends::add)
        assertEquals(listOf(false, true, false, false), ends)
        ends.clear()

        viewModel.openPrivateChat("c-1")
        runCurrent()
        coEvery { api.editPrivateMessage(A, "c-1", "p-1", any()) } throws java.io.IOException("sin red") andThen private
        viewModel.editPrivateMessage(private, "Corregido", ends::add)
        runCurrent()
        viewModel.editPrivateMessage(private, "Corregido", ends::add)
        runCurrent()
        viewModel.editPrivateMessage(private, " ", ends::add)
        viewModel.editPrivateMessage(private, "a".repeat(5000), ends::add)
        assertEquals(listOf(false, true, false, false), ends)
    }

    /** Con el chat abierto, los avisos de la pantalla de debajo pueden esperar sin fin: la edición no puede esperarlos (R373). */
    @Test
    fun `editar un mensaje contesta aunque los avisos no tengan sitio`() = test {
        backgroundScope.launch { viewModel.userMessage.collect { awaitCancellation() } }
        val ends = mutableListOf<Boolean>()
        val mine = message("m-1", A)
        val private = privateMessage("p-1", "c-1")
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        repeat(2) { viewModel.editChatMessage(mine, " x".repeat(5000)) } // uno se queda enseñándose y otro llena la cola
        runCurrent()

        coEvery { api.editChatMessage(A, "m-1", any()) } throws java.io.IOException("sin red") andThen mine
        coEvery { api.editPrivateMessage(A, "c-1", "p-1", any()) } throws java.io.IOException("sin red") andThen private
        repeat(2) {
            viewModel.editChatMessage(mine, "Corregido", ends::add)
            runCurrent()
        }
        assertEquals(listOf(false, true), ends)
        ends.clear()
        repeat(2) {
            viewModel.editPrivateMessage(private, "Corregido", ends::add)
            runCurrent()
        }
        assertEquals(listOf(false, true), ends)
    }

    @Test
    fun `lo que tarda en llegar no aparece en el chat de otra familia`() = test {
        val late = CompletableDeferred<ChatHistoryDto>()
        val lateSent = CompletableDeferred<ChatMessageDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { late.await() }
        coEvery { api.sendChatMessage(A, any()) } coAnswers { lateSent.await() }
        viewModel.openChat()
        opened.single().connected(true)
        runCurrent()
        viewModel.sendChat("Hola")
        runCurrent()
        viewModel.closeChat()
        activeFamily.value = B
        viewModel.openChat()
        runCurrent()

        late.complete(ChatHistoryDto(listOf(message("m-1", A)), true, "m-1"))
        lateSent.complete(message("m-2", A))
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
        assertEquals(false, viewModel.chatHasMoreOlder.value)
    }

    @Test
    fun `lo que tarda en llegar no aparece con el chat cerrado`() = test {
        val late = CompletableDeferred<ChatHistoryDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { late.await() }
        viewModel.openChat()
        runCurrent()
        viewModel.closeChat()

        late.complete(ChatHistoryDto(listOf(message("m-1", A)), true, "m-1"))
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
    }

    @Test
    fun `lo que se hace en una conversacion privada va a su familia`() = test {
        val mine = privateMessage("p-1", "c-1")
        coEvery { api.privateMessages(A, "c-1", null, any()) } returns PrivateMessageHistoryDto(listOf(mine), true, "p-1")
        coEvery { api.sendPrivateMessage(any(), any(), any()) } returns privateMessage("p-2", "c-1")
        viewModel.openPrivateChat("c-1")
        runCurrent()
        opened.single().connected(true)
        runCurrent()
        activeFamily.value = B

        viewModel.sendPrivateMessage("c-1", "Hola")
        viewModel.editPrivateMessage(mine, "Corregido")
        viewModel.deletePrivateMessage(mine)
        viewModel.loadOlderPrivateChat()
        viewModel.exportPrivateChat {}
        viewModel.clearPrivateChat("c-1")
        runCurrent()

        coVerify(exactly = 1) {
            api.sendPrivateMessage(A, "c-1", any())
            api.editPrivateMessage(A, "c-1", "p-1", any())
            api.deletePrivateMessage(A, "c-1", "p-1")
            api.privateMessages(A, "c-1", "p-1", any())
            api.exportPrivateConversation(A, "c-1")
            api.clearPrivateConversation(A, "c-1")
        }
    }

    @Test
    fun `lo que tarda en llegar no aparece en otra conversacion`() = test {
        val late = CompletableDeferred<PrivateMessageHistoryDto>()
        val lateSent = CompletableDeferred<PrivateMessageDto>()
        coEvery { api.privateMessages(A, "c-1", any(), any()) } coAnswers { late.await() }
        coEvery { api.sendPrivateMessage(A, "c-1", any()) } coAnswers { lateSent.await() }
        viewModel.openPrivateChat("c-1")
        opened.single().connected(true)
        runCurrent()
        viewModel.sendPrivateMessage("c-1", "Hola")
        runCurrent()
        viewModel.closePrivateChat()
        viewModel.openPrivateChat("c-2")
        runCurrent()

        late.complete(PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1"))
        lateSent.complete(privateMessage("p-2", "c-1"))
        runCurrent()

        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
        assertEquals(false, viewModel.privateChatHasMoreOlder.value)
    }

    /** Dos toques en Miembros: las respuestas pueden llegar al revés, o cuando ya se está en otro chat. */
    @Test
    fun `solo se abre la ultima conversacion que se ha pedido`() = test {
        val answers = List(4) { CompletableDeferred<Unit>() }
        val withAna = PrivateConversationDto("c-1", "ana", "Ana", null, null, null)
        val withLuis = PrivateConversationDto("c-2", "luis", "Luis", null, null, null)
        coEvery { api.createOrGetConversation(A, "ana") } coAnswers { answers[0].await(); withAna } coAndThen
            { withAna } coAndThen { answers[1].await(); withAna } coAndThen { answers[2].await(); withAna } coAndThen { answers[3].await(); withAna }
        coEvery { api.createOrGetConversation(A, "luis") } returns withLuis
        val shown = mutableListOf<String>()
        fun ask(person: String) {
            viewModel.createOrGetConversation(A, person) { shown += it.conversationId }
            runCurrent()
        }
        ask("ana")
        ask("luis")
        answers[0].complete(Unit)
        runCurrent()
        assertEquals(listOf("c-2"), shown)

        ask("ana") // ir después a propósito sigue valiendo
        assertEquals(listOf("c-2", "c-1"), shown)

        ask("ana")
        viewModel.openPrivateChat("c-2") // desde la lista de conversaciones
        answers[1].complete(Unit)
        runCurrent()
        ask("ana")
        viewModel.openChat()
        answers[2].complete(Unit)
        runCurrent()
        assertEquals(listOf("c-2", "c-1"), shown)

        ask("ana")
        user = "luis" // en el mismo teléfono y la misma familia
        answers[3].complete(Unit)
        runCurrent()
        assertEquals(listOf("c-2", "c-1"), shown)
    }

    @Test
    fun `lo decidido en una conversacion no se aplica a la que se abre despues`() = test {
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        viewModel.openPrivateChat("c-2")
        runCurrent()
        viewModel.sendPrivateImage("c-1", mockk(), mockk(), "") // sin conexión lo diría
        opened.single().connected(true)
        runCurrent()

        viewModel.sendPrivateMessage("c-1", "Hola")
        viewModel.clearPrivateChat("c-1")
        runCurrent()

        assertEquals(emptyList<String>(), messages)
        coVerify(exactly = 0) { api.sendPrivateMessage(any(), any(), any()); api.clearPrivateConversation(any(), any()) }
    }

    @Test
    fun `la conversacion se abre en la familia en la que se veia a la persona`() = test {
        val conversation = PrivateConversationDto("c-1", ANA.userId, "Ana", null, null, null)
        coEvery { api.createOrGetConversation(A, ANA.userId) } returns conversation
        var shown: PrivateConversationDto? = null

        activeFamily.value = B
        viewModel.createOrGetConversation(A, ANA.userId) { shown = it }
        runCurrent()
        coVerify(exactly = 1) { api.createOrGetConversation(A, ANA.userId) }
        assertNull("Ya se ve otra familia", shown)

        activeFamily.value = A
        viewModel.createOrGetConversation(A, ANA.userId) { shown = it }
        runCurrent()
        assertEquals(conversation, shown)
    }

    @Test
    fun `las conversaciones de la familia anterior no se quedan en la bandeja`() = test {
        val late = CompletableDeferred<List<PrivateConversationDto>>()
        coEvery { api.conversations(A) } coAnswers { late.await() }
        viewModel.loadConversations()
        runCurrent()
        activeFamily.value = B

        late.complete(listOf(PrivateConversationDto("c-1", ANA.userId, "Ana", null, null, null)))
        runCurrent()

        assertTrue(viewModel.conversations.value.isEmpty())
    }

    @Test
    fun `lo que aun mandan los sockets cerrados no toca lo de la familia nueva`() = test {
        viewModel.startChatBadge()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        val before = opened.toList()
        coEvery { api.families() } returns listOf(FamilyDto(B, "Los de B", role = "MEMBER"))
        viewModel.loadFamilyInfo()
        runCurrent()
        viewModel.openChat()
        viewModel.openPrivateChat("c-2")
        (opened - before.toSet()).forEach { it.connected(true) }
        runCurrent()

        before.forEach {
            it.message(message("m-1", A).copy(authorUserId = "ana"))
            it.presence(setOf("ana"))
            it.inbox(PrivateInboxPingDto("c-9", "ana", "2026-12-23T10:00:00Z"))
            it.activity(FamilyActivityPingDto("RECIPE", "ana"))
            it.privateMessage(privateMessage("p-1", "c-1"))
            it.connected(false)
        }
        runCurrent()

        assertEquals(emptySet<String>(), viewModel.onlineUserIds.value)
        assertEquals(emptyMap<String, Int>(), viewModel.privateChatUnread.value)
        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
        assertEquals(0, viewModel.chatUnread.value)
        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
        assertTrue("El chat nuevo sigue conectado", viewModel.chatConnected.value)
        assertTrue("La conversación nueva sigue conectada", viewModel.privateChatConnected.value)
    }

    @Test
    fun `lo que mandan los sockets abiertos se ve`() = test {
        coEvery { api.conversations(A) } returns listOf(PrivateConversationDto("c-9", "ana", "Ana", null, null, null))
        viewModel.startChatBadge()
        runCurrent()
        val badge = opened.single()
        badge.message(message("m-1", A).copy(authorUserId = "ana"))
        badge.presence(setOf("ana"))
        badge.inbox(PrivateInboxPingDto("c-9", "ana", "2026-12-23T10:00:00Z"))
        runCurrent()
        assertEquals(1, viewModel.chatUnread.value)
        assertEquals(setOf("ana"), viewModel.onlineUserIds.value)
        assertEquals(mapOf("c-9" to 1), viewModel.privateChatUnread.value)

        viewModel.openChat()
        runCurrent()
        opened.last().message(message("m-2", A))
        opened.last().presence(setOf("ana", "luis"))
        viewModel.openPrivateChat("c-1")
        runCurrent()
        opened.last().privateMessage(privateMessage("p-1", "c-1"))
        badge.message(message("m-3", A).copy(authorUserId = "ana"))
        runCurrent()
        assertEquals("Con el chat abierto no cuentan como sin leer", 0, viewModel.chatUnread.value)
        assertEquals(listOf("m-2"), viewModel.chatMessages.value.map { it.id })
        assertEquals(setOf("ana", "luis"), viewModel.onlineUserIds.value)
        assertEquals(listOf("p-1"), viewModel.privateMessages.value.map { it.id })
    }

    @Test
    fun `lo que tarda en llegar no vuelve a abrir la familia de quien ya ha salido`() = test {
        val late = CompletableDeferred<List<FamilyDto>>()
        coEvery { api.families() } coAnswers { late.await() }
        viewModel.startChatBadge()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.loadFamilyInfo()
        viewModel.switchActiveFamily(B)
        runCurrent()

        viewModel.logout()
        opened.forEach { verify(atLeast = 1) { it.socket.disconnect() } }
        late.complete(listOf(FamilyDto(A, "Los de A", role = "OWNER"), FamilyDto(B, "Los de B", role = "OWNER")))
        opened.first().message(message("m-9", A).copy(authorUserId = "ana"))
        opened.first().presence(setOf("ana"))
        runCurrent()

        assertEquals("Los contadores tampoco se mueven", 0, viewModel.chatUnread.value)
        assertEquals(emptySet<String>(), viewModel.onlineUserIds.value)
        assertNull(activeFamily.value)
        assertNull(viewModel.familyInfo.value)
        assertNull(viewModel.familyNotice.value)
        assertEquals(emptyList<FamilyDto>(), viewModel.families.value)
        verify(exactly = 0) { session.setActiveFamily(any(), any()) }
    }

    @Test
    fun `lo de una cuenta no se le pone a la siguiente`() = test {
        val late = CompletableDeferred<List<FamilyDto>>()
        val lateMe = CompletableDeferred<UserResponseDto>()
        coEvery { api.families() } coAnswers { late.await() }
        coEvery { container.userRepository.me() } coAnswers { lateMe.await() }
        viewModel.loadFamilyInfo()
        viewModel.loadAccountStatus()
        runCurrent()
        viewModel.logout()
        user = "otra"
        activeFamily.value = "fam-c"

        late.complete(listOf(FamilyDto(A, "Los de A", role = "OWNER")))
        lateMe.complete(UserResponseDto(id = ME, email = "yo@example.test", displayName = "Yo", avatarUrl = "https://recetas.test/yo.jpg", emailVerified = true))
        runCurrent()

        assertEquals("fam-c", activeFamily.value)
        assertEquals(emptyList<FamilyDto>(), viewModel.families.value)
        assertNull(viewModel.avatarUrl.value)
        assertNull(viewModel.emailVerified.value)
    }

    @Test
    fun `si la sesion caduca se cierra lo que tenia abierto`() = test {
        viewModel.startChatBadge()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()

        user = null
        activeFamily.value = null
        runCurrent()

        assertEquals(false, viewModel.isLoggedIn.value)
        assertEquals(3, opened.size)
        opened.forEach { verify(atLeast = 1) { it.socket.disconnect() } }
    }

    @Test
    fun `al reabrir el chat manda lo ultimo que se pidio`() = test {
        val first = CompletableDeferred<ChatHistoryDto>()
        val second = CompletableDeferred<ChatHistoryDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { first.await() } coAndThen { second.await() }
        viewModel.openChat()
        runCurrent()
        viewModel.closeChat()
        assertEquals("Al cerrar deja de cargar", false, viewModel.chatLoading.value)
        viewModel.openChat()
        runCurrent()
        second.complete(ChatHistoryDto(listOf(message("m-2", A)), false, null))
        runCurrent()

        first.complete(ChatHistoryDto(listOf(message("m-1", A)), true, "m-1"))
        runCurrent()

        assertEquals(listOf("m-2"), viewModel.chatMessages.value.map { it.id })
        assertEquals(false, viewModel.chatHasMoreOlder.value)
        assertEquals(false, viewModel.chatLoading.value)
    }

    @Test
    fun `al reabrir la misma conversacion manda lo ultimo que se pidio`() = test {
        val first = CompletableDeferred<PrivateMessageHistoryDto>()
        val second = CompletableDeferred<PrivateMessageHistoryDto>()
        coEvery { api.privateMessages(A, "c-1", any(), any()) } coAnswers { first.await() } coAndThen { second.await() }
        viewModel.openPrivateChat("c-1")
        runCurrent()
        viewModel.closePrivateChat()
        assertEquals("Al cerrar deja de cargar", false, viewModel.privateChatLoading.value)
        viewModel.openPrivateChat("c-1")
        runCurrent()
        second.complete(PrivateMessageHistoryDto(listOf(privateMessage("p-2", "c-1")), false, null))
        runCurrent()

        first.complete(PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1"))
        runCurrent()

        assertEquals(listOf("p-2"), viewModel.privateMessages.value.map { it.id })
        assertEquals(false, viewModel.privateChatHasMoreOlder.value)
    }

    @Test
    fun `lo enviado justo antes de cerrar se ve al reabrir el mismo chat`() = test {
        val sent = CompletableDeferred<ChatMessageDto>()
        val privateSent = CompletableDeferred<PrivateMessageDto>()
        coEvery { api.sendChatMessage(A, any()) } coAnswers { sent.await() }
        coEvery { api.sendPrivateMessage(A, "c-1", any()) } coAnswers { privateSent.await() }
        repeat(2) {
            viewModel.openChat()
            opened.last().connected(true)
            viewModel.openPrivateChat("c-1")
            opened.last().connected(true)
            runCurrent()
            if (it == 0) {
                viewModel.sendChat("Hola")
                viewModel.sendPrivateMessage("c-1", "Hola")
                runCurrent()
                viewModel.closeChat()
                viewModel.closePrivateChat()
            }
        }

        sent.complete(message("m-1", A))
        privateSent.complete(privateMessage("p-1", "c-1"))
        runCurrent()

        assertEquals(listOf("m-1"), viewModel.chatMessages.value.map { it.id })
        assertEquals(listOf("p-1"), viewModel.privateMessages.value.map { it.id })
    }

    @Test
    fun `lo que llega mientras se carga el historial no se pierde`() = test {
        val history = CompletableDeferred<ChatHistoryDto>()
        val privateHistory = CompletableDeferred<PrivateMessageHistoryDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { history.await() }
        coEvery { api.privateMessages(A, "c-1", any(), any()) } coAnswers { privateHistory.await() }
        viewModel.openChat()
        opened.last().message(message("m-2", A))
        viewModel.openPrivateChat("c-1")
        opened.last().privateMessage(privateMessage("p-2", "c-1"))
        runCurrent()

        history.complete(ChatHistoryDto(listOf(message("m-1", A)), false))
        privateHistory.complete(PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), false))
        runCurrent()

        assertEquals(listOf("m-1", "m-2"), viewModel.chatMessages.value.map { it.id })
        assertEquals(listOf("p-1", "p-2"), viewModel.privateMessages.value.map { it.id })
    }

    @Test
    fun `al reabrir el chat desaparece lo que otra persona ha vaciado`() = test {
        coEvery { api.chatMessages(A, any(), any()) } returnsMany
            listOf(ChatHistoryDto(listOf(message("m-1", A)), false), ChatHistoryDto(emptyList(), false))
        viewModel.openChat()
        opened.last().connected(true)
        runCurrent()
        assertEquals(listOf("m-1"), viewModel.chatMessages.value.map { it.id })
        viewModel.closeChat()

        viewModel.openChat()
        opened.last().connected(true)
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
    }

    @Test
    fun `si se borra el chat y se reabre antes de que acabe queda lo que dice el servidor`() = test {
        val cleared = CompletableDeferred<Unit>()
        val privateCleared = CompletableDeferred<Unit>()
        coEvery { api.clearChat(A) } coAnswers { cleared.await() }
        coEvery { api.clearPrivateConversation(A, "c-1") } coAnswers { privateCleared.await() }
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(listOf(message("m-1", A)), true, "m-1")
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1")
        repeat(2) {
            viewModel.openChat()
            viewModel.openPrivateChat("c-1")
            runCurrent()
            if (it == 0) {
                viewModel.clearChat()
                viewModel.clearPrivateChat("c-1")
                runCurrent()
                viewModel.closeChat()
                viewModel.closePrivateChat()
            }
        }
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(listOf(message("m-2", A)), false, null)
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-2", "c-1")), false, null)

        cleared.complete(Unit)
        privateCleared.complete(Unit)
        runCurrent()

        assertEquals(listOf("m-2"), viewModel.chatMessages.value.map { it.id })
        assertEquals(listOf("p-2"), viewModel.privateMessages.value.map { it.id })
        assertEquals(false, viewModel.chatHasMoreOlder.value)
        assertEquals(false, viewModel.privateChatHasMoreOlder.value)
    }

    @Test
    fun `si se vacia el chat y se cierra antes de que acabe no vuelve al reabrirlo`() = test {
        val clears = List(2) { CompletableDeferred<Unit>() }
        val reload = CompletableDeferred<Unit>()
        coEvery { api.clearChat(A) } coAnswers { clears[0].await() }
        coEvery { api.clearPrivateConversation(A, "c-1") } coAnswers { clears[1].await() }
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(listOf(message("m-1", A)), true, "m-1") coAndThen
            { reload.await(); throw java.io.IOException("sin red") }
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1") coAndThen
            { reload.await(); throw java.io.IOException("sin red") }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        assertEquals(listOf("m-1"), viewModel.chatMessages.value.map { it.id })
        viewModel.clearChat()
        viewModel.clearPrivateChat("c-1")
        viewModel.closeChat()
        viewModel.closePrivateChat()
        clears.forEach { it.complete(Unit) }
        runCurrent()

        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        fun check(loading: Boolean) {
            assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
            assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
            assertEquals(false, viewModel.chatHasMoreOlder.value || viewModel.privateChatHasMoreOlder.value)
            assertEquals(listOf(loading, loading), listOf(viewModel.chatLoading.value, viewModel.privateChatLoading.value))
        }
        check(loading = true)
        reload.complete(Unit)
        runCurrent()

        check(loading = false)
    }

    @Test
    fun `no se comparte la conversacion de un chat que ya se ha cerrado`() = test {
        val export = CompletableDeferred<ChatExportDto>()
        val privateExport = CompletableDeferred<PrivateMessageExportDto>()
        coEvery { api.exportChat(A) } coAnswers { export.await() }
        coEvery { api.exportPrivateConversation(A, "c-1") } coAnswers { privateExport.await() }
        val shared = mutableListOf<String>()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.exportChat { shared += it }
        viewModel.exportPrivateChat { shared += it }
        runCurrent()
        viewModel.closeChat()
        viewModel.closePrivateChat()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")

        export.complete(ChatExportDto(A, "2026-12-23T10:00:00Z", 1, listOf(message("m-1", A))))
        privateExport.complete(PrivateMessageExportDto("c-1", "2026-12-23T10:00:00Z", 1, listOf(privateMessage("p-1", "c-1"))))
        runCurrent()
        assertEquals(emptyList<String>(), shared)

        viewModel.exportChat { shared += it }
        viewModel.exportPrivateChat { shared += it }
        runCurrent()
        assertEquals("Con el chat abierto sí", 2, shared.size)
    }

    @Test
    fun `de una conversacion privada no queda nada al cerrarla ni al fallar la siguiente`() = test {
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1")
        coEvery { api.privateMessages(A, "c-2", any(), any()) } throws java.io.IOException("sin red")
        viewModel.openPrivateChat("c-1")
        runCurrent()
        assertEquals(1, viewModel.privateMessages.value.size)

        viewModel.closePrivateChat()
        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
        assertEquals(false, viewModel.privateChatHasMoreOlder.value)

        viewModel.openPrivateChat("c-1")
        runCurrent()
        viewModel.openPrivateChat("c-2") // sin pasar por cerrar
        runCurrent()
        viewModel.loadOlderPrivateChat()
        runCurrent()

        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
        coVerify(exactly = 0) { api.privateMessages(A, "c-2", "p-1", any()) }
        verify(atLeast = 1) { opened[1].socket.disconnect() }
    }

    @Test
    fun `un fallo al cargar un chat ya cerrado no avisa`() = test {
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        val gates = List(3) { CompletableDeferred<Unit>() }
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { gates[0].await(); throw java.io.IOException() }
        coEvery { api.privateMessages(A, any(), any(), any()) } coAnswers { gates[1].await(); throw java.io.IOException() }
        coEvery { api.conversations(A) } coAnswers { gates[2].await(); throw java.io.IOException() }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.loadConversations()
        runCurrent()
        viewModel.closeChat()
        viewModel.closePrivateChat()
        activeFamily.value = B

        gates.forEach { it.complete(Unit) }
        runCurrent()

        assertEquals(emptyList<String>(), messages)
    }

    /** Dos personas de la misma familia en el mismo teléfono: la familia coincide, la cuenta no. */
    @Test
    fun `lo privado de una persona no lo ve otra de su familia que entra despues`() = test {
        val messages = mutableListOf<String>()
        backgroundScope.launch { viewModel.userMessage.collect { messages += it } }
        val mine = PrivateConversationDto("c-1", ANA.userId, "Ana", null, "Es un secreto", null)
        val hers = PrivateConversationDto("c-2", ANA.userId, "Ana", null, null, null)
        val gates = List(6) { CompletableDeferred<Unit>() }
        coEvery { api.familyActivity(A) } coAnswers { gates[5].await(); FamilyActivityDto(recipe = true, note = false, stock = false) }
        coEvery { api.conversations(A) } coAnswers { gates[0].await(); listOf(mine) } coAndThen { gates[1].await(); throw java.io.IOException() } coAndThen { listOf(hers) }
        coEvery { api.createOrGetConversation(A, ANA.userId) } coAnswers { gates[2].await(); mine }
        coEvery { api.clearChat(A) } coAnswers { gates[3].await() }
        coEvery { api.clearPrivateConversation(A, "c-1") } coAnswers { gates[4].await() }
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(listOf(message("m-1", A)), false)
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), false)
        var shown: PrivateConversationDto? = null
        repeat(2) { viewModel.loadConversations() }
        viewModel.loadFamilyActivity()
        viewModel.createOrGetConversation(A, ANA.userId) { shown = it }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.clearChat()
        viewModel.clearPrivateChat("c-1")
        runCurrent()
        viewModel.logout()
        user = "luis"
        activeFamily.value = A
        viewModel.loadConversations()
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()

        gates.forEach { it.complete(Unit) }
        runCurrent()

        assertEquals(listOf(hers), viewModel.conversations.value)
        assertNull(shown)
        assertEquals(emptySet<String>(), viewModel.sectionsWithUnseenActivity.value)
        assertEquals(listOf("m-1"), viewModel.chatMessages.value.map { it.id })
        assertEquals(listOf("p-1"), viewModel.privateMessages.value.map { it.id })
        assertEquals(emptyList<String>(), messages)
    }

    /** Al caducar la sesión no se borra lo guardado, así que la generación de la caché no cambia. */
    @Test
    fun `lo pedido antes de caducar no vale al volver a entrar la misma persona`() = test {
        val late = CompletableDeferred<List<FamilyDto>>()
        coEvery { api.families() } coAnswers { late.await() }
        viewModel.loadFamilyInfo()
        runCurrent()
        user = null
        activeFamily.value = null
        runCurrent()
        user = ME
        activeFamily.value = B

        late.complete(listOf(FamilyDto(A, "Los de A", role = "OWNER")))
        runCurrent()

        assertEquals(B, activeFamily.value)
        assertEquals(emptyList<FamilyDto>(), viewModel.families.value)
    }

    @Test
    fun `lo que se pidio antes de vaciar el chat no lo vuelve a llenar`() = clearWhileLoading(oldFirst = true)

    @Test
    fun `ni aunque llegue despues de lo nuevo`() = clearWhileLoading(oldFirst = false)

    private fun clearWhileLoading(oldFirst: Boolean) = test {
        val clears = List(2) { CompletableDeferred<Unit>() }
        val old = List(2) { CompletableDeferred<Unit>() }
        val new = List(2) { CompletableDeferred<Unit>() }
        coEvery { api.clearChat(A) } coAnswers { clears[0].await() }
        coEvery { api.clearPrivateConversation(A, "c-1") } coAnswers { clears[1].await() }
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { old[0].await(); ChatHistoryDto(listOf(message("m-1", A)), true, "m-1") } coAndThen
            { new[0].await(); ChatHistoryDto(listOf(message("m-2", A)), false, null) }
        coEvery { api.privateMessages(A, "c-1", any(), any()) } coAnswers { old[1].await(); PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1") } coAndThen
            { new[1].await(); PrivateMessageHistoryDto(listOf(privateMessage("p-2", "c-1")), false, null) }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        viewModel.clearChat()
        viewModel.clearPrivateChat("c-1")
        runCurrent()
        clears.forEach { it.complete(Unit) }
        runCurrent()

        if (oldFirst) { // tampoco se cuela como recién llegado
            old.forEach { it.complete(Unit) }
            runCurrent()
            assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
            assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
            assertTrue("Sigue cargando lo nuevo", viewModel.chatLoading.value && viewModel.privateChatLoading.value)
        }
        new.forEach { it.complete(Unit) }
        runCurrent()
        old.forEach { it.complete(Unit) }
        runCurrent()

        assertEquals(listOf("m-2"), viewModel.chatMessages.value.map { it.id })
        assertEquals(listOf("p-2"), viewModel.privateMessages.value.map { it.id })
        assertEquals(false, viewModel.chatHasMoreOlder.value)
        assertEquals(false, viewModel.privateChatHasMoreOlder.value)
        assertEquals(false, viewModel.chatLoading.value || viewModel.privateChatLoading.value)
    }

    @Test
    fun `los mensajes anteriores pedidos antes de vaciar tampoco vuelven`() = test {
        val gate = CompletableDeferred<Unit>()
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(listOf(message("m-2", A)), true, "m-2")
        coEvery { api.chatMessages(A, "m-2", any()) } coAnswers { gate.await(); ChatHistoryDto(listOf(message("m-1", A)), true, "m-1") }
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(listOf(privateMessage("p-2", "c-1")), true, "p-2")
        coEvery { api.privateMessages(A, "c-1", "p-2", any()) } coAnswers { gate.await(); PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), true, "p-1") }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        viewModel.loadOlderChat()
        viewModel.loadOlderPrivateChat()
        runCurrent()
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(emptyList(), false)
        coEvery { api.privateMessages(A, "c-1", any(), any()) } returns PrivateMessageHistoryDto(emptyList(), false)
        viewModel.clearChat()
        viewModel.clearPrivateChat("c-1")
        runCurrent()

        gate.complete(Unit)
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
        assertEquals(false, viewModel.chatHasMoreOlder.value || viewModel.privateChatHasMoreOlder.value)
        assertEquals(false, viewModel.privateChatLoading.value)
    }

    @Test
    fun `la consulta de respaldo pedida antes de vaciar tampoco los devuelve`() = test {
        val gate = CompletableDeferred<Unit>()
        viewModel.openChat()
        runCurrent()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { gate.await(); ChatHistoryDto(listOf(message("m-1", A)), false) }
        testScheduler.advanceTimeBy(60_000) // sin conexión: la consulta sale sola
        runCurrent()
        coVerify(atLeast = 2) { api.chatMessages(A, any(), any()) }
        coEvery { api.chatMessages(A, any(), any()) } returns ChatHistoryDto(emptyList(), false)
        viewModel.clearChat()
        runCurrent()

        gate.complete(Unit)
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
    }

    @Test
    fun `un mensaje no vuelve a una version anterior`() = test {
        val history = CompletableDeferred<ChatHistoryDto>()
        val privateHistory = CompletableDeferred<PrivateMessageHistoryDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { history.await() }
        coEvery { api.privateMessages(A, "c-1", any(), any()) } coAnswers { privateHistory.await() }
        viewModel.openChat()
        viewModel.openPrivateChat("c-1")
        runCurrent()
        val (chat, private) = opened
        chat.message(message("m-1", A).copy(body = null, syncVersion = 3, deleted = true))
        private.privateMessage(privateMessage("p-1", "c-1").copy(body = "Editado", syncVersion = 2))
        runCurrent()

        history.complete(ChatHistoryDto(listOf(message("m-1", A)), false))
        privateHistory.complete(PrivateMessageHistoryDto(listOf(privateMessage("p-1", "c-1")), false))
        runCurrent()
        chat.message(message("m-1", A).copy(body = "Editado", syncVersion = 2))
        private.privateMessage(privateMessage("p-1", "c-1"))
        runCurrent()

        assertEquals(listOf(null), viewModel.chatMessages.value.map { it.body })
        assertEquals(listOf("Editado"), viewModel.privateMessages.value.map { it.body })

        chat.message(message("m-1", A).copy(body = "Otra vez", syncVersion = 4))
        private.privateMessage(privateMessage("p-1", "c-1").copy(body = "Otra vez", syncVersion = 3))
        runCurrent()
        assertEquals(listOf("Otra vez"), viewModel.chatMessages.value.map { it.body })
        assertEquals(listOf("Otra vez"), viewModel.privateMessages.value.map { it.body })
    }

    @Test
    fun `un mensaje de la conexion cerrada no entra al reabrir el mismo chat`() = test {
        repeat(2) {
            viewModel.openChat()
            viewModel.openPrivateChat("c-1")
            runCurrent()
            if (it == 0) {
                viewModel.closeChat()
                viewModel.closePrivateChat()
            }
        }

        opened[0].message(message("m-1", A))
        opened[1].privateMessage(privateMessage("p-1", "c-1"))
        runCurrent()

        assertEquals(emptyList<ChatMessageDto>(), viewModel.chatMessages.value)
        assertEquals(emptyList<PrivateMessageDto>(), viewModel.privateMessages.value)
    }

    private fun message(id: String, family: String) =
        ChatMessageDto(id, family, ME, "Yo", "Hola", emptyList(), "2026-12-23T10:00:00Z", "2026-12-23T10:00:00Z", 1)

    private fun privateMessage(id: String, conversation: String) =
        PrivateMessageDto(id, conversation, ME, "Yo", "Hola", emptyList(), "2026-12-23T10:00:00Z", "2026-12-23T10:00:00Z", 1)

    private companion object {
        const val A = "fam-a"
        const val B = "fam-b"
        const val ME = "yo"
        val ANA = FamilyMemberDto("ana", "Ana", "ana@example.test", null, "MEMBER")
        val ANA_IN_B = ANA.copy(role = "ADMIN")
    }
}
