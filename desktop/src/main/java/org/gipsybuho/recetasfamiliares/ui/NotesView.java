package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.transform.Shear;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.NoteDtos.FamilyNoteDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.SoundEffect;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.NoteBook;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.List;
import java.util.Objects;

/** Las notas de la familia: las fichas a la izquierda y, al lado, la hoja donde se leen y se escriben. */
public class NotesView extends HBox {

    private static final int BOARD_NOTES = 4;

    private final AppContext context;
    private final Runnable onSync;
    private final ObservableList<FamilyNoteDto> shown = FXCollections.observableArrayList();
    private final ListView<FamilyNoteDto> listView = new ListView<>(shown);
    private final TextField searchField = new TextField();
    private final Button boardBtn = new Button("Fijadas");
    private final Label statusLabel = new Label();
    private final StackPane sidePane = new StackPane();

    private final TextField titleField = new TextField();
    private final TextArea bodyArea = new TextArea();
    private final ToggleButton pinnedTag = Pizarra.filterTag("Fijada", Icon.PIN);
    private final Label recipeLabel = new Label();
    private final Button saveBtn = new Button("Guardar");
    private final Button moreBtn = Pizarra.iconButton(Icon.MORE, "Más acciones", () -> { });
    private final Label sheetStatus = new Label();
    private final Node sheet = buildSheet();

    private List<FamilyNoteDto> notes = List.of();
    /** La nota de la hoja; null si es nueva. Solo cuenta con {@link #sheetOpen}. */
    private FamilyNoteDto editing;
    private boolean sheetOpen;
    /** Sube cada vez que cambia la hoja: lo que llega de un guardado anterior ya no es de la nota que se ve. */
    private int sheetRound;
    private boolean saving;
    /** Guardados y borrados hechos aquí: una lista pedida antes ya no vale. */
    private int changes;
    /** Mientras se rehace la lista, la selección se pierde sin que nadie haya elegido otra nota. */
    private boolean replacingItems;
    private boolean loading;
    private boolean loadFailed;
    private String shownFamily;

    public NotesView(AppContext context, Runnable onSync) {
        this.context = context;
        this.onSync = onSync;
        build();
    }

    // ── Montaje ───────────────────────────────────────────────────────────────

    private void build() {
        getStyleClass().add("stock-view");

        Label header = new Label("Notas");
        header.getStyleClass().add("book-title");
        header.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.getStyleClass().add("text-button");
        boardBtn.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.setAccessibleText("Volver a la pizarra de notas fijadas");
        boardBtn.setOnAction(e -> leaveSheet(this::closeSheet));
        Button refreshBtn = Pizarra.iconButton(Icon.REFRESH, "Traer los últimos cambios", onSync);
        Button newBtn = Pizarra.iconButton(Icon.PLUS, "Nueva nota (Ctrl+N)", this::startNew);
        newBtn.getStyleClass().add("icon-button-primary");
        HBox head = new HBox(2, header, spacer(), boardBtn, refreshBtn, newBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Buscar en las notas");
        searchField.getStyleClass().addAll("search-field", "book-search");
        searchField.textProperty().addListener((obs, old, query) -> showFiltered());
        StackPane searchIcon = Pizarra.icon(Icon.SEARCH, 22, "icon-muted");
        searchIcon.setMouseTransparent(true);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 14));
        StackPane search = new StackPane(searchField, searchIcon);
        search.setAlignment(Pos.CENTER_LEFT);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);

        listView.getStyleClass().add("recipe-list");
        listView.setCellFactory(lv -> new NoteCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, note) -> {
            if (replacingItems || note == null || isOpen(note)) return;
            // Fuera del aviso de la selección: si se decide seguir escribiendo, hay que deshacerla
            Platform.runLater(() -> leaveSheet(() -> show(note)));
        });
        listView.setOnKeyPressed(e -> {
            if (e.getCode() != KeyCode.DELETE && e.getCode() != KeyCode.BACK_SPACE) return;
            confirmDelete();
            e.consume();
        });
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!e.isControlDown() || e.isAltDown()) return; // AltGr llega como Ctrl+Alt
            if (e.getCode() == KeyCode.S && sheetOpen) save(() -> { });
            else if (e.getCode() == KeyCode.N) startNew();
            else return;
            e.consume();
        });
        VBox.setVgrow(listView, Priority.ALWAYS);
        VBox.setMargin(listView, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        VBox column = new VBox(14, head, search, statusLabel, listView);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        column.minWidthProperty().bind(widthProperty().multiply(0.4).map(w -> Math.clamp(w.doubleValue(), 345, 452)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        HBox.setHgrow(sidePane, Priority.ALWAYS);
        sidePane.setMinWidth(0);
        getChildren().addAll(column, sidePane);
        closeSheet();
        showFiltered();
    }

    private Node buildSheet() {
        titleField.setPromptText("Título");
        titleField.setAccessibleText("Título de la nota");
        titleField.getStyleClass().add("note-title");
        HBox.setHgrow(titleField, Priority.ALWAYS);
        MenuItem delete = new MenuItem("Eliminar la nota…");
        delete.getStyleClass().add("danger-item");
        delete.setOnAction(e -> confirmDelete());
        ContextMenu actions = new ContextMenu(delete);
        DialogStyler.apply(actions);
        moreBtn.getStyleClass().add("square-button");
        moreBtn.managedProperty().bind(moreBtn.visibleProperty());
        moreBtn.setOnAction(e -> actions.show(moreBtn, Side.BOTTOM, 0, 4));
        HBox head = new HBox(10, titleField, moreBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        recipeLabel.getStyleClass().add("recipe-meta");
        recipeLabel.managedProperty().bind(recipeLabel.visibleProperty());

        bodyArea.setPromptText("Un truco, un recuerdo, la cantidad que no viene en ninguna receta…");
        bodyArea.setAccessibleText("Texto de la nota");
        bodyArea.setWrapText(true);
        bodyArea.getStyleClass().add("note-body");
        VBox.setVgrow(bodyArea, Priority.ALWAYS);

        saveBtn.getStyleClass().add("action-button-primary");
        saveBtn.setMinWidth(Region.USE_PREF_SIZE);
        Tooltip tip = new Tooltip("Guardar (Ctrl+S)");
        tip.setShowDelay(Duration.millis(400));
        saveBtn.setTooltip(tip);
        saveBtn.setOnAction(e -> save(() -> { }));
        sheetStatus.getStyleClass().add("status-label");
        sheetStatus.setWrapText(true);
        HBox foot = new HBox(12, pinnedTag, sheetStatus, spacer(), saveBtn);
        foot.setAlignment(Pos.CENTER_LEFT);

        titleField.textProperty().addListener((obs, old, now) -> written());
        bodyArea.textProperty().addListener((obs, old, now) -> written());
        pinnedTag.selectedProperty().addListener((obs, old, now) -> written());

        VBox page = new VBox(12, head, recipeLabel, bodyArea, foot);
        page.getStyleClass().add("recipe-paper");
        page.setPadding(new Insets(24, 22, 24, 22));
        return page;
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    // ── Lista ─────────────────────────────────────────────────────────────────

    private void showFiltered() {
        List<FamilyNoteDto> next = NoteBook.matching(notes, searchField.getText());
        if (!shown.equals(next)) {
            replacingItems = true;
            shown.setAll(next);
            replacingItems = false;
            select(false);
        }
        listView.setPlaceholder(emptyState());
    }

    private void setNotes(List<FamilyNoteDto> next) {
        notes = next;
        showFiltered();
        if (!sheetOpen) sidePane.getChildren().setAll(board());
    }

    private void showCount() {
        statusLabel.setText(UserText.count(notes.size(), "nota", "notas"));
    }

    private Region emptyState() {
        if (loading) return new Region();
        if (loadFailed) return message("No se han podido cargar las notas", "Comprueba la conexión y prueba otra vez.", "Reintentar", this::refresh);
        String query = searchField.getText();
        if (query != null && !query.isBlank()) return message("Sin resultados para «" + query.strip() + "»", "Prueba con otra palabra.", null, null);
        return message("Sin notas todavía", "Escribe recuerdos, anécdotas y secretos culinarios de vuestra familia.", "Escribir la primera", this::startNew);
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

    private void select(boolean scroll) {
        replacingItems = true;
        listView.getSelectionModel().clearSelection();
        for (int i = 0; sheetOpen && editing != null && i < shown.size(); i++) {
            if (!editing.id().equals(shown.get(i).id())) continue;
            listView.getSelectionModel().select(i);
            if (scroll) listView.scrollTo(i);
            break;
        }
        replacingItems = false;
    }

    // ── La hoja ───────────────────────────────────────────────────────────────

    /** Abre la nota elegida en la búsqueda, aunque todavía no haya llegado la lista. */
    public void open(FamilyNoteDto note) {
        leaveSheet(() -> {
            searchField.clear();
            show(note);
            select(true);
        });
    }

    private boolean isOpen(FamilyNoteDto note) {
        return sheetOpen && editing != null && editing.id().equals(note.id());
    }

    /** La nota abierta, si tiene algo sin guardar; si no, vacío. */
    public String unsavedText() {
        return unsaved() ? (titleField.getText() + "\n" + bodyArea.getText()).strip() : "";
    }

    private boolean unsaved() {
        return sheetOpen && NoteBook.changed(editing, titleField.getText(), bodyArea.getText(), pinnedTag.isSelected());
    }

    private void written() {
        pinnedTag.setText(pinnedTag.isSelected() ? "Fijada" : "Fijar");
        saveBtn.setDisable(saving || !unsaved());
        if (!saving) sheetStatus.setText(unsaved() ? "Sin guardar" : "");
    }

    private void startNew() {
        leaveSheet(() -> {
            show(null);
            titleField.requestFocus();
        });
    }

    /** {@code note} a null es una hoja nueva. */
    private void show(FamilyNoteDto note) {
        sheetRound++;
        saving = false;
        editing = note;
        sheetOpen = true;
        titleField.setText(note == null || note.title() == null ? "" : note.title());
        bodyArea.setText(note == null || note.body() == null ? "" : note.body());
        bodyArea.setScrollTop(0);
        pinnedTag.setSelected(note != null && note.pinned());
        String recipe = note == null ? null : note.recipeTitle();
        recipeLabel.setText(recipe == null ? "" : "De la receta «" + recipe + "»");
        recipeLabel.setVisible(recipe != null);
        moreBtn.setVisible(note != null);
        written();
        sidePane.getChildren().setAll(sheet);
        boardBtn.setVisible(true);
        select(false);
    }

    private void closeSheet() {
        sheetRound++;
        saving = false;
        editing = null;
        sheetOpen = false;
        select(false);
        sidePane.getChildren().setAll(board());
        boardBtn.setVisible(false);
    }

    /** Antes de quitar de la vista lo escrito sin guardar, pregunta. */
    private void leaveSheet(Runnable then) {
        if (!unsaved()) {
            then.run();
            return;
        }
        ButtonType keep = new ButtonType("Seguir escribiendo", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType discard = new ButtonType("Descartar", ButtonBar.ButtonData.OTHER);
        ButtonType store = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        String name = titleField.getText().isBlank() ? "La nota" : "«" + titleField.getText().strip() + "»";
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, name + " tiene cambios sin guardar.", keep, discard, store);
        ask.setTitle("Cambios sin guardar");
        ask.setHeaderText("¿Guardar lo escrito?");
        if (getScene() != null) ask.initOwner(getScene().getWindow()); // desde la búsqueda, la pantalla aún no está puesta
        DialogStyler.apply(ask);
        ButtonType answer = ask.showAndWait().orElse(keep);
        if (answer == store) {
            select(false);
            save(then);
        } else if (answer == discard) {
            then.run();
        } else {
            select(false);
        }
    }

    // ── Pizarra de notas fijadas ──────────────────────────────────────────────

    private Node board() {
        Label title = new Label("Para no olvidar");
        title.getStyleClass().add("board-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        VBox.setMargin(title, new Insets(0, 0, 10, 4));
        VBox writing = new VBox(title);
        List<FamilyNoteDto> pinned = notes.stream().filter(FamilyNoteDto::pinned).toList();
        for (FamilyNoteDto note : pinned.stream().limit(BOARD_NOTES).toList()) {
            Label name = new Label(note.title());
            name.getStyleClass().add("board-dish");
            name.setWrapText(true);
            VBox line = new VBox(2, name);
            if (note.body() != null && !note.body().isBlank()) {
                Label body = new Label(note.body().strip());
                body.getStyleClass().add("board-text");
                body.setWrapText(true);
                body.setMaxHeight(76);
                line.getChildren().add(body);
            }
            line.setPadding(new Insets(8, 4, 8, 4));
            line.setMouseTransparent(true);
            Button button = new Button(); // cubre la nota entera; lo escrito va encima
            button.getStyleClass().add("board-row");
            button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            button.setAccessibleText("Abrir la nota «" + note.title() + "»");
            button.setOnAction(e -> {
                show(note);
                select(true);
            });
            writing.getChildren().add(new StackPane(button, line));
        }
        if (pinned.size() > BOARD_NOTES) {
            Label more = new Label("y " + (pinned.size() - BOARD_NOTES) + " más en la lista");
            more.getStyleClass().add("board-muted");
            VBox.setMargin(more, new Insets(4, 0, 0, 4));
            writing.getChildren().add(more);
        }
        if (pinned.isEmpty()) {
            Label hint = new Label("Fija una nota y la verás aquí, escrita con tiza.");
            hint.getStyleClass().add("board-text");
            hint.setWrapText(true);
            VBox.setMargin(hint, new Insets(0, 0, 0, 4));
            writing.getChildren().add(hint);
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

    // ── Guardar y eliminar ────────────────────────────────────────────────────

    private void save(Runnable then) {
        if (saving || !unsaved()) return;
        String title = titleField.getText().trim();
        if (title.isBlank()) {
            sheetStatus.setText("Ponle un título para guardarla.");
            titleField.requestFocus();
            return;
        }
        String body = bodyArea.getText().trim();
        boolean pinned = pinnedTag.isSelected();
        FamilyNoteDto target = editing;
        int round = sheetRound;
        String family = context.getSession().getFamilyId();
        saving = true;
        saveBtn.setDisable(true);
        sheetStatus.setText("Guardando…");
        Thread.ofVirtual().start(() -> {
            try {
                FamilyNoteDto stored = target == null ? context.getNoteRepository().create(title, body, pinned)
                        : context.getNoteRepository().update(target.id(), title, body, pinned);
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    changes++;
                    context.getNoteRepository().updateFromSync(List.of(stored));
                    SoundPlayer.play(SoundEffect.SUCCESS);
                    boolean known = notes.stream().anyMatch(note -> note.id().equals(stored.id()));
                    List<FamilyNoteDto> next = new java.util.ArrayList<>(
                            notes.stream().map(note -> note.id().equals(stored.id()) ? stored : note).toList());
                    if (!known) next.addFirst(stored);
                    if (round != sheetRound) { // ya se está en otra nota: su hoja no se toca
                        setNotes(next);
                        return;
                    }
                    saving = false;
                    editing = stored;
                    // Si se ha seguido escribiendo mientras se guardaba, eso queda y sigue sin guardar
                    if (titleField.getText().trim().equals(title)) titleField.setText(Objects.requireNonNullElse(stored.title(), ""));
                    if (bodyArea.getText().trim().equals(body) && !bodyArea.getText().equals(Objects.requireNonNullElse(stored.body(), ""))) {
                        int caret = bodyArea.getCaretPosition();
                        bodyArea.setText(Objects.requireNonNullElse(stored.body(), ""));
                        bodyArea.positionCaret(Math.min(caret, bodyArea.getLength()));
                    }
                    if (pinnedTag.isSelected() == pinned) pinnedTag.setSelected(stored.pinned());
                    moreBtn.setVisible(true);
                    setNotes(next);
                    select(false);
                    showCount();
                    written();
                    if (unsaved()) return;
                    sheetStatus.setText("Guardada");
                    then.run();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (round != sheetRound) return;
                    saving = false;
                    written();
                    sheetStatus.setText("No se ha podido guardar. " + UserText.error(ex));
                });
            }
        });
    }

    private void confirmDelete() {
        FamilyNoteDto note = editing;
        if (!sheetOpen || note == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "«" + note.title() + "» se eliminará de las notas de la familia.", ButtonType.CANCEL, ButtonType.OK);
        confirm.setTitle("Eliminar nota");
        confirm.setHeaderText("¿Eliminar la nota?");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.OK)).setText("Eliminar");
        ((Button) confirm.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        confirm.initOwner(getScene().getWindow());
        DialogStyler.apply(confirm);
        if (confirm.showAndWait().filter(b -> b == ButtonType.OK).isPresent()) delete(note);
    }

    private void delete(FamilyNoteDto note) {
        String family = context.getSession().getFamilyId();
        statusLabel.setText("Eliminando…");
        Thread.ofVirtual().start(() -> {
            try {
                context.getNoteRepository().delete(note.id());
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    changes++;
                    var cached = context.getNoteRepository().getCache().getItems();
                    context.getNoteRepository().updateCache(cached.stream().filter(other -> !other.id().equals(note.id())).toList());
                    SoundPlayer.play(SoundEffect.DELETE);
                    if (isOpen(note)) closeSheet();
                    fadeOut(note, () -> {
                        setNotes(notes.stream().filter(other -> !other.id().equals(note.id())).toList());
                        statusLabel.setText("«" + note.title() + "» eliminada");
                    });
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (Objects.equals(family, context.getSession().getFamilyId())) {
                        statusLabel.setText("No se ha podido eliminar. " + UserText.error(ex));
                    }
                });
            }
        });
    }

    private void fadeOut(FamilyNoteDto note, Runnable then) {
        Node cell = listView.lookupAll(".list-cell").stream()
                .filter(node -> node instanceof ListCell<?> c && c.getItem() instanceof FamilyNoteDto other && other.id().equals(note.id()))
                .findFirst().orElse(null);
        if (cell == null || MotionPreferences.isReducedMotion()) {
            then.run();
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(150), cell);
        fade.setToValue(0);
        fade.setOnFinished(e -> {
            then.run();
            cell.setOpacity(1); // la lista reutiliza la celda para otra nota
        });
        fade.play();
    }

    // ── Carga ─────────────────────────────────────────────────────────────────

    public void refresh() {
        String family = context.getSession().getFamilyId();
        if (!Objects.equals(family, shownFamily)) { // otra familia: nada de lo anterior sigue a la vista
            boolean first = shownFamily == null;
            shownFamily = family;
            notes = List.of();
            showFiltered();
            if (!first) closeSheet(); // sin estrenar, lo abierto viene de la búsqueda
        }
        int asked = changes;
        loading = true;
        loadFailed = false;
        statusLabel.setText("Cargando…");
        listView.setPlaceholder(emptyState());
        Thread.ofVirtual().start(() -> {
            try {
                List<FamilyNoteDto> loaded = context.getNoteRepository().loadAll();
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    if (asked != changes) { // lo recién guardado o borrado no está en lo que ha llegado
                        refresh();
                        return;
                    }
                    loading = false;
                    context.getNoteRepository().updateCache(loaded);
                    setNotes(loaded);
                    showCount();
                    updateSheet();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    loading = false;
                    loadFailed = true;
                    listView.setPlaceholder(emptyState());
                    statusLabel.setText("No se han podido cargar las notas.");
                });
            }
        });
    }

    /** Pone al día la nota abierta, salvo que se esté escribiendo en ella. */
    private void updateSheet() {
        if (!sheetOpen || editing == null || saving || unsaved()) return;
        FamilyNoteDto now = notes.stream().filter(this::isOpen).findFirst().orElse(null);
        if (now == null) closeSheet();
        else if (!now.equals(editing)) show(now);
        else select(false);
    }

    // ── Ficha ─────────────────────────────────────────────────────────────────

    private static class NoteCell extends ListCell<FamilyNoteDto> {
        @Override
        protected void updateItem(FamilyNoteDto item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            Label title = new Label(item.title());
            title.getStyleClass().add("recipe-cell-title");
            title.setWrapText(true);
            HBox.setHgrow(title, Priority.ALWAYS);
            title.setMaxWidth(Double.MAX_VALUE);
            HBox head = new HBox(8, title);
            if (item.pinned()) {
                Node pin = Pizarra.icon(Icon.PIN, 18, "icon-muted");
                pin.setAccessibleText("Fijada");
                head.getChildren().add(pin);
            }
            VBox card = new VBox(2, head);
            String preview = item.body() == null ? "" : item.body().strip().replaceAll("\\s+", " ");
            if (!preview.isEmpty()) {
                Label body = new Label(preview);
                body.getStyleClass().add("recipe-cell-meta");
                body.setWrapText(true);
                body.setMaxHeight(38); // dos líneas
                card.getChildren().add(body);
            }
            if (item.recipeTitle() != null) {
                Label recipe = new Label(item.recipeTitle());
                recipe.getStyleClass().addAll("recipe-cell-meta", "note-recipe");
                card.getChildren().add(recipe);
            }
            card.setPrefWidth(0); // el texto se parte en vez de ensanchar la ficha
            card.getStyleClass().add("recipe-cell");
            card.setPadding(new Insets(12, 14, 12, 14));
            setGraphic(card);
        }
    }
}
