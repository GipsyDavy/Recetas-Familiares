package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageDto
import org.gipsybuho.recetasfamiliares.data.repository.PRIVATE_CHAT_MAX_BODY_LENGTH

@Composable
fun PrivateChatScreen(viewModel: RecetasViewModel, conversation: PrivateConversationDto, onClose: () -> Unit) {
    val messages by viewModel.privateMessages.collectAsState()
    val connected by viewModel.privateChatConnected.collectAsState()
    val loading by viewModel.privateChatLoading.collectAsState()
    val failed by viewModel.privateChatFailed.collectAsState()
    val hasMoreOlder by viewModel.privateChatHasMoreOlder.collectAsState()
    val context = LocalContext.current

    // La conexión se abre al entrar en esta conversación y se cierra siempre al salir de ella
    DisposableEffect(conversation.conversationId) {
        viewModel.openPrivateChat(conversation.conversationId)
        onDispose { viewModel.closePrivateChat() }
    }

    fun message(id: String) = messages.firstOrNull { it.id == id }
    ChatSheet(
        words = ChatWords(
            title = conversation.otherUserDisplayName,
            close = "Cerrar conversación",
            // «En línea» bajo un nombre parecería decir que lo está esa persona
            status = if (connected) null else "Sin conexión en tiempo real",
            empty = "Esta es tu conversación privada con ${conversation.otherUserDisplayName}. Escribe el primer mensaje para empezar.",
            export = "Exportar conversación",
            clear = "Se ocultará tu historial en esta conversación. La otra persona conservará el suyo. Esta acción no se puede deshacer.",
            delete = "Se mostrará como mensaje eliminado para ambos."
        ),
        lines = remember(messages) { messages.map(PrivateMessageDto::line) },
        myUserId = viewModel.myUserId,
        connected = connected,
        loading = loading,
        failed = failed,
        hasMoreOlder = hasMoreOlder,
        maxLength = PRIVATE_CHAT_MAX_BODY_LENGTH,
        notices = viewModel.userMessage,
        calls = ChatCalls(
            send = viewModel::sendPrivateMessage,
            sendPicture = { uri, caption, onDone -> viewModel.sendPrivateImage(context, uri, caption, onDone) },
            edit = { id, text, onDone -> message(id)?.let { viewModel.editPrivateMessage(it, text, onDone) } },
            delete = { id -> message(id)?.let(viewModel::deletePrivateMessage) },
            loadOlder = viewModel::loadOlderPrivateChat,
            retry = viewModel::retryPrivateChat,
            clear = viewModel::clearPrivateChat,
            export = viewModel::exportPrivateChat,
            savePicture = { viewModel.saveChatImageToGallery(context, it) }
        ),
        onClose = onClose
    )
}

private fun PrivateMessageDto.line() = ChatLine(
    id, authorUserId, authorDisplayName, body,
    attachments.orEmpty().map { ChatPicture(it.url, it.thumbnailUrl, it.width, it.height) }, createdAt, deleted
)
