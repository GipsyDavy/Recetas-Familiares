package org.gipsybuho.recetasfamiliares.ui;

import javafx.geometry.Insets;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import org.gipsybuho.recetasfamiliares.ui.state.Section;
import org.gipsybuho.recetasfamiliares.ui.state.Unseen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Las pantallas de un apartado, cuando tiene varias. */
final class SectionTabs extends HBox {
    private static final Map<String, String> TITLES = Map.of(
            "menu", "Menú", "shopping", "Compra",
            "chat", "Chat", "conversations", "Privados", "notes", "Notas", "members", "Miembros");

    private final Consumer<String> onOpen;
    private final Map<String, ToggleButton> tabs = new HashMap<>();

    SectionTabs(Consumer<String> onOpen) {
        this.onOpen = onOpen;
        getStyleClass().add("section-tabs");
        setPadding(new Insets(12, 22, 12, 22));
        managedProperty().bind(visibleProperty());
        setVisible(false);
    }

    void show(String view) {
        List<String> views = Section.of(view).views();
        setVisible(views.size() > 1);
        if (!isVisible()) {
            return;
        }
        if (!tabs.containsKey(view)) {
            build(views);
        }
        tabs.get(view).setSelected(true);
    }

    void show(Unseen unseen) {
        tabs.forEach((view, tab) -> {
            String mark = unseen.mark(view);
            tab.setText(mark.isEmpty() ? TITLES.get(view) : TITLES.get(view) + "  " + mark);
            tab.setAccessibleText(unseen.spoken(view, TITLES.get(view)));
        });
    }

    private void build(List<String> views) {
        tabs.clear();
        ToggleGroup group = new ToggleGroup();
        for (int i = 0; i < views.size(); i++) {
            String view = views.get(i);
            ToggleButton tab = new ToggleButton();
            tab.setToggleGroup(group);
            tab.getStyleClass().setAll("segment",
                    i == 0 ? "segment-first" : i == views.size() - 1 ? "segment-last" : "segment-middle");
            tab.setMinWidth(116);
            tab.setOnAction(e -> onOpen.accept(view)); // al abrirla, show la deja elegida
            tabs.put(view, tab);
        }
        getChildren().setAll(views.stream().map(tabs::get).toList());
    }
}
