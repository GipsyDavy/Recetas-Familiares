package org.gipsybuho.recetasfamiliares.ui.state;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Lo pendiente de ver en cada pantalla: mensajes sin leer, que se cuentan, y novedades de la familia. */
public final class Unseen {
    /** La marca de «hay novedades», sin número. */
    public static final String NEWS = "●";
    private static final Map<String, String> ACTIVITY =
            Map.of("recipes", "RECIPE", "stock", "STOCK", "notes", "NOTE");

    private final Map<String, Integer> messages = new HashMap<>();
    private final Set<String> opened = new HashSet<>();
    private Set<String> atEntry = Set.of();
    private Set<String> activity = Set.of();

    public void setMessages(String view, int unread) {
        messages.put(view, unread);
    }

    /** Lo que había al entrar. Puede llegar tarde: lo que ya se ha abierto no cuenta. */
    public void setActivityAtEntry(Set<String> sections) {
        atEntry = Set.copyOf(sections);
    }

    public void opened(String view) {
        opened.add(view);
    }

    /** Lo que va llegando mientras la aplicación está abierta. */
    public void setActivity(Set<String> sections) {
        activity = Set.copyOf(sections);
    }

    public String mark(String view) {
        return mark(messages.getOrDefault(view, 0), hasNews(view));
    }

    public String mark(Section section) {
        return mark(count(section), hasNews(section));
    }

    /** Lo mismo con palabras, para el lector de pantalla. */
    public String spoken(Section section) {
        return spoken(section.title(), count(section), hasNews(section));
    }

    public String spoken(String view, String title) {
        return spoken(title, messages.getOrDefault(view, 0), hasNews(view));
    }

    private static String spoken(String title, int unread, boolean news) {
        if (unread > 0) {
            return title + ", " + unread + (unread == 1 ? " mensaje sin leer" : " mensajes sin leer");
        }
        return news ? title + ", hay novedades" : title;
    }

    private int count(Section section) {
        return section.views().stream().mapToInt(view -> messages.getOrDefault(view, 0)).sum();
    }

    private boolean hasNews(Section section) {
        return section.views().stream().anyMatch(this::hasNews);
    }

    private boolean hasNews(String view) {
        String section = ACTIVITY.get(view);
        return section != null
                && (activity.contains(section) || atEntry.contains(section) && !opened.contains(view));
    }

    private static String mark(int unread, boolean news) {
        return unread > 9 ? "9+" : unread > 0 ? String.valueOf(unread) : news ? NEWS : "";
    }
}
