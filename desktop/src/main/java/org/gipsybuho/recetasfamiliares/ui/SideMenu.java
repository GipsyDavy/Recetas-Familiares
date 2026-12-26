package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Shear;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.ui.state.Section;
import org.gipsybuho.recetasfamiliares.ui.state.SyncText;
import org.gipsybuho.recetasfamiliares.ui.state.Unseen;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** El menú lateral: la familia, la búsqueda, los cinco apartados y cuándo se sincronizó por última vez. */
final class SideMenu extends VBox {
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass NEWS = PseudoClass.getPseudoClass("news");
    private static final Map<Section, Pizarra.Icon> ICONS = Map.of(
            Section.RECIPES, Pizarra.Icon.BOOK,
            Section.PLAN, Pizarra.Icon.CALENDAR,
            Section.PANTRY, Pizarra.Icon.FRIDGE,
            Section.FAMILY, Pizarra.Icon.CHATS,
            Section.PROFILE, Pizarra.Icon.PERSON);

    private final Label familyName = new Label("Recetas Familiares");
    private final Label familySize = new Label();
    private final Button familyButton = new Button();
    private final StackPane brandArrow = Pizarra.icon(Pizarra.Icon.EXPAND, 20, "icon-side");
    private final Map<Section, Button> buttons = new EnumMap<>(Section.class);
    private final Map<Section, Label> marks = new EnumMap<>(Section.class);
    private final Button syncLine = new Button();
    private final Timeline clock = new Timeline(new KeyFrame(Duration.seconds(30), e -> showSyncAge()));
    private ContextMenu choices = new ContextMenu();
    private Section current;
    private Instant lastSync;
    private boolean syncing;

    SideMenu(TextField search, Instant lastSync, Consumer<Section> onOpen, Runnable onSync) {
        this.lastSync = lastSync;
        getStyleClass().add("sidebar");
        setPadding(new Insets(22, 14, 14, 14));
        setSpacing(4);

        getChildren().addAll(brand(), search);
        setMargin(search, new Insets(0, 0, 12, 0));
        for (Section section : Section.values()) {
            getChildren().add(destination(section, onOpen));
        }
        Region space = new Region();
        setVgrow(space, Priority.ALWAYS);

        syncLine.getStyleClass().add("sync-line");
        syncLine.setMaxWidth(Double.MAX_VALUE);
        syncLine.setWrapText(true);
        syncLine.setMinHeight(Region.USE_PREF_SIZE);
        syncLine.setOnAction(e -> onSync.run());
        syncLine.setTooltip(tooltip("Traer ahora los cambios de la familia"));
        getChildren().addAll(space, syncLine);
        showSyncAge();

        clock.setCycleCount(Animation.INDEFINITE);
        sceneProperty().subscribe(scene -> { // al cambiar de cuenta o de familia se monta otro menú
            if (scene == null) {
                clock.stop();
            } else {
                clock.play();
            }
        });
    }

    private StackPane brand() {
        familyName.getStyleClass().add("side-brand");
        familyName.setWrapText(true);
        familyName.setMaxHeight(70); // dos líneas; un nombre más largo se corta
        familySize.getStyleClass().add("side-brand-size");
        familySize.getTransforms().add(new Shear(-0.18, 0, 0, 12));
        familySize.managedProperty().bind(familySize.textProperty().isNotEmpty());
        VBox text = new VBox(familyName, familySize);
        HBox.setHgrow(text, Priority.ALWAYS);
        showArrow(false);
        HBox row = new HBox(4, text, brandArrow);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(2, 10, 6, 10));
        row.setMouseTransparent(true);

        familyButton.getStyleClass().add("side-family");
        familyButton.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        familyButton.setDisable(true);
        familyButton.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> familyName.getText() + (familySize.getText().isEmpty() ? "" : ", " + familySize.getText())
                        + (familyButton.isDisable() ? "" : ". Cambiar de familia"),
                familyName.textProperty(), familySize.textProperty(), familyButton.disableProperty()));
        StackPane brand = new StackPane(familyButton, row);
        setMargin(brand, new Insets(0, 0, 10, 0));
        return brand;
    }

    private StackPane destination(Section section, Consumer<Section> onOpen) {
        Button button = new Button(section.title(), Pizarra.icon(ICONS.get(section), 24, "icon-side"));
        button.setGraphicTextGap(12);
        button.getStyleClass().add("side-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(e -> onOpen.accept(section));
        buttons.put(section, button);

        Label mark = new Label();
        mark.getStyleClass().add("side-mark");
        mark.setMouseTransparent(true);
        mark.visibleProperty().bind(mark.textProperty().isNotEmpty());
        marks.put(section, mark);
        StackPane.setAlignment(mark, Pos.CENTER_RIGHT);
        StackPane.setMargin(mark, new Insets(0, 12, 0, 0));
        return new StackPane(button, mark);
    }

    void select(Section opened) {
        current = opened;
        for (Section section : Section.values()) {
            buttons.get(section).pseudoClassStateChanged(CURRENT, section == opened);
            marks.get(section).pseudoClassStateChanged(CURRENT, section == opened);
        }
    }

    void show(Unseen unseen) {
        for (Section section : Section.values()) {
            Label mark = marks.get(section);
            mark.setText(unseen.mark(section));
            mark.pseudoClassStateChanged(NEWS, Unseen.NEWS.equals(mark.getText()));
            buttons.get(section).setAccessibleText(
                    unseen.spoken(section) + (section == current ? ", apartado abierto" : ""));
        }
    }

    /** Con varias familias, el nombre abre la lista para cambiar de una a otra. Sin ninguna, no hay activa. */
    void showFamilies(List<FamilyDtos.FamilyResponse> families, FamilyDtos.FamilyResponse active,
            Consumer<FamilyDtos.FamilyResponse> onSwitch) {
        familyName.setText(active == null ? "Sin familia" : active.name());
        if (active == null) {
            familySize.setText("");
        }
        familyButton.setDisable(families.size() < 2);
        showArrow(families.size() > 1);
        choices.hide(); // si estaba abierto, ofrecía familias en las que quizá ya no se está
        choices = new ContextMenu();
        choices.getStyleClass().add("recetas-context-menu");
        for (FamilyDtos.FamilyResponse family : families) {
            CheckMenuItem choice = new CheckMenuItem(family.name());
            choice.setMnemonicParsing(false);
            choice.setSelected(family.id().equals(active.id()));
            choice.setOnAction(e -> {
                choice.setSelected(family.id().equals(active.id()));
                onSwitch.accept(family);
            });
            choices.getItems().add(choice);
        }
        familyButton.setTooltip(tooltip("Cambiar de familia"));
        familyButton.setOnAction(e -> choices.show(familyButton, Side.BOTTOM, 0, 0));
    }

    void showMembers(long members) {
        familySize.setText(members == 1 ? "1 miembro" : members + " miembros");
    }

    private void showArrow(boolean visible) {
        brandArrow.setVisible(visible);
        brandArrow.setManaged(visible);
    }

    void syncStarted() {
        syncing = true;
        syncLine.setDisable(true);
        showSync("Sincronizando…", Pizarra.Icon.REFRESH);
    }

    void syncFinished(boolean ok) {
        syncing = false;
        syncLine.setDisable(false);
        if (ok) {
            lastSync = Instant.now();
            showSyncAge();
        } else {
            showSync("No se ha podido sincronizar", Pizarra.Icon.CLOUD_OFF);
        }
    }

    private void showSyncAge() {
        if (syncing || Pizarra.Icon.CLOUD_OFF == syncLine.getUserData()) {
            return;
        }
        java.time.Duration elapsed = lastSync == null ? null : java.time.Duration.between(lastSync, Instant.now());
        showSync(SyncText.since(elapsed), elapsed == null ? Pizarra.Icon.REFRESH : Pizarra.Icon.CLOUD_DONE);
    }

    private void showSync(String text, Pizarra.Icon icon) {
        syncLine.setText(text);
        if (icon != syncLine.getUserData()) {
            syncLine.setUserData(icon);
            syncLine.setGraphic(Pizarra.icon(icon, 19, "icon-sync"));
        }
    }

    private static Tooltip tooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(400));
        return tooltip;
    }
}
