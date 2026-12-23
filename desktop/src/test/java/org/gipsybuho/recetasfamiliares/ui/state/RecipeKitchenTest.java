package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen.Pantry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RecipeKitchenTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    void quantitiesReadLikeInARecipe() {
        assertEquals("½", RecipeKitchen.quantityLabel(0.5, "ud"));
        assertEquals("1½ l", RecipeKitchen.quantityLabel(1.5, "l"));
        assertEquals("¼ kg", RecipeKitchen.quantityLabel(0.25, " kg "));
        assertEquals("2", RecipeKitchen.quantityLabel(2.0, "unidades"));
        assertEquals("0,4 l", RecipeKitchen.quantityLabel(0.4, "l"));
        assertEquals("66,67 g", RecipeKitchen.quantityLabel(66.6666, "g"));
        assertEquals("1000 g", RecipeKitchen.quantityLabel(1000.0, "g"));
        assertEquals("al gusto", RecipeKitchen.quantityLabel(null, "al gusto"));
        assertEquals("", RecipeKitchen.quantityLabel(null, null));
        assertEquals("<0,01 g", RecipeKitchen.quantityLabel(0.001, "g"));
    }

    @Test
    void quantitiesFollowTheServings() {
        assertEquals(150.0, RecipeKitchen.scaled(100.0, 4, 6), 0.0001);
        assertEquals(100.0, RecipeKitchen.scaled(100.0, null, 6), 0.0001);
        assertEquals(100.0, RecipeKitchen.scaled(100.0, 0, 6), 0.0001);
        assertNull(RecipeKitchen.scaled(null, 4, 6));
    }

    @Test
    void anIngredientIsLookedUpInThePantry() {
        List<StockItemDto> stock = List.of(
                stock("Leche entera", 2.0, "l", null, null), stock("Harína", 50.0, "g", null, null), stock("Sal", null, null, null, null),
                stock("Huevos", 12.0, "ud", 12.0, null), stock("Yogur", 4.0, "ud", null, "2026-12-22"),
                stock("Pan", 0.0, "ud", null, null), stock("Aceite", 1.0, "l", null, null));
        assertEquals(Pantry.HOME, RecipeKitchen.pantry("leche  entera", 1.0, "L", stock, TODAY));
        assertEquals(Pantry.LOW, RecipeKitchen.pantry("Harina", 100.0, "g", stock, TODAY));
        assertEquals(Pantry.HOME, RecipeKitchen.pantry("Sal", 3.0, "g", stock, TODAY));
        assertEquals(Pantry.LOW, RecipeKitchen.pantry("Huevos", 2.0, "ud", stock, TODAY));
        assertEquals(Pantry.EXPIRED, RecipeKitchen.pantry("Yogur", 1.0, "ud", stock, TODAY));
        assertEquals(Pantry.MISSING, RecipeKitchen.pantry("Pan", 1.0, "ud", stock, TODAY));
        assertEquals(Pantry.MISSING, RecipeKitchen.pantry("Mantequilla", 80.0, "g", stock, TODAY));
        // Unidades distintas no se comparan: hay, y ya se verá cuánto
        assertEquals(Pantry.HOME, RecipeKitchen.pantry("Aceite", 100.0, "ml", stock, TODAY));
    }

    @Test
    void severalLotsOfTheSameThingAddUpWithoutTheExpiredOne() {
        List<StockItemDto> stock = List.of(stock("Arroz", 200.0, "g", null, null), stock("Arroz", 300.0, "g", null, null),
                stock("Arroz", 900.0, "g", null, "2026-12-01"));
        assertEquals(Pantry.HOME, RecipeKitchen.pantry("Arroz", 500.0, "g", stock, TODAY));
        assertEquals(Pantry.LOW, RecipeKitchen.pantry("Arroz", 600.0, "g", stock, TODAY));
    }

    @Test
    void theExpiryIsSaidInPlainWords() {
        assertEquals("Caducado", RecipeKitchen.expiryLabel("2026-12-22", TODAY));
        assertEquals("Caduca hoy", RecipeKitchen.expiryLabel("2026-12-23T00:00:00Z", TODAY));
        assertEquals("Caduca mañana", RecipeKitchen.expiryLabel("2026-12-24", TODAY));
        assertEquals("Caduca en 7 días", RecipeKitchen.expiryLabel("2026-12-30", TODAY));
        assertEquals("Caduca el 31 de diciembre", RecipeKitchen.expiryLabel("2026-12-31", TODAY));
        assertEquals("Caduca el 11 de julio de 2027", RecipeKitchen.expiryLabel("2027-07-11", TODAY));
        assertNull(RecipeKitchen.expiryLabel(null, TODAY));
        assertNull(RecipeKitchen.expiryLabel("pronto", TODAY));
        assertNull(RecipeKitchen.expiryLabel("fecha rota de verdad", TODAY));
        assertEquals("hoy", RecipeKitchen.dayLabel("2026-12-23T10:00:00Z", TODAY));
        assertEquals("ayer", RecipeKitchen.dayLabel("2026-12-22", TODAY));
        assertEquals("4 de mayo de 2025", RecipeKitchen.dayLabel("2025-05-04", TODAY));
    }

    private static StockItemDto stock(String name, Double quantity, String unit, Double low, String expires) {
        return new StockItemDto(name + expires, "f1", name, quantity, unit, low, expires, null, "", 1, false);
    }
}
