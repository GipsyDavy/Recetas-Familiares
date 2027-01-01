package org.gipsybuho.recetasfamiliares.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil3.compose.SubcomposeAsyncImage
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.gipsybuho.recetasfamiliares.ui.theme.BoardSystemBar
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors
import org.gipsybuho.recetasfamiliares.ui.theme.ShrinkForKeyboard

// Lo que comparten el chat familiar y los privados: lo de los demás va en papel, y lo propio, escrito en pizarra.

/** Lo que las dos clases de mensaje tienen en común. */
internal data class ChatLine(
    val id: String,
    val authorUserId: String,
    val author: String,
    val body: String?,
    val pictures: List<ChatPicture>,
    val createdAt: String,
    val deleted: Boolean,
)

internal data class ChatPicture(val url: String, val thumbnailUrl: String?, val width: Int?, val height: Int?)

/** [day]: rótulo del día, solo en su primer mensaje. [first]: el primero de varios seguidos de la misma persona. */
internal data class ChatRow(val line: ChatLine, val mine: Boolean, val first: Boolean, val day: String?)

internal fun chatRows(lines: List<ChatLine>, myUserId: String?, today: LocalDate, zone: ZoneId): List<ChatRow> {
    var day: LocalDate? = null
    var author: String? = null
    return lines.map { line ->
        val sent = runCatching { OffsetDateTime.parse(line.createdAt).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
        val newDay = sent != null && sent != day
        if (newDay) day = sent
        val first = newDay || line.authorUserId != author
        author = line.authorUserId
        ChatRow(line, line.authorUserId == myUserId, first, if (newDay) dayLabel(sent.toString(), today)?.replaceFirstChar(Char::uppercase) else null)
    }
}

/** Ancho y alto, en dp, del hueco que se guarda a una foto para que al llegar no mueva los mensajes. */
internal fun pictureSize(width: Int?, height: Int?): Pair<Float, Float> {
    if (width == null || height == null || width <= 0 || height <= 0) return 240f to 180f
    val scale = minOf(240f / width, 240f / height)
    return maxOf(48f, width * scale) to maxOf(48f, height * scale)
}

/** Los textos en que se distinguen los dos chats. */
internal class ChatWords(
    val title: String,
    val close: String,
    val status: String?,
    val empty: String,
    val export: String,
    val clear: String,
    val delete: String,
)

/** Lo que se puede hacer en un chat. Lo que recibe `onDone` lo llama solo si ha salido bien; `onEnd`, siempre, y dice si se ha guardado. */
internal class ChatCalls(
    val send: (String, onDone: () -> Unit) -> Unit,
    val sendPicture: (Uri, String, onDone: () -> Unit) -> Unit,
    val edit: (String, String, onEnd: (saved: Boolean) -> Unit) -> Unit,
    val delete: (String) -> Unit,
    val loadOlder: () -> Unit,
    val clear: () -> Unit,
    val export: ((String) -> Unit) -> Unit,
    val savePicture: (String) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatSheet(
    words: ChatWords,
    lines: List<ChatLine>,
    myUserId: String?,
    connected: Boolean,
    loading: Boolean,
    hasMoreOlder: Boolean,
    maxLength: Int,
    notices: Flow<String>,
    calls: ChatCalls,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var deleting by remember { mutableStateOf<ChatLine?>(null) }
    var viewing by remember { mutableStateOf<ChatPicture?>(null) }
    var draft by remember { mutableStateOf("") }
    // Vale también con un mensaje de camino: salir no lo anula
    LeaveFormOnBack(
        typed = { draft.trim() }, leave = "Salir del chat", detail = "Lo que no se haya enviado se perderá.",
        stay = "Seguir escribiendo", written = { unsentTexts(draft.trim(), editing?.unsaved.orEmpty()) }, onLeave = onClose
    )
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val rows = remember(lines, myUserId) { chatRows(lines, myUserId, LocalDate.now(), ZoneId.systemDefault()) }
    val listState = rememberLazyListState()

    // Con un chat abierto no se compone el Scaffold de RecetasApp: los avisos salen aquí
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(notices) { notices.collect { snackbarHostState.showSnackbar(it) } }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            calls.sendPicture(uri, caption) { if (draft.trim() == caption) draft = "" }
        }
    }

    // Lo que se estaba editando o borrando puede haber desaparecido desde otro dispositivo
    LaunchedEffect(lines) {
        fun stillThere(line: ChatLine) = lines.any { it.id == line.id && !it.deleted }
        // Sin ninguno, es que se ha cerrado el chat: lo escrito se enseña aparte
        if (lines.isNotEmpty() && editing?.let { stillThere(it.line) } == false) editing = null
        deleting?.let { asked ->
            if (!stillThere(asked)) deleting = null
            else if (lines.none { it.id == asked.id && it.body == asked.body }) {
                deleting = null
                scope.launch { snackbarHostState.showSnackbar(CHANGED_MEANWHILE) } // aparte: otro mensaje cortaría el aviso
            }
        }
    }

    FollowNewest(lines, myUserId, listState)
    ShrinkForKeyboard()
    MaterialTheme.colorScheme.background.let { BoardSystemBar(it, darkIcons = it.luminance() > 0.5f) }

    // Cargar más antiguos al llegar arriba del todo
    LaunchedEffect(listState.firstVisibleItemIndex, hasMoreOlder) {
        if (hasMoreOlder && listState.firstVisibleItemIndex == 0) calls.loadOlder()
    }

    Scaffold(
        modifier = Modifier.kraftPaper(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    // Como «Atrás»: también pregunta si hay un mensaje a medias
                    IconButton(onClick = { back?.onBackPressed() ?: onClose() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = words.close) }
                },
                title = {
                    Column {
                        Text(
                            words.title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.headlineSmall
                        )
                        words.status?.let {
                            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(words.export) },
                            onClick = { menuOpen = false; calls.export { text -> shareChatText(context, text) } }
                        )
                        DropdownMenuItem(
                            text = { Text("Borrar chat para mí") },
                            onClick = { menuOpen = false; confirmClear = true }
                        )
                    }
                }
            )
        },
        bottomBar = {
            WriteBar(
                draft, connected, maxLength,
                onDraft = { draft = it.take(maxLength) },
                onPickImage = { imagePicker.launch("image/*") },
                onSend = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) calls.send(text) { if (draft.trim() == text) draft = "" }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && rows.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                rows.isEmpty() -> BoardNote("Aún no hay mensajes", words.empty, Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md)
                ) {
                    // El rótulo del día va dentro de su mensaje: así, al cargar más antiguos, la lista no pierde el sitio
                    items(rows, key = { it.line.id }) { row ->
                        Column(Modifier.animateItem().fillMaxWidth()) {
                            row.day?.let { DayTag(it, Modifier.align(Alignment.CenterHorizontally)) }
                            MessageRow(row, onEdit = { editing = Editing(row.line) }, onDelete = { deleting = row.line }, onPicture = { viewing = it })
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog("Borrar chat para ti", words.clear, "Borrar", onDismiss = { confirmClear = false }, onConfirm = calls.clear)
    }
    editing?.let { edit ->
        // Una respuesta tardía solo cierra la edición que la pidió
        EditDialog(edit, maxLength, onDismiss = { editing = null }) { text, onEnd ->
            calls.edit(edit.line.id, text) { saved -> if (onEnd(saved) && editing === edit) editing = null }
        }
    }
    deleting?.let { line ->
        ConfirmDialog("Eliminar mensaje", words.delete, "Eliminar", onDismiss = { deleting = null }) { calls.delete(line.id) }
    }
    viewing?.let { picture ->
        PictureViewer(picture, onDismiss = { viewing = null }, onSave = { calls.savePicture(picture.url) })
    }
}

/** Baja al último mensaje al entrar, al escribir uno, o si ya se estaba abajo. Quien lee lo antiguo no se mueve. */
@Composable
private fun FollowNewest(lines: List<ChatLine>, myUserId: String?, listState: LazyListState) {
    var lastId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lines.lastOrNull()?.id) {
        val newest = lines.lastOrNull() ?: return@LaunchedEffect
        if (newest.id == lastId) return@LaunchedEffect
        val arriving = lastId == null
        lastId = newest.id
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        when {
            arriving -> listState.scrollToItem(lines.lastIndex)
            lastVisible >= lines.lastIndex - 2 || newest.authorUserId == myUserId -> listState.animateScrollToItem(lines.lastIndex)
        }
    }
    // El teclado quita alto a la lista: si se veía el último, se sigue viendo
    LaunchedEffect(listState) {
        var height = 0
        var atEnd = false
        snapshotFlow { listState.layoutInfo }.collect { info ->
            if (info.viewportSize.height < height && atEnd && info.totalItemsCount > 0) listState.scrollToItem(info.totalItemsCount - 1)
            else atEnd = !listState.canScrollForward
            height = info.viewportSize.height
        }
    }
}

@Composable
private fun DayTag(day: String, modifier: Modifier) = Surface(
    modifier.padding(top = 14.dp, bottom = 2.dp),
    shape = RoundedCornerShape(6.dp),
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    shadowElevation = 1.dp
) {
    Text(day, Modifier.padding(horizontal = 12.dp, vertical = 4.dp).semantics { heading() }, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun MessageRow(row: ChatRow, onEdit: () -> Unit, onDelete: () -> Unit, onPicture: (ChatPicture) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (row.first) Spacing.lg else Spacing.xs),
        horizontalArrangement = if (row.mine) Arrangement.End else Arrangement.spacedBy(Spacing.md)
    ) {
        if (row.mine) {
            if (!row.line.deleted) MessageMenu(row.line, onEdit, onDelete, Modifier.align(Alignment.CenterVertically))
        } else if (row.first) {
            Face(row.line.author, null, FaceSize)
        } else {
            Spacer(Modifier.size(FaceSize))
        }
        Note(row, onPicture, Modifier.weight(1f, fill = false))
    }
}

private val FaceSize = 34.dp

@Composable
private fun Note(row: ChatRow, onPicture: (ChatPicture) -> Unit, modifier: Modifier) {
    val (line, mine) = row
    val board = LocalBoardColors.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val night = colors.background.luminance() < 0.3f
    val time = formatTime(line.createdAt)
    val text = if (line.deleted) "Mensaje eliminado" else line.body?.takeIf { it.isNotBlank() }
    val speaker = if (mine) "Tú" else line.author
    val pictures = when (line.pictures.size) {
        0 -> null
        1 -> "1 imagen"
        else -> "${line.pictures.size} imágenes"
    }
    val said = listOfNotNull(text, pictures).ifEmpty { listOf("Mensaje") }.joinToString(", ")
    Surface(
        modifier.widthIn(max = 300.dp),
        shape = if (mine) RoundedCornerShape(12.dp, 3.dp, 12.dp, 12.dp) else RoundedCornerShape(3.dp, 12.dp, 12.dp, 12.dp),
        color = if (mine) board.slate else if (night) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        contentColor = if (mine) board.chalk else colors.onSurface,
        // De noche la pizarra casi no se separa del fondo
        border = if (mine && night) BorderStroke(1.dp, colors.outlineVariant) else null,
        shadowElevation = if (night) 0.dp else 2.dp
    ) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md), Arrangement.spacedBy(Spacing.xs)) {
            // El lector de pantalla lo dice todo de una vez, abajo; cada foto lleva lo suyo y se puede tocar
            if (!mine && row.first) Text(line.author, Modifier.semantics { hideFromAccessibility() }, style = type.titleSmall.copy(fontFamily = type.titleLarge.fontFamily, fontSize = 15.sp))
            line.pictures.forEach { Picture(it, speaker, text, onClick = { onPicture(it) }) }
            Column(Modifier.clearAndSetSemantics { contentDescription = "$speaker, $time: $said" }, Arrangement.spacedBy(Spacing.xs)) {
                if (text != null) Text(text, style = type.bodyLarge.copy(fontStyle = if (line.deleted) FontStyle.Italic else null))
                Text(time, color = if (mine) board.chalkMuted else colors.onSurfaceVariant, style = type.labelSmall)
            }
        }
    }
}

@Composable
private fun MessageMenu(line: ChatLine, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    var open by remember(line.id) { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreHoriz, contentDescription = "Opciones del mensaje") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!line.body.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text("Editar") },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = { open = false; onEdit() }
                )
            }
            val red = MaterialTheme.colorScheme.error
            DropdownMenuItem(
                text = { Text("Eliminar", color = red) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = red) },
                onClick = { open = false; onDelete() }
            )
        }
    }
}

@Composable
private fun Picture(picture: ChatPicture, speaker: String, caption: String?, onClick: () -> Unit) {
    val base = "Imagen compartida por $speaker" + if (caption.isNullOrBlank()) "" else ": $caption"
    val (width, height) = pictureSize(picture.width, picture.height)
    val waiting = LocalContentColor.current.copy(alpha = 0.12f)
    SubcomposeAsyncImage(
        model = picture.thumbnailUrl ?: picture.url,
        contentDescription = null, // va abajo: aquí solo se diría con la foto ya cargada
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .widthIn(max = width.dp)
            .fillMaxWidth()
            .aspectRatio(width / height)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$base. Toca para ampliar." },
        loading = {
            Box(Modifier.fillMaxSize().background(waiting), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            }
        },
        error = {
            Box(Modifier.fillMaxSize().background(waiting), contentAlignment = Alignment.Center) {
                Text("Imagen no disponible", style = MaterialTheme.typography.labelMedium)
            }
        }
    )
}

@Composable
private fun WriteBar(
    draft: String,
    connected: Boolean,
    maxLength: Int,
    onDraft: (String) -> Unit,
    onPickImage: () -> Unit,
    onSend: () -> Unit,
) {
    val ready = connected && draft.isNotBlank()
    Row(
        Modifier
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        OutlinedIconButton(
            onClick = onPickImage, enabled = connected, modifier = Modifier.padding(bottom = Spacing.xs).size(48.dp), shape = PaperShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = if (connected) "Añadir imagen" else "Sin conexión en tiempo real")
        }
        OutlinedTextField(
            value = draft,
            onValueChange = onDraft,
            placeholder = { Text("Escribe un mensaje…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingText = if (draft.length >= maxLength - 160) {
                { Text("${draft.length}/$maxLength") }
            } else null,
            shape = PaperShape,
            colors = paperFields(),
            modifier = Modifier.weight(1f),
            maxLines = 4
        )
        FilledIconButton(
            onClick = onSend, enabled = ready, modifier = Modifier.padding(bottom = Spacing.xs).size(48.dp), shape = PaperShape
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = when {
                    ready -> "Enviar mensaje"
                    !connected -> "Sin conexión en tiempo real"
                    else -> "Mensaje no listo para enviar"
                }
            )
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text(action) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Un mensaje que se está cambiando. Cada vez que se abre es otro. */
private class Editing(val line: ChatLine) {
    var draft by mutableStateOf(line.body.orEmpty())
    var stored by mutableStateOf(line.body.orEmpty()) // lo último que se ha guardado
    val unsaved get() = draft.trim().takeIf { it != stored.trim() }.orEmpty()
}

/** Para enseñarlo al cerrarse el chat solo: si están los dos, se dice cuál es cuál. */
private fun unsentTexts(message: String, edited: String) =
    if (message.isEmpty() || edited.isEmpty()) message + edited else "Mensaje nuevo\n$message\n\nMensaje que cambiabas\n$edited"

@Composable
private fun EditDialog(edit: Editing, maxLength: Int, onDismiss: () -> Unit, onSave: (String, onEnd: (Boolean) -> Boolean) -> Unit) {
    var saving by remember(edit) { mutableStateOf(false) }
    // Lo que se añade mientras se guarda no se pierde: se cierra solo si se ha guardado lo que hay escrito
    fun save(text: String) {
        if (saving) return
        saving = true
        onSave(text) { saved ->
            saving = false
            if (saved) edit.stored = text
            saved && edit.draft.trim() == text
        }
    }
    val text = edit.draft.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar mensaje") },
        text = {
            OutlinedTextField(
                value = edit.draft,
                onValueChange = { edit.draft = it.take(maxLength) },
                supportingText = { Text("${edit.draft.length}/$maxLength") },
                colors = paperFields(),
                modifier = Modifier.fillMaxWidth(),
                maxLines = 5
            )
        },
        confirmButton = {
            TextButton(enabled = !saving && text.isNotEmpty() && text != edit.stored, onClick = { save(text) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * La foto original a tamaño completo, con opción de guardarla en la galería.
 * Antes de Android 10 hay que pedir permiso para escribir en ella.
 */
@Composable
private fun PictureViewer(picture: ChatPicture, onDismiss: () -> Unit, onSave: () -> Unit) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onSave() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))) {
            SubcomposeAsyncImage(
                model = picture.url,
                contentDescription = "Imagen a tamaño completo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(Spacing.md),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No se pudo cargar la imagen", color = Color.White) }
                }
            )
            Row(Modifier.fillMaxWidth().padding(Spacing.md), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White) }
                TextButton(
                    onClick = {
                        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                        if (needsPermission) permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else onSave()
                    }
                ) { Text("Guardar", color = Color.White) }
            }
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Una fecha ISO-8601, en hora de aquí. */
private fun formatTime(iso: String): String =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(timeFormatter) }.getOrElse { iso }

private fun shareChatText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Exportar chat"))
}
