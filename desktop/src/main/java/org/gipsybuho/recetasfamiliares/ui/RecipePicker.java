package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.Filters;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Elegir una receta de todo el recetario, buscando por su nombre. */
final class RecipePicker {

    private static final int PAGE_SIZE = 100;

    private RecipePicker() {}

    static Optional<RecipeDto> choose(AppContext context, String heading) {
        ObservableList<RecipeDto> recipes = context.getRecipeRepository().getCache().getItems();
        ObservableList<RecipeDto> shown = FXCollections.observableArrayList();
        ListView<RecipeDto> list = new ListView<>(shown);
        list.getStyleClass().add("picker-list");
        list.setCellFactory(view -> new Row());
        list.setPrefSize(440, 340);
        Label empty = new Label("Cargando recetas…");
        empty.getStyleClass().add("recipe-meta");
        empty.setWrapText(true);
        empty.setPadding(new Insets(16));
        list.setPlaceholder(empty);

        TextField search = new TextField();
        search.setPromptText("Buscar receta");
        search.getStyleClass().add("search-field");
        Runnable filter = () -> {
            RecipeDto chosen = list.getSelectionModel().getSelectedItem();
            shown.setAll(new Filters(search.getText(), false, null, false, RecipeBook.Order.NAME).apply(recipes, Set.of()));
            int kept = -1;
            for (int i = 0; chosen != null && i < shown.size(); i++) if (shown.get(i).id().equals(chosen.id())) kept = i;
            if (kept >= 0) list.getSelectionModel().select(kept);
            else if (!search.getText().isBlank() && !shown.isEmpty()) list.getSelectionModel().select(0);
            else list.getSelectionModel().clearSelection();
        };
        search.textProperty().addListener((obs, old, text) -> filter.run());
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !shown.isEmpty()) {
                list.requestFocus();
                if (list.getSelectionModel().isEmpty()) list.getSelectionModel().select(0);
                e.consume();
            }
        });
        ListChangeListener<RecipeDto> changes = change -> filter.run();

        ButtonType add = new ButtonType("Añadir al menú", ButtonBar.ButtonData.OK_DONE);
        Dialog<RecipeDto> dialog = new Dialog<>();
        dialog.setTitle("Elegir receta");
        dialog.setHeaderText(heading);
        dialog.setResizable(true);
        VBox.setVgrow(list, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(10, search, list));
        dialog.getDialogPane().getButtonTypes().setAll(add, ButtonType.CANCEL);
        DialogStyler.apply(dialog);
        Button addButton = (Button) dialog.getDialogPane().lookupButton(add);
        addButton.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !addButton.isDisabled()) addButton.fire();
        });
        dialog.setResultConverter(button -> button == add ? list.getSelectionModel().getSelectedItem() : null);
        dialog.setOnShown(e -> Platform.runLater(search::requestFocus));

        filter.run();
        recipes.addListener(changes);
        loadAll(context, message -> empty.setText(message));
        try {
            return dialog.showAndWait();
        } finally {
            recipes.removeListener(changes);
        }
    }

    /** Se enseña ya lo descargado y va entrando el resto: con más de una página, si no, faltarían recetas sin decirlo. */
    private static void loadAll(AppContext context, java.util.function.Consumer<String> whenEmpty) {
        String family = context.getSession().getFamilyId();
        Thread.ofVirtual().start(() -> {
            try {
                int pages = 1;
                for (int page = 0; page < pages; page++) {
                    var loaded = context.getRecipeRepository().loadPage(family, page, PAGE_SIZE);
                    pages = loaded.totalPages();
                    Platform.runLater(() -> {
                        if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                        context.getRecipeRepository().getCache().mergeById(loaded.items(), RecipeDto::id, RecipeDto::deleted);
                    });
                }
                Platform.runLater(() -> whenEmpty.accept("Ninguna receta con ese nombre."));
            } catch (Exception ex) {
                Platform.runLater(() -> whenEmpty.accept("No se han podido cargar todas las recetas. " + UserText.error(ex)));
            }
        });
    }

    private static final class Row extends ListCell<RecipeDto> {
        @Override
        protected void updateItem(RecipeDto recipe, boolean empty) {
            super.updateItem(recipe, empty);
            setText(null);
            setGraphic(empty || recipe == null ? null : row(recipe));
        }

        private static Node row(RecipeDto recipe) {
            Label title = new Label(recipe.title());
            title.getStyleClass().add("picker-title");
            Region space = new Region();
            HBox.setHgrow(space, Priority.ALWAYS);
            HBox row = new HBox(12, title, space);
            String time = RecipeBook.totalTime(recipe);
            if (time != null) {
                Label minutes = new Label(time);
                minutes.getStyleClass().add("recipe-meta");
                minutes.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(minutes);
            }
            return row;
        }
    }
}
