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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

/** Menú de la semana y lista de la compra, en el mismo apartado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanScreen(modifier: Modifier, menu: @Composable () -> Unit, shopping: @Composable () -> Unit) {
    var showShopping by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.xs)) {
            listOf("Menú", "Compra").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = showShopping == (index == 1),
                    onClick = { showShopping = index == 1 },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    colors = boardSegments()
                ) { Text(label) }
            }
        }
        Crossfade(showShopping, label = "plan") { if (it) shopping() else menu() }
    }
}

/** Los dos chats, a la vista, y debajo las notas. */
@Composable
internal fun FamilyScreen(
    chatUnread: Int,
    privateUnread: Int,
    onOpenChat: () -> Unit,
    onOpenConversations: () -> Unit,
    modifier: Modifier,
    notes: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.lg)) {
            ChatCard("Chat familiar", Icons.Outlined.ChatBubbleOutline, chatUnread, onOpenChat, Modifier.weight(1f))
            ChatCard("Chat privado", Icons.Outlined.Lock, privateUnread, onOpenConversations, Modifier.weight(1f))
        }
        notes()
    }
}

@Composable
private fun ChatCard(label: String, icon: ImageVector, unread: Int, onClick: () -> Unit, modifier: Modifier) {
    val board = LocalBoardColors.current
    Row(
        modifier
            .paperCard()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                if (unread > 0) contentDescription = "$label, $unread ${if (unread == 1) "mensaje nuevo" else "mensajes nuevos"}"
            },
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        if (unread > 0) Badge(containerColor = board.active, contentColor = board.onActive) { Text(if (unread > 99) "99+" else "$unread") }
    }
}

@Composable
internal fun MyAvatar(displayName: String?, avatarUrl: String?) {
    Surface(Modifier.size(34.dp), CircleShape, MaterialTheme.colorScheme.primary) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                displayName?.trim()?.firstOrNull()?.uppercase() ?: "?",
                Modifier.semantics { contentDescription = "Mi perfil" }, style = MaterialTheme.typography.labelLarge
            )
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(avatarUrl, contentDescription = null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            }
        }
    }
}
