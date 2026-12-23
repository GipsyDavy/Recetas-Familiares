package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind

/** Lo cambiado aquí que perdió contra otro dispositivo. Tocar fuera no lo cierra: solo se olvida al darse por enterado. */
@Composable
internal fun DiscardedChangesDialog(changes: List<DiscardedChangeEntity>, onAcknowledge: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Cambios que no se han guardado") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("Se cambiaron a la vez en otro dispositivo de la familia y se ha quedado la otra versión. Si hace falta, vuelve a hacerlos.")
                changes.forEach { Text("• ${it.description()}") }
            }
        },
        confirmButton = { TextButton(onClick = onAcknowledge) { Text("Entendido") } }
    )
}

internal fun DiscardedChangeEntity.description(): String {
    val what = when (kind) {
        DiscardedKind.RECIPE -> "Receta"
        DiscardedKind.STOCK -> "Despensa"
        DiscardedKind.NOTE -> "Nota"
        DiscardedKind.SHOPPING_LIST -> "Lista"
        DiscardedKind.SHOPPING_ITEM -> "Compra"
    }
    val result = when (change) {
        DiscardedChange.EDIT -> "tu cambio no se ha guardado"
        DiscardedChange.EDIT_OF_DELETED -> "no se ha guardado tu cambio porque se borró en otro dispositivo"
        DiscardedChange.DELETE -> "no se ha borrado"
    }
    return "$what «$name»: $result"
}
