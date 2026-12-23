package org.gipsybuho.recetasfamiliares.ui

import androidx.lifecycle.viewModelScope
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.remote.ChatSocket
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatHistoryDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatMessageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageHistoryDto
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
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRole } returns "OWNER"
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
        every { userId } returns ME
        every { setActiveFamily(any(), any()) } answers { activeFamily.value = firstArg() }
    }

    /** Sockets abiertos: de qué familia y conversación son, y lo que avisan. */
    private class Opened(val family: String, val conversation: String?, val connected: (Boolean) -> Unit, val socket: ChatSocket)
    private val opened = mutableListOf<Opened>()
    private val chat = spyk(ChatRepository(api, mockk(relaxed = true), session, { "https://recetas.test/" })) {
        every { openRealtime(any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            mockk<ChatSocket>(relaxed = true).also { opened += Opened(firstArg(), arg(4), arg(2), it) }
        }
    }
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { recipeRepository.recipes } returns emptyFlow()
        every { stockRepository.stockItems } returns emptyFlow()
        every { authRepository.isLoggedIn } returns true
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
        viewModel.updateMember(A, ANA.userId, "Otro nombre", ANA.email, null, null)
        viewModel.inviteMember(A, "nueva@example.test", "MEMBER")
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
        assertEquals(listOf("Ya no estás en la familia que veías. Ahora ves Los de B"), messages)

        viewModel.sendChat("Hola")
        viewModel.sendPrivateMessage("Hola")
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
    }

    @Test
    fun `lo que se hace en el chat abierto va a su familia`() = test {
        val mine = message("m-1", A)
        coEvery { api.chatMessages(A, null, any()) } returns ChatHistoryDto(listOf(mine), true, "m-1")
        viewModel.openChat()
        runCurrent()
        opened.single().connected(true)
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

    @Test
    fun `lo que tarda en llegar no aparece en el chat de otra familia`() = test {
        val late = CompletableDeferred<ChatHistoryDto>()
        val lateSent = CompletableDeferred<ChatMessageDto>()
        coEvery { api.chatMessages(A, any(), any()) } coAnswers { late.await() }
        coEvery { api.sendChatMessage(A, any()) } coAnswers { lateSent.await() }
        viewModel.openChat()
        opened.single().connected(true)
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
        activeFamily.value = B

        viewModel.sendPrivateMessage("Hola")
        viewModel.editPrivateMessage(mine, "Corregido")
        viewModel.deletePrivateMessage(mine)
        viewModel.loadOlderPrivateChat()
        viewModel.exportPrivateChat {}
        viewModel.clearPrivateChat()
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
        viewModel.sendPrivateMessage("Hola")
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
