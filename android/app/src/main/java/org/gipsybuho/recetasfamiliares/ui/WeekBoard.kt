package org.gipsybuho.recetasfamiliares.ui

import java.time.LocalDate
import java.util.Locale
import java.time.format.DateTimeFormatter
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity

// La semana del menú, sin pintar nada.

private val knownMeals = setOf("BREAKFAST", "LUNCH", "DINNER", "SNACK")

internal data class DayMenu(val date: LocalDate, val dishes: List<MenuItemEntity>) {
    fun of(type: String) = dishes.filter { it.mealType.equals(type, ignoreCase = true) }
    val others = dishes.filter { it.mealType.uppercase() !in knownMeals }
}

internal fun weekMenu(menu: List<MenuItemEntity>, monday: LocalDate): List<DayMenu> {
    val byDay = menu.groupBy { it.plannedDate.take(10) }
    return (0L..6L).map { monday.plusDays(it) }.map { DayMenu(it, byDay[it.toString()].orEmpty()) }
}

private val spanish = Locale.forLanguageTag("es")

/** «14 – 20 de diciembre»; el año solo se dice si no es el de hoy. */
internal fun weekLabel(monday: LocalDate, today: LocalDate): String {
    val sunday = monday.plusDays(6)
    val start = monday.format(DateTimeFormatter.ofPattern(if (monday.month == sunday.month) "d" else "d 'de' MMMM", spanish))
    val end = sunday.format(DateTimeFormatter.ofPattern(if (sunday.year == today.year) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy", spanish))
    return "$start – $end"
}

/** El título vivo de la receta; si ya no existe, el que se guardó al planificar. */
internal fun dishTitle(item: MenuItemEntity, recipes: List<RecipeEntity>): String =
    recipes.firstOrNull { it.id == item.recipeId }?.title
        ?: item.recipeTitle?.takeIf { it.isNotBlank() }
        ?: item.note?.takeIf { it.isNotBlank() }
        ?: mealTypeLabel(item.mealType)
