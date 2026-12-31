@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.gipsybuho.recetasfamiliares.ui

import android.app.Activity
import android.content.res.Configuration
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import org.gipsybuho.recetasfamiliares.core.SoundEffect
import org.gipsybuho.recetasfamiliares.core.SoundPlayer
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

private val SwipeThreshold = 80.dp

/** Un paso, una pizarra. Se pasa con los botones, deslizando o con las teclas de volumen. */
@Composable
internal fun CookingScreen(
    recipe: RecipeEntity,
    viewModel: RecetasViewModel,
    preparation: Preparation,
    onExit: () -> Unit
) {
    val cooking = remember(recipe.id) { CookingSteps() }
    LaunchedEffect(cooking) { viewModel.stepsFor(recipe.id).collect(cooking::update) }
    val steps = cooking.list
    val index = cooking.index
    val step = steps.getOrNull(index)
    val finished = steps.isNotEmpty() && index >= steps.size
    val timer = cooking.timer

    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val focusRequester = remember { FocusRequester() }
    var showHint by remember { mutableStateOf(true) }
    var showIngredients by remember { mutableStateOf(false) }

    fun buzz() { if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    // El gesto se queda con lo que había al empezar a escucharlo, y la receta puede cambiar antes de una pulsación: el paso de ahora se lee aquí
    val stepBy by rememberUpdatedState { delta: Int ->
        if (cooking.go(cooking.index + delta)) {
            SoundPlayer.play(SoundEffect.STEP)
            buzz()
        }
    }

    BackHandler(onBack = onExit)
    // Al cerrar los ingredientes el foco se pierde, y con él las teclas de volumen
    LaunchedEffect(showIngredients) { if (!showIngredients) runCatching { focusRequester.requestFocus() } }
    LaunchedEffect(Unit) { delay(3_000L); showHint = false }
    LaunchedEffect(timer, timer?.running) {
        if (timer == null || !timer.running) return@LaunchedEffect
        while (timer.left > 0) {
            delay(1_000L)
            timer.left--
        }
        timer.running = false
        buzz()
        SoundPlayer.play(SoundEffect.TIMER)
    }
    BehindSystemBars(darkIcons = false)
    KeepScreenOnWithoutBars()

    val board = LocalBoardColors.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val next: @Composable () -> Unit = {
        AnimatedContent(if (showHint && steps.isNotEmpty()) "" else steps.getOrNull(index + 1)?.instruction, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) }, label = "next") { NextStep(it) }
    }
    val buttons: @Composable () -> Unit = {
        CookButtons(index, steps.size, onPrevious = { stepBy(-1) }, onNext = { if (finished || steps.isEmpty()) onExit() else stepBy(1) })
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(board.frame)
            .pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag < -SwipeThreshold.toPx() / 2) stepBy(1) else if (drag > SwipeThreshold.toPx() / 2) stepBy(-1)
                    },
                    onHorizontalDrag = { _, delta -> drag += delta }
                )
            }
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                val forward = when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP   -> 1
                    KeyEvent.KEYCODE_VOLUME_DOWN -> -1
                    else                         -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) stepBy(forward)
                true
            }
            .padding(9.dp)
            .clip(RoundedCornerShape(6.dp))
            .boardSurface(board.slate)
            .displayCutoutPadding()
    ) {
        CompositionLocalProvider(LocalContentColor provides board.chalk) {
            val top: @Composable () -> Unit = {
                CookTop(recipe.title, onExit, onIngredients = { showIngredients = true })
                if (steps.isNotEmpty()) StepTally(index, steps.size)
            }
            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1.5f).fillMaxHeight()) {
                        top()
                        StepText(step, index, steps, finished, Modifier.weight(1f))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f), Alignment.Center) { timer?.let { TimerRing(it, size = 148) } }
                        buttons()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 20.dp)) {
                    top()
                    StepText(step, index, steps, finished, Modifier.weight(1f))
                    timer?.let { Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) { TimerRing(it, size = 196) } }
                    Box(Modifier.heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp), Alignment.CenterStart) { next() }
                    buttons()
                }
            }
        }
    }
    if (showIngredients) IngredientsSheet(recipe, viewModel, preparation) { showIngredients = false }
}

/**
 * El paso que se cocina y su temporizador. Si alguien cambia la receta entretanto, se sigue al mismo paso, esté donde esté, con su cuenta.
 * Al editar la receta en Android, los pasos que quedan conservan su identificador; al guardarla en el escritorio, todos llevan uno nuevo.
 */
internal class CookingSteps {
    var list by mutableStateOf(emptyList<RecipeStepEntity>())
        private set
    var index by mutableIntStateOf(0)
        private set
    var timer by mutableStateOf<StepTimer?>(null)
        private set

    /** Pasa al paso [to]; el número de pasos es «terminada». Devuelve si ha cambiado. */
    fun go(to: Int): Boolean {
        if (to == index || to !in 0..list.size || list.isEmpty()) return false
        index = to
        timer = timerOf(list.getOrNull(to))
        return true
    }

    fun update(steps: List<RecipeStepEntity>) {
        // Al sincronizar pueden faltar un momento. Y si se los han quitado todos, quien cocina acaba con los que tenía: al salir ya no están
        if (steps.isEmpty()) return
        val before = list
        list = steps
        val current = before.getOrNull(index)
        val place = if (current == null) null else placeOf(current, before, steps)
        val finished = before.isNotEmpty() && current == null
        index = if (finished) steps.size else place ?: index.coerceAtMost(steps.lastIndex)
        val now = steps.getOrNull(index)
        if (place != null && now != null && current != null && minutesOf(now) == minutesOf(current)) return
        // Con otros minutos se cuentan los nuevos, sin pararse
        val goesOn = place != null && now?.instruction == current?.instruction && timer?.running == true
        timer = timerOf(now)?.apply { running = goesOn }
    }

    /** Dónde está ahora [step], el paso que se cocinaba, o null si ya no está o no se puede saber. */
    private fun placeOf(step: RecipeStepEntity, before: List<RecipeStepEntity>, after: List<RecipeStepEntity>): Int? {
        val known = before.map { it.id }
        if (after.any { it.id in known }) return after.indexOfFirst { it.id == step.id }.takeIf { it >= 0 }

        // Todos llevan un identificador nuevo: queda lo que dicen. Con el texto repetido, solo si sus tiempos siguen siendo los mismos
        fun List<RecipeStepEntity>.times(text: String) = filter { it.instruction == text }.map(::minutesOf).sorted()
        val times = before.times(step.instruction)
        val timesNow = after.times(step.instruction)
        if (times.size == 1 && timesNow.size == 1) return after.indexOfFirst { it.instruction == step.instruction }
        if (timesNow.isNotEmpty()) {
            if (timesNow != times) return null
            fun List<RecipeStepEntity>.twins() = indices.filter { this[it].instruction == step.instruction && minutesOf(this[it]) == minutesOf(step) }
            return after.twins()[before.twins().indexOf(index)] // entre idénticos, el del mismo orden
        }

        // Su texto ya no está: se lo han corregido si hay uno nuevo, uno solo, justo entre los mismos vecinos
        fun List<RecipeStepEntity>.around(place: Int) = listOf(place - 1, place + 1).map { getOrNull(it)?.instruction }
        val around = before.around(index)
        if (around.filterNotNull().any { before.times(it).size != after.times(it).size }) return null
        return after.indices.singleOrNull { place -> after.around(place) == around && before.none { it.instruction == after[place].instruction } }
    }

    /** Sin minutos y con cero es lo mismo: no hay temporizador. */
    private fun minutesOf(step: RecipeStepEntity) = step.timerMinutes?.takeIf { it > 0 } ?: 0

    private fun timerOf(step: RecipeStepEntity?) = step?.let(::minutesOf)?.takeIf { it > 0 }?.let { StepTimer(it * 60) }
}

internal class StepTimer(seconds: Int) {
    var total by mutableIntStateOf(seconds)
    var left by mutableIntStateOf(seconds)
    var running by mutableStateOf(false)
}

private fun clock(seconds: Int) = "%02d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun KeepScreenOnWithoutBars() {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = WindowCompat.getInsetsController(window, view)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun CookTop(title: String, onExit: () -> Unit, onIngredients: () -> Unit) {
    val board = LocalBoardColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onExit) { Icon(Icons.Filled.Close, contentDescription = "Salir del modo cocina") }
        Text(
            title, Modifier.weight(1f).padding(horizontal = 4.dp), color = board.chalkMuted,
            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onIngredients), Alignment.Center) {
            FactTag(hole = board.slate) {
                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, Modifier.size(17.dp))
                Text("Ingredientes")
            }
        }
    }
}

/** Rayas de cuenta: hechos en tiza, el actual en oro y los que quedan en discontinuo. */
@Composable
private fun StepTally(index: Int, count: Int) {
    val board = LocalBoardColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp).clearAndSetSemantics {},
        Arrangement.spacedBy(if (count > 12) 3.dp else 7.dp)
    ) {
        repeat(count) { i ->
            val fill by animateColorAsState(
                if (i < index) board.chalk.copy(alpha = 0.85f) else if (i == index) board.active else Color.Transparent, label = "tally"
            )
            Spacer(Modifier.weight(1f).height(7.dp).drawBehind {
                val radius = CornerRadius(size.height / 2)
                if (i > index) {
                    val line = 1.5.dp.toPx()
                    drawRoundRect(
                        board.chalk.copy(alpha = 0.45f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), radius,
                        style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    )
                }
                drawRoundRect(fill, cornerRadius = radius)
            })
        }
    }
}

@Composable
private fun StepText(step: RecipeStepEntity?, index: Int, steps: List<RecipeStepEntity>, finished: Boolean, modifier: Modifier) {
    val board = LocalBoardColors.current
    val type = MaterialTheme.typography
    AnimatedContent(
        index to step?.instruction, modifier.fillMaxWidth().chalkWriting().padding(horizontal = 10.dp),
        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "step"
    ) { (shown, instruction) ->
        if (instruction == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                if (finished) {
                    Text("¡Buen provecho!", color = board.active, style = type.displaySmall.copy(fontStyle = FontStyle.Italic), textAlign = TextAlign.Center)
                } else if (steps.isEmpty()) {
                    Text("Esta receta aún no tiene pasos", color = board.chalkMuted, style = type.headlineSmall, textAlign = TextAlign.Center)
                }
            }
        } else {
            // Un paso largo o la letra grande se desplazan: nunca se cortan ni tapan el temporizador
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Row(Modifier.semantics(mergeDescendants = true) { heading() }) {
                    Text("Paso ${shown + 1}", Modifier.alignByBaseline(), color = board.active, style = type.headlineMedium.copy(fontSize = 27.sp, fontStyle = FontStyle.Italic))
                    Text(" de ${steps.size}", Modifier.alignByBaseline().padding(start = 4.dp), color = board.chalkMuted, style = type.bodyLarge)
                }
                Text(
                    instruction, Modifier.padding(top = 8.dp, bottom = 12.dp),
                    style = type.bodyLarge.copy(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
internal fun TimerRing(timer: StepTimer, size: Int) {
    val density = LocalDensity.current
    // No crece con la letra del sistema, que se saldría del aro. Dividir entre la escala no vale: desde Android 14 no es proporcional
    fun TextStyle.fixed(height: Float) = copy(fontSize = with(density) { height.dp.toSp() }, lineHeight = (lineHeight.value / height).em)
    val board = LocalBoardColors.current
    val type = MaterialTheme.typography
    val done = timer.left == 0
    val progress by animateFloatAsState(timer.left.toFloat() / timer.total, tween(if (timer.running) 1_000 else 250, easing = LinearEasing), label = "timer")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(size.dp).drawBehind {
                val width = 6.dp.toPx()
                val area = Size(this.size.width - 2 * width, this.size.height - 2 * width)
                val corner = Offset(width, width)
                drawArc(board.chalk.copy(alpha = 0.22f), 0f, 360f, false, corner, area, style = Stroke(width * 0.8f))
                chalk { drawArc(board.active, -90f, 360f * progress, false, corner, area, style = Stroke(width, cap = StrokeCap.Round)) }
            },
            Alignment.Center
        ) {
            Column(Modifier.chalkWriting(), horizontalAlignment = Alignment.CenterHorizontally) {
                val hours = timer.left >= 6_000
                Text(
                    if (done) "¡Listo!" else clock(timer.left),
                    Modifier.clearAndSetSemantics { contentDescription = if (done) "Tiempo cumplido" else "Quedan ${timer.left / 60} minutos y ${timer.left % 60} segundos" },
                    color = if (done) board.active else board.chalk,
                    style = type.displayLarge.fixed(size * (if (done) 0.2f else if (hours) 0.22f else 0.27f)).copy(
                        fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum, lnum"
                    ),
                    maxLines = 1, softWrap = false
                )
                Text(
                    "de ${clock(timer.total)}", color = board.chalkMuted, maxLines = 1, softWrap = false,
                    style = type.bodyMedium.fixed(type.bodyMedium.fontSize.value)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // A medias: con el teléfono girado y la letra grande, el primero dejaba al otro sin sitio
            ChalkButton({ timer.total += 60; timer.left += 60 }, Modifier.weight(1f, fill = false), "Un minuto más") {
                Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(19.dp))
                ButtonWord("1 min")
            }
            ChalkButton({ if (done) timer.left = timer.total; timer.running = !timer.running || done }, Modifier.weight(1f, fill = false)) {
                Icon(if (timer.running) Icons.Filled.Pause else if (done) Icons.Filled.Replay else Icons.Filled.PlayArrow, contentDescription = null, Modifier.size(19.dp))
                ButtonWord(
                    when {
                        timer.running            -> "Pausa"
                        done                     -> "Otra vez"
                        timer.left < timer.total -> "Seguir"
                        else                     -> "Empezar"
                    }
                )
            }
        }
    }
}

/** Antes que partirse o cortarse, encoge. */
@Composable
private fun RowScope.ButtonWord(word: String) {
    val style = MaterialTheme.typography.labelLarge
    Text(
        word, Modifier.weight(1f, fill = false), autoSize = TextAutoSize.StepBased(5.sp, style.fontSize, 0.5.sp),
        style = style, maxLines = 1, softWrap = false
    )
}

@Composable
private fun ChalkButton(onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .clip(shape)
            .border(1.5.dp, LocalBoardColors.current.chalk.copy(alpha = 0.5f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description })
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically, content
    )
}

/** Lo que viene después; en blanco, la pista de cómo pasar de paso. */
@Composable
private fun NextStep(instruction: String?) {
    if (instruction == null) return
    val board = LocalBoardColors.current
    Row(Modifier.fillMaxWidth().chalkWriting(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, Modifier.size(22.dp), tint = board.chalkMuted)
        Text(
            if (instruction.isEmpty()) buildAnnotatedString { append("Desliza o usa las teclas de volumen para cambiar de paso") }
            else buildAnnotatedString {
                withStyle(SpanStyle(color = board.chalk, fontWeight = FontWeight.SemiBold)) { append("Después: ") }
                append(instruction.replaceFirstChar { it.lowercase() })
            },
            color = board.chalkMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CookButtons(index: Int, count: Int, onPrevious: () -> Unit, onNext: () -> Unit) {
    val board = LocalBoardColors.current
    val style = MaterialTheme.typography.titleMedium.copy(fontFamily = MaterialTheme.typography.labelLarge.fontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val shape = RoundedCornerShape(18.dp)
    // Con la letra grande encoge lo justo para que la palabra quepa entera
    @Composable
    fun fitted(text: String, color: Color, modifier: Modifier) =
        Text(text, modifier, color, TextAutoSize.StepBased(8.sp, style.fontSize, 0.5.sp), style = style, maxLines = 1, softWrap = false)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(index > 0, Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().clip(shape).border(2.dp, board.chalk.copy(alpha = 0.75f), shape).clickable(role = Role.Button, onClick = onPrevious).heightIn(min = 64.dp).padding(horizontal = 10.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, Modifier.size(22.dp))
                fitted("Anterior", board.chalk, Modifier.weight(1f, fill = false))
            }
        }
        Row(
            Modifier.weight(1.35f).clip(shape).background(board.chalk).clickable(role = Role.Button, onClick = onNext).heightIn(min = 64.dp).padding(horizontal = 10.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically
        ) {
            fitted(if (index >= count) "Cerrar" else if (index == count - 1) "Terminar" else "Siguiente", board.slate, Modifier.weight(1f, fill = false))
            if (index < count - 1) Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(22.dp), tint = board.slate)
        }
    }
}

/** Los ingredientes sin salir del paso, con las mismas raciones y lo ya tachado. */
@Composable
private fun IngredientsSheet(recipe: RecipeEntity, viewModel: RecetasViewModel, preparation: Preparation, onDismiss: () -> Unit) {
    val ingredients by viewModel.ingredientsFor(recipe.id).collectAsState(initial = emptyList())
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        LazyColumn(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceBetween) {
                    Text("Ingredientes", Modifier.alignByBaseline().semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    preparation.servings?.let {
                        Text(if (it == 1) "1 ración" else "$it raciones", Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (ingredients.isEmpty()) Text("Esta receta aún no tiene ingredientes", style = MaterialTheme.typography.bodyMedium)
            }
            items(ingredients, key = { it.id }) { IngredientLine(it, preparation, pantry = null, listed = false, onAddToList = null) }
        }
    }
}
