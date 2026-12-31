package org.gipsybuho.recetasfamiliares.ui

import java.time.LocalDate
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeBookTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val lentils = recipe("r1", "Lentejas estofadas", prep = 10, cook = 60)
    private val omelette = recipe("r2", "Tortilla de patatas", prep = 10, cook = 25, difficulty = "EASY")
    private val stew = recipe("r3", "Cocido", description = "El de los domingos", difficulty = "HARD")
    private val book = listOf(lentils, omelette, stew)

    @Test
    fun lunchAndDinnerAlwaysHaveARow() {
        val meals = todayMeals(emptyList(), book, today.atTime(12, 0))
        assertEquals(listOf("Comida", "Cena"), meals.map { it.label })
        assertEquals(listOf(null, null), meals.map { it.title })
        assertEquals(listOf(false, false), meals.map { it.now })
    }

    @Test
    fun todayListsOnlyTodayInTheOrderOfTheDay() {
        val menu = listOf(
            menuItem("DINNER", omelette), menuItem("LUNCH", lentils), menuItem("BREAKFAST", null, note = "Tostadas"),
            menuItem("LUNCH", stew, date = "2026-12-24"),
        )
        val meals = todayMeals(menu, book, today.atTime(9, 0))
        assertEquals(listOf("Desayuno", "Comida", "Cena"), meals.map { it.label })
        assertEquals(listOf("Tostadas", "Lentejas estofadas", "Tortilla de patatas"), meals.map { it.title })
        assertEquals(listOf(null, "1 h 10", "35 min"), meals.map { it.time })
        assertEquals(listOf(null, "r1", "r2"), meals.map { it.recipeId })
    }

    @Test
    fun onlyTheNextPlannedMealIsTheCurrentOne() {
        val menu = listOf(menuItem("LUNCH", lentils), menuItem("DINNER", omelette))
        fun now(hour: Int) = todayMeals(menu, book, today.atTime(hour, 30)).filter { it.now }.map { it.label }
        assertEquals(listOf("Comida"), now(9))
        assertEquals(listOf("Comida"), now(15))
        assertEquals(listOf("Cena"), now(17))
        assertEquals(listOf("Cena"), now(23))
        assertEquals(listOf("Cena"), todayMeals(listOf(menuItem("DINNER", omelette)), book, today.atTime(12, 0)).filter { it.now }.map { it.label })
    }

    @Test
    fun aMealWhoseRecipeIsGoneKeepsItsNameButOpensNothing() {
        val gone = menuItem("LUNCH", recipe("r9", "Empanada"))
        val lunch = todayMeals(listOf(gone), book, today.atTime(12, 0)).first()
        assertEquals("Empanada", lunch.title)
        assertNull(lunch.recipeId)
        assertNull(lunch.time)
    }

    @Test
    fun soonToExpireLeavesOutWhatIsAlreadyExpiredOrFarAway() {
        val stock = listOf(
            stock("Harina", "2027-07-11"), stock("Yogur", "2026-12-25"), stock("Leche", "2026-12-22"), stock("Sal", null),
            stock("Calabacín", "2026-12-24"), stock("Pan", "2026-12-23"), stock("Queso", "roto"), stock("Nata", "2026-12-26"),
        )
        assertEquals(
            listOf("Pan" to "hoy", "Calabacín" to "mañana", "Yogur" to "en 2 días"),
            useSoon(stock, today).map { it.name to it.whenLabel }
        )
    }

    @Test
    fun timesReadAsTheyAreSpoken() {
        assertEquals("50 min", minutesLabel(50))
        assertEquals("1 h", minutesLabel(60))
        assertEquals("1 h 30", minutesLabel(90))
        assertEquals("2 h 5", minutesLabel(125))
        assertNull(totalTime(stew))
    }

    @Test
    fun searchLooksIntoIngredientsAndIgnoresAccents() {
        val names = mapOf("r2" to listOf("Patata", "Calabacín"))
        fun titles(q: String) = RecipeFilters(query = q).apply(book, names, emptySet()).map { it.id }
        assertEquals(listOf("r2"), titles("calabacin"))
        assertEquals(listOf("r3"), titles("DOMINGOS"))
        assertEquals(listOf("r1"), titles(" lentejas "))
        assertEquals(emptyList<String>(), titles("pulpo"))
        assertEquals(3, titles("").size)
    }

    @Test
    fun filtersAddUpAndUntimedRecipesAreNotQuick() {
        val quick = recipe("r4", "Ensalada", prep = 15, difficulty = "EASY")
        val all = book + quick
        fun ids(f: RecipeFilters) = f.apply(all, emptyMap(), setOf("r1", "r4")).map { it.id }
        assertEquals(listOf("r2", "r4"), ids(RecipeFilters(difficulty = "EASY")))
        assertEquals(listOf("r1", "r4"), ids(RecipeFilters(favorites = true)))
        assertEquals(listOf("r4"), ids(RecipeFilters(quick = true)))
        assertEquals(listOf("r4"), ids(RecipeFilters(favorites = true, difficulty = "EASY")))
    }

    @Test
    fun orderByNameIgnoresAccentsAndByTimeLeavesTheUntimedLast() {
        val book = listOf(stew, recipe("r5", "Ñoquis", cook = 20), recipe("r6", "Ánade", cook = 90), omelette)
        assertEquals(listOf("r3", "r5", "r6", "r2"), RecipeFilters().apply(book, emptyMap(), emptySet()).map { it.id })
        assertEquals(listOf("r6", "r3", "r5", "r2"), RecipeFilters(order = RecipeOrder.NAME).apply(book, emptyMap(), emptySet()).map { it.id })
        assertEquals(listOf("r5", "r2", "r6", "r3"), RecipeFilters(order = RecipeOrder.TIME).apply(book, emptyMap(), emptySet()).map { it.id })
    }

    private fun recipe(
        id: String, title: String, prep: Int? = null, cook: Int? = null, difficulty: String? = null, description: String? = null,
    ) = RecipeEntity(id, "f1", title, description, null, prep, cook, difficulty, "", "", 1, false)

    private fun menuItem(type: String, recipe: RecipeEntity?, date: String = "2026-12-23", note: String? = null) =
        MenuItemEntity("$type$date", "f1", recipe?.id, recipe?.title, date, type, note, "", "", 1, false)

    private fun stock(name: String, expires: String?) =
        StockItemEntity(name, "f1", name, 1.0, "ud", null, expires, null, "", "", 1, false)
}
