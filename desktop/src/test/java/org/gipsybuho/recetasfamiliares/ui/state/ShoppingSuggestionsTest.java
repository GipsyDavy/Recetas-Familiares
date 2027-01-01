package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeIngredientDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions.ShoppingSuggestion;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions.Source;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misma regla que Android (ShoppingSuggestionsTest.kt): las dos apps sugieren igual. */
class ShoppingSuggestionsTest {

    @Test
    void normalizaMayusculasTildesYEspacios() {
        assertEquals("platanos de canarias", ShoppingSuggestions.normalize("  PLÁTANOS  de  Canarias "));
    }

    @Test
    void historialMandaYRellenaLaUltimaCantidadUnidadYNota() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(item("i1", "Leche", 1.0, "ud", "entera", "2026-12-01T10:00:00Z", "vieja"),
                        item("i2", "leche", 6.0, "bricks", "desnatada", "2026-12-10T10:00:00Z", "vieja")),
                List.of(), List.of(), null);

        ShoppingSuggestion s = catalog.get(0);
        assertEquals(1, catalog.size());
        assertEquals("leche", s.name());
        assertEquals(6.0, s.quantity());
        assertEquals("bricks", s.unit());
        assertEquals("desnatada", s.note());
        assertEquals(2, s.timesUsed());
        assertEquals(Source.HISTORY, s.source());
    }

    @Test
    void mismaClaveEnDespensaYRecetaNoDuplicaYConservaHistory() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(item("i1", "Plátanos", null, null, null, "2026-12-01T10:00:00Z", "vieja")),
                List.of(stock("PLATANOS ", false)), List.of(ingredient("plátanos", false)), null);

        assertEquals(1, catalog.size());
        assertEquals(Source.HISTORY, catalog.get(0).source());
    }

    @Test
    void ordenPorVecesUsadoLuegoRecienteLuegoAlfabetico() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(item("a1", "Pan", null, null, null, "2026-12-01T10:00:00Z", "vieja"),
                        item("b1", "Huevos", null, null, null, "2026-12-02T10:00:00Z", "vieja"),
                        item("b2", "Huevos", null, null, null, "2026-12-03T10:00:00Z", "vieja"),
                        item("c1", "Aceite", null, null, null, "2026-12-05T10:00:00Z", "vieja"),
                        item("d1", "Sal", null, null, null, "2026-12-05T10:00:00Z", "vieja")),
                List.of(), List.of(), null);

        assertEquals(List.of("Huevos", "Aceite", "Sal", "Pan"), catalog.stream().map(ShoppingSuggestion::name).toList());
    }

    @Test
    void despensaAntesQueRecetaCuandoNingunoTieneHistorial() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(), List.of(stock("Arroz", false)), List.of(ingredient("Ajo", false)), null);

        assertEquals(List.of("Arroz", "Ajo"), catalog.stream().map(ShoppingSuggestion::name).toList());
    }

    @Test
    void excluyeLosProductosDeLaListaAbiertaYLosBorrados() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(item("i1", "Leche", null, null, null, "t", "abierta"),
                        item("i2", "Pan", null, null, null, "t", "vieja")),
                List.of(stock("Arroz", true)), List.of(ingredient("Ajo", true)), "abierta");

        assertEquals(List.of("Pan"), catalog.stream().map(ShoppingSuggestion::name).toList());
    }

    @Test
    void matchingPorPrefijoDePalabra() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(), List.of(stock("Plátanos de Canarias", false)), List.of(), null);

        assertEquals(1, ShoppingSuggestions.matching(catalog, "cana", Set.of(), 8).size());
        assertEquals(1, ShoppingSuggestions.matching(catalog, "PLA", Set.of(), 8).size());
        assertTrue(ShoppingSuggestions.matching(catalog, "ana", Set.of(), 8).isEmpty());
        assertTrue(ShoppingSuggestions.matching(catalog, "   ", Set.of(), 8).isEmpty());
    }

    @Test
    void matchingExcluyeLoQueYaEstaEnLaListaYLimitaA8() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                List.of(), IntStream.rangeClosed(1, 12).mapToObj(i -> stock("Producto " + i, false)).toList(),
                List.of(), null);

        List<ShoppingSuggestion> found = ShoppingSuggestions.matching(
                catalog, "prod", Set.of(ShoppingSuggestions.normalize("Producto 1")), 8);

        assertEquals(8, found.size());
        assertTrue(found.stream().noneMatch(s -> s.name().equals("Producto 1")));
    }

    @Test
    void habitualesSoloHistorialYMaximo20() {
        List<ShoppingSuggestion> catalog = ShoppingSuggestions.catalog(
                IntStream.rangeClosed(1, 25).mapToObj(i -> item("i" + i, "Producto " + i, null, null, null, "t", "vieja")).toList(),
                List.of(stock("Arroz", false)), List.of(), null);

        List<ShoppingSuggestion> habituales = ShoppingSuggestions.habituales(catalog, Set.of(), 20);

        assertEquals(20, habituales.size());
        assertTrue(habituales.stream().allMatch(s -> s.source() == Source.HISTORY));
    }

    @Test
    void laListaNuevaSeLlamaCompraDelDia() {
        assertEquals("Compra del 17 de diciembre",
                ShoppingSuggestions.defaultListName(java.time.LocalDate.of(2026, 12, 17)));
    }

    @Test
    void laCantidadAceptaComaYPuntoYRechazaLoDemas() {
        assertEquals(1.5, ShoppingSuggestions.parseQuantity("1,5"));
        assertEquals(2.0, ShoppingSuggestions.parseQuantity(" 2.0 "));
        assertEquals(null, ShoppingSuggestions.parseQuantity("  "));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ShoppingSuggestions.parseQuantity("dos"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ShoppingSuggestions.parseQuantity("-1"));
    }

    private static ShoppingListItemDto item(String id, String name, Double quantity, String unit, String note,
                                            String updatedAt, String listId) {
        return new ShoppingListItemDto(id, listId, 1, name, quantity, unit, false, note, updatedAt, updatedAt, 1L, false);
    }

    private static StockItemDto stock(String name, boolean deleted) {
        return new StockItemDto("s-" + name, "familia", name, null, null, null, null, null, "t", 1L, deleted);
    }

    private static RecipeIngredientDto ingredient(String name, boolean deleted) {
        return new RecipeIngredientDto("r-" + name, "receta", 1, name, null, null, null, "t", 1L, deleted);
    }

    @Test
    void laListaDelMenuLlevaLasFechasDeLaSemana() {
        assertEquals("Menú del 21 al 27 de diciembre", ShoppingSuggestions.menuListName(LocalDate.of(2026, 12, 21)));
        assertEquals("Menú del 28 de diciembre al 3 de enero", ShoppingSuggestions.menuListName(LocalDate.of(2026, 12, 28)));
    }

    @Test
    void encuentraLaListaQueYaSeHizoParaEsaSemana() {
        ShoppingListDto otra = plannedList("l1", "2026-12-14", "2026-12-20");
        ShoppingListDto suelta = plannedList("l2", null, null);
        ShoppingListDto empiezaIgual = plannedList("l4", "2026-12-21", "2026-12-23");
        ShoppingListDto acabaIgual = plannedList("l5", "2026-12-25", "2026-12-27");
        ShoppingListDto deLaSemana = plannedList("l3", "2026-12-21", "2026-12-27");

        assertEquals(deLaSemana, ShoppingSuggestions.listOfWeek(List.of(otra, suelta, empiezaIgual, acabaIgual, deLaSemana), LocalDate.of(2026, 12, 21)).orElseThrow());
        assertTrue(ShoppingSuggestions.listOfWeek(List.of(otra, suelta, empiezaIgual, acabaIgual), LocalDate.of(2026, 12, 21)).isEmpty());
    }

    private static ShoppingListDto plannedList(String id, String from, String to) {
        return new ShoppingListDto(id, "fam-1", "Compra", from, to, null, false, null, null, 1L, false);
    }
}
