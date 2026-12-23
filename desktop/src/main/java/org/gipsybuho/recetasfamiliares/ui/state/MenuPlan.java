package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Qué se come cada día, listo para escribirlo en la pizarra. */
public final class MenuPlan {

    private static final Locale SPANISH = Locale.forLanguageTag("es");
    private static final DateTimeFormatter DAY_AND_MONTH = DateTimeFormatter.ofPattern("d 'de' MMMM", SPANISH);

    /** Una comida de un día. */
    public record Slot(LocalDate day, String meal) {}

    private MenuPlan() {}

    /** Una comida puede llevar varios platos: salen todos, en el orden en que llegan. */
    public static Map<Slot, List<MenuItemDto>> bySlot(List<MenuItemDto> items) {
        Map<Slot, List<MenuItemDto>> plan = new HashMap<>();
        for (MenuItemDto item : items) {
            if (item.deleted() || item.plannedDate() == null || item.mealType() == null) continue;
            try {
                plan.computeIfAbsent(new Slot(LocalDate.parse(item.plannedDate()), item.mealType()), s -> new ArrayList<>()).add(item);
            } catch (DateTimeParseException ignored) {
                // Una fecha ilegible no tiene sitio en el calendario
            }
        }
        return plan;
    }

    /** «14 – 20 de diciembre»; si la semana cambia de mes, se dicen los dos. */
    public static String weekLabel(LocalDate monday) {
        LocalDate sunday = monday.plusDays(6);
        String from = monday.getMonth() == sunday.getMonth() ? String.valueOf(monday.getDayOfMonth()) : monday.format(DAY_AND_MONTH);
        return from + " – " + sunday.format(DAY_AND_MONTH);
    }

    public static String monthLabel(YearMonth month) {
        String text = month.format(DateTimeFormatter.ofPattern("MMMM 'de' yyyy", SPANISH));
        return text.substring(0, 1).toUpperCase(SPANISH) + text.substring(1);
    }

    /** Los lunes de las semanas que tocan el mes: entre cuatro y seis. */
    public static List<LocalDate> mondaysOf(YearMonth month) {
        LocalDate first = month.atDay(1).with(DayOfWeek.MONDAY);
        return first.datesUntil(month.atEndOfMonth().plusDays(1), java.time.Period.ofWeeks(1)).toList();
    }
}
