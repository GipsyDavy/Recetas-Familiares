package org.gipsybuho.recetasfamiliares.ui

import java.time.LocalDate
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekBoardTest {
    @Test
    fun theWeekIsNamedByItsDays() {
        assertEquals("14 – 20 de diciembre", weekLabel(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 23)))
        assertEquals("30 de noviembre – 6 de diciembre", weekLabel(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 23)))
        // Fuera de este año hace falta decir cuál
        assertEquals("28 de diciembre – 3 de enero de 2027", weekLabel(LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 23)))
        assertEquals("4 – 10 de enero de 2027", weekLabel(LocalDate.of(2027, 1, 4), LocalDate.of(2026, 12, 23)))
    }

    @Test
    fun eachDishFallsInItsDayAndMeal() {
        val monday = LocalDate.of(2026, 12, 14)
        val menu = listOf(
            dish("a", "2026-12-14", "LUNCH"), dish("b", "2026-12-14T00:00:00Z", "lunch"), dish("c", "2026-12-14", "BRUNCH"),
            dish("d", "2026-12-20", "DINNER"), dish("e", "2026-12-21", "DINNER"), dish("f", "sin fecha", "DINNER"),
        )
        val week = weekMenu(menu, monday)
        assertEquals((14..20).toList(), week.map { it.date.dayOfMonth })
        assertEquals(listOf("a", "b"), week[0].of("LUNCH").map { it.id })
        // Un tipo que esta versión no conoce no desaparece: sale con el desayuno y la merienda
        assertEquals(listOf("c"), week[0].others.map { it.id })
        assertEquals(listOf("d"), week[6].of("DINNER").map { it.id })
        assertEquals(2 + 1 + 1, week.sumOf { day -> day.dishes.size })
    }

    private fun dish(id: String, date: String, type: String) =
        MenuItemEntity(id, "f1", null, "Plato $id", date, type, null, "", "", 1, false)
}
