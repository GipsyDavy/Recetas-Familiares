package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

/** Menú de la semana y lista de la compra, en el mismo apartado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanScreen(
    showShopping: Boolean,
    onShowShopping: (Boolean) -> Unit,
    modifier: Modifier,
    menu: @Composable () -> Unit,
    shopping: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.xs)) {
            listOf("Menú", "Compra").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = showShopping == (index == 1),
                    onClick = { onShowShopping(index == 1) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    colors = boardSegments()
                ) { Text(label) }
            }
        }
        // Mirar el menú no cierra la lista abierta ni borra lo que se estaba escribiendo en ella
        val saved = rememberSaveableStateHolder()
        Crossfade(showShopping, label = "plan") { saved.SaveableStateProvider(it) { if (it) shopping() else menu() } }
    }
}

/** Los dos chats, a la vista, encima de las notas. */
@Composable
internal fun FamilyChats(chatUnread: Int, privateUnread: Int, onOpenChat: () -> Unit, onOpenConversations: () -> Unit) {
    @Composable
    fun chats(modifier: Modifier) {
        ChatCard("Chat familiar", Icons.Outlined.ChatBubbleOutline, chatUnread, onOpenChat, modifier)
        ChatCard("Chat privado", Icons.Outlined.Lock, privateUnread, onOpenConversations, modifier)
    }
    val place = Modifier.padding(vertical = Spacing.xs)
    // Con la letra grande no caben una al lado de la otra: se partirían las palabras
    if (LocalDensity.current.fontScale >= 1.4f) Column(place, Arrangement.spacedBy(Spacing.md)) { chats(Modifier.fillMaxWidth()) }
    else Row(place, Arrangement.spacedBy(Spacing.lg)) { chats(Modifier.weight(1f)) }
}

@Composable
private fun ChatCard(label: String, icon: ImageVector, unread: Int, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .paperCard()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        if (unread > 0) UnreadBadge(unread)
    }
}

/** Mensajes sin leer. El lector de pantalla dice de qué es el número. */
@Composable
internal fun UnreadBadge(unread: Int) {
    val board = LocalBoardColors.current
    Badge(containerColor = board.active, contentColor = board.onActive) {
        Text(
            if (unread > 99) "99+" else "$unread",
            Modifier.clearAndSetSemantics { contentDescription = if (unread == 1) "1 mensaje nuevo" else "$unread mensajes nuevos" }
        )
    }
}

@Composable
internal fun MyAvatar(displayName: String?, avatarUrl: String?) {
    Surface(Modifier.size(34.dp), CircleShape, MaterialTheme.colorScheme.primary) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                displayName?.trim()?.firstOrNull()?.uppercase() ?: "?",
                Modifier.clearAndSetSemantics { contentDescription = "Mi perfil" }, style = MaterialTheme.typography.labelLarge
            )
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(avatarUrl, contentDescription = null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            }
        }
    }
}
