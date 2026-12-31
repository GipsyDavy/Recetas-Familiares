@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class
)

package org.gipsybuho.recetasfamiliares.ui

import android.content.Intent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoThumbnail(photo: RecipePhotoEntity, onChanged: () -> Unit, onDelete: () -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        val asked = remember { photo.seen() }
        OnlyIfUnchanged(asked, photo.seen(), onChanged = { confirming = false; onChanged() }) {
            ConfirmDelete(
                title = "¿Eliminar foto?",
                text = "Se eliminará de la receta para toda la familia.",
                onDismiss = { confirming = false },
                onConfirm = { confirming = false; onDelete() }
            )
        }
    }
    Box {
        AsyncImage(
            model = photo.thumbnailUrl ?: photo.url,
            contentDescription = listOfNotNull("Foto", photo.caption?.takeIf { it.isNotBlank() }).joinToString(": ") + ". Opciones",
            modifier = Modifier.size(120.dp, 88.dp).clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = { showMenu = true }, onLongClick = { showMenu = true }),
            contentScale = ContentScale.Crop
        )
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Eliminar foto") }, onClick = { showMenu = false; confirming = true })
        }
    }
}

/** Lo que se escribe al valorar. Va con la receta abierta, no con su sitio en la lista: al desplazarla se perdería. */
@Stable
internal class RatingForm {
    var open by mutableStateOf(false)
        private set
    var stars by mutableStateOf(0)
    var comment by mutableStateOf("")
    var sending by mutableStateOf(Sending())
        private set

    fun start(mine: RecipeRatingDto?) {
        stars = mine?.stars ?: 0
        comment = mine?.comment.orEmpty()
        sending = Sending()
        open = true
    }

    /** Mi valoración ha llegado con el formulario ya abierto: solo se copia si no se ha escrito nada. */
    fun fill(mine: RecipeRatingDto) {
        if (open && stars == 0 && comment.isEmpty()) start(mine)
    }

    fun close() {
        open = false
        sending = Sending()
    }
}

@Composable
internal fun RatingsSection(
    ratings: List<RecipeRatingDto>,
    myUserId: String?,
    form: RatingForm,
    onSubmit: (stars: Int, comment: String?, existingId: String?, onDone: () -> Unit, onError: (String) -> Unit) -> Unit,
    onDelete: (ratingId: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit,
    onChanged: () -> Unit = {}
) {
    val myRating = ratings.firstOrNull { it.userId == myUserId }
    // Se ha preguntado por esta: si llega otra, o cambia, hay que volver a preguntar
    var asked by remember { mutableStateOf<RecipeRatingDto?>(null) }
    LaunchedEffect(myRating) {
        if (asked != null && asked != myRating) {
            asked = null
            if (myRating != null) onChanged()
        }
    }
    val sending = form.sending
    LaunchedEffect(myRating) { myRating?.let(form::fill) }

    asked?.takeIf { it == myRating }?.let { mine ->
        ConfirmDelete(
            title = "¿Eliminar tu valoración?",
            text = "Se borrarán tus estrellas y tu comentario.",
            onDismiss = { asked = null },
            onConfirm = {
                asked = null
                sending.send(onDone = form::close, doing = "Eliminando…") { onDone, onError -> onDelete(mine.id, onDone, onError) }
            }
        )
    }

    Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        if (myRating == null) {
            if (!form.open) {
                OutlinedButton(onClick = { form.start(null) }, enabled = !sending.inProgress, modifier = Modifier.fillMaxWidth()) { Text("Añadir valoración") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Tu valoración:", style = MaterialTheme.typography.labelLarge)
                Row {
                    TextButton(onClick = { form.start(myRating) }, enabled = !form.open && !sending.inProgress) { Text("Editar") }
                    TextButton(onClick = { asked = myRating }, enabled = !sending.inProgress) {
                        Text("Eliminar", color = if (sending.inProgress) LocalContentColor.current else MaterialTheme.colorScheme.error)
                    }
                }
            }
            StarRow(stars = myRating.stars, interactive = false)
            myRating.comment?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // Al borrarla sin tener el formulario abierto, también si entretanto ha dejado de estar
        if (!form.open) FormProblem(sending.problem, sending.inProgress, sending.doing)
        if (form.open) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(if (myRating == null) "Nueva valoración" else "Editar valoración", style = MaterialTheme.typography.titleSmall)
                StarRow(stars = form.stars, interactive = true, enabled = !sending.inProgress, onSelect = { form.stars = it })
                OutlinedTextField(value = form.comment, onValueChange = { form.comment = it }, enabled = !sending.inProgress, colors = paperFields(),
                    label = { Text("Comentario (opcional)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                FormProblem(sending.problem, sending.inProgress, sending.doing)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Button(onClick = {
                        sending.send(onDone = form::close) { onDone, onError ->
                            onSubmit(form.stars, form.comment.trim().ifBlank { null }, myRating?.id, onDone, onError)
                        }
                    }, enabled = form.stars > 0 && !sending.inProgress) { Text("Guardar") }
                    OutlinedButton(onClick = form::close, enabled = !sending.inProgress) { Text("Cancelar") }
                }
            }
        }
        val othersRatings = ratings.filter { it.userId != myUserId }
        if (othersRatings.isNotEmpty()) {
            HorizontalDivider()
            othersRatings.forEach { rating ->
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(rating.userDisplayName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        StarRow(stars = rating.stars, interactive = false)
                    }
                    rating.comment?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        if (ratings.isEmpty() && !form.open) {
            Text("Sé el primero en valorar esta receta", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Busqueda web simple (punto 8 del roadmap, version sin backend ni IA):
 * abre el navegador con la consulta; ningun dato sale de la app salvo el titulo.
 */
internal fun searchRecipeOnWeb(context: android.content.Context, title: String) {
    val query = java.net.URLEncoder.encode("receta $title", Charsets.UTF_8.name())
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$query"))
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        // Sin navegador instalado: no hay nada razonable que hacer
    }
}

internal fun shareRecipe(
    context: android.content.Context,
    recipe: org.gipsybuho.recetasfamiliares.data.local.RecipeEntity,
    ingredients: List<org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity>,
    steps: List<org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity>
) {
    val text = buildString {
        appendLine("🍳 ${recipe.title}")
        val meta = buildList {
            recipe.servings?.let { add(if (it == 1) "1 ración" else "$it raciones") }
            val mins = (recipe.prepMinutes ?: 0) + (recipe.cookMinutes ?: 0)
            if (mins > 0) add("$mins min")
            recipe.difficulty?.let { add(difficultyLabel(it)) }
        }
        if (meta.isNotEmpty()) appendLine(meta.joinToString(" · "))
        creatorLabel(recipe)?.let { appendLine("Creada por $it") }
        recipe.description?.let { appendLine(); appendLine(it) }
        if (ingredients.isNotEmpty()) {
            appendLine(); appendLine("🥗 Ingredientes:")
            ingredients.sortedBy { it.position }.forEach { ing ->
                val qty = buildString {
                    ing.quantity?.let { append(it.toBigDecimal().stripTrailingZeros().toPlainString()) }
                    ing.unit?.takeIf { it.isNotBlank() }?.let { append(" $it") }
                }
                appendLine("• ${ing.name}${if (qty.isNotBlank()) "  $qty" else ""}")
            }
        }
        if (steps.isNotEmpty()) {
            appendLine(); appendLine("👨‍🍳 Preparación:")
            steps.sortedBy { it.position }.forEach { step ->
                val timer = step.timerMinutes?.let { " ⏱ $it min" } ?: ""
                appendLine("${step.position}. ${step.instruction}$timer")
            }
        }
        appendLine(); append("📱 Recetas Familiares")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, recipe.title)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir receta"))
}

internal fun difficultyLabel(difficulty: String): String = when (difficulty.uppercase()) {
    "EASY"   -> "Fácil"
    "MEDIUM" -> "Media"
    "HARD"   -> "Difícil"
    else     -> difficulty.lowercase().replaceFirstChar { it.uppercase() }
}

internal fun creatorLabel(recipe: org.gipsybuho.recetasfamiliares.data.local.RecipeEntity): String? =
    recipe.createdByDisplayName?.takeIf { it.isNotBlank() }

internal fun familyRoleLabel(role: String?): String = when (role?.uppercase()) {
    "OWNER" -> "Propietario"
    "ADMIN" -> "Admin"
    else -> "Miembro"
}

@Composable
internal fun StarRow(stars: Int, interactive: Boolean, enabled: Boolean = true, onSelect: ((Int) -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        for (i in 1..5) {
            val filled = i <= stars
            if (interactive && onSelect != null) {
                IconButton(onClick = { onSelect(i) }, enabled = enabled, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (filled) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (i == 1) "1 estrella" else "$i estrellas",
                        tint = if (filled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = if (filled) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = if (filled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
