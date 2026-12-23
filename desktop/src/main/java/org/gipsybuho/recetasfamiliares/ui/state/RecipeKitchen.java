package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Cuentas del detalle de receta: cantidades por raciones y qué hay en casa. Misma regla que Android ({@code RecipeKitchen.kt}). */
public final class RecipeKitchen {

    public enum Pantry {
        HOME(null), LOW("queda poco"), EXPIRED("caducado"), MISSING("falta");

        public final String note;

        Pantry(String note) {
            this.note = note;
        }
    }

    private static final Map<String, String> FRACTIONS = Map.of("0.25", "¼", "0.5", "½", "0.75", "¾");
    private static final Set<String> COUNT_UNITS = Set.of("ud", "uds", "ud.", "uds.", "unidad", "unidades");
    private static final Locale SPANISH = Locale.forLanguageTag("es");

    private RecipeKitchen() {}

    public static Double scaled(Double quantity, Integer from, Integer to) {
        return quantity == null || from == null || to == null || from <= 0 ? quantity : (Double) (quantity * to / from);
    }

    /** «½», «1½ l», «66,67 g». Lo que se cuenta por piezas va sin unidad, como en un recetario. */
    public static String quantityLabel(Double quantity, String unit) {
        String shown = unit == null ? "" : unit.strip();
        if (quantity != null && COUNT_UNITS.contains(shown.toLowerCase(SPANISH))) shown = "";
        return Stream.of(quantity == null ? "" : numberLabel(quantity), shown).filter(s -> !s.isEmpty()).collect(Collectors.joining(" "));
    }

    private static String numberLabel(double quantity) {
        BigDecimal rounded = BigDecimal.valueOf(quantity).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        if (rounded.signum() == 0 && quantity > 0) return "<0,01";
        BigInteger whole = rounded.toBigInteger();
        String fraction = FRACTIONS.get(rounded.subtract(new BigDecimal(whole)).stripTrailingZeros().toPlainString());
        if (fraction == null) return rounded.toPlainString().replace('.', ',');
        return whole.signum() == 0 ? fraction : whole + fraction;
    }

    /** Solo compara cantidades cuando la unidad es la misma: con unidades distintas basta con que haya. */
    public static Pantry pantry(String name, Double quantity, String unit, List<StockItemDto> stock, LocalDate today) {
        String wanted = normalized(name);
        List<StockItemDto> found = stock.stream()
                .filter(i -> !i.deleted() && normalized(i.name()).equals(wanted) && (i.quantity() == null || i.quantity() > 0)).toList();
        List<StockItemDto> usable = found.stream().filter(i -> !expired(i, today)).toList();
        if (usable.isEmpty()) return found.isEmpty() ? Pantry.MISSING : Pantry.EXPIRED;
        boolean comparable = quantity != null && usable.stream()
                .allMatch(i -> i.quantity() != null && normalized(i.unit()).equals(normalized(unit)));
        boolean notEnough = comparable && usable.stream().mapToDouble(StockItemDto::quantity).sum() < quantity;
        boolean runningLow = usable.stream()
                .allMatch(i -> i.quantity() != null && i.lowStockThreshold() != null && i.quantity() <= i.lowStockThreshold());
        return notEnough || runningLow ? Pantry.LOW : Pantry.HOME;
    }

    private static String normalized(String text) {
        return text == null ? "" : ShoppingSuggestions.normalize(text);
    }

    private static boolean expired(StockItemDto item, LocalDate today) {
        Long days = daysToExpiry(item.expiresAt(), today);
        return days != null && days < 0;
    }

    public static Long daysToExpiry(String expiresAt, LocalDate today) {
        LocalDate day = day(expiresAt);
        return day == null ? null : (Long) ChronoUnit.DAYS.between(today, day);
    }

    /** «Caducado», «Caduca mañana», «Caduca en 5 días», «Caduca el 11 de julio». El año, solo si es otro. */
    public static String expiryLabel(String expiresAt, LocalDate today) {
        Long days = daysToExpiry(expiresAt, today);
        if (days == null) return null;
        if (days < 0) return "Caducado";
        if (days == 0) return "Caduca hoy";
        if (days == 1) return "Caduca mañana";
        return days <= 7 ? "Caduca en " + days + " días" : "Caduca el " + dayLabel(expiresAt, today);
    }

    /** «hoy», «ayer», «11 de julio» y, si es de otro año, «11 de julio de 2025». */
    public static String dayLabel(String date, LocalDate today) {
        LocalDate day = day(date);
        if (day == null) return null;
        if (day.equals(today)) return "hoy";
        if (day.equals(today.minusDays(1))) return "ayer";
        return day.format(DateTimeFormatter.ofPattern(day.getYear() == today.getYear() ? "d 'de' MMMM" : "d 'de' MMMM 'de' yyyy", SPANISH));
    }

    private static LocalDate day(String date) {
        if (date == null || date.length() < 10) return null;
        try {
            return LocalDate.parse(date.substring(0, 10));
        } catch (DateTimeException notADate) {
            return null;
        }
    }

    public static String minutesLabel(int minutes) {
        if (minutes < 60) return minutes + " min";
        return minutes % 60 == 0 ? minutes / 60 + " h" : minutes / 60 + " h " + minutes % 60;
    }
}
