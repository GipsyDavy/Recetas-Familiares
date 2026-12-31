package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.gipsybuho.recetasfamiliares.R
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotesScreen(
    notes: List<FamilyNoteEntity>,
    modifier: Modifier,
    viewModel: RecetasViewModel,
    openItemId: String? = null,
    onItemOpened: () -> Unit = {},
    chats: @Composable () -> Unit = {}
) {
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    // Con la familia como clave: lo abierto de la anterior no se queda a la vista. Los formularios sí, con lo escrito.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var selectedNote by remember(activeFamilyId) { mutableStateOf<FamilyNoteEntity?>(null) }
    var editingNote by remember { mutableStateOf<FamilyNoteEntity?>(null) }
    var showCreateForm by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var pendingDeleteNote by remember(activeFamilyId) { mutableStateOf<FamilyNoteEntity?>(null) }
    var pendingNoteSwipeState by remember { mutableStateOf<SwipeToDismissBoxState?>(null) }
    val filtered = if (query.isBlank()) notes
        else notes.filter {
            it.title.contains(query, ignoreCase = true) || it.body.contains(query, ignoreCase = true)
        }

    LaunchedEffect(openItemId, notes) {
        notes.find { it.id == openItemId }?.let { selectedNote = it; onItemOpened() }
    }

    val shown = selectedNote?.let { opened -> notes.find { it.id == opened.id } ?: opened } // como está ahora, no como se abrió

    if (selectedNote != null && editingNote == null) BackHandler { selectedNote = null }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = { viewModel.refresh() }, modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
        val writingOrReading = showCreateForm || editingNote != null || selectedNote != null
        // Con la lista, el margen de arriba lo ponen los chats
        Column(Modifier.padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl, top = if (writingOrReading) Spacing.xl else 0.dp)) {
            when {
                showCreateForm -> {
                    val owner = remember { viewModel.formOwner() }
                    NoteForm(
                        initialTitle = "", initialBody = "", initialPinned = false,
                        onSave = { title, body, pinned, onProblem ->
                            viewModel.createNote(title, body, pinned, owner, onProblem) { showCreateForm = false }
                        },
                        onCancel = { showCreateForm = false }
                    )
                }
                editingNote != null -> NoteForm(
                    initialTitle = editingNote!!.title, initialBody = editingNote!!.body,
                    initialPinned = editingNote!!.pinned,
                    onSave = { title, body, pinned, onProblem ->
                        viewModel.updateNote(editingNote!!, title, body, pinned, onProblem) { editingNote = null; selectedNote = null }
                    },
                    onCancel = { editingNote = null }
                )
                shown != null -> NoteDetail(
                    note = shown,
                    onBack = { selectedNote = null },
                    onEdit = { editingNote = shown },
                    onDelete = { pendingDeleteNote = shown }
                )
                else -> {
                    HeaderAndList(header = {
                        chats()
                        SearchField(query, { query = it }, "Buscar notas", Modifier.padding(top = Spacing.xl))
                        Spacer(Modifier.height(Spacing.md))
                    }) {
                        if (notes.isEmpty() && isRefreshing) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                repeat(4) { SkeletonNoteCard() }
                            }
                        } else Crossfade(targetState = filtered.isEmpty(), label = "notesListState") { isEmpty ->
                            if (isEmpty) {
                                if (query.isBlank()) {
                                    LottieEmptyStateView(
                                        lottieRes   = R.raw.lottie_empty_list,
                                        title       = "Sin notas familiares",
                                        subtitle    = "Escribe recuerdos, anécdotas y secretos culinarios de vuestra familia",
                                        actionLabel = "Nueva nota",
                                        onAction    = { showCreateForm = true }
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("Sin resultados para «${query.trim()}»",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                    }
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.lg), contentPadding = PaddingValues(bottom = 80.dp)) {
                                    items(filtered, key = { it.id }) { note ->
                                        val swipeState = rememberSwipeToDismissBoxState()
                                        LaunchedEffect(swipeState.currentValue) {
                                            if (swipeState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                                pendingDeleteNote = note
                                                pendingNoteSwipeState = swipeState
                                            }
                                        }
                                        SwipeToDismissBox(
                                            state = swipeState,
                                            modifier = Modifier.animateItem(),
                                            enableDismissFromStartToEnd = false,
                                            backgroundContent = {
                                                // En reposo asomaría por el canto de la ficha
                                                if (swipeState.dismissDirection == SwipeToDismissBoxValue.EndToStart)
                                                Box(
                                                    Modifier.fillMaxSize()
                                                        .clip(MaterialTheme.shapes.medium)
                                                        .background(MaterialTheme.colorScheme.errorContainer),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = null,
                                                        modifier = Modifier.padding(horizontal = Spacing.xl),
                                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        ) {
                                            NoteCard(note, onClick = { selectedNote = note })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!writingOrReading) {
            AddButton("Nota", "Nueva nota", { showCreateForm = true }, Modifier.align(Alignment.BottomEnd))
        }
        }
    }

    pendingDeleteNote?.let { note ->
        val dismiss = {
            // Guardado antes: al arrancar la corrutina ya se ha puesto a null
            val swiped = pendingNoteSwipeState
            scope.launch { swiped?.reset() }
            pendingDeleteNote = null; pendingNoteSwipeState = null
        }
        OnlyIfUnchanged(note.seen(), notes.find { it.id == note.id }?.seen(), onChanged = { dismiss(); viewModel.teller()(CHANGED_MEANWHILE) }) {
            ConfirmDelete(
                title = "¿Eliminar nota?",
                text = "«${note.title}» se eliminará de las notas familiares.",
                onDismiss = dismiss,
                onConfirm = {
                    viewModel.deleteNote(note)
                    pendingDeleteNote = null; pendingNoteSwipeState = null
                    selectedNote = null
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteCard(note: FamilyNoteEntity, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().paperCard().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(note.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
            if (note.pinned) Icon(Icons.Filled.PushPin, contentDescription = "Fijada", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(note.body.replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis, color = muted, style = MaterialTheme.typography.bodyMedium)
        note.recipeTitle?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
internal fun NoteDetail(note: FamilyNoteEntity, onBack: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
                Text(note.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (note.pinned) FactTag { Text("Fijada") }
                note.recipeTitle?.let { FactTag { Text(it) } }
            }
        }
        item { Text(note.body, Modifier.fillMaxWidth().paperCard().padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Button(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Editar")
                }
                OutlinedButton(onClick = onDelete, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Eliminar")
                }
            }
        }
    }
}

@Composable
internal fun NoteForm(
    initialTitle: String, initialBody: String, initialPinned: Boolean,
    onSave: (title: String, body: String, pinned: Boolean, onProblem: (String) -> Unit) -> Unit, onCancel: () -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var body by remember(initialBody) { mutableStateOf(initialBody) }
    var pinned by remember(initialPinned) { mutableStateOf(initialPinned) }
    // Hasta que contesta no se cambia nada ni se sale: el motivo se perdería, o lo añadido. Al guardarse, lo cierra quien lo abrió.
    val sending = remember { Sending() }

    // Al cambiar algo, el motivo ya no habla de lo que hay escrito
    LaunchedEffect(title, body, pinned) { sending.forget() }

    LeaveFormOnBack(typed = { Triple(title, body, pinned) }, busy = sending.inProgress, onLeave = onCancel)

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Text(if (initialTitle.isEmpty()) "Nueva nota" else "Editar nota", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(colors = paperFields(), value = title, onValueChange = { title = it }, enabled = !sending.inProgress,
            label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(colors = paperFields(), value = body, onValueChange = { body = it }, enabled = !sending.inProgress,
            label = { Text("Contenido") }, minLines = 6, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Checkbox(checked = pinned, onCheckedChange = { pinned = it }, enabled = !sending.inProgress)
            Text("Fijar nota")
        }
        FormProblem(sending.problem, sending.inProgress, sending.doing)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Button(onClick = { sending.send(onDone = {}, doing = SAVING) { _, onError -> onSave(title.trim(), body.trim(), pinned, onError) } },
                enabled = title.isNotBlank() && !sending.inProgress) { Text("Guardar") }
            OutlinedButton(onClick = onCancel, enabled = !sending.inProgress) { Text("Cancelar") }
        }
    }
}

@Composable
private fun SkeletonNoteCard() {
    val alpha by rememberInfiniteTransition(label = "shimmer")
        .animateFloat(initialValue = 0.25f, targetValue = 0.65f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha")
    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = {
                Box(modifier = Modifier.fillMaxWidth(0.6f).height(16.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha / 4)))
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Box(modifier = Modifier.fillMaxWidth(0.9f).height(12.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
                    Box(modifier = Modifier.fillMaxWidth(0.7f).height(12.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
                }
            }
        )
    }
}
