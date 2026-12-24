package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatMessageDto
import org.gipsybuho.recetasfamiliares.data.repository.CHAT_MAX_BODY_LENGTH

@Composable
fun ChatScreen(viewModel: RecetasViewModel, onClose: () -> Unit) {
    val messages by viewModel.chatMessages.collectAsState()
    val connected by viewModel.chatConnected.collectAsState()
    val loading by viewModel.chatLoading.collectAsState()
    val failed by viewModel.chatFailed.collectAsState()
    val hasMoreOlder by viewModel.chatHasMoreOlder.collectAsState()
    val context = LocalContext.current

    // La conexión en tiempo real dura lo que la pantalla
    DisposableEffect(Unit) {
        viewModel.openChat()
        onDispose { viewModel.closeChat() }
    }

    fun message(id: String) = messages.firstOrNull { it.id == id }
    ChatSheet(
        words = ChatWords(
            title = "Chat familiar",
            close = "Cerrar chat",
            status = if (connected) "En línea" else "Sin conexión en tiempo real",
            empty = "Este es el chat de tu familia. Escribe el primer mensaje para empezar a coordinar la cocina.",
            export = "Exportar chat",
            clear = "Se ocultará tu historial en este chat. Los demás miembros conservarán el suyo. Esta acción no se puede deshacer.",
            delete = "Se mostrará como mensaje eliminado para todos los miembros."
        ),
        lines = remember(messages) { messages.map(ChatMessageDto::line) },
        myUserId = viewModel.myUserId,
        connected = connected,
        loading = loading,
        failed = failed,
        hasMoreOlder = hasMoreOlder,
        maxLength = CHAT_MAX_BODY_LENGTH,
        notices = viewModel.userMessage,
        calls = ChatCalls(
            send = viewModel::sendChat,
            sendPicture = { uri, caption, onDone -> viewModel.sendChatImage(context, uri, caption, onDone) },
            edit = { id, text, onDone -> message(id)?.let { viewModel.editChatMessage(it, text, onDone) } },
            delete = { id -> message(id)?.let(viewModel::deleteChatMessage) },
            loadOlder = viewModel::loadOlderChat,
            retry = viewModel::retryChat,
            clear = viewModel::clearChat,
            export = viewModel::exportChat,
            savePicture = { viewModel.saveChatImageToGallery(context, it) }
        ),
        onClose = onClose
    )
}

private fun ChatMessageDto.line() = ChatLine(
    id, authorUserId, authorDisplayName, body,
    attachments.orEmpty().map { ChatPicture(it.url, it.thumbnailUrl, it.width, it.height) }, createdAt, deleted
)
