package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** Qué se ve de la despensa y en qué orden. */
public final class Pantry {

    private static final int SOON_DAYS = 7;
    private static final Comparator<StockItemDto> BY_NAME = Comparator.comparing(item -> normalized(item.name()));
    private static final Comparator<StockItemDto> BY_EXPIRY =
            Comparator.comparing(StockItemDto::expiresAt, Comparator.nullsLast(Comparator.naturalOrder()));

    /** {@code byExpiry}: primero lo que caduca antes; lo que no caduca, al final. */
    public record Filters(String query, boolean byExpiry, boolean onlyLow) {

        public static final Filters NONE = new Filters("", false, false);

        public List<StockItemDto> apply(List<StockItemDto> items) {
            String wanted = normalized(query);
            return items.stream()
                    .filter(item -> !item.deleted() && normalized(item.name()).contains(wanted) && (!onlyLow || runningLow(item)))
                    .sorted(byExpiry ? BY_EXPIRY.thenComparing(BY_NAME) : BY_NAME)
                    .toList();
        }
    }

    private Pantry() {}

    /** La misma regla que Android: llegar al mínimo ya es quedar poco. */
    public static boolean runningLow(StockItemDto item) {
        return item.quantity() != null && item.lowStockThreshold() != null && item.quantity() <= item.lowStockThreshold();
    }

    /** Lo caducado y lo que caduca esta semana, lo más urgente primero. */
    public static List<StockItemDto> expiringSoon(List<StockItemDto> items, LocalDate today) {
        return items.stream()
                .filter(item -> !item.deleted() && RecipeKitchen.daysToExpiry(item.expiresAt(), today) != null
                        && RecipeKitchen.daysToExpiry(item.expiresAt(), today) <= SOON_DAYS)
                .sorted(BY_EXPIRY.thenComparing(BY_NAME))
                .toList();
    }

    private static String normalized(String text) {
        return text == null ? "" : ShoppingSuggestions.normalize(text);
    }
}
