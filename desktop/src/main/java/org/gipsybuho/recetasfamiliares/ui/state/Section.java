package org.gipsybuho.recetasfamiliares.ui.state;

import java.util.List;

/** Los cinco destinos del menú lateral. Los que reúnen varias pantallas las enseñan en pestañas. */
public enum Section {
    RECIPES("Recetas", "recipes"),
    PLAN("Planificar", "menu", "shopping"),
    PANTRY("Despensa", "stock"),
    FAMILY("Familia", "chat", "conversations", "notes", "members"),
    PROFILE("Perfil", "settings");

    private final String title;
    private final List<String> views;

    Section(String title, String... views) {
        this.title = title;
        this.views = List.of(views);
    }

    public String title() {
        return title;
    }

    public List<String> views() {
        return views;
    }

    public static Section of(String view) {
        for (Section section : values()) {
            if (section.views.contains(view)) {
                return section;
            }
        }
        throw new IllegalArgumentException("Pantalla sin apartado: " + view);
    }
}
