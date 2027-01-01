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
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen;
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

/** Las listas a la izquierda y la abierta a la derecha, en una hoja de papel donde lo comprado se tacha con tiza. */
public class ShoppingListView extends HBox {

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
    private final StackPane sheetPane = new StackPane();
    private Sheet sheet;
    /** Mientras se recarga la lista de listas, la selección cambia sin que nadie haya elegido otra. */
    private boolean replacing;
    private long shownGeneration = -1;
    /** Con algo guardándose, lo que se cargó antes ya no vale: borraría de la vista lo recién apuntado. */
    private int saving;
    private int saved;

    /** La lista abierta: sus productos tal como los confirmó el servidor y cómo volver a pintarlos. */
    private record Sheet(ShoppingListDto list, AtomicReference<List<ShoppingListItemDto>> items, Label title, Runnable paint) {}

    public ShoppingListView(AppContext context, Runnable onSync) {
        this.context = context;
        this.onSync = onSync;
        build();
    }

    // ── Build ──────────────────────────────────────────────────────────────────

    private void build() {
        getStyleClass().add("stock-view");

        Label header = new Label("Compra");
        header.getStyleClass().add("book-title");
        header.setMinWidth(Region.USE_PREF_SIZE);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button refreshBtn = Pizarra.iconButton(Icon.REFRESH, "Traer los últimos cambios", onSync);
        Button newBtn = Pizarra.iconButton(Icon.PLUS, "Nueva lista", this::createList);
        newBtn.getStyleClass().add("icon-button-primary");
        HBox head = new HBox(6, header, space, refreshBtn, newBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        listView.getStyleClass().add("recipe-list");
        listView.setPlaceholder(new Region());
        listView.setCellFactory(lv -> new ShoppingListCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, list) -> {
            if (!replacing && list != null && !isOpen(list)) open(list, null);
        });
        VBox.setVgrow(listView, Priority.ALWAYS);
        VBox.setMargin(listView, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);

        VBox column = new VBox(12, head, statusLabel, listView);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        column.minWidthProperty().bind(widthProperty().multiply(0.34).map(w -> Math.clamp(w.doubleValue(), 290, 380)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        HBox.setHgrow(sheetPane, Priority.ALWAYS);
        sheetPane.setMinWidth(0);
        getChildren().addAll(column, sheetPane);
    }

    // ── Refresh ────────────────────────────────────────────────────────────────

    public void refresh() {
        statusLabel.setText("Cargando...");
        long started = context.getShoppingListRepository().generation();
        if (started != shownGeneration) { // otra familia u otra sesión: nada de lo anterior sigue a la vista
            shownGeneration = started;
            replaceLists(List.of());
            sheet = null;
            sheetPane.getChildren().clear();
        }
        Thread.ofVirtual().start(() -> {
            try {
                List<SyncDtos.ShoppingDtos.ShoppingListDto> lists =
                        context.getShoppingListRepository().loadAll();
                Platform.runLater(() -> {
                    if (stale(started)) return;
                    replaceLists(lists);
                    statusLabel.setText(UserText.count(lists.size(), "lista", "listas"));
                    openAfterRefresh();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> { if (!stale(started)) statusLabel.setText(loadErrorText(ex)); });
            }
        });
    }

    private void replaceLists(List<ShoppingListDto> lists) {
        replacing = true;
        listView.getItems().setAll(lists);
        replacing = false;
    }

    /** Sigue abierta la que había, puesta al día; si ya no existe, la primera. */
    private void openAfterRefresh() {
        ShoppingListDto same = sheet == null ? null
                : listView.getItems().stream().filter(this::isOpen).findFirst().orElse(null);
        if (same != null) {
            sheet.title().setText(same.name());
            select(same);
            reloadSheet();
        } else {
            openFirst();
        }
    }

    private void openFirst() {
        sheet = null;
        if (listView.getItems().isEmpty()) showNoLists();
        else open(listView.getItems().getFirst(), null);
    }

    private boolean isOpen(ShoppingListDto list) {
        return sheet != null && sheet.list().id().equals(list.id());
    }

    private void select(ShoppingListDto list) {
        replacing = true;
        listView.getSelectionModel().select(list);
        replacing = false;
    }

    // ── Lists: create, rename, delete ─────────────────────────────────────────

    private void createList() {
        String name = ShoppingSuggestions.defaultListName(LocalDate.now());
        statusLabel.setText("Creando lista...");
        ShoppingListRepository.Scope scope = context.getShoppingListRepository().scope();
        background(() -> context.getShoppingListRepository().createList(scope, name), created -> {
            replacing = true;
            listView.getItems().add(0, created);
            replacing = false;
            statusLabel.setText("");
            // Tras arrancar, las cachés están vacías: sin esto una lista nueva no sugiere nada.
            boolean stockLoaded = stockLoaded();
            Thread.ofVirtual().start(() -> warmHistory(stockLoaded));
            open(created, List.of());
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
        dialog.showAndWait().filter(name -> !name.isBlank()).ifPresent(name -> background(
                () -> context.getShoppingListRepository().renameList(list, name),
                renamed -> {
                    replacing = true;
                    listView.getItems().replaceAll(l -> l.id().equals(renamed.id()) ? renamed : l);
                    replacing = false;
                    if (isOpen(renamed)) {
                        sheet.title().setText(renamed.name());
                        select(renamed);
                    }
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
            boolean wasOpen = isOpen(deleted);
            replacing = true;
            listView.getItems().removeIf(l -> l.id().equals(deleted.id()));
            replacing = false;
            if (wasOpen) openFirst();
            statusLabel.setText("«" + deleted.name() + "» borrada");
        }, ex -> statusLabel.setText(errorText(ex, LIST_NOT_SAVED_OFFLINE)));
    }

    // ── La lista abierta ───────────────────────────────────────────────────────

    /** Abre una lista pedida desde otra pantalla. */
    void open(ShoppingListDto list) {
        open(list, null);
    }

    /** Con {@code known} a null los productos se piden al servidor. */
    private void open(ShoppingListDto list, List<ShoppingListItemDto> known) {
        sheet = buildSheet(list, known);
        select(list);
        if (known != null) return;
        boolean stockLoaded = stockLoaded();
        reloadSheet();
        Thread.ofVirtual().start(() -> warmHistory(stockLoaded));
    }

    private void reloadSheet() {
        Sheet asked = sheet;
        long started = context.getShoppingListRepository().generation();
        int savedBefore = saved;
        Thread.ofVirtual().start(() -> {
            try {
                List<ShoppingListItemDto> items = context.getShoppingListRepository().loadItems(asked.list().id());
                Platform.runLater(() -> {
                    if (stale(started) || sheet != asked) return;
                    if (asked.items().get() != null && (saving > 0 || saved != savedBefore)) return;
                    if (items.equals(asked.items().get())) return;
                    asked.items().set(items);
                    asked.paint().run();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (stale(started) || sheet != asked) return;
                    if (asked.items().get() == null) showLoadError(asked.list(), loadErrorText(ex));
                    else statusLabel.setText(loadErrorText(ex));
                });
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

    private Sheet buildSheet(ShoppingListDto list, List<ShoppingListItemDto> known) {
        VBox rows = new VBox();
        var itemsRef = new AtomicReference<>(known);

        Label title = new Label(list.name());
        title.getStyleClass().add("recipe-title");
        title.setWrapText(true);
        Label summary = new Label();
        summary.getStyleClass().add("recipe-meta");
        VBox name = new VBox(4, title, summary);
        HBox.setHgrow(name, Priority.ALWAYS);
        Button moreBtn = Pizarra.iconButton(Icon.MORE, "Más acciones", () -> { });
        moreBtn.getStyleClass().add("square-button");
        ContextMenu actions = listActions();
        moreBtn.setOnAction(e -> actions.show(moreBtn, Side.BOTTOM, 0, 4));
        HBox head = new HBox(16, name, moreBtn);

        Label feedback = new Label();
        feedback.getStyleClass().add("status-label");
        feedback.setWrapText(true);
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        feedback.visibleProperty().bind(feedback.managedProperty());

        Runnable rebuild = () -> buildItemRows(rows, itemsRef, list, feedback, summary);

        TextField addField = new TextField();
        addField.setPromptText("Añadir producto");
        addField.setAccessibleText("Añadir producto");
        addField.getStyleClass().add("search-field");
        HBox.setHgrow(addField, Priority.ALWAYS);
        Button addBtn = new Button("Añadir");
        addBtn.getStyleClass().add("action-button-primary");
        addBtn.setMinWidth(Region.USE_PREF_SIZE);
        Button habitualesBtn = new Button("Habituales");
        habitualesBtn.getStyleClass().add("text-button");
        habitualesBtn.setMinWidth(Region.USE_PREF_SIZE);
        habitualesBtn.setTooltip(tooltip("Productos que compras a menudo"));
        HBox addBar = new HBox(8, addField, addBtn, habitualesBtn);
        addBar.setAlignment(Pos.CENTER_LEFT);
        addBar.disableProperty().bind(summary.textProperty().isEmpty()); // hasta saber qué hay ya apuntado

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

        VBox page = new VBox(16, head, addBar, feedback, rows);
        page.getStyleClass().add("recipe-paper");
        page.setPadding(new Insets(28, 34, 28, 34));
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true); // la hoja llega hasta abajo aunque haya pocos productos
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("paper-scroll");
        sheetPane.getChildren().setAll(scroll);
        rebuild.run();
        return new Sheet(list, itemsRef, title, rebuild);
    }

    private ContextMenu listActions() {
        MenuItem rename = new MenuItem("Cambiar el nombre…");
        rename.setOnAction(e -> renameSelected());
        MenuItem export = new MenuItem("Guardar en un archivo de texto…");
        export.setOnAction(e -> exportToFile());
        MenuItem delete = new MenuItem("Borrar la lista…");
        delete.getStyleClass().add("danger-item");
        delete.setOnAction(e -> deleteSelected());
        ContextMenu menu = new ContextMenu(rename, export, new SeparatorMenuItem(), delete);
        DialogStyler.apply(menu);
        return menu;
    }

    private void showNoLists() {
        Label title = new Label("¿Qué falta en casa?");
        title.getStyleClass().add("board-dish");
        Label text = new Label("Crea una lista y apunta lo que necesitas. La ve toda la familia, y lo comprado se tacha para todos.");
        text.getStyleClass().add("board-text");
        text.setWrapText(true);
        VBox writing = new VBox(8, title, text);
        writing.setPadding(new Insets(24, 32, 28, 32));
        Button create = new Button("Nueva lista");
        create.getStyleClass().add("action-button-primary");
        create.setOnAction(e -> createList());
        showMessage(Pizarra.framedBoard(writing), create);
    }

    private void showLoadError(ShoppingListDto list, String message) {
        sheet = null;
        Label text = new Label(message);
        text.getStyleClass().add("recipe-cell-title");
        text.setWrapText(true);
        Button retry = new Button("Reintentar");
        retry.getStyleClass().add("action-button-primary");
        retry.setOnAction(e -> open(list, null));
        showMessage(text, retry);
    }

    private void showMessage(Region message, Button action) {
        message.setMaxWidth(560);
        VBox box = new VBox(20, message, action);
        box.setAlignment(Pos.TOP_CENTER);
        box.setPadding(new Insets(40, 34, 28, 34));
        sheetPane.getChildren().setAll(box);
    }

    private void buildItemRows(
            VBox rows,
            AtomicReference<List<ShoppingListItemDto>> itemsRef,
            ShoppingListDto list,
            Label feedback,
            Label summary
    ) {
        rows.getChildren().clear();
        List<ShoppingListItemDto> items = itemsRef.get();
        if (items == null) {
            rows.getChildren().add(note("Cargando productos…"));
            return;
        }
        long pending = items.stream().filter(i -> !i.checked()).count();
        summary.setText(items.isEmpty() ? "Sin productos todavía"
                : pending == 0 ? "Todo comprado"
                : UserText.count((int) pending, "producto pendiente", "productos pendientes") + " de " + items.size());
        if (items.isEmpty()) {
            rows.getChildren().add(note("Escribe arriba el primer producto."));
            return;
        }
        for (ShoppingListItemDto item : items) {
            rows.getChildren().add(itemRow(item, itemsRef, feedback, () -> buildItemRows(rows, itemsRef, list, feedback, summary), rows));
        }
    }

    private static Label note(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("recipe-meta");
        label.setWrapText(true);
        return label;
    }

    private Node itemRow(ShoppingListItemDto item, AtomicReference<List<ShoppingListItemDto>> itemsRef, Label feedback,
                         Runnable repaint, VBox rows) {
        Text name = new Text(item.name());
        name.getStyleClass().add("ingredient-item");
        TextFlow text = new TextFlow(name);
        boolean noted = item.note() != null && !item.note().isBlank();
        if (noted) {
            Text note = new Text(" · " + item.note().strip());
            note.getStyleClass().add("ingredient-note");
            text.getChildren().add(note);
        }
        text.setMinWidth(0);
        text.setMaxHeight(Region.USE_PREF_SIZE);
        text.setMouseTransparent(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        String amount = RecipeKitchen.quantityLabel(item.quantity(), item.unit());
        Label quantity = new Label(amount);
        quantity.getStyleClass().add("ingredient-quantity");
        quantity.setMinWidth(Region.USE_PREF_SIZE);
        quantity.setMouseTransparent(true);

        Button edit = Pizarra.iconButton(Icon.EDIT, "Editar " + item.name(), () -> editProduct(item, itemsRef, feedback, repaint));
        Button remove = Pizarra.iconButton(Icon.CLOSE, "Quitar " + item.name(), () -> { });
        HBox buttons = new HBox(edit, remove);
        buttons.setAlignment(Pos.CENTER);
        HBox line = new HBox(14, Pizarra.CheckRow.ring(), text, quantity, buttons);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPickOnBounds(false);

        Pizarra.CheckRow row = new Pizarra.CheckRow(line, item.checked(),
                "Comprado: " + item.name() + (amount.isEmpty() ? "" : ", " + amount) + (noted ? ", " + item.note().strip() : ""), 90);
        row.setUserData(item.id());
        remove.setOnAction(e -> {
            remove.setDisable(true);
            background(() -> {
                context.getShoppingListRepository().deleteItem(item);
                return item;
            }, removed -> fadeOut(row, () -> {
                itemsRef.set(itemsRef.get().stream().filter(i -> !i.id().equals(removed.id())).toList());
                feedback.setText("«" + removed.name() + "» quitado");
                repaint.run();
            }), ex -> {
                remove.setDisable(false);
                feedback.setText(errorText(ex, ITEM_NOT_SAVED_OFFLINE));
            });
        });
        row.check.setOnAction(e -> {
            // Leído en el hilo FX: el hilo de trabajo no toca controles JavaFX
            boolean checked = row.check.isSelected();
            boolean focused = row.getScene().getFocusOwner() == row.check;
            row.check.setDisable(true);
            // Solo el PUT: lo que confirma el servidor se aplica aunque no haya recarga después
            background(() -> context.getShoppingListRepository().checkItem(item, checked), updated -> {
                itemsRef.set(itemsRef.get().stream().map(i -> i.id().equals(updated.id()) ? updated : i).toList());
                feedback.setText("");
                repaint.run();
                if (focused) focusRow(rows, item.id()); // con el teclado se sigue por donde se iba
            }, ex -> {
                row.check.setSelected(!checked); // rollback
                row.check.setDisable(false);
                if (focused) row.check.requestFocus();
                feedback.setText(errorText(ex, ITEM_NOT_SAVED_OFFLINE));
            });
        });
        return row;
    }

    private static void focusRow(VBox rows, String itemId) {
        rows.getChildren().stream().filter(node -> itemId.equals(node.getUserData()))
                .findFirst().ifPresent(node -> ((Pizarra.CheckRow) node).check.requestFocus());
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

    /**
     * Guarda en segundo plano; lo que sigue vuelve al hilo de JavaFX. Las respuestas que llegan tras cambiar de familia o cerrar sesión se descartan: abrirían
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
        saving++;
        task.setOnSucceeded(e -> {
            saving--;
            saved++;
            if (!stale(started)) onSuccess.accept(task.getValue());
        });
        task.setOnFailed(e -> {
            saving--;
            saved++; // pudo guardarse una parte
            if (!stale(started)) onError.accept(task.getException());
        });
        Thread.ofVirtual().start(task);
    }

    private boolean stale(long started) {
        return context.getShoppingListRepository().generation() != started;
    }

    /** Mensaje claro sin detalles técnicos: sin red, dato inválido o fallo genérico. */
    static String errorText(Throwable ex, String offlineText) {
        return errorText(ex, offlineText, NOT_SAVED);
    }

    static String errorText(Throwable ex, String offlineText, String failedText) {
        if (ex instanceof IllegalArgumentException) return UserText.error(ex);
        if (ex instanceof ApiException api && api.getHttpStatus() == 0) return offlineText;
        if (ex instanceof ApiException api && api.getHttpStatus() == 403) return FORBIDDEN;
        return failedText;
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

    private static Tooltip tooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(400));
        return tooltip;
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
                title.getStyleClass().add("recipe-cell-title");
                title.setWrapText(true);
                VBox box = new VBox(2, title);
                box.setMinWidth(0);
                box.setPrefWidth(0); // el nombre se parte en vez de ensanchar la ficha
                String meta = item.completed() ? "Completada"
                        : (item.note() != null && !item.note().isBlank() ? item.note() : "");
                if (!meta.isEmpty()) {
                    Label subtitle = new Label(meta);
                    subtitle.getStyleClass().add("recipe-cell-meta");
                    box.getChildren().add(subtitle);
                }
                box.getStyleClass().add("recipe-cell");
                box.setPadding(new Insets(12, 14, 12, 14));
                setGraphic(box);
                setText(null);
            }
        }
    }
}
