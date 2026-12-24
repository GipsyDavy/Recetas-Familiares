package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition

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

/** Se pregunta siempre antes de borrar: no hay forma de recuperarlo desde la aplicación. */
@Composable
internal fun ConfirmDelete(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onConfirm()
            }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Un formulario que espera al servidor: se cierra cuando ha salido y, si no, dice por qué y conserva lo escrito. */
internal class Sending {
    var inProgress by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    fun send(onDone: () -> Unit, ask: (onDone: () -> Unit, onError: (String) -> Unit) -> Unit) {
        inProgress = true
        problem = null
        ask({ inProgress = false; onDone() }, { inProgress = false; problem = it })
    }
}

/** Por qué no se ha guardado, junto a los botones: abajo, en el aviso de siempre, lo tapaba el teclado. */
@Composable
internal fun FormProblem(problem: String?) {
    Crossfade(problem, label = "formProblem") { shown ->
        if (shown != null) {
            val requester = remember { BringIntoViewRequester() }
            LaunchedEffect(Unit) { requester.bringIntoView() }
            Text(
                shown,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** El formulario que esté abierto. Quien vaya a quitarlo de la pantalla pasa por aquí. */
internal class OpenForm {
    var ask: ((then: () -> Unit) -> Unit)? = null

    /** Hace [then], si no hay nada escrito que perder o si se acepta perderlo. */
    fun leave(then: () -> Unit) = ask?.invoke(then) ?: then()
}

internal val LocalOpenForm = staticCompositionLocalOf { OpenForm() }

/** Al salir de un formulario: si [typed] ya no es lo que había al abrirlo, pregunta antes de perderlo. Mientras está [busy] no se sale. */
@Composable
internal fun AskBeforeLeavingForm(typed: () -> Any, onLeave: () -> Unit, busy: Boolean = false) {
    val opened = remember { typed() }
    var asking by remember { mutableStateOf<(() -> Unit)?>(null) }
    val leave by rememberUpdatedState { then: () -> Unit ->
        if (!busy) { if (typed() == opened) then() else asking = then }
    }
    val close by rememberUpdatedState(onLeave)
    BackHandler { leave(close) }
    val form = LocalOpenForm.current
    DisposableEffect(form) {
        val ask = { then: () -> Unit -> leave { close(); then() } }
        form.ask = ask
        onDispose { if (form.ask === ask) form.ask = null }
    }
    asking?.let { then ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("¿Salir sin guardar?") },
            text = { Text("Se perderá lo que has escrito.") },
            confirmButton = {
                TextButton(onClick = { asking = null; then() }) {
                    Text("Salir sin guardar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Seguir editando") } }
        )
    }
}
