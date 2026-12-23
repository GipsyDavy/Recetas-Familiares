package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.transform.Shear;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.SoundEffect;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.Pantry;
import org.gipsybuho.recetasfamiliares.ui.state.Pantry.Filters;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** La despensa: las fichas a la izquierda y, al lado, el producto abierto o la pizarra con lo que corre prisa. */
public class StockView extends HBox {

    private static final int BOARD_ROWS = 6;

    private final AppContext context;
    private final Runnable onSync;
    private final Consumer<String> onStatusUpdate;
    private final ObservableList<StockItemDto> shown = FXCollections.observableArrayList();
    private final ListView<StockItemDto> listView = new ListView<>(shown);
    private final TextField searchField = new TextField();
    private final ToggleButton expiryTag = Pizarra.filterTag("Lo que caduca antes", null);
    private final ToggleButton lowTag = Pizarra.filterTag("Queda poco", null);
    private final Button boardBtn = new Button("Avisos");
    private final Label statusLabel = new Label();
    private final StackPane sidePane = new StackPane();

    private Filters filters = Filters.NONE;
    private StockItemDto opened;
    /** Abierto desde la búsqueda: puede no estar todavía en la lista. */
    private boolean openedFromSearch;
    /** Mientras se rehace la lista, la selección se pierde sin que nadie haya elegido otro producto. */
    private boolean replacingItems;
    private boolean loading;
    private boolean loadFailed;
    private String shownFamily;

    public StockView(AppContext context, Runnable onSync, Consumer<String> onStatusUpdate) {
        this.context = context;
        this.onSync = onSync;
        this.onStatusUpdate = onStatusUpdate;
        build();
    }

    private void build() {
        getStyleClass().add("stock-view");

        Label header = new Label("Despensa");
        header.getStyleClass().add("book-title");
        header.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.getStyleClass().add("text-button");
        boardBtn.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.setAccessibleText("Volver a la pizarra de avisos");
        boardBtn.setOnAction(e -> close());
        Button refreshBtn = Pizarra.iconButton(Icon.REFRESH, "Traer los últimos cambios", onSync);
        Button newBtn = Pizarra.iconButton(Icon.PLUS, "Nuevo producto (Ctrl+N)", this::openCreateDialog);
        newBtn.getStyleClass().add("icon-button-primary");
        HBox head = new HBox(2, header, spacer(), boardBtn, refreshBtn, newBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Buscar en la despensa");
        searchField.getStyleClass().addAll("search-field", "book-search");
        searchField.textProperty().addListener((obs, old, query) ->
                setFilters(new Filters(query == null ? "" : query, filters.byExpiry(), filters.onlyLow())));
        StackPane searchIcon = Pizarra.icon(Icon.SEARCH, 22, "icon-muted");
        searchIcon.setMouseTransparent(true);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 14));
        StackPane search = new StackPane(searchField, searchIcon);
        search.setAlignment(Pos.CENTER_LEFT);

        expiryTag.setOnAction(e -> setFilters(new Filters(filters.query(), !filters.byExpiry(), filters.onlyLow())));
        lowTag.setOnAction(e -> setFilters(new Filters(filters.query(), filters.byExpiry(), !filters.onlyLow())));
        FlowPane tags = new FlowPane(9, 9, expiryTag, lowTag);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);

        listView.getStyleClass().add("recipe-list");
        listView.setCellFactory(lv -> new ProductCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> {
            if (!replacingItems && item != null) show(item);
        });
        listView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) confirmDelete();
            else if (e.getCode() == KeyCode.ENTER) openEditDialog();
            else return;
            e.consume();
        });
        setOnKeyPressed(e -> {
            if (!e.isControlDown() || e.getCode() != KeyCode.N) return;
            openCreateDialog();
            e.consume();
        });
        VBox.setVgrow(listView, Priority.ALWAYS);
        VBox.setMargin(listView, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        // La lista sale de la caché: se rehace sola tras sincronizar, crear, editar o quitar
        context.getStockRepository().getCache().getItems().addListener((ListChangeListener<StockItemDto>) change -> cacheChanged());

        VBox column = new VBox(14, head, search, tags, statusLabel, listView);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        column.minWidthProperty().bind(widthProperty().multiply(0.4).map(w -> Math.clamp(w.doubleValue(), 345, 452)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        HBox.setHgrow(sidePane, Priority.ALWAYS);
        sidePane.setMinWidth(0);
        getChildren().addAll(column, sidePane);
        setFilters(filters);
        close();
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    // ── Lista ─────────────────────────────────────────────────────────────────

    private List<StockItemDto> stock() {
        return context.getStockRepository().getCache().getItems();
    }

    private void setFilters(Filters next) {
        filters = next;
        expiryTag.setSelected(next.byExpiry());
        lowTag.setSelected(next.onlyLow());
        showFiltered();
    }

    private void showFiltered() {
        List<StockItemDto> next = filters.apply(stock());
        if (!shown.equals(next)) {
            replacingItems = true;
            shown.setAll(next);
            replacingItems = false;
            select(false);
        }
        listView.setPlaceholder(emptyState());
    }

    private void cacheChanged() {
        showFiltered();
        if (opened == null) {
            sidePane.getChildren().setAll(board());
            return;
        }
        StockItemDto now = stock().stream().filter(item -> item.id().equals(opened.id())).findFirst().orElse(null);
        if (now == null && openedFromSearch && loading) return;
        if (now == null) close();
        else if (!now.equals(opened)) show(now);
    }

    private void showCount() {
        statusLabel.setText(UserText.count(stock().size(), "producto", "productos"));
    }

    private Region emptyState() {
        if (loading) return new Region();
        if (loadFailed) return message("No se ha podido cargar la despensa", "Comprueba la conexión y prueba otra vez.", "Reintentar", this::refresh);
        if (!filters.query().isBlank()) return message("Sin resultados para «" + filters.query().strip() + "»", "Prueba con otra palabra.", null, null);
        if (filters.onlyLow()) return message("No hay nada a punto de acabarse", "Pulsa «Queda poco» para volver a verlo todo.", null, null);
        return message("La despensa está vacía", "Apunta lo que hay en casa y te avisaremos de lo que caduca o se acaba.",
                "Añadir el primer producto", this::openCreateDialog);
    }

    private static Region message(String title, String text, String actionText, Runnable action) {
        Label heading = new Label(title);
        heading.getStyleClass().add("empty-state-title");
        heading.setWrapText(true);
        Label body = new Label(text);
        body.getStyleClass().add("recipe-meta");
        body.setWrapText(true);
        VBox box = new VBox(10, heading, body);
        box.setPadding(new Insets(24, 16, 24, 16));
        if (action != null) {
            Button button = new Button(actionText);
            button.getStyleClass().add("action-button-primary");
            button.setOnAction(e -> action.run());
            box.getChildren().add(button);
        }
        return box;
    }

    // ── Abrir y cerrar ────────────────────────────────────────────────────────

    /** Enseña el producto elegido en la búsqueda. */
    public void open(StockItemDto item) {
        searchField.clear();
        setFilters(new Filters("", filters.byExpiry(), false));
        show(item);
        openedFromSearch = true;
        select(true);
    }

    private void show(StockItemDto item) {
        opened = item;
        openedFromSearch = false;
        sidePane.getChildren().setAll(sheet(item));
        boardBtn.setVisible(true);
    }

    private void close() {
        opened = null;
        openedFromSearch = false;
        select(false);
        sidePane.getChildren().setAll(board());
        boardBtn.setVisible(false);
    }

    private void select(boolean scroll) {
        replacingItems = true;
        listView.getSelectionModel().clearSelection();
        for (int i = 0; opened != null && i < shown.size(); i++) {
            if (!opened.id().equals(shown.get(i).id())) continue;
            listView.getSelectionModel().select(i);
            if (scroll) listView.scrollTo(i);
            break;
        }
        replacingItems = false;
    }

    private Node sheet(StockItemDto item) {
        LocalDate today = LocalDate.now();
        Label title = new Label(item.name());
        title.getStyleClass().add("recipe-title");
        title.setWrapText(true);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        Button editBtn = Pizarra.iconButton(Icon.EDIT, "Editar producto (Intro)", this::openEditDialog);
        editBtn.getStyleClass().add("square-button");
        Button moreBtn = Pizarra.iconButton(Icon.MORE, "Más acciones", () -> { });
        moreBtn.getStyleClass().add("square-button");
        MenuItem delete = new MenuItem("Quitar de la despensa… (Supr)");
        delete.getStyleClass().add("danger-item");
        delete.setOnAction(e -> confirmDelete());
        ContextMenu actions = new ContextMenu(delete);
        DialogStyler.apply(actions);
        moreBtn.setOnAction(e -> actions.show(moreBtn, Side.BOTTOM, 0, 4));
        HBox head = new HBox(10, title, editBtn, moreBtn);

        VBox facts = new VBox();
        String amount = RecipeKitchen.quantityLabel(item.quantity(), item.unit());
        facts.getChildren().add(fact("Queda", amount.isEmpty() ? "Sin apuntar" : amount, Pantry.runningLow(item)));
        String expiry = RecipeKitchen.expiryLabel(item.expiresAt(), today);
        facts.getChildren().add(fact("Caducidad", expiry == null ? "Sin fecha" : expiry.replaceFirst("^Caduca ", ""), urgent(item, today)));
        if (item.lowStockThreshold() != null) {
            facts.getChildren().add(fact("Avisar cuando quede", RecipeKitchen.quantityLabel(item.lowStockThreshold(), item.unit()), false));
        }
        VBox page = new VBox(20, head, facts);
        if (item.note() != null && !item.note().isBlank()) {
            Label text = new Label(item.note().strip());
            text.getStyleClass().add("kraft-note-text");
            text.setWrapText(true);
            StackPane note = new StackPane(text);
            note.setAlignment(Pos.CENTER_LEFT);
            note.getStyleClass().add("kraft-note");
            page.getChildren().add(note);
        }
        page.getStyleClass().add("recipe-paper");
        page.setPadding(new Insets(28, 22, 28, 22));
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("paper-scroll");
        return scroll;
    }

    private static Node fact(String name, String value, boolean warning) {
        Label label = new Label(name);
        label.getStyleClass().add("recipe-meta");
        label.setMinWidth(Region.USE_PREF_SIZE);
        Label written = new Label(value);
        written.getStyleClass().add("ingredient-quantity");
        if (warning) written.getStyleClass().add("pantry-warning");
        HBox row = new HBox(12, label, spacer(), written);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ingredient-row");
        return row;
    }

    private static boolean urgent(StockItemDto item, LocalDate today) {
        Long days = RecipeKitchen.daysToExpiry(item.expiresAt(), today);
        return days != null && days <= 3;
    }

    // ── Pizarra de avisos ─────────────────────────────────────────────────────

    private Node board() {
        LocalDate today = LocalDate.now();
        Label title = new Label("Que no se pierda");
        title.getStyleClass().add("board-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        VBox writing = new VBox(title);
        VBox.setMargin(title, new Insets(0, 0, 10, 4));
        List<StockItemDto> soon = Pantry.expiringSoon(stock(), today);
        List<StockItemDto> low = new Filters("", false, true).apply(stock());
        if (!soon.isEmpty()) addSection(writing, "Gastar pronto", soon, item -> RecipeKitchen.expiryLabel(item.expiresAt(), today));
        if (!soon.isEmpty() && !low.isEmpty()) {
            Region line = Pizarra.chalkLine("chalk-stroke-faint");
            VBox.setMargin(line, new Insets(12, 0, 12, 0));
            writing.getChildren().add(line);
        }
        if (!low.isEmpty()) addSection(writing, "Queda poco", low, item -> RecipeKitchen.quantityLabel(item.quantity(), item.unit()));
        if (soon.isEmpty() && low.isEmpty()) {
            Label calm = new Label(stock().isEmpty() ? "Aquí verás lo que caduca pronto y lo que se acaba."
                    : "Nada caduca esta semana ni está a punto de acabarse.");
            calm.getStyleClass().add("board-text");
            calm.setWrapText(true);
            VBox.setMargin(calm, new Insets(0, 0, 0, 4));
            writing.getChildren().add(calm);
        }
        writing.setPadding(new Insets(24, 28, 28, 28));
        VBox page = new VBox(Pizarra.framedBoard(writing));
        page.setPadding(new Insets(24, 28, 28, 28));
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("bare-scroll");
        return scroll;
    }

    private void addSection(VBox writing, String name, List<StockItemDto> items, java.util.function.Function<StockItemDto, String> detail) {
        Label heading = new Label(name);
        heading.getStyleClass().add("board-label");
        VBox.setMargin(heading, new Insets(0, 0, 4, 4));
        writing.getChildren().add(heading);
        for (StockItemDto item : items.stream().limit(BOARD_ROWS).toList()) {
            Label product = new Label(item.name());
            product.getStyleClass().add("board-text");
            Label when = new Label(detail.apply(item));
            when.getStyleClass().add("board-muted");
            when.setMinWidth(Region.USE_PREF_SIZE);
            HBox row = new HBox(12, product, spacer(), when);
            row.setAlignment(Pos.BASELINE_LEFT);
            row.setPadding(new Insets(6, 4, 6, 4));
            row.setMouseTransparent(true);
            Button button = new Button(); // cubre la fila entera; lo escrito va encima
            button.getStyleClass().add("board-row");
            button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            button.setAccessibleText(item.name() + ", " + when.getText());
            button.setOnAction(e -> {
                show(item);
                select(true);
            });
            writing.getChildren().add(new StackPane(button, row));
        }
        if (items.size() > BOARD_ROWS) {
            Label more = new Label("y " + (items.size() - BOARD_ROWS) + " más en la lista");
            more.getStyleClass().add("board-muted");
            VBox.setMargin(more, new Insets(4, 0, 0, 4));
            writing.getChildren().add(more);
        }
    }

    // ── Crear, editar y quitar ────────────────────────────────────────────────

    private void openCreateDialog() {
        StockFormDialog.forCreate(getScene().getWindow(), context, saved -> saved(saved, "«" + saved.name() + "» en la despensa")).show();
    }

    private void openEditDialog() {
        if (opened == null) return;
        StockFormDialog.forEdit(getScene().getWindow(), context, opened, saved -> saved(saved, "Cambios guardados")).show();
    }

    private void saved(StockItemDto item, String message) {
        context.getStockRepository().getCache().replaceOrAdd(item, other -> other.id().equals(item.id()));
        show(item);
        select(true);
        statusLabel.setText(message);
    }

    private void confirmDelete() {
        StockItemDto item = opened;
        if (item == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "«" + item.name() + "» dejará de estar en la despensa de la familia.", ButtonType.CANCEL, ButtonType.OK);
        confirm.setTitle("Quitar de la despensa");
        confirm.setHeaderText("¿Quitar de la despensa?");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.OK)).setText("Quitar");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        confirm.initOwner(getScene().getWindow());
        DialogStyler.apply(confirm);
        if (confirm.showAndWait().filter(b -> b == ButtonType.OK).isPresent()) delete(item);
    }

    private void delete(StockItemDto item) {
        statusLabel.setText("Quitando…");
        String family = context.getSession().getFamilyId();
        Thread.ofVirtual().start(() -> {
            try {
                context.getStockRepository().delete(item.id());
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    SoundPlayer.play(SoundEffect.DELETE);
                    onStatusUpdate.accept("Producto quitado");
                    fadeOut(item, () -> {
                        stock().stream().filter(other -> other.id().equals(item.id())).findFirst()
                                .ifPresent(context.getStockRepository().getCache()::remove);
                        statusLabel.setText("«" + item.name() + "» quitado");
                    });
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (Objects.equals(family, context.getSession().getFamilyId())) {
                        statusLabel.setText("No se ha podido quitar. " + UserText.error(ex));
                    }
                });
            }
        });
    }

    private void fadeOut(StockItemDto item, Runnable then) {
        Node cell = listView.lookupAll(".list-cell").stream()
                .filter(node -> node instanceof ListCell<?> c && item.equals(c.getItem())).findFirst().orElse(null);
        if (cell == null || MotionPreferences.isReducedMotion()) {
            then.run();
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(150), cell);
        fade.setToValue(0);
        fade.setOnFinished(e -> {
            then.run();
            cell.setOpacity(1); // la lista reutiliza la celda para otro producto
        });
        fade.play();
    }

    // ── Carga ─────────────────────────────────────────────────────────────────

    public void refresh() {
        String family = context.getSession().getFamilyId();
        if (!Objects.equals(family, shownFamily)) { // otra familia: nada de lo anterior sigue a la vista
            if (shownFamily != null) close();
            shownFamily = family;
        }
        loading = true;
        loadFailed = false;
        statusLabel.setText("Cargando…");
        listView.setPlaceholder(emptyState());
        Thread.ofVirtual().start(() -> {
            try {
                List<StockItemDto> items = context.getStockRepository().load();
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    loading = false;
                    context.getStockRepository().getCache().replaceAll(items.stream().filter(i -> !i.deleted()).toList());
                    showFiltered();
                    showCount();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    loading = false;
                    loadFailed = true;
                    listView.setPlaceholder(emptyState());
                    statusLabel.setText("No se ha podido cargar la despensa.");
                });
            }
        });
    }

    // ── Ficha ─────────────────────────────────────────────────────────────────

    private static class ProductCell extends ListCell<StockItemDto> {
        @Override
        protected void updateItem(StockItemDto item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            LocalDate today = LocalDate.now();
            Label name = new Label(item.name());
            name.getStyleClass().add("recipe-cell-title");
            name.setWrapText(true);
            VBox left = new VBox(2, name);
            left.setMinWidth(0);
            left.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(left, Priority.ALWAYS);
            String expiry = RecipeKitchen.expiryLabel(item.expiresAt(), today);
            if (expiry != null) left.getChildren().add(meta(expiry, urgent(item, today)));
            Label amount = new Label(RecipeKitchen.quantityLabel(item.quantity(), item.unit()));
            amount.getStyleClass().add("ingredient-quantity");
            VBox right = new VBox(2, amount);
            right.setAlignment(Pos.CENTER_RIGHT);
            right.setMinWidth(Region.USE_PREF_SIZE);
            if (Pantry.runningLow(item)) right.getChildren().add(meta("Queda poco", true));
            HBox card = new HBox(12, left, right);
            card.setPrefWidth(0); // el nombre se parte en vez de ensanchar la ficha
            card.getStyleClass().add("recipe-cell");
            card.setPadding(new Insets(12, 14, 12, 14));
            setGraphic(card);
        }

        private static Label meta(String text, boolean warning) {
            Label label = new Label(text);
            label.getStyleClass().add("recipe-cell-meta");
            if (warning) label.getStyleClass().add("pantry-warning");
            return label;
        }
    }
}
