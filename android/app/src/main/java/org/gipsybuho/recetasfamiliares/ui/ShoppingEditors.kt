package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestion

/** Texto corto con cantidad, unidad y nota, para filas y sugerencias. */
internal fun shoppingDetail(quantity: Double?, unit: String?, note: String?): String? =
    listOfNotNull(
        quantity?.let { q ->
            q.toBigDecimal().stripTrailingZeros().toPlainString() +
                (unit?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
        } ?: unit?.takeIf { it.isNotBlank() },
        note?.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifEmpty { null }

/**
 * Campo fijo para apuntar productos. Intro o «+» añade solo el nombre; tocar una sugerencia
 * la añade con su última cantidad, unidad y nota.
 */
@Composable
internal fun ShoppingAddBar(listId: String, viewModel: RecetasViewModel, onOpenHabituales: () -> Unit) {
    // La lista va en la clave: lo escrito en una no aparece en otra
    var text by rememberSaveable(listId, key = "producto-$listId") { mutableStateOf("") }
    val query = remember(listId) { MutableStateFlow(text) }
    val suggestions by remember(listId) { viewModel.suggestionsFor(listId, query) }
        .collectAsState(initial = emptyList())

    fun submit() {
        if (text.isBlank()) return
        viewModel.addShoppingItem(listId, text, "", null, null)
        text = ""
        query.value = ""
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                colors = paperFields(),
                value = text,
                onValueChange = { text = it.take(180); query.value = text },
                label = { Text("Añadir producto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(onClick = { submit() }, enabled = text.isNotBlank()) {
                Icon(Icons.Filled.Add, contentDescription = "Añadir producto")
            }
        }
        TextButton(onClick = onOpenHabituales) {
            Icon(Icons.Filled.History, contentDescription = null)
            Text("  Habituales")
        }
        AnimatedVisibility(
            visible = text.isNotBlank() && suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(tonalElevation = 2.dp, shape = MaterialTheme.shapes.medium) {
                Column {
                    suggestions.forEach { s ->
                        ListItem(
                            headlineContent = { Text(s.name) },
                            supportingContent = shoppingDetail(s.quantity, s.unit, s.note)?.let { { Text(it) } },
                            modifier = Modifier.clickable(role = Role.Button) {
                                viewModel.addShoppingSuggestions(listId, listOf(s))
                                text = ""
                                query.value = ""
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Edición de un producto: solo el nombre es obligatorio. */
@Composable
internal fun ShoppingItemDialog(
    initialName: String,
    initialQuantity: Double?,
    initialUnit: String?,
    initialNote: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, quantityText: String, unit: String, note: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var quantity by remember {
        mutableStateOf(initialQuantity?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: "")
    }
    var quantityError by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(initialUnit ?: "") }
    var note by remember { mutableStateOf(initialNote ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Producto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(name, { name = it.take(180) }, colors = paperFields(), label = { Text("Nombre") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    OutlinedTextField(
                        quantity, { quantity = it.take(12); quantityError = false }, colors = paperFields(),
                        label = { Text("Cantidad") }, singleLine = true, isError = quantityError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(unit, { unit = it.take(40) }, colors = paperFields(), label = { Text("Unidad") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                }
                // A todo el ancho: bajo «Cantidad», que ocupa media fila, el texto se partiría en varias líneas
                AnimatedVisibility(quantityError) {
                    Text(
                        INVALID_SHOPPING_QUANTITY,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                OutlinedTextField(
                    note, { note = it.take(255) }, colors = paperFields(), label = { Text("Observaciones") },
                    placeholder = { Text("Marca, tamaño, «la de oferta»…") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    // Se comprueba aquí: el aviso general queda tapado por este diálogo
                    if (quantity.isNotBlank() && parseQuantity(quantity) == null) quantityError = true
                    else onSave(name, quantity, unit, note)
                },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Nombre de una lista (renombrar). */
@Composable
internal fun ShoppingListNameDialog(initialName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renombrar lista") },
        text = { OutlinedTextField(name, { name = it.take(180) }, colors = paperFields(), label = { Text("Nombre") }, singleLine = true) },
        confirmButton = { Button(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Los más comprados, para añadir varios de golpe. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitualesSheet(listId: String, viewModel: RecetasViewModel, onDismiss: () -> Unit) {
    val habituales by remember(listId) { viewModel.habitualesFor(listId) }.collectAsState(initial = emptyList())
    val picked = remember(listId) { mutableStateListOf<ShoppingSuggestion>() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.xl).navigationBarsPadding()) {
            Text("Habituales", style = MaterialTheme.typography.titleLarge)
            if (habituales.isEmpty()) {
                Text(
                    "Aquí aparecerán los productos que más compras, en cuanto tengas alguna lista anterior.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = Spacing.lg)
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(habituales, key = { it.name }) { s ->
                        val checked = s in picked
                        ListItem(
                            leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                            headlineContent = { Text(s.name) },
                            supportingContent = shoppingDetail(s.quantity, s.unit, s.note)?.let { { Text(it) } },
                            modifier = Modifier.clickable(role = Role.Checkbox) {
                                if (checked) picked.remove(s) else picked.add(s)
                            }
                        )
                    }
                }
            }
            Button(
                onClick = { viewModel.addShoppingSuggestions(listId, picked.toList()); onDismiss() },
                enabled = picked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg)
            ) { Text(if (picked.isEmpty()) "Añadir" else "Añadir ${picked.size}") }
        }
    }
}
