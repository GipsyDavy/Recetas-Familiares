package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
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
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StockList(
    stockItems: List<StockItemEntity>,
    modifier: Modifier,
    viewModel: RecetasViewModel,
    openItemId: String? = null,
    onItemOpened: () -> Unit = {}
) {
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    // Con la familia como clave: lo abierto de la anterior no se queda a la vista. Los formularios sí, con lo escrito.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var selectedItem by remember(activeFamilyId) { mutableStateOf<StockItemEntity?>(null) }
    var editingItem by remember { mutableStateOf<StockItemEntity?>(null) }
    var showCreateForm by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortByExpiry by remember { mutableStateOf(false) }
    var onlyLow by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var pendingDeleteItem by remember(activeFamilyId) { mutableStateOf<StockItemEntity?>(null) }
    var pendingDismissState by remember { mutableStateOf<SwipeToDismissBoxState?>(null) }
    val filtered = stockItems
        .let { list -> if (query.isBlank()) list else list.filter { it.name.contains(query, ignoreCase = true) } }
        .let { list -> if (onlyLow) list.filter { it.runningLow() } else list }
        .let { list -> if (sortByExpiry) list.sortedBy { it.expiresAt ?: "9999-99-99" } else list }

    LaunchedEffect(openItemId, stockItems) {
        stockItems.find { it.id == openItemId }?.let { selectedItem = it; onItemOpened() }
    }

    val shown = selectedItem?.let { opened -> stockItems.find { it.id == opened.id } ?: opened } // como está ahora, no como se abrió

    if (selectedItem != null && editingItem == null) BackHandler { selectedItem = null }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = { viewModel.refresh() }, modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.padding(Spacing.xl)) {
                when {
                    showCreateForm -> {
                        val owner = remember { viewModel.formOwner() }
                        StockForm(
                            initial = null,
                            onSave = { name, qty, unit, threshold, expires, note, onProblem ->
                                viewModel.createStockItem(name, qty, unit, threshold, expires, note, owner, onProblem) { showCreateForm = false }
                            },
                            onCancel = { showCreateForm = false }
                        )
                    }
                    editingItem != null -> StockForm(
                        initial = editingItem,
                        onSave = { name, qty, unit, threshold, expires, note, onProblem ->
                            viewModel.updateStockItem(editingItem!!, name, qty, unit, threshold, expires, note, onProblem) {
                                editingItem = null; selectedItem = null }
                        },
                        onCancel = { editingItem = null }
                    )
                    shown != null -> StockDetail(
                        item = shown,
                        onBack = { selectedItem = null },
                        onEdit = { editingItem = shown },
                        onDelete = { pendingDeleteItem = shown }
                    )
                    else -> {
                        HeaderAndList(header = {
                            SearchField(query, { query = it }, "Buscar en la despensa")
                            FlowRow(Modifier.padding(top = Spacing.xs), Arrangement.spacedBy(Spacing.md)) {
                                FilterTag(sortByExpiry, { sortByExpiry = !sortByExpiry }) { Text("Lo que caduca antes") }
                                FilterTag(onlyLow, { onlyLow = !onlyLow }) { Text("Queda poco") }
                            }
                            Spacer(Modifier.height(Spacing.md))
                        }) {
                            if (stockItems.isEmpty() && isRefreshing) {
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                    repeat(4) { SkeletonStockCard() }
                                }
                            } else Crossfade(targetState = filtered.isEmpty(), label = "stockListState") { isEmpty ->
                                if (isEmpty) {
                                    if (query.isBlank() && !onlyLow) {
                                        LottieEmptyStateView(
                                            lottieRes   = R.raw.lottie_empty_list,
                                            title       = "La despensa está vacía",
                                            subtitle    = "Apunta lo que hay en casa y te avisaremos de lo que caduca o se acaba",
                                            actionLabel = "Añadir el primer producto",
                                            onAction    = { showCreateForm = true }
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(if (query.isBlank()) "No hay nada a punto de acabarse" else "Sin resultados para «${query.trim()}»",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                        }
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.lg), contentPadding = PaddingValues(bottom = 80.dp)) {
                                        items(filtered, key = { it.id }) { item ->
                                            val swipeState = rememberSwipeToDismissBoxState()
                                            LaunchedEffect(swipeState.currentValue) {
                                                if (swipeState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                                    pendingDeleteItem = item
                                                    pendingDismissState = swipeState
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
                                                StockItemCard(item, onClick = { selectedItem = item })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!showCreateForm && editingItem == null && selectedItem == null) {
                AddButton("Producto", "Nuevo producto", { showCreateForm = true }, Modifier.align(Alignment.BottomEnd))
            }
        }
    }

    pendingDeleteItem?.let { item ->
        val dismiss = {
            // Guardado antes: al arrancar la corrutina ya se ha puesto a null
            val swiped = pendingDismissState
            scope.launch { swiped?.reset() }
            pendingDeleteItem = null; pendingDismissState = null
        }
        OnlyIfUnchanged(item.seen(), stockItems.find { it.id == item.id }?.seen(), onChanged = { dismiss(); viewModel.teller()(CHANGED_MEANWHILE) }) {
            ConfirmDelete(
                title = "¿Quitar de la despensa?",
                text = "«${item.name}» dejará de estar en la despensa de la familia.",
                onDismiss = dismiss,
                onConfirm = {
                    viewModel.deleteStockItem(item)
                    pendingDeleteItem = null; pendingDismissState = null
                    selectedItem = null
                }
            )
        }
    }
}

private fun StockItemEntity.runningLow() = lowStockThreshold != null && quantity != null && quantity <= lowStockThreshold

@Composable
internal fun StockItemCard(item: StockItemEntity, onClick: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val days = daysToExpiry(item.expiresAt, today)
    val expiryColor by animateColorAsState(
        if (days != null && days <= 3) colors.error else if (days != null && days <= 7) colors.tertiary else colors.onSurfaceVariant, label = "expiryColor"
    )
    Row(
        Modifier.fillMaxWidth().paperCard().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
            expiryLabel(item.expiresAt, today)?.let { Text(it, color = expiryColor, style = MaterialTheme.typography.bodyMedium) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(quantityLabel(item.quantity, item.unit), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            if (item.runningLow()) Text("Queda poco", color = colors.error, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StockDetail(item: StockItemEntity, onBack: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
            Text(item.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        Column(Modifier.fillMaxWidth().paperCard().padding(16.dp), Arrangement.spacedBy(Spacing.lg)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quantityLabel(item.quantity, item.unit).takeIf { it.isNotEmpty() }?.let { FactTag { Text(it) } }
                expiryLabel(item.expiresAt, LocalDate.now())?.let { FactTag { Text(it) } }
                item.lowStockThreshold?.let {
                    FactTag { Text(if (item.runningLow()) "Queda poco" else "Avisar con ${quantityLabel(it, item.unit)}") }
                }
            }
            item.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockForm(
    initial: StockItemEntity?,
    onSave: (
        name: String, quantity: Double?, unit: String?, lowStockThreshold: Double?, expiresAt: String?, note: String?,
        onProblem: (String) -> Unit
    ) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var quantity by remember(initial) { mutableStateOf(initial?.quantity?.toString() ?: "") }
    var unit by remember(initial) { mutableStateOf(initial?.unit ?: "") }
    var expiresAt by remember(initial) { mutableStateOf(initial?.expiresAt?.take(10) ?: "") }
    var lowStockThreshold by remember(initial) { mutableStateOf(initial?.lowStockThreshold?.toString() ?: "") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var showAdvanced by remember { mutableStateOf(initial?.lowStockThreshold != null || !initial?.note.isNullOrEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var quantityError by remember { mutableStateOf(false) }
    var thresholdError by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Hasta que contesta no se cambia nada ni se sale: el motivo se perdería, o lo añadido. Al guardarse, lo cierra quien lo abrió.
    val sending = remember { Sending() }

    // Al cambiar algo, el motivo ya no habla de lo que hay escrito
    LaunchedEffect(name, quantity, unit, expiresAt, lowStockThreshold, note) { problem = null; sending.forget() }

    LeaveFormOnBack(typed = { listOf(name, quantity, unit, expiresAt, lowStockThreshold, note) }, busy = sending.inProgress, onLeave = onCancel)

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial?.expiresAt?.take(10)?.let {
            runCatching { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
        }
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        expiresAt = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } }
        ) { DatePicker(state = datePickerState) }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Text(if (initial == null) "Nuevo producto" else "Editar producto", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(colors = paperFields(), value = name, onValueChange = { name = it; nameError = false }, enabled = !sending.inProgress,
            label = { Text("Nombre *") }, isError = nameError, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(colors = paperFields(), value = quantity, onValueChange = { quantity = it; quantityError = false }, enabled = !sending.inProgress,
                label = { Text("Cantidad") }, isError = quantityError, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(colors = paperFields(), value = unit, onValueChange = { unit = it }, enabled = !sending.inProgress,
                label = { Text("Unidad") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
            colors = paperFields(),
            value = if (expiresAt.isEmpty()) "" else "Caduca: $expiresAt",
            onValueChange = {}, label = { Text("Fecha de caducidad") }, readOnly = true, enabled = !sending.inProgress,
            trailingIcon = { TextButton(onClick = { showDatePicker = true }, enabled = !sending.inProgress) { Text("Seleccionar") } },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(onClick = { showAdvanced = !showAdvanced }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showAdvanced) "Menos opciones" else "Más opciones")
        }
        if (showAdvanced) {
            OutlinedTextField(colors = paperFields(), value = lowStockThreshold, onValueChange = { lowStockThreshold = it; thresholdError = false }, enabled = !sending.inProgress,
                label = { Text("Avisar cuando queden") }, isError = thresholdError, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(colors = paperFields(), value = note, onValueChange = { note = it }, enabled = !sending.inProgress,
                label = { Text("Notas") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
        }
        FormProblem(problem ?: sending.problem, sending.inProgress, sending.doing)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Button(onClick = {
                nameError = name.isBlank()
                quantityError = quantity.isNotBlank() && parseQuantity(quantity) == null
                thresholdError = lowStockThreshold.isNotBlank() && parseQuantity(lowStockThreshold) == null
                if (thresholdError) showAdvanced = true
                problem = listOfNotNull(
                    "Ponle un nombre".takeIf { nameError },
                    INVALID_STOCK_QUANTITY.takeIf { quantityError },
                    INVALID_STOCK_THRESHOLD.takeIf { thresholdError }
                ).joinToString("\n").ifEmpty { null }
                if (problem != null) return@Button
                sending.send(onDone = {}, doing = SAVING) { _, onError ->
                    onSave(name.trim(), parseQuantity(quantity), unit.trim().ifBlank { null },
                        parseQuantity(lowStockThreshold), expiresAt.ifBlank { null }, note.trim().ifBlank { null }, onError)
                }
            }, enabled = !sending.inProgress) { Text(if (initial == null) "Guardar" else "Guardar cambios") }
            OutlinedButton(onClick = onCancel, enabled = !sending.inProgress) { Text("Cancelar") }
        }
    }
}

@Composable
private fun SkeletonStockCard() {
    val alpha by rememberInfiniteTransition(label = "shimmer")
        .animateFloat(initialValue = 0.25f, targetValue = 0.65f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha")
    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            colors = clearRow(),
            headlineContent = {
                Box(modifier = Modifier.fillMaxWidth(0.55f).height(16.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha / 4)))
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Box(modifier = Modifier.fillMaxWidth(0.35f).height(12.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
                }
            }
        )
    }
}
