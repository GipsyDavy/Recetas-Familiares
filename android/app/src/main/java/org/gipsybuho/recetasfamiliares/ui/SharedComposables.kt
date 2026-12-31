package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import kotlinx.coroutines.flow.StateFlow

/**
 * Solo lo de la familia [active]: al cambiarla, y al volver a mirar tras un rato, la lista sigue siendo
 * la de la anterior hasta que contesta la consulta nueva.
 */
@Composable
internal fun <T> StateFlow<List<T>>.collectOf(active: String?, familyOf: (T) -> String): List<T> {
    val rows by collectAsState()
    return remember(rows, active) { rows.filter { familyOf(it) == active } }
}

@Composable
internal fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            modifier = Modifier.padding(40.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(Spacing.md))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
internal fun LottieEmptyStateView(
    @RawRes lottieRes: Int,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(lottieRes))
    val progress by animateLottieCompositionAsState(composition, iterations = LottieConstants.IterateForever)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            modifier = Modifier.padding(40.dp)
        ) {
            LottieAnimation(
                composition = composition,
                progress    = { progress },
                modifier    = Modifier.size(160.dp)
            )
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                subtitle,
                style     = MaterialTheme.typography.bodyMedium,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(Spacing.md))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

/** [header] y, debajo, [list]. Con poca altura (el móvil girado) no quedaría sitio para la lista: [header] se aparta al desplazar. */
@Composable
internal fun HeaderAndList(modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, list: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        val height = maxHeight
        val short = height < 360.dp
        // Siempre los mismos nodos: al girar no se pierde lo que haya en la lista
        Column(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
            header()
            Box(if (short) Modifier.height(height) else Modifier.weight(1f)) { list() }
        }
    }
}

/** «Atrás» en un formulario: si [typed] ya no es lo que había al abrirlo, pregunta antes de perderlo. */
@Composable
internal fun LeaveFormOnBack(typed: () -> Any, onLeave: () -> Unit) {
    val opened = remember { typed() }
    var asking by remember { mutableStateOf(false) }
    BackHandler { if (typed() == opened) onLeave() else asking = true }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("¿Salir sin guardar?") },
            text = { Text("Se perderá lo que has escrito.") },
            confirmButton = {
                TextButton(onClick = { asking = false; onLeave() }) {
                    Text("Salir sin guardar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Seguir editando") } }
        )
    }
}
