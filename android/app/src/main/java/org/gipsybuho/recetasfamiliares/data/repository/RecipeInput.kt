package org.gipsybuho.recetasfamiliares.data.repository

import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity

/** Lo que hay escrito en el formulario de una receta. */
data class RecipeInput(
    val title: String,
    val description: String? = null,
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val difficulty: String? = null,
    val ingredients: List<IngredientInput> = emptyList(),
    val steps: List<StepInput> = emptyList()
)

/** [from]: el ingrediente que mostraba el formulario al abrirse, o null si se ha añadido en él. */
data class IngredientInput(
    val name: String, val quantity: Double?, val unit: String?, val note: String?, val from: RecipeIngredientEntity? = null
)

/** [from]: el paso que mostraba el formulario al abrirse, o null si se ha añadido en él. */
data class StepInput(val instruction: String, val timerMinutes: Int?, val from: RecipeStepEntity? = null)

/** Para quién se abrió un formulario de algo nuevo: una receta, una nota o un artículo de la despensa. */
data class FormOwner(val familyId: String, val userId: String, val cacheGeneration: Int)

/** No se ha guardado nada; [message] se enseña tal cual a la persona. */
class RecipeNotSavedException(override val message: String) : Exception(message)

/**
 * Límites del servidor para una receta, o null si los cumple. Un dato inválido guardado aquí haría fallar con
 * 400 cada subida posterior, también la de todo lo demás.
 */
internal fun RecipeInput.problem(): String? = when {
    title.isBlank() -> MISSING_RECIPE_TITLE
    title.length > 180 -> "El título no puede pasar de 180 caracteres."
    (description?.length ?: 0) > 1000 -> "La descripción no puede pasar de 1000 caracteres."
    servings != null && servings !in 1..100 -> "Las porciones deben estar entre 1 y 100."
    listOfNotNull(prepMinutes, cookMinutes).any { it !in 0..MAX_MINUTES } ->
        "Los tiempos de preparación y cocción deben estar entre 0 y $MAX_MINUTES minutos."
    ingredients.any { it.name.isBlank() || it.name.length > 180 } ->
        "Cada ingrediente necesita un nombre de 180 caracteres como máximo."
    ingredients.any { it.quantity != null && !(it.quantity >= MIN_QUANTITY) } ->
        "La cantidad de un ingrediente debe ser mayor que cero. Si no la sabes, déjala vacía."
    ingredients.any { !validItemFields(null, null, it.quantity) } -> "La cantidad de un ingrediente es demasiado grande."
    ingredients.any { !validItemFields(it.unit, it.note, null) } ->
        "La unidad de un ingrediente no puede pasar de 40 caracteres, ni su nota de 255."
    steps.any { it.instruction.isBlank() || it.instruction.length > 2000 } ->
        "Cada paso necesita una instrucción de 2000 caracteres como máximo."
    steps.any { it.timerMinutes != null && it.timerMinutes < 0 } -> "Los minutos de un paso no pueden ser negativos."
    else -> null
}

internal const val MISSING_RECIPE_TITLE = "Escribe un título para la receta."
private const val MAX_MINUTES = 4320
private const val MIN_QUANTITY = 0.001
