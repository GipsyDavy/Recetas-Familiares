package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.Pantry.Filters;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PantryTest {

    private final List<StockItemDto> items = List.of(
            item("Tomates", 4.0, 2.0, null), item("Leche", 1.0, 1.0, "2026-12-30T00:00:00Z"),
            item("azúcar", 1.0, null, null), item("Jamón", 3.0, 1.0, "2026-12-26"));

    @Test
    void namesAreInOrderWithoutMindingCaseOrAccents() {
        assertEquals(List.of("azúcar", "Jamón", "Leche", "Tomates"), names(Filters.NONE));
    }

    @Test
    void searchIgnoresCaseAndAccents() {
        assertEquals(List.of("Jamón"), names(new Filters(" JAMON ", false, false)));
    }

    @Test
    void whatExpiresFirstGoesFirstAndWhatNeverExpiresLast() {
        assertEquals(List.of("Jamón", "Leche", "azúcar", "Tomates"), names(new Filters("", true, false)));
    }

    @Test
    void onlyWhatIsRunningLow() {
        assertEquals(List.of("Leche"), names(new Filters("", false, true)));
    }

    /** La misma regla que Android: llegar al mínimo ya es quedar poco. */
    @Test
    void runningLowNeedsAMinimumToCompareWith() {
        assertTrue(Pantry.runningLow(item("Leche", 1.0, 1.0, null)));
        assertFalse(Pantry.runningLow(item("Leche", 1.5, 1.0, null)));
        assertFalse(Pantry.runningLow(item("Leche", 0.0, null, null)));
        assertFalse(Pantry.runningLow(item("Leche", null, 1.0, null)));
    }

    /** Lo caducado sigue a la vista: hay que tirarlo o apuntarlo. */
    @Test
    void theBoardListsWhatIsExpiredOrExpiresThisWeek() {
        List<StockItemDto> stock = List.of(item("Queso", 1.0, null, "2026-12-31"), item("Nata", 1.0, null, "2027-01-01"),
                item("Yogur", 1.0, null, "2026-12-20"), item("Arroz", 1.0, null, null), item("Raro", 1.0, null, "pronto"));

        assertEquals(List.of("Yogur", "Queso"),
                Pantry.expiringSoon(stock, LocalDate.of(2026, 12, 24)).stream().map(StockItemDto::name).toList());
    }

    @Test
    void deletedItemsAreNotShown() {
        StockItemDto gone = new StockItemDto("x", "f", "Sal", 1.0, null, null, null, null, null, 0, true);
        assertEquals(List.of(), Filters.NONE.apply(List.of(gone)));
    }

    private List<String> names(Filters filters) {
        return filters.apply(items).stream().map(StockItemDto::name).toList();
    }

    private static StockItemDto item(String name, Double quantity, Double minimum, String expiresAt) {
        return new StockItemDto(name, "f", name, quantity, "l", minimum, expiresAt, null, null, 0, false);
    }
}
