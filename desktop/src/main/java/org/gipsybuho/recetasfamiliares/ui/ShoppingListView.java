package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions.ShoppingSuggestion;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.stage.FileChooser;

public class ShoppingListView extends VBox {

    private static final String ITEM_NOT_SAVED_OFFLINE = "No hay conexión; el producto no se ha guardado. Prueba de nuevo.";
    private static final int HISTORY_LISTS = 10;
    private static final String FORBIDDEN = "Solo quien administra la familia puede cambiar las listas de la compra.";
    private static final String LIST_NOT_SAVED_OFFLINE = "No hay conexión; la lista no se ha guardado. Prueba de nuevo.";
    private static final String NOT_SAVED = "No se ha podido guardar. Prueba de nuevo.";

    /** Producto a añadir: escrito a mano o elegido de las sugerencias. */
    private record NewItem(String name, Double quantity, String unit, String note) {}

    private final AppContext context;
    private final Runnable onSync;
    private final Label statusLabel = new Label();
    private final ListView<SyncDtos.ShoppingDtos.ShoppingListDto> listView = new ListView<>();

    public ShoppingListView(AppContext context, Runnable onSync) {
        this.context = context;
        this.onSync = onSync;
        build();
    }

    // ── Build ──────────────────────────────────────────────────────────────────

    private void build() {
        getStyleClass().add("stock-view");
        setSpacing(0);
        setPadding(new Insets(24));

        Label header = new Label("Lista de la compra");
        header.getStyleClass().add("view-header");

        Button refreshBtn = new Button("Actualizar");
        refreshBtn.getStyleClass().add("action-button-secondary");
        refreshBtn.setOnAction(e -> onSync.run());

        Button exportBtn = new Button("💾  Exportar");
        exportBtn.getStyleClass().add("action-button-secondary");
        exportBtn.setOnAction(e -> exportToFile());

        Button newBtn = new Button("Nueva lista");
        newBtn.getStyleClass().add("action-button-primary");
        newBtn.setOnAction(e -> createList());

        Button renameBtn = new Button("Renombrar");
        renameBtn.getStyleClass().add("action-button-secondary");
        renameBtn.disableProperty().bind(listView.getSelectionModel().selectedItemProperty().isNull());
        renameBtn.setOnAction(e -> renameSelected());

        Button deleteBtn = new Button("Borrar");
        deleteBtn.getStyleClass().add("action-button-secondary");
        deleteBtn.disableProperty().bind(listView.getSelectionModel().selectedItemProperty().isNull());
        deleteBtn.setOnAction(e -> deleteSelected());

        HBox toolbar = new HBox(12, newBtn, renameBtn, deleteBtn, refreshBtn, exportBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8, 0, 16, 0));

        listView.getStyleClass().add("shopping-list");
        listView.setPlaceholder(buildEmptyState(
                "🛒",
                "Sin listas de la compra",
                "Pulsa «Nueva lista» y apunta lo que necesitas comprar"
        ));
        listView.setCellFactory(lv -> new ShoppingListCell());
        listView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                var selected = listView.getSelectionModel().getSelectedItem();
                if (selected != null) openDetail(selected);
            }
        });
        VBox.setVgrow(listView, Priority.ALWAYS);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setPadding(new Insets(8, 0, 0, 0));

        getChildren().addAll(header, toolbar, listView, statusLabel);
    }

    // ── Refresh ────────────────────────────────────────────────────────────────

    public void refresh() {
        statusLabel.setText("Cargando...");
        long started = context.getShoppingListRepository().generation();
        Thread.ofVirtual().start(() -> {
            try {
                List<SyncDtos.ShoppingDtos.ShoppingListDto> lists =
                        context.getShoppingListRepository().loadAll();
                Platform.runLater(() -> {
                    if (stale(started)) return;
                    listView.getItems().setAll(lists);
                    statusLabel.setText(UserText.count(lists.size(), "lista", "listas"));
                });
            } catch (Exception ex) {
                Platform.runLater(() -> statusLabel.setText(loadErrorText(ex)));
            }
        });
    }

    // ── Lists: create, rename, delete ─────────────────────────────────────────

    private void createList() {
        String name = ShoppingSuggestions.defaultListName(LocalDate.now());
        statusLabel.setText("Creando lista...");
        ShoppingListRepository.Scope scope = context.getShoppingListRepository().scope();
        background(() -> context.getShoppingListRepository().createList(scope, name), created -> {
            listView.getItems().add(0, created);
            listView.getSelectionModel().select(created);
            statusLabel.setText("");
            // Tras arrancar, las cachés están vacías: sin esto una lista nueva no sugiere nada.
            boolean stockLoaded = stockLoaded();
            Thread.ofVirtual().start(() -> warmHistory(stockLoaded));
            showItemsDialog(created, List.of());
        }, ex -> statusLabel.setText(errorText(ex, LIST_NOT_SAVED_OFFLINE)));
    }

    private void renameSelected() {
        ShoppingListDto list = listView.getSelectionModel().getSelectedItem();
        if (list == null) return;
        TextInputDialog dialog = new TextInputDialog(list.name());
        dialog.setTitle("Renombrar lista");
        dialog.setHeaderText(null);
        dialog.setContentText("Nombre:");
        DialogStyler.apply(dialog);
        dialog.showAndWait().ifPresent(name -> background(
                () -> context.getShoppingListRepository().renameList(list, name),
                renamed -> {
                    int index = listView.getItems().indexOf(list);
                    if (index >= 0) listView.getItems().set(index, renamed);
                    statusLabel.setText("");
                },
                ex -> statusLabel.setText(errorText(ex, LIST_NOT_SAVED_OFFLINE))));
    }

    private void deleteSelected() {
        ShoppingListDto list = listView.getSelectionModel().getSelectedItem();
        if (list == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Se borra la lista con todos sus productos.",
                ButtonType.CANCEL, ButtonType.OK);
        confirm.setTitle("Borrar lista");
        confirm.setHeaderText("¿Borrar «" + list.name() + "»?");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.OK)).setText("Borrar");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        DialogStyler.apply(confirm);
        if (confirm.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return;
        background(() -> {
            context.getShoppingListRepository().deleteList(list.id());
            return list;
        }, deleted -> {
            listView.getItems().remove(deleted);
            statusLabel.setText("«" + deleted.name() + "» borrada");
        }, ex -> statusLabel.setText(errorText(ex, LIST_NOT_SAVED_OFFLINE)));
    }

    // ── Detail dialog ──────────────────────────────────────────────────────────

    private void openDetail(SyncDtos.ShoppingDtos.ShoppingListDto list) {
        statusLabel.setText("Cargando artículos...");
        long started = context.getShoppingListRepository().generation();
        boolean stockLoaded = stockLoaded();
        Thread.ofVirtual().start(() -> {
            try {
                List<SyncDtos.ShoppingDtos.ShoppingListItemDto> items =
                        context.getShoppingListRepository().loadItems(list.id());
                Platform.runLater(() -> {
                    if (stale(started)) return;
                    statusLabel.setText("");
                    showItemsDialog(list, items);
                });
                warmHistory(stockLoaded);
            } catch (Exception ex) {
                Platform.runLater(() -> statusLabel.setText(loadErrorText(ex)));
            }
        });
    }

    /** Solo en el hilo de JavaFX: la caché es una lista observable enlazada a la interfaz. */
    private boolean stockLoaded() {
        return !context.getStockRepository().getCache().getItems().isEmpty();
    }

    /**
     * Trae los productos de las listas recientes y, si aún no está cargada, la despensa para las
     * sugerencias. Si falla, siguen saliendo del resto de fuentes: no hay nada que avisar.
     */
    private void warmHistory(boolean stockLoaded) {
        long started = context.getShoppingListRepository().generation();
        try {
            context.getShoppingListRepository().loadHistory(HISTORY_LISTS);
        } catch (Exception ignored) {
            // Sin historial reciente las sugerencias usan el resto de fuentes
        }
        if (stockLoaded) return;
        try {
            var stock = context.getStockRepository().load();
            Platform.runLater(() -> {
                var cache = context.getStockRepository().getCache();
                if (stale(started) || !cache.getItems().isEmpty()) return;
                cache.replaceAll(stock.stream().filter(i -> !i.deleted()).toList());
            });
        } catch (Exception ignored) {
            // Sin despensa las sugerencias usan el resto de fuentes
        }
    }

    private void showItemsDialog(
            SyncDtos.ShoppingDtos.ShoppingListDto list,
            List<SyncDtos.ShoppingDtos.ShoppingListItemDto> initialItems
    ) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle(list.name());
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox content = new VBox(6);
        content.setPadding(new Insets(16));
        content.setPrefWidth(460);

        // Mutable snapshot — refreshed when user checks/unchecks
        var itemsRef = new AtomicReference<>(initialItems);

        Label feedback = new Label();
        feedback.getStyleClass().add("status-label");
        feedback.setWrapText(true);
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        feedback.visibleProperty().bind(feedback.managedProperty());

        Runnable rebuild = () -> buildItemRows(content, itemsRef, list, feedback);

        TextField addField = new TextField();
        addField.setPromptText("Añadir producto");
        addField.setAccessibleText("Añadir producto");
        HBox.setHgrow(addField, Priority.ALWAYS);
        Button addBtn = new Button("Añadir");
        addBtn.getStyleClass().add("action-button-primary");
        Button habitualesBtn = new Button("Habituales");
        habitualesBtn.getStyleClass().add("action-button-secondary");
        habitualesBtn.setTooltip(tooltip("Productos que compras a menudo"));
        HBox addBar = new HBox(8, addField, addBtn, habitualesBtn);
        addBar.setAlignment(Pos.CENTER_LEFT);

        ContextMenu suggestions = new ContextMenu();
        addField.textProperty().addListener((obs, old, text) -> {
            List<ShoppingSuggestion> found = ShoppingSuggestions.matching(
                    catalog(list.id()), text, namesIn(itemsRef.get()), 8);
            if (found.isEmpty()) {
                suggestions.hide();
                return;
            }
            suggestions.getItems().setAll(found.stream().map(s -> {
                MenuItem option = new MenuItem(suggestionLabel(s));
                option.setOnAction(e -> addProducts(list, List.of(fromSuggestion(s)), itemsRef, feedback,
                        () -> { addField.clear(); rebuild.run(); }));
                return option;
            }).toList());
            if (!suggestions.isShowing()) suggestions.show(addField, Side.BOTTOM, 0, 0);
        });
        Runnable addTyped = () -> {
            String text = addField.getText();
            if (text == null || text.isBlank()) return;
            suggestions.hide();
            addProducts(list, List.of(new NewItem(text, null, null, null)), itemsRef, feedback,
                    () -> { addField.clear(); rebuild.run(); });
        };
        addField.setOnAction(e -> addTyped.run());
        addBtn.setOnAction(e -> addTyped.run());
        habitualesBtn.setOnAction(e -> chooseHabituales(list, itemsRef).ifPresent(picks ->
                addProducts(list, picks, itemsRef, feedback, rebuild)));

        rebuild.run();

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(400);
        VBox root = new VBox(10, addBar, feedback, scroll);
        root.setPadding(new Insets(16, 16, 0, 16));
        dialog.getDialogPane().setContent(root);
        DialogStyler.apply(dialog);
        Platform.runLater(addField::requestFocus);
        dialog.showAndWait();
    }

    private void buildItemRows(
            VBox content,
            AtomicReference<List<ShoppingListItemDto>> itemsRef,
            ShoppingListDto list,
            Label feedback
    ) {
        content.getChildren().clear();
        List<ShoppingListItemDto> items = itemsRef.get();
        if (items.isEmpty()) {
            Label empty = new Label("Lista vacía. Escribe arriba el primer producto.");
            empty.getStyleClass().add("empty-state-subtitle");
            content.getChildren().add(empty);
            return;
        }
        long pending = items.stream().filter(i -> !i.checked()).count();
        Label summary = new Label(pending + " pendiente" + (pending != 1 ? "s" : "") + " de " + items.size());
        summary.getStyleClass().add("recipe-meta");
        content.getChildren().add(summary);

        for (ShoppingListItemDto item : items) {
            CheckBox cb = new CheckBox();
            cb.setSelected(item.checked());
            cb.getStyleClass().add("shopping-item-checkbox");
            cb.setAccessibleText("Comprado: " + item.name());

            Label name = new Label(item.name());
            if (item.checked()) name.getStyleClass().add("shopping-item-checked");
            VBox text = new VBox(2, name);
            String detail = itemDetail(item);
            if (!detail.isEmpty()) {
                Label detailLabel = new Label(detail);
                detailLabel.getStyleClass().add("recipe-meta");
                detailLabel.setWrapText(true);
                text.getChildren().add(detailLabel);
            }
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMaxWidth(Double.MAX_VALUE);

            Button edit = iconButton("✎", "Editar producto");
            Button remove = iconButton("✕", "Quitar producto");
            HBox row = new HBox(8, cb, text, edit, remove);
            row.setAlignment(Pos.CENTER_LEFT);

            Runnable editItem = () -> editProduct(item, itemsRef, feedback, () -> buildItemRows(content, itemsRef, list, feedback));
            edit.setOnAction(e -> editItem.run());
            text.setOnMouseClicked(e -> { if (e.getClickCount() == 2) editItem.run(); });
            remove.setOnAction(e -> {
                remove.setDisable(true);
                background(() -> {
                    context.getShoppingListRepository().deleteItem(item);
                    return item;
                }, removed -> fadeOut(row, () -> {
                    itemsRef.set(itemsRef.get().stream().filter(i -> !i.id().equals(removed.id())).toList());
                    feedback.setText("«" + removed.name() + "» quitado");
                    buildItemRows(content, itemsRef, list, feedback);
                }), ex -> {
                    remove.setDisable(false);
                    feedback.setText(errorText(ex, ITEM_NOT_SAVED_OFFLINE));
                });
            });

            cb.setOnAction(e -> {
                cb.setDisable(true);
                // Leído en el hilo FX: el hilo de trabajo no toca controles JavaFX
                boolean checked = cb.isSelected();
                // Solo el PUT: lo que confirma el servidor se aplica aunque no haya recarga después
                background(() -> context.getShoppingListRepository().checkItem(item, checked), updated -> {
                    itemsRef.set(itemsRef.get().stream().map(i -> i.id().equals(updated.id()) ? updated : i).toList());
                    buildItemRows(content, itemsRef, list, feedback);
                }, ex -> {
                    cb.setSelected(!checked); // rollback
                    cb.setDisable(false);
                    feedback.setText(errorText(ex, ITEM_NOT_SAVED_OFFLINE));
                });
            });
            content.getChildren().add(row);
        }
    }

    // ── Products: add, edit, habituales ───────────────────────────────────────

    /** Añade en orden al final de la lista; si falla uno, se queda lo ya guardado y se avisa. */
    private void addProducts(ShoppingListDto list, List<NewItem> picks,
                             AtomicReference<List<ShoppingListItemDto>> itemsRef,
                             Label feedback, Runnable onDone) {
        if (picks.isEmpty()) return;
        int firstPosition = itemsRef.get().stream().mapToInt(ShoppingListItemDto::position).max().orElse(0) + 1;
        List<ShoppingListItemDto> created = new ArrayList<>();
        feedback.setText("Guardando...");
        background(() -> {
            int position = firstPosition;
            for (NewItem pick : picks) {
                created.add(context.getShoppingListRepository().addItem(
                        list.id(), position++, pick.name(), pick.quantity(), pick.unit(), pick.note()));
            }
            return created;
        }, all -> {
            appendItems(itemsRef, all);
            feedback.setText("");
            onDone.run();
        }, ex -> {
            if (!created.isEmpty()) {
                appendItems(itemsRef, List.copyOf(created));
                onDone.run();
            }
            feedback.setText(errorText(ex, ITEM_NOT_SAVED_OFFLINE));
        });
    }

    private static void appendItems(AtomicReference<List<ShoppingListItemDto>> itemsRef, List<ShoppingListItemDto> added) {
        List<ShoppingListItemDto> next = new ArrayList<>(itemsRef.get());
        added.stream().filter(java.util.Objects::nonNull).forEach(next::add);
        itemsRef.set(next);
    }

    private void editProduct(ShoppingListItemDto item, AtomicReference<List<ShoppingListItemDto>> itemsRef,
                             Label feedback, Runnable onDone) {
        editProduct(item, itemsRef, feedback, onDone, item.name(),
                item.quantity() == null ? "" : formatQuantity(item.quantity()),
                item.unit() == null ? "" : item.unit(), item.note() == null ? "" : item.note(), null);
    }

    /**
     * Valida dentro del diálogo, que no se cierra mientras haya un error; si falla al guardar,
     * se vuelve a abrir con lo escrito para no perderlo.
     */
    private void editProduct(ShoppingListItemDto item, AtomicReference<List<ShoppingListItemDto>> itemsRef,
                             Label feedback, Runnable onDone, String nameText, String quantityText,
                             String unitText, String noteText, String initialError) {
        TextField name = new TextField(nameText);
        TextField quantity = new TextField(quantityText);
        TextField unit = new TextField(unitText);
        TextField note = new TextField(noteText);
        Label error = new Label(initialError == null ? "" : initialError);
        error.getStyleClass().add("login-error");
        error.setWrapText(true);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
        quantity.setPromptText("Opcional, p. ej. 1,5");
        unit.setPromptText("Opcional, p. ej. kg");
        note.setPromptText("Opcional, p. ej. sin lactosa");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.addRow(0, new Label("Nombre"), name);
        grid.addRow(1, new Label("Cantidad"), quantity);
        grid.addRow(2, new Label("Unidad"), unit);
        grid.addRow(3, new Label("Observaciones"), note);
        grid.add(error, 0, 4, 2, 1);
        GridPane.setHgrow(name, Priority.ALWAYS);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Editar producto");
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).setText("Guardar");
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        dialog.getDialogPane().setContent(grid);
        DialogStyler.apply(dialog);
        AtomicReference<Double> parsed = new AtomicReference<>();
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                parsed.set(ShoppingSuggestions.parseQuantity(quantity.getText()));
                ShoppingListRepository.validateItemFields(name.getText(), parsed.get(), unit.getText(), note.getText());
            } catch (IllegalArgumentException ex) {
                error.setText(UserText.error(ex));
                event.consume();
            }
        });
        Platform.runLater(name::requestFocus);
        if (dialog.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return;

        feedback.setText("Guardando...");
        // Leídos en el hilo FX: el hilo de trabajo no toca controles JavaFX
        String nameValue = name.getText();
        String quantityValue = quantity.getText();
        String unitValue = unit.getText();
        String noteValue = note.getText();
        Double quantityParsed = parsed.get();
        background(() -> context.getShoppingListRepository().updateItem(
                item, nameValue, quantityParsed, unitValue, noteValue), updated -> {
            itemsRef.set(itemsRef.get().stream().map(i -> i.id().equals(updated.id()) ? updated : i).toList());
            feedback.setText("");
            onDone.run();
        }, ex -> {
            feedback.setText("");
            editProduct(item, itemsRef, feedback, onDone, nameValue, quantityValue,
                    unitValue, noteValue, errorText(ex, ITEM_NOT_SAVED_OFFLINE));
        });
    }

    private java.util.Optional<List<NewItem>> chooseHabituales(ShoppingListDto list,
                                                               AtomicReference<List<ShoppingListItemDto>> itemsRef) {
        List<ShoppingSuggestion> habituales = ShoppingSuggestions.habituales(
                catalog(list.id()), namesIn(itemsRef.get()), 20);
        VBox options = new VBox(8);
        options.setPadding(new Insets(16));
        options.setPrefWidth(380);
        List<CheckBox> boxes = new ArrayList<>();
        if (habituales.isEmpty()) {
            Label empty = new Label("Todavía no hay productos de listas anteriores. Aparecerán aquí cuando hayas usado alguna.");
            empty.setWrapText(true);
            empty.getStyleClass().add("empty-state-subtitle");
            options.getChildren().add(empty);
        }
        for (ShoppingSuggestion s : habituales) {
            CheckBox box = new CheckBox(suggestionLabel(s));
            box.setUserData(s);
            boxes.add(box);
            options.getChildren().add(box);
        }
        ScrollPane scroll = new ScrollPane(options);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Habituales");
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).setText("Añadir");
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        dialog.getDialogPane().setContent(scroll);
        DialogStyler.apply(dialog);
        if (dialog.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return java.util.Optional.empty();
        return java.util.Optional.of(boxes.stream().filter(CheckBox::isSelected)
                .map(b -> fromSuggestion((ShoppingSuggestion) b.getUserData())).toList());
    }

    private List<ShoppingSuggestion> catalog(String listId) {
        return ShoppingSuggestions.catalog(
                context.getShoppingListRepository().historyItems(),
                context.getStockRepository().getCache().getItems(),
                context.getRecipeRepository().getIngredientCache().getItems(),
                listId);
    }

    private static Set<String> namesIn(List<ShoppingListItemDto> items) {
        return items.stream().map(i -> ShoppingSuggestions.normalize(i.name())).collect(Collectors.toSet());
    }

    private static NewItem fromSuggestion(ShoppingSuggestion s) {
        return new NewItem(s.name(), s.quantity(), s.unit(), s.note());
    }

    private static String suggestionLabel(ShoppingSuggestion s) {
        String detail = detail(s.quantity(), s.unit(), s.note());
        return detail.isEmpty() ? s.name() : s.name() + " · " + detail;
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    /** Red en un Task en segundo plano; los callbacks vuelven al hilo de JavaFX. */
    /**
     * Las respuestas que llegan tras cambiar de familia o cerrar sesión se descartan: abrirían
     * el detalle o pintarían listas de la familia anterior.
     */
    private <T> void background(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        long started = context.getShoppingListRepository().generation();
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(e -> { if (!stale(started)) onSuccess.accept(task.getValue()); });
        task.setOnFailed(e -> { if (!stale(started)) onError.accept(task.getException()); });
        Thread.ofVirtual().start(task);
    }

    private boolean stale(long started) {
        return context.getShoppingListRepository().generation() != started;
    }

    /** Mensaje claro sin detalles técnicos: sin red, dato inválido o fallo genérico. */
    private static String errorText(Throwable ex, String offlineText) {
        if (ex instanceof IllegalArgumentException) return UserText.error(ex);
        if (ex instanceof ApiException api && api.getHttpStatus() == 0) return offlineText;
        if (ex instanceof ApiException api && api.getHttpStatus() == 403) return FORBIDDEN;
        return NOT_SAVED;
    }

    /** Al cargar no se ha escrito nada: el texto no puede hablar de guardar. */
    static String loadErrorText(Throwable ex) {
        return ex instanceof ApiException api && api.getHttpStatus() == 0
                ? "No hay conexión. Comprueba la red y prueba de nuevo."
                : "No se han podido cargar los datos. Prueba de nuevo.";
    }

    private static void fadeOut(Node node, Runnable then) {
        if (MotionPreferences.isReducedMotion()) {
            then.run();
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(150), node);
        fade.setToValue(0);
        fade.setOnFinished(e -> then.run());
        fade.play();
    }

    private static Button iconButton(String glyph, String description) {
        Button button = new Button(glyph);
        button.getStyleClass().add("action-button-secondary");
        button.setAccessibleText(description);
        button.setTooltip(tooltip(description));
        return button;
    }

    private static Tooltip tooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(400));
        return tooltip;
    }

    private static String itemDetail(ShoppingListItemDto item) {
        return detail(item.quantity(), item.unit(), item.note());
    }

    private static String detail(Double quantity, String unit, String note) {
        StringBuilder sb = new StringBuilder();
        if (quantity != null) sb.append(formatQuantity(quantity));
        if (unit != null && !unit.isBlank()) sb.append(sb.isEmpty() ? "" : " ").append(unit.strip());
        if (note != null && !note.isBlank()) sb.append(sb.isEmpty() ? "" : " · ").append(note.strip());
        return sb.toString();
    }

    private static String formatQuantity(double quantity) {
        return BigDecimal.valueOf(quantity).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private void exportToFile() {
        var selected = listView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            statusLabel.setText("Selecciona una lista para exportar.");
            return;
        }

        statusLabel.setText("Preparando exportación...");
        long started = context.getShoppingListRepository().generation();
        Thread.ofVirtual().start(() -> {
            try {
                List<SyncDtos.ShoppingDtos.ShoppingListItemDto> items =
                        context.getShoppingListRepository().loadItems(selected.id());
                Platform.runLater(() -> { if (!stale(started)) saveListToFile(selected, items); });
            } catch (Exception ex) {
                Platform.runLater(() -> statusLabel.setText(loadErrorText(ex)));
            }
        });
    }

    private void saveListToFile(
            SyncDtos.ShoppingDtos.ShoppingListDto list,
            List<SyncDtos.ShoppingDtos.ShoppingListItemDto> items
    ) {
        String text = buildExportText(list, items);
        String safeTitle = list.name().replaceAll("[\\\\/:*?\"<>|]", "_").trim();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar lista de la compra");
        chooser.setInitialFileName(safeTitle + ".txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texto plano", "*.txt"));
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) {
            statusLabel.setText("");
            return;
        }

        try {
            Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
            statusLabel.setText("Lista exportada: " + file.getName() + " ✓");
        } catch (Exception ex) {
            statusLabel.setText("No se ha podido exportar. " + UserText.error(ex));
        }
    }

    private String buildExportText(
            SyncDtos.ShoppingDtos.ShoppingListDto list,
            List<SyncDtos.ShoppingDtos.ShoppingListItemDto> items
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("🛒 ").append(list.name()).append("\n\n");
        for (var item : items) {
            sb.append(item.checked() ? "✅  " : "☐ ");
            sb.append(item.name());
            if (item.quantity() != null) sb.append(" ").append(item.quantity());
            if (item.unit() != null && !item.unit().isBlank()) sb.append(" ").append(item.unit());
            if (item.checked()) sb.append(" (marcado)");
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private Node buildEmptyState(String emoji, String title, String subtitle) {
        Label emojiLabel = new Label(emoji);
        emojiLabel.setStyle("-fx-font-size: 48px;");

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("empty-state-title");

        Label subtitleLabel = new Label(subtitle);
        subtitleLabel.getStyleClass().add("empty-state-subtitle");
        subtitleLabel.setWrapText(true);
        subtitleLabel.setMaxWidth(320);
        subtitleLabel.setAlignment(Pos.CENTER);

        VBox box = new VBox(12, emojiLabel, titleLabel, subtitleLabel);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(40));
        return box;
    }

    // ── Cell ───────────────────────────────────────────────────────────────────

    private static class ShoppingListCell extends ListCell<SyncDtos.ShoppingDtos.ShoppingListDto> {
        @Override
        protected void updateItem(SyncDtos.ShoppingDtos.ShoppingListDto item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
            } else {
                Label title = new Label(item.name());
                title.getStyleClass().add("recipe-title-small");
                String meta = item.completed() ? "Completada"
                        : (item.note() != null && !item.note().isBlank() ? item.note() : "");
                Label subtitle = new Label(meta);
                subtitle.getStyleClass().add("recipe-meta");
                VBox box = new VBox(2, title, subtitle);
                box.setPadding(new Insets(6, 8, 6, 8));
                setGraphic(box);
                setText(null);
            }
        }
    }
}
