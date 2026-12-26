package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions
import org.gipsybuho.recetasfamiliares.ui.theme.BoardColors
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

// ── Pizarra de hoy ────────────────────────────────────────────────────────────

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d", Locale.forLanguageTag("es"))

@Composable
internal fun TodayBoard(
    today: LocalDate,
    meals: List<TodayMeal>,
    soon: List<UseSoon>,
    onOpenRecipe: (String) -> Unit,
    onPlan: () -> Unit,
    onCookWithStock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = LocalBoardColors.current
    val type = MaterialTheme.typography
    FramedBoard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
            // Con la letra grande, lo que no cabe al lado baja a la línea siguiente
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Hoy", Modifier.semantics { heading() }, style = type.headlineSmall.copy(fontSize = 25.sp, fontStyle = FontStyle.Italic))
                Text(today.format(dayFormat), Modifier.align(Alignment.Bottom).padding(bottom = 4.dp), color = board.chalkMuted, style = type.bodyMedium)
            }
            meals.forEach { MealRow(it, board, onOpenRecipe, onPlan) }
            if (soon.isNotEmpty()) {
                Spacer(Modifier.fillMaxWidth().height(8.dp).drawBehind { chalkLine(board.chalk.copy(alpha = 0.45f), 1.4.dp) })
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Gastar pronto", Modifier.align(Alignment.CenterVertically), color = board.chalkMuted, style = type.labelLarge)
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onCookWithStock).heightIn(min = 48.dp).padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ver recetas", color = board.link, style = type.labelLarge)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, Modifier.size(18.dp), tint = board.link)
                    }
                }
                soon.take(2).forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceBetween) {
                        Text(item.name, Modifier.weight(1f), style = type.bodyLarge.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.whenLabel, Modifier.padding(start = 8.dp), color = board.chalkMuted, style = type.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MealRow(meal: TodayMeal, board: BoardColors, onOpenRecipe: (String) -> Unit, onPlan: () -> Unit) {
    val type = MaterialTheme.typography
    val tone = if (meal.now) board.active else board.chalkMuted
    val action: (() -> Unit)? = when {
        meal.title == null    -> onPlan
        meal.recipeId != null -> ({ onOpenRecipe(meal.recipeId) })
        else                  -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
            .heightIn(min = 48.dp)
            .then(
                if (meal.title == null) Modifier.clearAndSetSemantics { contentDescription = "${meal.label}, sin planificar. Planificar" }
                else Modifier.semantics(mergeDescendants = true) {}
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = @Composable { modifier: Modifier -> Text(meal.label, modifier, color = tone, style = type.labelLarge) }
        val time = @Composable { meal.time?.let { Text(it, color = tone, style = type.bodyMedium) } }
        val dish = @Composable {
            if (meal.title == null) {
                Spacer(Modifier.size(64.dp, 2.dp).drawBehind { dashes(board.chalk.copy(alpha = 0.4f)) })
            } else {
                Text(
                    meal.title,
                    if (meal.now) Modifier.drawBehind { underline(board.active) } else Modifier,
                    style = type.titleMedium.copy(fontSize = 19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        // Con la letra grande, la comida y el tiempo dejaban al plato unas pocas letras
        if (LocalDensity.current.fontScale >= 1.4f) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp), Arrangement.spacedBy(2.dp)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { label(Modifier); time() }
                dish()
                if (meal.title == null) Spacer(Modifier.height(6.dp))
            }
        } else {
            label(Modifier.widthIn(min = 70.dp).padding(end = 8.dp))
            Box(Modifier.weight(1f).padding(end = if (meal.time == null) 0.dp else 8.dp)) { dish() }
            time()
        }
    }
}

internal fun DrawScope.dashes(color: androidx.compose.ui.graphics.Color) = drawLine(
    color, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(),
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx()))
)

private fun DrawScope.underline(color: androidx.compose.ui.graphics.Color) =
    translate(top = size.height / 2 + 1.dp.toPx()) { chalkLine(color, 2.6.dp, y = 0.5f, bend = 0.06f) }

// ── Ficha de receta ───────────────────────────────────────────────────────────

@Composable
internal fun RecipeCard(
    recipe: RecipeEntity,
    coverUrl: String?,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Box(modifier.fillMaxWidth().paperCard().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RecipeThumb(coverUrl, size = 84.dp, title = recipe.title)
            Column(Modifier.weight(1f)) {
                Text(
                    recipe.title, Modifier.padding(end = 32.dp, top = 1.dp), style = type.titleMedium.copy(fontSize = 19.sp, lineHeight = 22.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val origin = listOfNotNull(creatorLabel(recipe)?.let { "De $it" }, "sin foto todavía".takeIf { coverUrl == null })
                if (origin.isNotEmpty()) {
                    Text(
                        origin.joinToString(" · ").replaceFirstChar { it.uppercase() },
                        Modifier.padding(top = 3.dp), color = muted, style = type.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    totalTime(recipe)?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, Modifier.size(16.dp), tint = muted)
                            Spacer(Modifier.width(3.dp))
                            Text(it, color = muted, style = type.bodyMedium)
                        }
                    }
                    recipe.difficulty?.let { Text(difficultyLabel(it), color = muted, style = type.bodyMedium) }
                }
            }
        }
        IconToggleButton(favorite, onCheckedChange = { onToggleFavorite() }, Modifier.align(Alignment.TopEnd)) {
            Icon(
                if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (favorite) "Quitar ${recipe.title} de favoritas" else "Añadir ${recipe.title} a favoritas",
                tint = if (favorite) MaterialTheme.colorScheme.primary else muted
            )
        }
    }
}

// ── Sin foto: un dibujo de tiza ───────────────────────────────────────────────

/**
 * Miniatura cuadrada de portada para fichas, búsqueda y menú. Sin foto, una pizarra pequeña con un
 * dibujo: nunca un hueco vacío, porque los títulos quedarían en dos márgenes distintos.
 */
@Composable
internal fun RecipeThumb(coverUrl: String?, size: Dp, modifier: Modifier = Modifier, title: String = "") {
    val board = LocalBoardColors.current
    val shape = RoundedCornerShape(8.dp)
    Crossfade(coverUrl, modifier.size(size).clip(shape), label = "recipeThumbCover") { url ->
        if (url.isNullOrBlank()) {
            Box(Modifier.fillMaxSize().boardSurface(board.slate).border(size / 28, board.frame, shape), Alignment.Center) {
                ChalkDrawing(title, Modifier.size(size * 0.76f))
            }
        } else {
            AsyncImage(url, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

internal enum class Sketch { RING, POT, PLATE }

private val sweets = listOf("rosquilla", "donut", "galleta", "bizcocho", "tarta", "flan", "roscon", "magdalena", "bunuelo", "natilla", "arroz con leche", "torrija", "churro")
private val spoonDishes = listOf("sopa", "crema", "cocido", "lenteja", "garbanzo", "alubia", "fabada", "potaje", "guiso", "estofad", "gazpacho", "pure", "caldo", "puchero", "marmitako")

internal fun sketchFor(title: String): Sketch {
    val name = ShoppingSuggestions.normalize(title)
    return when {
        sweets.any { it in name }      -> Sketch.RING
        spoonDishes.any { it in name } -> Sketch.POT
        else                           -> Sketch.PLATE
    }
}

@Composable
internal fun ChalkDrawing(title: String, modifier: Modifier = Modifier) {
    val board = LocalBoardColors.current
    val sketch = sketchFor(title)
    Canvas(modifier) {
        chalk {
            // Los trazos están pensados en una hoja de 64 × 64
            scale(size.minDimension / 64f, pivot = Offset.Zero) {
                when (sketch) {
                    Sketch.RING  -> ring(board)
                    Sketch.POT   -> pot(board)
                    Sketch.PLATE -> plate(board)
                }
            }
        }
    }
}

private fun DrawScope.line(color: androidx.compose.ui.graphics.Color, width: Float, vararg xy: Float) {
    for (i in 0 until xy.size - 3 step 4) drawLine(color, Offset(xy[i], xy[i + 1]), Offset(xy[i + 2], xy[i + 3]), width, StrokeCap.Round)
}

private fun DrawScope.ring(board: BoardColors) {
    drawCircle(board.chalk, 20f, Offset(32f, 34f), style = Stroke(2.6f))
    drawCircle(board.chalk, 8f, Offset(32f, 34f), style = Stroke(2.2f))
    line(board.active, 2.4f, 22f, 22f, 24f, 23f, 38f, 18f, 40f, 17f, 45f, 30f, 47f, 31f, 20f, 42f, 18f, 43f, 41f, 46f, 42f, 48f, 30f, 52f, 32f, 52f)
}

private fun DrawScope.pot(board: BoardColors) {
    val outline = Stroke(2.6f, cap = StrokeCap.Round)
    drawArc(board.chalk, 0f, 180f, false, Offset(14f, 14f), Size(36f, 42f), style = outline)
    line(board.chalk, 2.6f, 11f, 35f, 53f, 35f, 7f, 40f, 13f, 40f, 51f, 40f, 57f, 40f)
    listOf(24f, 32f, 40f).forEach { x ->
        val steam = androidx.compose.ui.graphics.Path().apply { moveTo(x, 28f); cubicTo(x - 4f, 23f, x + 4f, 18f, x, 12f) }
        drawPath(steam, board.active, style = Stroke(2.2f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.plate(board: BoardColors) {
    drawCircle(board.chalk, 16f, Offset(32f, 33f), style = Stroke(2.6f))
    drawCircle(board.chalk, 9f, Offset(32f, 33f), style = Stroke(1.8f))
    line(board.chalk, 2.4f, 8f, 16f, 8f, 50f, 5f, 16f, 5f, 24f, 11f, 16f, 11f, 24f, 5f, 26f, 11f, 26f, 56f, 16f, 56f, 50f)
    val blade = androidx.compose.ui.graphics.Path().apply { moveTo(56f, 16f); cubicTo(60f, 20f, 60f, 28f, 56f, 32f) }
    drawPath(blade, board.chalk, style = Stroke(2.4f, cap = StrokeCap.Round))
    line(board.active, 2.4f, 29f, 31f, 31f, 30f, 34f, 35f, 36f, 36f, 30f, 37f, 31f, 37f)
}
