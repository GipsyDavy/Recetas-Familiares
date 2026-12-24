package org.gipsybuho.recetasfamiliares.ui

import java.text.Collator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions

// Lo que decide el recetario, sin pintar nada: qué toca hoy, qué gastar pronto y qué recetas se ven.

/** Un renglón de la pizarra de hoy. Sin [title], el hueco está sin planificar. */
internal data class TodayMeal(
    val label: String,
    val title: String?,
    val time: String?,
    val recipeId: String?,
    val now: Boolean,
)

/** Orden del día y hora a la que cada comida deja de ser «lo que toca». */
private val mealsOfTheDay = listOf("BREAKFAST" to 12, "LUNCH" to 17, "SNACK" to 20, "DINNER" to 24)

internal fun mealTypeLabel(type: String): String = when (type.uppercase()) {
    "BREAKFAST" -> "Desayuno"
    "LUNCH"     -> "Comida"
    "DINNER"    -> "Cena"
    "SNACK"     -> "Merienda"
    else        -> type.lowercase().replaceFirstChar { it.uppercase() }
}

/** Comida y cena salen siempre; desayuno y merienda, solo si hay algo planificado. */
internal fun todayMeals(menu: List<MenuItemEntity>, recipes: List<RecipeEntity>, now: LocalDateTime): List<TodayMeal> {
    val today = menu.filter { it.plannedDate.take(10) == now.toLocalDate().toString() }
    val current = mealsOfTheDay.firstOrNull { (type, until) ->
        now.hour < until && today.any { it.mealType.equals(type, ignoreCase = true) }
    }?.first
    return mealsOfTheDay.flatMap { (type, _) ->
        val planned = today.filter { it.mealType.equals(type, ignoreCase = true) }
        when {
            planned.isNotEmpty() -> planned.map { item ->
                val recipe = recipes.firstOrNull { it.id == item.recipeId }
                TodayMeal(
                    label = mealTypeLabel(type),
                    title = dishTitle(item, recipes),
                    time = recipe?.let(::totalTime),
                    recipeId = recipe?.id,
                    now = type == current,
                )
            }
            type == "LUNCH" || type == "DINNER" -> listOf(TodayMeal(mealTypeLabel(type), null, null, null, now = false))
            else -> emptyList()
        }
    }
}

internal data class UseSoon(val name: String, val whenLabel: String)

/** Lo que caduca en los próximos dos días. Lo ya caducado no se propone para cocinar. */
internal fun useSoon(stock: List<StockItemEntity>, today: LocalDate): List<UseSoon> = stock
    .mapNotNull { item ->
        val date = item.expiresAt?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        date?.let { item.name to ChronoUnit.DAYS.between(today, it) }
    }
    .filter { (_, days) -> days in 0..2 }
    .sortedBy { (_, days) -> days }
    .map { (name, days) ->
        UseSoon(name, when (days) { 0L -> "hoy"; 1L -> "mañana"; else -> "en $days días" })
    }

internal fun totalMinutes(recipe: RecipeEntity): Int? =
    ((recipe.prepMinutes ?: 0) + (recipe.cookMinutes ?: 0)).takeIf { it > 0 }

internal fun totalTime(recipe: RecipeEntity): String? = totalMinutes(recipe)?.let(::minutesLabel)

internal fun minutesLabel(minutes: Int): String = when {
    minutes < 60      -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else              -> "${minutes / 60} h ${minutes % 60}"
}

internal enum class RecipeOrder(val label: String) { RECENT("Recientes"), NAME("Por nombre"), TIME("Las más rápidas") }

internal data class RecipeFilters(
    val query: String = "",
    val favorites: Boolean = false,
    val difficulty: String? = null,
    val quick: Boolean = false,
    val order: RecipeOrder = RecipeOrder.RECENT,
) {
    val narrowed get() = favorites || quick || difficulty != null

    /** [recipes] llega ya de la más reciente a la más antigua. */
    fun apply(recipes: List<RecipeEntity>, ingredients: Map<String, List<String>>, favoriteIds: Set<String>): List<RecipeEntity> {
        val wanted = ShoppingSuggestions.normalize(query)
        fun mentions(text: String?) = text != null && wanted in ShoppingSuggestions.normalize(text)
        val shown = recipes.filter { recipe ->
            (wanted.isEmpty() || mentions(recipe.title) || mentions(recipe.description) || ingredients[recipe.id].orEmpty().any(::mentions)) &&
                (!favorites || recipe.id in favoriteIds) &&
                (difficulty == null || recipe.difficulty == difficulty) &&
                (!quick || (totalMinutes(recipe) ?: Int.MAX_VALUE) <= QUICK_MINUTES)
        }
        return when (order) {
            RecipeOrder.RECENT -> shown
            RecipeOrder.NAME   -> Collator.getInstance(Locale.forLanguageTag("es")).let { names -> shown.sortedWith { a, b -> names.compare(a.title, b.title) } }
            RecipeOrder.TIME   -> shown.sortedBy { totalMinutes(it) ?: Int.MAX_VALUE }
        }
    }
}

private const val QUICK_MINUTES = 30
