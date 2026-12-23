package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.MenuPlan.Slot;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuPlanTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    @Test
    void severalDishesInTheSameMealAreAllKept() {
        var plan = MenuPlan.bySlot(List.of(dish("a", "2026-12-14", "LUNCH", false), dish("b", "2026-12-14", "LUNCH", false),
                dish("c", "2026-12-14", "DINNER", false)));

        assertEquals(List.of("a", "b"), plan.get(new Slot(MONDAY, "LUNCH")).stream().map(MenuItemDto::id).toList());
        assertEquals(1, plan.get(new Slot(MONDAY, "DINNER")).size());
    }

    @Test
    void whatCannotBePlacedIsLeftOut() {
        var plan = MenuPlan.bySlot(List.of(dish("a", "2026-12-14", "LUNCH", true), dish("b", null, "LUNCH", false),
                dish("c", "mañana", "LUNCH", false), dish("d", "2026-12-14", null, false)));

        assertEquals(0, plan.size());
    }

    @Test
    void theWeekIsNamedWithoutRepeatingTheMonth() {
        assertEquals("14 – 20 de diciembre", MenuPlan.weekLabel(MONDAY));
        assertEquals("28 de diciembre – 3 de enero", MenuPlan.weekLabel(LocalDate.of(2026, 12, 28)));
    }

    @Test
    void theMonthIsNamedWithItsYear() {
        assertEquals("Diciembre de 2026", MenuPlan.monthLabel(YearMonth.of(2026, 12)));
    }

    /** Antes se pintaban siempre cinco semanas y los últimos días de algunos meses no salían. */
    @Test
    void aMonthShowsAllItsDays() {
        assertEquals(6, MenuPlan.mondaysOf(YearMonth.of(2026, 8)).size());
        assertEquals(4, MenuPlan.mondaysOf(YearMonth.of(2027, 2)).size());
        assertEquals(LocalDate.of(2026, 7, 27), MenuPlan.mondaysOf(YearMonth.of(2026, 8)).getFirst());
    }

    private static MenuItemDto dish(String id, String date, String meal, boolean deleted) {
        return new MenuItemDto(id, "f", "r-" + id, "Plato " + id, date, meal, null, null, null, 1, deleted);
    }
}
