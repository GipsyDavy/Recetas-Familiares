package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.animation.Crossfade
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import kotlinx.coroutines.flow.StateFlow
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity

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

/** Se pregunta por lo que se ve: si entretanto lo cambia otra persona, la pregunta se retira. Si ya no está, no hay nada que perder. */
@Composable
internal fun <T> OnlyIfUnchanged(asked: T, now: T?, onChanged: () -> Unit, question: @Composable () -> Unit) {
    if (now == null || now == asked) question() else LaunchedEffect(Unit) { onChanged() }
}

/** Al retirarse sola la pregunta: lo cambiado puede no estar a la vista. */
internal const val CHANGED_MEANWHILE = "Ha cambiado mientras tanto. Revísalo antes de borrar."

// Lo que se ve de cada cosa, sin lo que cambia solo al sincronizar: al confirmarse en el servidor sigue siendo lo mismo
internal fun StockItemEntity.seen() = copy(createdAt = "", updatedAt = "", syncVersion = 0)
internal fun FamilyNoteEntity.seen() = copy(createdAt = "", updatedAt = "", syncVersion = 0)
internal fun ShoppingListEntity.seen() = copy(createdAt = "", updatedAt = "", syncVersion = 0)
internal fun ShoppingListItemEntity.seen() = copy(createdAt = "", updatedAt = "", syncVersion = 0)
internal fun RecipeEntity.seen() = copy(createdAt = "", updatedAt = "", syncVersion = 0, createdByUserId = null, createdByDisplayName = null)
internal fun RecipeIngredientEntity.seen() = copy(id = "", createdAt = "", updatedAt = "", syncVersion = 0)
internal fun RecipeStepEntity.seen() = copy(id = "", createdAt = "", updatedAt = "", syncVersion = 0)
internal fun RecipePhotoEntity.seen() = Triple(id, url, thumbnailUrl) // el servidor puede cambiar la imagen de una foto

/** Un formulario que espera al servidor: se cierra cuando ha salido y, si no, dice por qué y conserva lo escrito. */
internal class Sending {
    var inProgress by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    /** Qué se dice mientras tanto. */
    var doing = SENDING
        private set
    private var tell: ((String) -> Unit)? = null

    /** Quien lo pidió se va de la pantalla: si ha fallado, o falla después, que no se quede sin decir. */
    fun leave(tell: (String) -> Unit) {
        this.tell = tell
        problem?.let(tell)
    }

    /** Se ha desistido: ya no hay nada que contar. */
    fun forget() { problem = null }

    fun send(onDone: () -> Unit, doing: String = SENDING, ask: (onDone: () -> Unit, onError: (String) -> Unit) -> Unit) {
        if (inProgress) return // un segundo toque lo pediría dos veces
        this.doing = doing
        inProgress = true
        problem = null
        ask({ inProgress = false; onDone() }, { inProgress = false; problem = it; tell?.invoke(it) })
    }
}

private const val SENDING = "Enviando…"
internal const val SAVING = "Guardando…"

/** Para un diálogo que puede quitarse solo, por ejemplo al cambiar de familia: lo que falle entonces lo dice [tell]. */
@Composable
internal fun rememberSending(key: Any?, tell: (String) -> Unit): Sending {
    val sending = remember(key) { Sending() }
    DisposableEffect(sending) { onDispose { sending.leave(tell) } }
    return sending
}

/** Por qué no se ha guardado, o que se está enviando, junto a los botones: abajo, en el aviso de siempre, lo tapaba el teclado. */
@Composable
internal fun FormProblem(problem: String?, sending: Boolean = false, doing: String = SENDING) {
    Crossfade(if (sending) doing else problem, label = "formProblem") { shown ->
        if (shown != null) {
            val requester = remember { BringIntoViewRequester() }
            LaunchedEffect(Unit) { requester.bringIntoView() }
            Text(
                shown,
                color = if (shown == doing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/**
 * [header] y, debajo, [list]. Con poca altura (el móvil girado o el teclado abierto) no quedaría sitio para la lista:
 * [header] se aparta al desplazar, y antes de que la lista empiece a pasar. «Actualizar» va por fuera: dentro se quedaría el gesto de volver.
 */
@Composable
internal fun HeaderAndList(modifier: Modifier = Modifier, header: @Composable ColumnScope.() -> Unit, list: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        val height = maxHeight
        val short = height < 360.dp
        val scroll = rememberScrollState()
        val headerFirst = remember(scroll) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                    if (available.y < 0) Offset(0f, -scroll.dispatchRawDelta(-available.y)) else Offset.Zero
            }
        }
        // Siempre los mismos nodos: al girar no se pierde lo que haya en la lista
        Column(if (short) Modifier.verticalScroll(scroll) else Modifier) {
            header()
            Box(if (short) Modifier.nestedScroll(headerFirst).height(height) else Modifier.weight(1f)) { list() }
        }
    }
}

/** Lo que esté abierto a medias. Quien lo tape o lo cambie por otra cosa (otro apartado, la búsqueda) pasa por [leave]. */
internal class Unfinished {
    var form: ((then: () -> Unit) -> Unit)? = null
    fun leave(then: () -> Unit) = form?.invoke(then) ?: then()

    /** Lo escrito en él, para no perderlo si la familia cambia sola y se cierra sin preguntar. */
    var written: () -> String = { "" }
}

/** RecetasApp da uno a cada ventana: el formulario de una no cuenta para otra. */
internal val LocalUnfinished = staticCompositionLocalOf { Unfinished() }

/** Donde se escribe: si [typed] ya no es lo que había al abrirlo, «Atrás» o irse a otra parte preguntan antes de perderlo. Con [busy] no se sale. */
@Composable
internal fun LeaveFormOnBack(
    typed: () -> Any,
    busy: Boolean = false,
    leave: String = "Salir sin guardar",
    detail: String = "Se perderán los cambios.",
    stay: String = "Seguir editando",
    written: () -> String = { "" },
    onLeave: () -> Unit
) {
    val opened = remember { typed() }
    var asking by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf({}) }
    val leaving by rememberUpdatedState { then: () -> Unit ->
        when {
            busy -> Unit
            typed() == opened -> { onLeave(); then() }
            else -> { next = then; asking = true }
        }
    }
    val kept by rememberUpdatedState { if (typed() == opened) "" else written() }
    BackHandler { leaving {} }
    val unfinished = LocalUnfinished.current
    DisposableEffect(unfinished) {
        val mine = { then: () -> Unit -> leaving(then) }
        unfinished.form = mine
        unfinished.written = { kept() }
        onDispose {
            if (unfinished.form === mine) {
                unfinished.form = null
                unfinished.written = { "" }
            }
        }
    }
    val nothingToLose = asking && typed() == opened
    // Lo que se estaba enviando ha llegado con la pregunta puesta
    LaunchedEffect(nothingToLose) { if (nothingToLose) asking = false }
    if (asking && !nothingToLose) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("¿$leave?") },
            text = { Text(detail) },
            confirmButton = {
                TextButton(onClick = { asking = false; onLeave(); next() }) {
                    Text(leave, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stay) } }
        )
    }
}
