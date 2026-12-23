package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.Filters;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.Order;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.Sketch;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.TodayMeal;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.UseSoon;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeBookTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private final RecipeDto lentils = recipe("r1", "Lentejas estofadas", 10, 60, null, null);
    private final RecipeDto omelette = recipe("r2", "Tortilla de patatas", 10, 25, "EASY", null);
    private final RecipeDto stew = recipe("r3", "Cocido", null, null, "HARD", "El de los domingos");
    private final List<RecipeDto> book = List.of(lentils, omelette, stew);

    @Test
    void lunchAndDinnerAlwaysHaveARow() {
        List<TodayMeal> meals = RecipeBook.todayMeals(List.of(), book, TODAY.atTime(12, 0));
        assertEquals(List.of("Comida", "Cena"), meals.stream().map(TodayMeal::label).toList());
        assertTrue(meals.stream().allMatch(m -> m.title() == null && !m.now()));
    }

    @Test
    void todayListsOnlyTodayInTheOrderOfTheDay() {
        List<MenuItemDto> menu = List.of(dish("DINNER", omelette, "2026-12-23", null), dish("LUNCH", lentils, "2026-12-23", null),
                dish("BREAKFAST", null, "2026-12-23", "Tostadas"), dish("LUNCH", stew, "2026-12-24", null));
        List<TodayMeal> meals = RecipeBook.todayMeals(menu, book, TODAY.atTime(9, 0));
        assertEquals(List.of("Desayuno", "Comida", "Cena"), meals.stream().map(TodayMeal::label).toList());
        assertEquals(List.of("Tostadas", "Lentejas estofadas", "Tortilla de patatas"), meals.stream().map(TodayMeal::title).toList());
        assertEquals(Arrays.asList(null, "1 h 10", "35 min"), meals.stream().map(TodayMeal::time).toList());
        assertEquals(Arrays.asList(null, lentils, omelette), meals.stream().map(TodayMeal::recipe).toList());
    }

    @Test
    void onlyTheNextPlannedMealIsTheCurrentOne() {
        List<MenuItemDto> menu = List.of(dish("LUNCH", lentils, "2026-12-23", null), dish("DINNER", omelette, "2026-12-23", null));
        assertEquals(List.of("Comida"), now(menu, 9));
        assertEquals(List.of("Comida"), now(menu, 15));
        assertEquals(List.of("Cena"), now(menu, 17));
        assertEquals(List.of("Cena"), now(menu, 23));
    }

    private List<String> now(List<MenuItemDto> menu, int hour) {
        return RecipeBook.todayMeals(menu, book, TODAY.atTime(hour, 30)).stream().filter(TodayMeal::now).map(TodayMeal::label).toList();
    }

    @Test
    void aMealWhoseRecipeIsGoneKeepsItsNameButOpensNothing() {
        MenuItemDto gone = dish("LUNCH", recipe("r9", "Empanada", 5, 5, null, null), "2026-12-23", null);
        TodayMeal lunch = RecipeBook.todayMeals(List.of(gone), book, TODAY.atTime(12, 0)).getFirst();
        assertEquals("Empanada", lunch.title());
        assertNull(lunch.recipe());
        assertNull(lunch.time());
    }

    @Test
    void soonToExpireLeavesOutWhatIsAlreadyExpiredOrFarAway() {
        List<StockItemDto> stock = List.of(stock("Harina", "2027-07-11"), stock("Yogur", "2026-12-25"), stock("Leche", "2026-12-22"),
                stock("Sal", null), stock("Calabacín", "2026-12-24"), stock("Pan", "2026-12-23"), stock("Queso", "roto"), stock("Nata", "2026-12-26"));
        assertEquals(List.of(new UseSoon("Pan", "hoy"), new UseSoon("Calabacín", "mañana"), new UseSoon("Yogur", "en 2 días")),
                RecipeBook.useSoon(stock, TODAY));
    }

    @Test
    void timesReadAsTheyAreSpoken() {
        assertEquals("50 min", RecipeKitchen.minutesLabel(50));
        assertEquals("1 h", RecipeKitchen.minutesLabel(60));
        assertEquals("2 h 5", RecipeKitchen.minutesLabel(125));
        assertEquals("1 h 10", RecipeBook.totalTime(lentils));
        assertNull(RecipeBook.totalTime(stew));
    }

    @Test
    void searchLooksIntoTheDescriptionAndIgnoresAccents() {
        assertEquals(List.of("r3"), search("DOMINGOS"));
        assertEquals(List.of("r1"), search(" lentejas "));
        assertEquals(List.of("r2"), search("tortílla"));
        assertEquals(List.of(), search("pulpo"));
        assertEquals(3, search("").size());
    }

    private List<String> search(String query) {
        return ids(Filters.NONE.withQuery(query), book);
    }

    private static List<String> ids(Filters filters, List<RecipeDto> recipes) {
        return filters.apply(recipes, Set.of("r1", "r4")).stream().map(RecipeDto::id).toList();
    }

    @Test
    void filtersAddUpAndUntimedRecipesAreNotQuick() {
        List<RecipeDto> all = List.of(lentils, omelette, stew, recipe("r4", "Ensalada", 15, null, "EASY", null));
        assertEquals(List.of("r2", "r4"), ids(new Filters("", false, "EASY", false, Order.RECENT), all));
        assertEquals(List.of("r1", "r4"), ids(new Filters("", true, null, false, Order.RECENT), all));
        assertEquals(List.of("r4"), ids(new Filters("", false, null, true, Order.RECENT), all));
        assertEquals(List.of("r4"), ids(new Filters("", true, "EASY", false, Order.RECENT), all));
    }

    @Test
    void orderByNameIgnoresAccentsAndByTimeLeavesTheUntimedLast() {
        List<RecipeDto> all = List.of(stew, recipe("r5", "Ñoquis", null, 20, null, null), recipe("r6", "Ánade", null, 90, null, null), omelette);
        assertEquals(List.of("r3", "r5", "r6", "r2"), ids(Filters.NONE, all));
        assertEquals(List.of("r6", "r3", "r5", "r2"), ids(new Filters("", false, null, false, Order.NAME), all));
        assertEquals(List.of("r5", "r2", "r6", "r3"), ids(new Filters("", false, null, false, Order.TIME), all));
    }

    /** El listado llega por páginas: filtrar u ordenar solo la primera daría un resultado a medias. */
    @Test
    void onlyThePlainBookWorksWithoutAllItsPages() {
        assertFalse(Filters.NONE.needsWholeBook());
        assertFalse(Filters.NONE.withQuery("  ").needsWholeBook());
        assertTrue(Filters.NONE.withQuery("pan").needsWholeBook());
        assertTrue(new Filters("", true, null, false, Order.RECENT).needsWholeBook());
        assertTrue(new Filters("", false, null, false, Order.NAME).needsWholeBook());
    }

    @Test
    void theDrawingFollowsTheDish() {
        assertEquals(Sketch.RING, RecipeBook.sketchFor("Rosquillas de anís"));
        assertEquals(Sketch.POT, RecipeBook.sketchFor("Puré de calabacín"));
        assertEquals(Sketch.POT, RecipeBook.sketchFor("LENTEJAS"));
        assertEquals(Sketch.PLATE, RecipeBook.sketchFor("Croquetas de jamón"));
    }

    private static RecipeDto recipe(String id, String title, Integer prep, Integer cook, String difficulty, String description) {
        return new RecipeDto(id, "f1", title, description, null, prep, cook, difficulty, "", "", 1, false, null, null, null);
    }

    private static MenuItemDto dish(String type, RecipeDto recipe, String date, String note) {
        return new MenuItemDto(type + date, "f1", recipe == null ? null : recipe.id(), recipe == null ? null : recipe.title(),
                date, type, note, "", "", 1, false);
    }

    private static StockItemDto stock(String name, String expires) {
        return new StockItemDto(name, "f1", name, 1.0, "ud", null, expires, null, "", 1, false);
    }
}
