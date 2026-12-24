package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeIngredientDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Sugerencias de la lista de la compra con datos de la familia activa. Misma regla que
 * Android ({@code ShoppingSuggestions.kt}): historial de listas > despensa > recetas.
 */
public final class ShoppingSuggestions {

    /** Orden de prioridad de las fuentes. */
    public enum Source { HISTORY, STOCK, RECIPE }

    public record ShoppingSuggestion(String name, Double quantity, String unit, String note,
                                     Source source, int timesUsed, String lastUsedAt) {}

    private static final Pattern DIACRITICS = Pattern.compile("\\p{Mn}+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private ShoppingSuggestions() {}

    public static String normalize(String name) {
        String noMarks = DIACRITICS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("");
        return SPACES.matcher(noMarks.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    public static List<ShoppingSuggestion> catalog(List<ShoppingListItemDto> history,
                                                   List<StockItemDto> stock,
                                                   List<RecipeIngredientDto> ingredients,
                                                   String excludeListId) {
        Map<String, ShoppingSuggestion> byKey = new LinkedHashMap<>();

        Map<String, List<ShoppingListItemDto>> groups = history.stream()
                .filter(i -> !i.deleted() && !Objects.equals(i.shoppingListId(), excludeListId))
                .filter(i -> !normalize(i.name()).isEmpty())
                .collect(Collectors.groupingBy(i -> normalize(i.name()), LinkedHashMap::new, Collectors.toList()));
        groups.forEach((key, items) -> {
            ShoppingListItemDto latest = items.stream()
                    .max(Comparator.comparing(i -> Objects.requireNonNullElse(i.updatedAt(), "")))
                    .orElseThrow();
            byKey.put(key, new ShoppingSuggestion(display(latest.name()), latest.quantity(), latest.unit(),
                    latest.note(), Source.HISTORY, items.size(), latest.updatedAt()));
        });

        stock.stream().filter(s -> !s.deleted()).forEach(s -> addNameOnly(byKey, s.name(), Source.STOCK));
        ingredients.stream().filter(i -> !i.deleted()).forEach(i -> addNameOnly(byKey, i.name(), Source.RECIPE));

        return byKey.values().stream()
                .sorted(Comparator.comparingInt(ShoppingSuggestion::timesUsed).reversed()
                        .thenComparing((ShoppingSuggestion s) -> Objects.requireNonNullElse(s.lastUsedAt(), ""),
                                Comparator.reverseOrder())
                        .thenComparingInt(s -> s.source().ordinal())
                        .thenComparing(s -> normalize(s.name())))
                .toList();
    }

    public static List<ShoppingSuggestion> matching(List<ShoppingSuggestion> catalog, String query,
                                                    Set<String> alreadyInList, int limit) {
        String q = normalize(query == null ? "" : query);
        if (q.isEmpty()) return List.of();
        return catalog.stream()
                .filter(s -> !alreadyInList.contains(normalize(s.name())))
                .filter(s -> {
                    String n = normalize(s.name());
                    return n.startsWith(q) || n.contains(" " + q);
                })
                .limit(limit)
                .toList();
    }

    public static List<ShoppingSuggestion> habituales(List<ShoppingSuggestion> catalog,
                                                      Set<String> alreadyInList, int limit) {
        return catalog.stream()
                .filter(s -> s.source() == Source.HISTORY && !alreadyInList.contains(normalize(s.name())))
                .limit(limit)
                .toList();
    }

    private static final java.time.format.DateTimeFormatter DAY_MONTH =
            java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es"));

    /** Nombre propuesto para una lista nueva: «Compra del 17 de diciembre». */
    public static String defaultListName(java.time.LocalDate date) {
        return "Compra del " + DAY_MONTH.format(date);
    }

    /** «Menú del 21 al 27 de diciembre», o con los dos meses si la semana los cruza. */
    public static String menuListName(java.time.LocalDate monday) {
        java.time.LocalDate sunday = monday.plusDays(6);
        String start = monday.getMonth() == sunday.getMonth() ? String.valueOf(monday.getDayOfMonth()) : DAY_MONTH.format(monday);
        return "Menú del " + start + " al " + DAY_MONTH.format(sunday);
    }

    /** La lista que ya se hizo desde el menú de esa semana, si la hay. */
    public static java.util.Optional<ShoppingListDto> listOfWeek(List<ShoppingListDto> lists, java.time.LocalDate monday) {
        return lists.stream()
                .filter(l -> monday.toString().equals(l.plannedFrom()) && monday.plusDays(6).toString().equals(l.plannedTo()))
                .findFirst();
    }

    /** Cantidad escrita a mano: vacío es sin cantidad; acepta «1,5» y «1.5». */
    public static Double parseQuantity(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            double value = Double.parseDouble(text.strip().replace(',', '.'));
            if (Double.isFinite(value) && value >= 0) return value;
        } catch (NumberFormatException ignored) {
            // cae al aviso de abajo
        }
        throw new IllegalArgumentException("La cantidad debe ser un número, por ejemplo 1,5");
    }

    private static void addNameOnly(Map<String, ShoppingSuggestion> byKey, String name, Source source) {
        if (name == null) return;
        String key = normalize(name);
        if (key.isEmpty() || byKey.containsKey(key)) return;
        byKey.put(key, new ShoppingSuggestion(display(name), null, null, null, source, 0, null));
    }

    private static String display(String name) {
        return SPACES.matcher(name).replaceAll(" ").trim();
    }
}
