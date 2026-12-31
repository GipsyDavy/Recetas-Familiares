package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.DialogProperties
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind

/**
 * Los avisos de la familia que se ve: al cambiar de familia, los de la anterior tardan un instante en irse. Mientras se leen
 * unos no se añaden otros, así que «Entendido» solo olvida lo que se ha enseñado; los nuevos salen después.
 */
@Composable
internal fun DiscardedChanges(viewModel: RecetasViewModel) {
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    val changes by viewModel.discardedChanges.collectAsState()
    var postponed by remember { mutableStateOf(emptySet<String>()) }
    val waiting = changes.filter { it.familyId == activeFamilyId && it.occurrence !in postponed }
    val batch = remember(activeFamilyId, waiting.isEmpty()) { mutableStateOf(waiting) }
    if (batch.value.none { it in waiting }) batch.value = waiting
    val shown = batch.value
    if (shown.isNotEmpty()) {
        DiscardedChangesDialog(
            shown,
            onAcknowledge = { viewModel.acknowledgeDiscarded(shown) },
            onPostpone = { postponed = postponed + shown.map { it.occurrence } }
        )
    }
}

/** Lo cambiado aquí que perdió contra otro dispositivo. Tocar fuera no lo cierra: solo se olvida al darse por enterado. */
@Composable
internal fun DiscardedChangesDialog(changes: List<DiscardedChangeEntity>, onAcknowledge: () -> Unit, onPostpone: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        // El título se desplaza con lo demás: con el móvil girado y la letra grande no dejaba sitio a los avisos
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                item {
                    Text(
                        "Cambios que no se han guardado", Modifier.padding(bottom = Spacing.md).semantics { heading() },
                        color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall
                    )
                }
                item {
                    Text("En otro dispositivo de la familia se cambió o se borró lo mismo, y ha quedado eso. Revísalo por si tienes que repetir algo.")
                }
                if (changes.size > 1) item { Text("Son ${changes.size} avisos.") }
                items(changes, key = { it.occurrence }) { Text("• ${it.description()}") }
            }
        },
        confirmButton = { TextButton(onClick = onAcknowledge) { Text("Entendido") } },
        // Vuelve a salir al abrir la aplicación: así se puede seguir cocinando o ir a rehacerlo sin perder la lista
        dismissButton = { TextButton(onClick = onPostpone) { Text("Más tarde") } }
    )
}

internal fun DiscardedChangeEntity.description(): String {
    val what = when (kind) {
        DiscardedKind.RECIPE -> "Receta"
        DiscardedKind.STOCK -> "Despensa"
        DiscardedKind.NOTE -> "Nota"
        DiscardedKind.SHOPPING_LIST -> "Lista de la compra"
        DiscardedKind.SHOPPING_ITEM -> "Producto de la compra"
    }
    val result = when (change) {
        DiscardedChange.EDIT -> "tu cambio no se ha guardado"
        DiscardedChange.EDIT_OF_DELETED -> "no se ha guardado tu cambio porque se borró en otro dispositivo"
        DiscardedChange.DELETE -> "no se ha borrado"
    }
    return "$what «$name»: $result"
}
