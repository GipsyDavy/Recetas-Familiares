package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButtonColors
import android.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.Canvas
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import coil3.compose.AsyncImage
import kotlin.math.floor
import kotlin.random.Random
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

// Piezas de la Pizarra de Obrador (DESIGN.md §7). Las medidas son las de la maqueta elegida.

// ── Tiza ──────────────────────────────────────────────────────────────────────

/** Baldosa con motas: [alpha] da la opacidad de cada una. Semilla fija, para que el trazo no baile al repintar. */
private fun speckles(size: Int, color: Int, alpha: (Random) -> Int): ShaderBrush {
    val random = Random(4)
    val pixels = IntArray(size * size) { (alpha(random) shl 24) or color }
    val tile = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

private val chalkGrain by lazy { speckles(128, 0xFFFFFF) { if (it.nextInt(100) < 24) it.nextInt(70) else 170 + it.nextInt(86) } }
private val paperGrain by lazy { speckles(180, 0x523819) { it.nextInt(20) } }

/** Pinta [strokes] y les quita motas, como la tiza sobre la pizarra. */
internal fun DrawScope.chalk(strokes: DrawScope.() -> Unit) {
    val margin = 8.dp.toPx() // el trazo se sale un poco de su caja
    val area = Rect(-margin, -margin, size.width + margin, size.height + margin)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(area, Paint())
        strokes()
        drawRect(chalkGrain, area.topLeft, area.size, blendMode = BlendMode.DstIn)
        canvas.restore()
    }
}

/**
 * Lo que deja la tiza al escribir: vetas inclinadas donde no llegó a rozar y algo de grano.
 * El ruido se repite sin costura porque cada octava da la vuelta al llegar al borde.
 */
private val chalkWear by lazy {
    val size = 192
    fun octave(cell: Int, seed: Int): (Float, Float) -> Float {
        val cells = size / cell
        val random = Random(seed)
        val values = FloatArray(cells * cells) { random.nextFloat() }
        fun at(x: Int, y: Int) = values[Math.floorMod(y, cells) * cells + Math.floorMod(x, cells)]
        return { x, y ->
            val (cx, cy) = floor(x / cell) to floor(y / cell)
            val (fx, fy) = x / cell - cx to y / cell - cy
            val top = at(cx.toInt(), cy.toInt()) * (1 - fx) + at(cx.toInt() + 1, cy.toInt()) * fx
            val bottom = at(cx.toInt(), cy.toInt() + 1) * (1 - fx) + at(cx.toInt() + 1, cy.toInt() + 1) * fx
            top * (1 - fy) + bottom * fy
        }
    }
    val patch = octave(8, 1)
    val streak = octave(2, 2)
    val dust = Random(3)
    val pixels = IntArray(size * size) { i ->
        val (x, y) = (i % size).toFloat() to (i / size).toFloat()
        // x + y inclina la veta; x - y / 4 no cerraría en el borde
        val worn = 0.45f * patch(x, y) + 0.35f * streak(x + y, y) + 0.2f * dust.nextFloat()
        val kept = ((worn - 0.27f) / 0.2f).coerceIn(0f, 1f)
        ((120 + 135 * kept).toInt() shl 24) or 0xFFFFFF
    }
    val tile = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    ImageShader(tile, TileMode.Repeated, TileMode.Repeated)
}

/** Lo escrito dentro queda en tiza: la letra es la misma, pero con vetas, grano y algo de polvo alrededor. */
internal fun Modifier.chalkWriting(): Modifier = drawWithCache {
    // La veta mide lo mismo en cualquier pantalla: el dibujo está hecho a 2 píxeles por dp
    val wear = ShaderBrush(chalkWear.also { it.setLocalMatrix(Matrix().apply { setScale(density / 2f, density / 2f) }) })
    onDrawWithContent {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            drawContent()
            drawRect(wear, blendMode = BlendMode.DstIn)
            canvas.restore()
        }
    }
}

/** Línea a pulso de lado a lado; [y] y [bend] son fracciones del alto. */
internal fun DrawScope.chalkLine(color: Color, width: Dp, y: Float = 0.5f, bend: Float = 0.3f, until: Float = 1f) = chalk {
    val path = Path().apply {
        moveTo(0f, size.height * (y + bend / 3))
        cubicTo(
            size.width * 0.27f, size.height * (y - bend), size.width * 0.55f, size.height * (y + bend),
            size.width, size.height * (y - bend / 2)
        )
    }
    val shown = if (until >= 1f) path else Path().also { part ->
        androidx.compose.ui.graphics.PathMeasure().run { setPath(path, false); getSegment(0f, length * until, part, true) }
    }
    drawPath(shown, color, style = Stroke(width.toPx(), cap = StrokeCap.Round))
}

// ── Soportes ──────────────────────────────────────────────────────────────────

/** Fondo de papel de estraza, con su grano de día. */
@Composable
internal fun Modifier.kraftPaper(): Modifier {
    val ground = MaterialTheme.colorScheme.background
    val grain = ground.luminance() > 0.3f
    return drawBehind {
        drawRect(ground)
        if (grain) drawRect(paperGrain)
    }
}

/** Pizarra colgada: marco por fuera y pizarra por dentro. El contenido se escribe en tiza. */
@Composable
internal fun FramedBoard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val board = LocalBoardColors.current
    val frame = RoundedCornerShape(14.dp)
    val slate = RoundedCornerShape(7.dp)
    Box(
        modifier
            .shadow(8.dp, frame)
            .background(
                Brush.linearGradient(listOf(lerp(board.frame, Color.White, 0.3f), board.frame, lerp(board.frame, Color.Black, 0.35f))),
                frame
            )
            .padding(8.dp)
            .clip(slate)
            .boardSurface(board.slate)
    ) {
        CompositionLocalProvider(LocalContentColor provides board.chalk) { Box(Modifier.chalkWriting()) { content() } }
    }
}

/** Pizarra con el rastro de haberla borrado muchas veces. */
internal fun Modifier.boardSurface(slate: Color): Modifier = drawWithCache {
    fun smudge(x: Float, y: Float, radius: Dp, alpha: Float) = Brush.radialGradient(
        listOf(Color.White.copy(alpha = alpha), Color.Transparent), Offset(size.width * x, size.height * y), radius.toPx()
    )
    val smudges = listOf(smudge(0.18f, 0.35f, 120.dp, 0.05f), smudge(0.85f, 0.75f, 150.dp, 0.04f))
    onDrawBehind {
        drawRect(slate)
        smudges.forEach { drawRect(it) }
    }
}

/** Ficha de papel: debajo asoma el canto de otras dos hojas. */
@Composable
internal fun Modifier.paperCard(shape: RoundedCornerShape = PaperShape, corner: Dp = 12.dp): Modifier {
    val colors = MaterialTheme.colorScheme
    val paper = colors.surfaceContainerLow
    val second = lerp(paper, colors.background, 0.75f)
    val third = lerp(colors.background, Color.Black, 0.1f)
    return this
        .padding(bottom = 4.dp)
        .shadow(5.dp, shape, clip = false)
        .drawBehind {
            val radius = CornerRadius(corner.toPx())
            val inset = 1.dp.toPx()
            drawRoundRect(third, Offset(inset, 4.dp.toPx()), Size(size.width - 2 * inset, size.height), radius)
            drawRoundRect(second, Offset(0f, 2.dp.toPx()), size, radius)
        }
        .clip(shape)
        .background(paper)
}

internal val PaperShape = RoundedCornerShape(12.dp)

// ── Etiquetas ─────────────────────────────────────────────────────────────────

/** Etiqueta de tarro: punta a la izquierda y el resto recto. */
private val TagShape: Shape = GenericShape { size, _ ->
    val tip = size.height / 3
    moveTo(tip, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(tip, size.height)
    lineTo(0f, size.height / 2)
    close()
}

@Composable
private fun KraftTag(background: Color, ink: Color, hole: Color, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .defaultMinSize(minHeight = 34.dp)
            .shadow(2.dp, TagShape)
            .background(background, TagShape)
            .drawBehind {
                val center = Offset(size.height / 3 + 4.dp.toPx(), size.height / 2)
                drawCircle(lerp(hole, Color.Black, 0.35f), 4.dp.toPx(), center)
                drawCircle(hole, 3.5.dp.toPx(), center + Offset(0f, 0.7.dp.toPx()))
            }
            .padding(start = 28.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

/** Filtro: la etiqueta elegida pasa a pizarra (de noche, a menta). */
@Composable
internal fun FilterTag(selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.3f
    val background by animateColorAsState(
        if (selected) { if (dark) colors.primary else colors.inverseSurface } else if (dark) colors.secondary else colors.surfaceContainerLow,
        label = "tagBackground"
    )
    val ink = if (selected) { if (dark) colors.onPrimary else colors.inverseOnSurface } else if (dark) colors.onSecondary else colors.onSurface
    KraftTag(
        background, ink, hole = colors.background,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(selected, interactionSource = null, indication = null, role = Role.Checkbox, onValueChange = { onToggle() }),
        content = content
    )
}

/** Dato de una receta, en cartón. No se toca. */
@Composable
internal fun FactTag(modifier: Modifier = Modifier, hole: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.3f
    KraftTag(
        if (dark) colors.secondary else colors.tertiaryContainer, if (dark) colors.onSecondary else colors.onTertiaryContainer,
        hole, modifier, content
    )
}

// ── Lo que se tacha ───────────────────────────────────────────────────────────

/** Círculo de lo que se marca: discontinuo si falta, y lleno al marcarlo ([filled] de 0 a 1). */
@Composable
internal fun CheckRing(filled: Float, ink: Color, dashed: Boolean = false) = Canvas(Modifier.size(18.dp)) {
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null
    inset(2.dp.toPx()) {
        drawCircle(ink.copy(alpha = 0.55f * filled))
        drawCircle(ink, style = Stroke(2.dp.toPx(), pathEffect = dash))
    }
}

/** Raya de tiza que tacha lo marcado, de izquierda a derecha. */
internal fun Modifier.chalkStrike(done: Float, color: Color): Modifier = drawBehind {
    if (done > 0f) inset(-4.dp.toPx(), 0f) { chalkLine(color.copy(alpha = 0.8f), 3.dp, bend = 0.05f, until = done) }
}

// ── Comunes a los apartados ───────────────────────────────────────────────────

/** Los campos se escriben sobre papel, no sobre la estraza. */
@Composable
internal fun paperFields(): TextFieldColors = MaterialTheme.colorScheme.surfaceContainerLow.let {
    OutlinedTextFieldDefaults.colors(focusedContainerColor = it, unfocusedContainerColor = it, errorContainerColor = it)
}

/** Selector de dos o tres opciones: la elegida pasa a pizarra (de noche, a menta). */
@Composable
internal fun boardSegments(): SegmentedButtonColors {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.3f
    return SegmentedButtonDefaults.colors(
        activeContainerColor = if (dark) colors.primary else colors.inverseSurface,
        activeContentColor = if (dark) colors.onPrimary else colors.inverseOnSurface,
        inactiveContainerColor = Color.Transparent
    )
}

@Composable
internal fun SearchField(query: String, onQuery: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query, onValueChange = onQuery,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = "Borrar búsqueda") } }
        } else null,
        singleLine = true, shape = PaperShape,
        colors = paperFields(),
        modifier = modifier.fillMaxWidth()
    )
}

/** «+ Receta», «+ Nota»… El lector de pantalla solo dice [description]. */
@Composable
internal fun AddButton(label: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) = ExtendedFloatingActionButton(
    onClick = onClick,
    modifier = modifier.padding(Spacing.xl),
    shape = RoundedCornerShape(16.dp),
    containerColor = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
    icon = { Icon(Icons.Filled.Add, contentDescription = description) },
    text = { Text(label) }
)

/** Fila sin fondo propio: deja ver el papel de la ficha o de la hoja. */
@Composable
internal fun clearRow(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Un aviso escrito en una pizarra colgada, donde todavía no hay nada que enseñar. */
@Composable
internal fun BoardNote(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val type = MaterialTheme.typography
    FramedBoard(modifier.padding(Spacing.xl).fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), Arrangement.spacedBy(Spacing.md)) {
            Text(title, Modifier.semantics { heading() }, style = type.headlineSmall.copy(fontStyle = FontStyle.Italic))
            Text(text, style = type.bodyLarge)
            action?.invoke()
        }
    }
}

/** Lo que se ve donde algo no ha podido cargar: ni parece vacío ni hay que salir para volver a intentarlo. */
@Composable
internal fun RetryNote(title: String, onRetry: () -> Unit, modifier: Modifier = Modifier) =
    BoardNote(title, "Comprueba la conexión y vuelve a intentarlo.", modifier) {
        val chalk = LocalBoardColors.current.chalk
        OutlinedButton(onRetry, colors = ButtonDefaults.outlinedButtonColors(contentColor = chalk), border = BorderStroke(1.dp, chalk)) {
            Text("Reintentar")
        }
    }

/** Una persona: su foto o sus iniciales en un redondel de pizarra. */
@Composable
internal fun Face(name: String, avatarUrl: String?, size: Dp) {
    val board = LocalBoardColors.current
    // De noche la pizarra casi no se separa del papel
    val night = MaterialTheme.colorScheme.background.luminance() < 0.3f
    val edge = if (night) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape) else Modifier
    Box(Modifier.size(size).clip(CircleShape).background(board.slate).then(edge), contentAlignment = Alignment.Center) {
        val type = MaterialTheme.typography
        Text(
            name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() },
            Modifier.clearAndSetSemantics { }, color = board.chalk,
            style = type.labelLarge.copy(fontFamily = type.titleLarge.fontFamily, fontSize = with(LocalDensity.current) { (size * 0.38f).toSp() }) // no crece con la letra del sistema
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(avatarUrl, contentDescription = "Foto de $name", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
