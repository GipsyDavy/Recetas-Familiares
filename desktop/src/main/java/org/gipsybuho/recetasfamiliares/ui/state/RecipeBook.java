package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;

import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Qué toca hoy, qué gastar pronto y qué recetas se ven. Misma regla que Android ({@code RecipeBook.kt}). */
public final class RecipeBook {

    /** Un renglón de la pizarra de hoy. Sin {@code title}, el hueco está sin planificar. */
    public record TodayMeal(String label, String title, String time, RecipeDto recipe, boolean now) {}

    public record UseSoon(String name, String when) {}

    /** Qué se dibuja a tiza en una receta sin foto. */
    public enum Sketch { RING, POT, PLATE }

    private static final List<String> SWEETS = List.of("rosquilla", "donut", "galleta", "bizcocho", "tarta", "flan", "roscon",
            "magdalena", "bunuelo", "natilla", "arroz con leche", "torrija", "churro");
    private static final List<String> SPOON_DISHES = List.of("sopa", "crema", "cocido", "lenteja", "garbanzo", "alubia", "fabada",
            "potaje", "guiso", "estofad", "gazpacho", "pure", "caldo", "puchero", "marmitako");

    public static Sketch sketchFor(String title) {
        String name = ShoppingSuggestions.normalize(title);
        if (SWEETS.stream().anyMatch(name::contains)) return Sketch.RING;
        return SPOON_DISHES.stream().anyMatch(name::contains) ? Sketch.POT : Sketch.PLATE;
    }

    public enum Order {
        RECENT("Recientes"), NAME("Por nombre"), TIME("Las más rápidas");

        private final String label;

        Order(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public record Filters(String query, boolean favorites, String difficulty, boolean quick, Order order) {

        public static final Filters NONE = new Filters("", false, null, false, Order.RECENT);

        public Filters withQuery(String value) {
            return new Filters(value == null ? "" : value, favorites, difficulty, quick, order);
        }

        /** Alguna etiqueta puesta. */
        public boolean narrowed() {
            return favorites || quick || difficulty != null;
        }

        /** Con esto a cero se ve el recetario tal cual llega; si no, hacen falta todas las recetas para no dar un resultado a medias. */
        public boolean needsWholeBook() {
            return narrowed() || !query.isBlank() || order != Order.RECENT;
        }

        /** Las recetas llegan ya de la más reciente a la más antigua. */
        public List<RecipeDto> apply(List<RecipeDto> recipes, Set<String> favoriteIds) {
            String wanted = ShoppingSuggestions.normalize(query);
            List<RecipeDto> shown = recipes.stream()
                    .filter(r -> wanted.isEmpty() || mentions(r.title(), wanted) || mentions(r.description(), wanted))
                    .filter(r -> !favorites || favoriteIds.contains(r.id()))
                    .filter(r -> difficulty == null || difficulty.equals(r.difficulty()))
                    .filter(r -> !quick || minutesOrMax(r) <= QUICK_MINUTES)
                    .toList();
            return switch (order) {
                case RECENT -> shown;
                case NAME -> {
                    Collator names = Collator.getInstance(Locale.forLanguageTag("es"));
                    yield shown.stream().sorted((a, b) -> names.compare(a.title(), b.title())).toList();
                }
                case TIME -> shown.stream().sorted(Comparator.comparingInt(RecipeBook::minutesOrMax)).toList();
            };
        }

        private static boolean mentions(String text, String wanted) {
            return text != null && ShoppingSuggestions.normalize(text).contains(wanted);
        }
    }

    private static final int QUICK_MINUTES = 30;

    /** Orden del día y hora a la que cada comida deja de ser «lo que toca». */
    private record Meal(String type, int until) {}

    private static final List<Meal> MEALS_OF_THE_DAY =
            List.of(new Meal("BREAKFAST", 12), new Meal("LUNCH", 17), new Meal("SNACK", 20), new Meal("DINNER", 24));

    private RecipeBook() {}

    /** Comida y cena salen siempre; desayuno y merienda, solo si hay algo planificado. */
    public static List<TodayMeal> todayMeals(List<MenuItemDto> menu, List<RecipeDto> recipes, LocalDateTime now) {
        String today = now.toLocalDate().toString();
        List<MenuItemDto> planned = menu.stream()
                .filter(i -> !i.deleted() && i.plannedDate() != null && i.plannedDate().startsWith(today)).toList();
        String current = MEALS_OF_THE_DAY.stream()
                .filter(m -> now.getHour() < m.until() && planned.stream().anyMatch(i -> m.type().equalsIgnoreCase(i.mealType())))
                .map(Meal::type).findFirst().orElse(null);
        List<TodayMeal> meals = new ArrayList<>();
        for (Meal meal : MEALS_OF_THE_DAY) {
            List<MenuItemDto> dishes = planned.stream().filter(i -> meal.type().equalsIgnoreCase(i.mealType())).toList();
            String label = UserText.meal(meal.type());
            for (MenuItemDto dish : dishes) {
                RecipeDto recipe = recipeOf(dish, recipes);
                meals.add(new TodayMeal(label, dishTitle(dish, recipes), recipe == null ? null : totalTime(recipe), recipe,
                        meal.type().equals(current)));
            }
            if (dishes.isEmpty() && (meal.type().equals("LUNCH") || meal.type().equals("DINNER"))) {
                meals.add(new TodayMeal(label, null, null, null, false));
            }
        }
        return meals;
    }

    private static RecipeDto recipeOf(MenuItemDto dish, List<RecipeDto> recipes) {
        return recipes.stream().filter(r -> Objects.equals(r.id(), dish.recipeId())).findFirst().orElse(null);
    }

    /** El título vivo de la receta; si ya no existe, el que se guardó al planificar. */
    public static String dishTitle(MenuItemDto dish, List<RecipeDto> recipes) {
        RecipeDto recipe = recipeOf(dish, recipes);
        if (recipe != null) return recipe.title();
        if (dish.recipeTitle() != null && !dish.recipeTitle().isBlank()) return dish.recipeTitle();
        return dish.note() != null && !dish.note().isBlank() ? dish.note() : UserText.meal(dish.mealType());
    }

    /** Lo que caduca en los próximos dos días. Lo ya caducado no se propone para cocinar. */
    public static List<UseSoon> useSoon(List<StockItemDto> stock, LocalDate today) {
        record Lot(String name, long days) {}
        return stock.stream()
                .filter(i -> !i.deleted() && RecipeKitchen.daysToExpiry(i.expiresAt(), today) != null)
                .map(i -> new Lot(i.name(), RecipeKitchen.daysToExpiry(i.expiresAt(), today)))
                .filter(lot -> lot.days() >= 0 && lot.days() <= 2)
                .sorted(Comparator.comparingLong(Lot::days))
                .map(lot -> new UseSoon(lot.name(), lot.days() == 0 ? "hoy" : lot.days() == 1 ? "mañana" : "en 2 días"))
                .toList();
    }

    private static int minutesOrMax(RecipeDto recipe) {
        int total = totalMinutes(recipe);
        return total > 0 ? total : Integer.MAX_VALUE;
    }

    private static int totalMinutes(RecipeDto recipe) {
        return Objects.requireNonNullElse(recipe.prepMinutes(), 0) + Objects.requireNonNullElse(recipe.cookMinutes(), 0);
    }

    /** «1 h 10», o null si no se ha dicho cuánto tarda. */
    public static String totalTime(RecipeDto recipe) {
        int total = totalMinutes(recipe);
        return total > 0 ? RecipeKitchen.minutesLabel(total) : null;
    }
}
