package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.ui.theme.BoardSystemBar
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    viewModel: RecetasViewModel,
    initialConversation: PrivateConversationDto? = null,
    onClose: () -> Unit
) {
    var selectedConversation by remember(initialConversation) { mutableStateOf(initialConversation) }
    val conversations by viewModel.conversations.collectAsState()
    val loaded by viewModel.conversationsLoaded.collectAsState()
    val failed by viewModel.conversationsFailed.collectAsState()
    val unreadByConversation by viewModel.privateChatUnread.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.loadConversations()
    }

    val current = selectedConversation
    if (current != null) {
        PrivateChatScreen(
            viewModel = viewModel,
            conversation = current,
            onClose = { selectedConversation = null }
        )
        return
    }

    BackHandler(onBack = onClose)

    // Con un detalle de conversacion abierto, esta pantalla hace return antes de
    // componer su propio SnackbarHost, asi que PrivateChatScreen muestra los avisos
    // (mismo patron que ChatScreen respecto al Scaffold de RecetasApp).
    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    // Con la lista a la vista, que no se ha podido poner al día
    LaunchedEffect(failed) {
        if (failed && conversations.isNotEmpty()) snackbarHostState.showSnackbar("No se han podido actualizar los chats")
    }

    MaterialTheme.colorScheme.background.let { BoardSystemBar(it, darkIcons = it.luminance() > 0.5f) }
    Scaffold(
        modifier = Modifier.kraftPaper(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar conversaciones")
                    }
                },
                title = { Text("Chats privados", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall) }
            )
        }
    ) { padding ->
        if (conversations.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (failed) RetryNote("No se han podido cargar los chats", viewModel::loadConversations)
                else if (!loaded) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else BoardNote("¿Con quién hablamos?", "Aún no hay conversaciones privadas. Para empezar una, ve a Perfil, busca a la persona en Miembros y toca el icono del mensaje.")
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                items(conversations, key = { it.conversationId }) { conversation ->
                    ConversationCard(
                        conversation = conversation,
                        unread = unreadByConversation[conversation.conversationId] ?: 0,
                        onClick = { selectedConversation = conversation }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationCard(conversation: PrivateConversationDto, unread: Int, onClick: () -> Unit) {
    val board = LocalBoardColors.current
    val name = conversation.otherUserDisplayName
    Row(
        Modifier
            .fillMaxWidth()
            .paperCard()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                if (unread > 0) contentDescription = "$name, $unread mensajes nuevos"
            },
        Arrangement.spacedBy(Spacing.lg),
        Alignment.CenterVertically
    ) {
        Face(name, conversation.otherUserAvatarUrl, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            conversation.lastMessagePreview?.let {
                Text(
                    it, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (unread > 0) Badge(containerColor = board.active, contentColor = board.onActive) { Text(if (unread > 99) "99+" else "$unread") }
    }
}
