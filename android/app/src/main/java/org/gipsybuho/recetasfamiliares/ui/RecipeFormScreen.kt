package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.repository.IngredientInput
import org.gipsybuho.recetasfamiliares.data.repository.MISSING_RECIPE_TITLE
import org.gipsybuho.recetasfamiliares.data.repository.RecipeInput
import org.gipsybuho.recetasfamiliares.data.repository.StepInput
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private data class IngredientDraft(
    val name: String = "",
    val quantity: String = "",
    val unit: String = "",
    val from: RecipeIngredientEntity? = null,
    val id: String = java.util.UUID.randomUUID().toString()
)

private data class StepDraft(
    val instruction: String = "",
    val timerMinutes: String = "",
    val from: RecipeStepEntity? = null,
    val id: String = java.util.UUID.randomUUID().toString()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecipeForm(
    initial: RecipeEntity?,
    initialIngredients: List<RecipeIngredientEntity>,
    initialSteps: List<RecipeStepEntity>,
    viewModel: RecetasViewModel,
    onSaved: () -> Unit,
    onCancel: () -> Unit
) {
    var title       by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var description by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var servings    by remember(initial) { mutableStateOf(initial?.servings?.toString() ?: "") }
    var prepMinutes by remember(initial) { mutableStateOf(initial?.prepMinutes?.toString() ?: "") }
    var cookMinutes by remember(initial) { mutableStateOf(initial?.cookMinutes?.toString() ?: "") }
    var difficulty  by remember(initial) { mutableStateOf(initial?.difficulty ?: "") }
    var titleError  by remember { mutableStateOf(false) }
    var error       by remember { mutableStateOf<String?>(null) }
    var saving      by remember { mutableStateOf(false) }
    // Al abrirlo: si la familia activa cambia mientras se escribe, la receta no puede acabar en la otra
    val owner       = remember { viewModel.formOwner() }

    val ingredients: SnapshotStateList<IngredientDraft> = remember(initialIngredients) {
        if (initialIngredients.isNotEmpty())
            initialIngredients.map { IngredientDraft(it.name, it.quantity?.toString() ?: "", it.unit ?: "", it) }.toMutableStateList()
        else mutableListOf(IngredientDraft()).toMutableStateList()
    }
    val steps: SnapshotStateList<StepDraft> = remember(initialSteps) {
        if (initialSteps.isNotEmpty())
            initialSteps.map { StepDraft(it.instruction, it.timerMinutes?.toString() ?: "", it) }.toMutableStateList()
        else mutableListOf(StepDraft()).toMutableStateList()
    }

    LeaveFormOnBack(
        typed = {
            listOf(title, description, servings, prepMinutes, cookMinutes, difficulty) +
                ingredients.map { Triple(it.name, it.quantity, it.unit) } + steps.map { it.instruction to it.timerMinutes }
        },
        onLeave = onCancel
    )
    // Mientras guarda no se sale: el resultado cierra el formulario o explica por qué no se pudo
    if (saving) BackHandler {}

    val difficulties = listOf("EASY" to "Fácil", "MEDIUM" to "Media", "HARD" to "Difícil")

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fk = from.key as? String ?: return@rememberReorderableLazyListState
        val tk = to.key as? String ?: return@rememberReorderableLazyListState
        when {
            fk.startsWith("ing_") && tk.startsWith("ing_") -> {
                val fi = ingredients.indexOfFirst { "ing_${it.id}" == fk }
                val ti = ingredients.indexOfFirst { "ing_${it.id}" == tk }
                if (fi >= 0 && ti >= 0) ingredients.add(ti, ingredients.removeAt(fi))
            }
            fk.startsWith("step_") && tk.startsWith("step_") -> {
                val fi = steps.indexOfFirst { "step_${it.id}" == fk }
                val ti = steps.indexOfFirst { "step_${it.id}" == tk }
                if (fi >= 0 && ti >= 0) steps.add(ti, steps.removeAt(fi))
            }
        }
    }

    LazyColumn(
        state              = listState,
        contentPadding     = PaddingValues(bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item(key = "header") {
            Text(
                if (initial == null) "Nueva receta" else "Editar receta",
                style = MaterialTheme.typography.headlineSmall
            )
        }
        item(key = "field_title") {
            OutlinedTextField(
                colors = paperFields(),
                value = title, onValueChange = { title = it; if (titleError) { titleError = false; error = null } },
                label = { Text("Título *") }, isError = titleError, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item(key = "field_desc") {
            OutlinedTextField(
                colors = paperFields(),
                value = description, onValueChange = { description = it },
                label = { Text("Descripción") }, maxLines = 3, modifier = Modifier.fillMaxWidth()
            )
        }
        item(key = "field_meta") {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(colors = paperFields(), value = servings, onValueChange = { servings = it },
                    label = { Text("Raciones") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(colors = paperFields(), value = prepMinutes, onValueChange = { prepMinutes = it },
                    label = { Text("Preparar") }, suffix = { Text("min") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(colors = paperFields(), value = cookMinutes, onValueChange = { cookMinutes = it },
                    label = { Text("Cocinar") }, suffix = { Text("min") }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        item(key = "field_diff") {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                difficulties.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = difficulty == value,
                        onClick  = { difficulty = if (difficulty == value) "" else value },
                        shape    = SegmentedButtonDefaults.itemShape(index, difficulties.size),
                        colors   = boardSegments()
                    ) { Text(label) }
                }
            }
        }
        item(key = "ing_header") {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Text("Ingredientes", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { ingredients.add(IngredientDraft()) }) { Text("+ Añadir") }
            }
        }
        items(ingredients, key = { "ing_${it.id}" }) { ing ->
            ReorderableItem(reorderState, key = "ing_${ing.id}") { _ ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector        = Icons.Rounded.DragHandle,
                        contentDescription = "Reordenar ingrediente",
                        modifier           = Modifier.draggableHandle().size(20.dp),
                        tint               = MaterialTheme.colorScheme.outline
                    )
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = ing.name,
                        onValueChange = {
                            val idx = ingredients.indexOfFirst { it.id == ing.id }
                            if (idx >= 0) ingredients[idx] = ingredients[idx].copy(name = it)
                        },
                        label    = { Text("Nombre") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = ing.quantity,
                        onValueChange = {
                            val idx = ingredients.indexOfFirst { it.id == ing.id }
                            if (idx >= 0) ingredients[idx] = ingredients[idx].copy(quantity = it)
                        },
                        label    = { Text("Cant.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = ing.unit,
                        onValueChange = {
                            val idx = ingredients.indexOfFirst { it.id == ing.id }
                            if (idx >= 0) ingredients[idx] = ingredients[idx].copy(unit = it)
                        },
                        label    = { Text("Ud.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val idx = ingredients.indexOfFirst { it.id == ing.id }
                        if (idx >= 0 && ingredients.size > 1) ingredients.removeAt(idx)
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Eliminar fila",
                            modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item(key = "step_header") {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Text("Pasos", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { steps.add(StepDraft()) }) { Text("+ Añadir") }
            }
        }
        items(steps, key = { "step_${it.id}" }) { step ->
            ReorderableItem(reorderState, key = "step_${step.id}") { _ ->
                val stepNum = steps.indexOfFirst { it.id == step.id } + 1
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment     = Alignment.Top
                ) {
                    Icon(
                        imageVector        = Icons.Rounded.DragHandle,
                        contentDescription = "Reordenar paso",
                        modifier           = Modifier.draggableHandle().size(20.dp)
                            .align(Alignment.CenterVertically),
                        tint               = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        "$stepNum", Modifier.align(Alignment.CenterVertically),
                        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = step.instruction,
                        onValueChange = {
                            val idx = steps.indexOfFirst { it.id == step.id }
                            if (idx >= 0) steps[idx] = steps[idx].copy(instruction = it)
                        },
                        label    = { Text("Instrucción") },
                        maxLines = 3,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = step.timerMinutes,
                        onValueChange = {
                            val idx = steps.indexOfFirst { it.id == step.id }
                            if (idx >= 0) steps[idx] = steps[idx].copy(timerMinutes = it)
                        },
                        label    = { Text("Min.") },
                        singleLine = true,
                        modifier = Modifier.width(70.dp)
                    )
                    IconButton(onClick = {
                        val idx = steps.indexOfFirst { it.id == step.id }
                        if (idx >= 0 && steps.size > 1) steps.removeAt(idx)
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Eliminar fila",
                            modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item(key = "actions") {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Button(enabled = !saving, onClick = {
                    // Dos toques seguidos llegan antes de que el botón se desactive
                    if (saving) return@Button
                    if (title.isBlank()) {
                        // El campo suele quedar fuera de pantalla: el motivo se dice también aquí
                        titleError = true
                        error = MISSING_RECIPE_TITLE
                        return@Button
                    }
                    val filled = ingredients.filter { it.name.isNotBlank() }
                    val filledSteps = steps.filter { it.instruction.isNotBlank() }
                    if ((listOf(servings, prepMinutes, cookMinutes) + filledSteps.map { it.timerMinutes })
                            .any { it.isNotBlank() && it.trim().toIntOrNull() == null }) {
                        error = INVALID_RECIPE_NUMBER
                        return@Button
                    }
                    if (filled.any { it.quantity.isNotBlank() && parseQuantity(it.quantity) == null }) {
                        error = INVALID_SHOPPING_QUANTITY
                        return@Button
                    }
                    val input = RecipeInput(
                        title.trim(), description.trim().ifBlank { null },
                        servings.trim().toIntOrNull(), prepMinutes.trim().toIntOrNull(), cookMinutes.trim().toIntOrNull(), difficulty.ifBlank { null },
                        filled.map { IngredientInput(it.name.trim(), parseQuantity(it.quantity), it.unit.trim().ifBlank { null }, it.from?.note, it.from) },
                        filledSteps.map { StepInput(it.instruction.trim(), it.timerMinutes.trim().toIntOrNull(), it.from) }
                    )
                    saving = true
                    error = null
                    val onError: (String) -> Unit = { error = it; saving = false }
                    if (initial == null) viewModel.createRecipe(input, owner, onSaved, onError)
                    else viewModel.updateRecipe(initial, initialIngredients, initialSteps, input, onSaved, onError)
                }) { Text(if (initial == null) "Guardar receta" else "Guardar cambios") }
                OutlinedButton(onClick = onCancel, enabled = !saving) { Text("Cancelar") }
            }
        }
    }
}
