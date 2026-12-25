package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.FileChooser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen.Pantry;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** La receta abierta, sobre papel. Sin receta se ve {@code whenEmpty}, la pizarra de hoy. */
public class RecipeDetailView extends StackPane {

    private static final int MAX_SERVINGS = 99;

    private final AppContext context;
    private final Runnable onRecipeChanged;   // called after edit or delete so list refreshes
    private final Node whenEmpty;

    private final ScrollPane paper = new ScrollPane();
    private final GridPane hero = new GridPane();
    private final GridPane columns = new GridPane();
    private RecipeThumbnail cover;
    private double coverWidth;
    private int servings;

    private final Label titleText = new Label();
    private final Label originText = new Label();
    private final HBox average = new HBox(3);
    private final FlowPane factTags = new FlowPane(8, 8);
    private final HBox servingsBox = new HBox(10);
    private final Label servingsText = new Label();
    private final Label servingsNote = new Label();
    private final Button fewer = Pizarra.iconButton(Icon.MINUS, "Una ración menos", () -> setServings(servings - 1));
    private final Button more = Pizarra.iconButton(Icon.PLUS, "Una ración más", () -> setServings(servings + 1));
    private final Button favBtn = Pizarra.iconButton(Icon.HEART_OUTLINE, "Añadir a favoritas", this::toggleCurrentFavorite);
    private final MenuItem addPhotoItem = new MenuItem("Añadir foto…");
    private final MenuItem copyFamilyItem = new MenuItem("Copiar a otra familia…");
    private final Label statusLabel = new Label();

    private final Label ingredientsNote = new Label();
    private final VBox ingredientsList = new VBox();
    private final Label stepsNote = new Label();
    private final VBox stepsList = new VBox();
    private final Label descText = new Label();
    private final HBox descNote = new HBox(12, Pizarra.eyelet(), descText);
    private final HBox photosList = new HBox(10);
    private final Label photosStatusLabel = new Label();
    private final VBox ratingsBox = new VBox(10);
    private final Label ratingsStatusLabel = new Label();

    private RecipeDtos.RecipeDto currentRecipe;
    private List<RecipeDtos.RecipeIngredientDto> currentIngredients = new ArrayList<>();
    private List<RecipeDtos.RecipeStepDto> currentSteps = new ArrayList<>();
    private List<RecipeDtos.RecipePhotoResponse> currentPhotos = new ArrayList<>();
    /** Null mientras no se sabe qué hay en casa: entonces no se dice ni que hay ni que falta. */
    private List<StockItemDto> stock;
    /** Lo ya preparado, tachado. Dura lo que la receta siga abierta. */
    private final Set<String> ready = new HashSet<>();

    public RecipeDetailView(AppContext context, Runnable onRecipeChanged, Node whenEmpty) {
        this.context = context;
        this.onRecipeChanged = onRecipeChanged;
        this.whenEmpty = whenEmpty;
        build();
    }

    private void build() {
        getStyleClass().add("detail-view");
        setMinWidth(0);

        titleText.getStyleClass().add("recipe-title");
        titleText.setWrapText(true);
        titleText.setMinHeight(Region.USE_PREF_SIZE);
        originText.getStyleClass().add("recipe-meta");
        originText.setWrapText(true);
        average.setAlignment(Pos.CENTER_LEFT);

        Label servingsLabel = new Label("Raciones");
        servingsLabel.getStyleClass().add("servings-label");
        servingsNote.getStyleClass().add("recipe-meta");
        VBox servingsName = new VBox(servingsLabel, servingsNote);
        servingsName.setAlignment(Pos.CENTER_LEFT);
        servingsText.getStyleClass().add("servings-count");
        servingsText.setMinWidth(34);
        servingsText.setAlignment(Pos.CENTER);
        for (Button step : List.of(fewer, more)) step.getStyleClass().add("round-button");
        servingsBox.getStyleClass().add("servings-box");
        servingsBox.setAlignment(Pos.CENTER_LEFT);
        servingsBox.getChildren().addAll(servingsName, spacer(), fewer, servingsText, more);

        Button cookBtn = new Button("Cocinar", Pizarra.icon(Icon.PLAY, 22));
        cookBtn.getStyleClass().add("cook-button");
        cookBtn.setOnAction(e -> openCookingMode());
        cookBtn.setMinWidth(Region.USE_PREF_SIZE);
        Button editBtn = Pizarra.iconButton(Icon.EDIT, "Editar receta", this::openEditForm);
        Button moreBtn = Pizarra.iconButton(Icon.MORE, "Más acciones", () -> { });
        ContextMenu actions = buildActions();
        moreBtn.setOnAction(e -> actions.show(moreBtn, javafx.geometry.Side.BOTTOM, 0, 4));
        for (Button button : List.of(favBtn, editBtn, moreBtn)) button.getStyleClass().add("square-button");
        FlowPane actionBar = new FlowPane(10, 10, cookBtn, favBtn, editBtn, moreBtn);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);
        statusLabel.managedProperty().bind(statusLabel.visibleProperty());
        say(null);

        VBox info = new VBox(12, titleText, originText, average, factTags, servingsBox, actionBar, statusLabel);
        VBox.setMargin(originText, new Insets(-4, 0, 0, 0));
        info.setMinWidth(0);
        hero.setHgap(28);
        hero.setVgap(20);
        hero.add(info, 1, 0);

        VBox ingredients = new VBox(sectionHead("Ingredientes", ingredientsNote), ingredientsList);
        VBox steps = new VBox(sectionHead("Pasos", stepsNote), stepsList, descNote);
        VBox.setMargin(descNote, new Insets(18, 0, 0, 0));
        descNote.getStyleClass().add("kraft-note");
        descNote.setAlignment(Pos.TOP_LEFT);
        descNote.setFillHeight(false);
        HBox.setMargin(descNote.getChildren().getFirst(), new Insets(7, 0, 0, 0));
        descText.setWrapText(true);
        descText.setMinHeight(Region.USE_PREF_SIZE);
        descText.getStyleClass().add("kraft-note-text");
        HBox.setHgrow(descText, Priority.ALWAYS);
        columns.setHgap(34);
        columns.setVgap(26);
        columns.add(ingredients, 0, 0);
        columns.add(steps, 1, 0);

        ScrollPane photosScroll = new ScrollPane(photosList);
        photosScroll.setFitToHeight(true);
        photosScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        photosScroll.getStyleClass().add("bare-scroll");
        photosScroll.setMinHeight(Region.USE_PREF_SIZE);
        photosScroll.managedProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(photosList.getChildren()));
        photosScroll.visibleProperty().bind(photosScroll.managedProperty());
        photosStatusLabel.getStyleClass().add("status-label");
        ratingsStatusLabel.getStyleClass().add("status-label");
        VBox photos = new VBox(10, sectionHead("Fotos", null), photosScroll, photosStatusLabel);
        VBox ratings = new VBox(10, sectionHead("Valoraciones", null), ratingsBox, ratingsStatusLabel);

        VBox page = new VBox(26, hero, columns, photos, ratings);
        page.setPadding(new Insets(28, 34, 34, 34));
        page.getStyleClass().add("recipe-paper");
        paper.setContent(page);
        paper.setFitToWidth(true);
        paper.setFitToHeight(true);
        paper.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        paper.getStyleClass().add("paper-scroll");
        // Más tarde: lo que se cambia dentro del reparto de la ventana no se pinta hasta el siguiente
        paper.viewportBoundsProperty().addListener((obs, before, box) -> {
            if (before.getWidth() != box.getWidth()) Platform.runLater(() -> arrange(paper.getViewportBounds().getWidth() - 68));
        });
        arrange(684);

        ScrollPane board = new ScrollPane(whenEmpty);
        board.setFitToWidth(true);
        board.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        board.getStyleClass().add("bare-scroll");
        board.visibleProperty().bind(paper.visibleProperty().not());
        getChildren().addAll(board, paper);
    }

    private ContextMenu buildActions() {
        addPhotoItem.setOnAction(e -> chooseAndUploadPhoto());
        copyFamilyItem.setOnAction(e -> openCopyToFamilyDialog());
        MenuItem delete = action("Eliminar receta…", this::confirmDelete);
        delete.getStyleClass().add("danger-item");
        ContextMenu menu = new ContextMenu(addPhotoItem, new SeparatorMenuItem(),
                action("Copiar el texto", this::copyToClipboard), copyFamilyItem,
                action("Exportar como texto…", this::exportToFile), action("Exportar como PDF…", this::exportToPdf),
                action("Buscar en la web", this::openWebSearch), new SeparatorMenuItem(), delete);
        DialogStyler.apply(menu);
        return menu;
    }

    private static MenuItem action(String name, Runnable run) {
        MenuItem item = new MenuItem(name);
        item.setOnAction(e -> run.run());
        return item;
    }

    static HBox sectionHead(String name, Label note) {
        Label title = new Label(name);
        title.getStyleClass().add("paper-section");
        title.setMinWidth(Region.USE_PREF_SIZE);
        HBox head = new HBox(10, title, spacer());
        if (note != null) {
            note.getStyleClass().add("recipe-meta");
            head.getChildren().add(note);
        }
        head.setAlignment(Pos.BASELINE_LEFT);
        head.setPadding(new Insets(0, 0, 6, 0));
        return head;
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    /** Las medidas de la maqueta si caben; en una ventana pequeña, foto menor y una sola columna. */
    private void arrange(double width) {
        boolean beside = width >= 460;
        double photo = width >= 640 ? 300 : beside ? 200 : Math.max(200, Math.min(width, 420));
        if (Math.abs(photo - coverWidth) > 1) {
            coverWidth = photo;
            hero.getChildren().remove(cover);
            cover = new RecipeThumbnail(context, photo, Math.round(photo * 236 / 300), 14);
            hero.add(cover, 0, 0);
            GridPane.setValignment(cover, javafx.geometry.VPos.TOP);
            showCover();
        }
        Node info = hero.getChildren().getFirst();
        GridPane.setConstraints(info, beside ? 1 : 0, beside ? 0 : 1);
        hero.getColumnConstraints().setAll(beside ? List.of(fixed(photo), grow(0)) : List.of(grow(0)));

        boolean twoColumns = width >= 600;
        GridPane.setConstraints(columns.getChildren().getLast(), twoColumns ? 1 : 0, twoColumns ? 0 : 1);
        columns.getColumnConstraints().setAll(twoColumns ? List.of(grow(46.5), grow(53.5)) : List.of(grow(0)));
    }

    private static ColumnConstraints fixed(double width) {
        return new ColumnConstraints(width);
    }

    private static ColumnConstraints grow(double percent) {
        ColumnConstraints column = new ColumnConstraints();
        column.setMinWidth(0);
        column.setHgrow(Priority.ALWAYS);
        if (percent > 0) column.setPercentWidth(percent);
        return column;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public void load(RecipeDtos.RecipeDto recipe) {
        boolean another = currentRecipe == null || !recipe.id().equals(currentRecipe.id());
        boolean rewritten = another || !Objects.equals(recipe.servings(), currentRecipe.servings());
        currentRecipe = recipe;
        paper.setVisible(true);
        titleText.setText(recipe.title());
        renderFacts();
        String description = recipe.description() == null ? "" : recipe.description().strip();
        descText.setText(description);
        descNote.setVisible(!description.isEmpty());
        descNote.setManaged(!description.isEmpty());
        if (another) {
            ready.clear();
            currentIngredients = new ArrayList<>();
            currentSteps = new ArrayList<>();
            currentPhotos = new ArrayList<>();
            ingredientsList.getChildren().clear();
            ingredientsNote.setText("");
            stepsList.getChildren().clear();
            stepsNote.setText("");
            photosList.getChildren().clear();
            photosStatusLabel.setText("");
            average.getChildren().clear();
            showIfAny(average);
            ratingsBox.getChildren().clear();
            ratingsStatusLabel.setText("");
            paper.setVvalue(0);
        }
        if (rewritten) servings = recipe.servings() == null ? 0 : recipe.servings();
        renderServings();
        renderOrigin();
        showCover();
        favoritesChanged();
        say(another ? "Cargando…" : null);

        Thread.ofVirtual().start(() -> {
            try {
                var ingredients = context.getRecipeRepository().loadIngredients(recipe.id());
                var steps = context.getRecipeRepository().loadSteps(recipe.id());
                Platform.runLater(() -> {
                    if (isShown(recipe)) renderContent(ingredients, steps);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (isShown(recipe)) say("No se han podido cargar los detalles. " + UserText.error(ex));
                });
            }
        });
        Thread.ofVirtual().start(() -> {
            try {
                var items = context.getStockRepository().load();
                Platform.runLater(() -> {
                    if (!isShown(recipe)) return;
                    stock = items;
                    renderIngredients();
                });
            } catch (Exception ignored) {
                // Sin despensa la receta se lee igual: solo falta decir qué hay en casa
            }
        });
    }

    /** Lo que llega tarde, con otra receta ya abierta, no se pinta. */
    private boolean isShown(RecipeDtos.RecipeDto recipe) {
        return currentRecipe != null && recipe.id().equals(currentRecipe.id());
    }

    /** La receta que se está viendo, o null si ninguna. */
    RecipeDtos.RecipeDto shownRecipe() {
        return currentRecipe;
    }

    public void showEmpty() {
        currentRecipe = null;
        stock = null;
        paper.setVisible(false);
    }

    private void say(String text) {
        statusLabel.setText(text == null ? "" : text);
        statusLabel.setVisible(text != null);
    }

    private static void showIfAny(Pane pane) {
        pane.setVisible(!pane.getChildren().isEmpty());
        pane.setManaged(pane.isVisible());
    }

    // ── Cabecera ──────────────────────────────────────────────────────────────

    private void showCover() {
        if (currentRecipe == null) return;
        cover.show(currentRecipe.coverThumbnailUrl(), currentRecipe.title());
        if (!currentPhotos.isEmpty()) cover.swap(currentPhotos.getFirst().url());
    }

    private void renderOrigin() {
        List<String> origin = new ArrayList<>();
        String author = creatorLabel(currentRecipe);
        if (author != null) origin.add("De " + author);
        if (!currentPhotos.isEmpty()) origin.add(UserText.count(currentPhotos.size(), "foto", "fotos"));
        originText.setText(String.join(" · ", origin));
        originText.setVisible(!origin.isEmpty());
        originText.setManaged(!origin.isEmpty());
    }

    private void renderFacts() {
        factTags.getChildren().clear();
        addMinutes("Prep. ", currentRecipe.prepMinutes());
        addMinutes("Fuego ", currentRecipe.cookMinutes());
        String difficulty = UserText.difficulty(currentRecipe.difficulty());
        if (!difficulty.isBlank()) factTags.getChildren().add(Pizarra.factTag(difficulty));
        showIfAny(factTags);
    }

    private void addMinutes(String name, Integer minutes) {
        if (minutes != null && minutes > 0) factTags.getChildren().add(Pizarra.factTag(name + RecipeKitchen.minutesLabel(minutes)));
    }

    private void setServings(int value) {
        servings = value;
        renderServings();
        renderIngredients();
    }

    /** Sin raciones escritas no hay desde dónde calcular. */
    private void renderServings() {
        Integer written = currentRecipe.servings();
        boolean known = written != null && written > 0;
        servingsBox.setVisible(known);
        servingsBox.setManaged(known);
        servingsText.setText(String.valueOf(servings));
        servingsText.setAccessibleText(UserText.count(servings, "ración", "raciones"));
        fewer.setDisable(servings <= 1);
        more.setDisable(servings >= MAX_SERVINGS);
        boolean changed = known && servings != written;
        servingsNote.setText(changed ? "Escrita para " + written : "");
        servingsNote.setVisible(changed);
        servingsNote.setManaged(changed);
    }

    private void toggleCurrentFavorite() {
        if (currentRecipe != null) toggleFavorite(context, currentRecipe.id(), favBtn, this::say);
    }

    // ── Ingredientes y pasos ──────────────────────────────────────────────────

    private void renderContent(List<RecipeDtos.RecipeIngredientDto> ingredients,
                               List<RecipeDtos.RecipeStepDto> steps) {
        this.currentIngredients = ingredients != null ? ingredients : new ArrayList<>();
        this.currentSteps = steps != null ? steps : new ArrayList<>();
        say(null);
        renderIngredients();
        renderSteps();
        loadAndRenderPhotos();
        loadAndRenderRatings();
    }

    private Double quantityOf(RecipeDtos.RecipeIngredientDto ingredient) {
        return RecipeKitchen.scaled(ingredient.quantity(), currentRecipe.servings(), servings);
    }

    private void renderIngredients() {
        ingredientsList.getChildren().clear();
        ingredientsNote.setText("");
        if (currentIngredients.isEmpty()) {
            if (!statusLabel.isVisible()) ingredientsList.getChildren().add(noDataLabel("Esta receta aún no tiene ingredientes."));
            return;
        }
        // Con la despensa vacía no se sabe nada: marcarlo todo como «falta» sería ruido
        boolean pantryKnown = stock != null && stock.stream().anyMatch(item -> !item.deleted());
        int atHome = 0;
        for (var ingredient : currentIngredients) {
            Pantry pantry = pantryKnown
                    ? RecipeKitchen.pantry(ingredient.name(), quantityOf(ingredient), ingredient.unit(), stock, LocalDate.now())
                    : null;
            if (pantry == Pantry.HOME) atHome++;
            ingredientsList.getChildren().add(ingredientRow(ingredient, pantry));
        }
        if (pantryKnown) ingredientsNote.setText(atHome + " de " + currentIngredients.size() + " en casa");
    }

    private Node ingredientRow(RecipeDtos.RecipeIngredientDto ingredient, Pantry pantry) {
        boolean missing = pantry != null && pantry != Pantry.HOME;
        Region ring = Pizarra.CheckRow.ring();
        if (missing) ring.getStyleClass().add("check-ring-missing");

        Text name = new Text(ingredient.name());
        name.getStyleClass().add("ingredient-item");
        TextFlow text = new TextFlow(name);
        List<String> notes = new ArrayList<>();
        if (missing) notes.add(pantry.note);
        if (ingredient.note() != null && !ingredient.note().isBlank()) notes.add(ingredient.note().strip());
        if (!notes.isEmpty()) {
            Text note = new Text(" · " + String.join(" · ", notes));
            note.getStyleClass().add("ingredient-note");
            text.getChildren().add(note);
        }
        text.setMinWidth(0);
        text.setMaxHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(text, Priority.ALWAYS);
        String amount = RecipeKitchen.quantityLabel(quantityOf(ingredient), ingredient.unit());
        Label quantity = new Label(amount);
        quantity.getStyleClass().add("ingredient-quantity");
        quantity.setMinWidth(Region.USE_PREF_SIZE);
        HBox line = new HBox(14, ring, text);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPickOnBounds(false);
        for (Node written : List.of(text, quantity)) written.setMouseTransparent(true);
        if (missing) {
            Button add = new Button("+ Lista");
            add.getStyleClass().add("text-button");
            add.setMinWidth(Region.USE_PREF_SIZE);
            add.setAccessibleText("Añadir " + ingredient.name() + " a la lista de la compra");
            add.setOnAction(e -> addToShoppingList(add, ingredient.name(), quantityOf(ingredient), ingredient.unit()));
            line.getChildren().add(add);
        }
        line.getChildren().add(quantity);

        Pizarra.CheckRow row = new Pizarra.CheckRow(line, ready.contains(ingredient.id()),
                String.join(", ", ingredient.name(), amount, String.join(", ", notes)), -4);
        row.check.selectedProperty().addListener((obs, before, now) -> {
            if (now) ready.add(ingredient.id());
            else ready.remove(ingredient.id());
        });
        return row;
    }

    /** De una en una: dos altas a la vez, sin lista abierta, crearían dos listas. */
    private static final Object SHOPPING = new Object();

    private void addToShoppingList(Button button, String name, Double quantity, String unit) {
        var shopping = context.getShoppingListRepository();
        var scope = shopping.scope();
        // El servidor guarda tres decimales, y al cambiar las raciones salen más
        Double rounded = quantity == null ? null : (Double) BigDecimal.valueOf(quantity).setScale(3, RoundingMode.HALF_UP).doubleValue();
        button.setDisable(true);
        Thread.ofVirtual().start(() -> {
            String result;
            try {
                synchronized (SHOPPING) {
                    var open = shopping.loadAll().stream().filter(list -> !list.completed()).findFirst().orElse(null);
                    boolean already = open != null && shopping.loadItems(open.id()).stream().anyMatch(item -> !item.checked()
                            && ShoppingSuggestions.normalize(item.name()).equals(ShoppingSuggestions.normalize(name)));
                    if (already) {
                        result = name + " ya está en la lista «" + open.name() + "».";
                    } else {
                        var list = open != null ? open : shopping.createList(scope, ShoppingSuggestions.defaultListName(LocalDate.now()));
                        if (list == null || scope.generation() != shopping.generation()) return; // ya hay otra familia puesta
                        int position = open == null ? 0 : shopping.loadItems(open.id()).size();
                        shopping.addItem(list.id(), position, name, rounded, unit, null);
                        result = name + ", en la lista «" + list.name() + "».";
                    }
                }
            } catch (Exception ex) {
                result = "No se ha podido añadir " + name + " a la lista. " + UserText.error(ex);
            }
            String told = result;
            Platform.runLater(() -> {
                button.setDisable(false);
                say(told);
            });
        });
    }

    private void renderSteps() {
        stepsList.getChildren().clear();
        stepsNote.setText("");
        if (currentSteps.isEmpty()) {
            stepsList.getChildren().add(noDataLabel("Esta receta aún no tiene pasos."));
            return;
        }
        long timers = currentSteps.stream().filter(step -> step.timerMinutes() != null && step.timerMinutes() > 0).count();
        String count = UserText.count(currentSteps.size(), "paso", "pasos");
        stepsNote.setText(timers == 0 ? count : count + " · " + timers + " con temporizador");
        int number = 1;
        for (var step : currentSteps) {
            Label order = new Label(String.valueOf(number++));
            order.getStyleClass().add("step-number");
            order.setMinWidth(34);
            Label text = new Label(step.instruction());
            text.setWrapText(true);
            text.setMinHeight(Region.USE_PREF_SIZE);
            text.getStyleClass().add("step-desc");
            VBox body = new VBox(8, text);
            HBox.setHgrow(body, Priority.ALWAYS);
            body.setMinWidth(0);
            if (step.timerMinutes() != null && step.timerMinutes() > 0) {
                Label timer = new Label(RecipeKitchen.minutesLabel(step.timerMinutes()), Pizarra.icon(Icon.TIMER, 17));
                timer.getStyleClass().add("timer-pill");
                body.getChildren().add(timer);
            }
            HBox row = new HBox(10, order, body);
            row.setAlignment(Pos.BASELINE_LEFT);
            row.getStyleClass().add("step-row");
            stepsList.getChildren().add(row);
        }
    }

    // ── Fotos ─────────────────────────────────────────────────────────────────

    private void loadAndRenderPhotos() {
        if (currentRecipe == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        if (currentPhotos.isEmpty()) photosStatusLabel.setText("Cargando fotos…");

        Thread.ofVirtual().start(() -> {
            try {
                var photos = context.getRecipeRepository().loadPhotos(familyId(recipe), recipe.id());
                Platform.runLater(() -> {
                    if (!isShown(recipe)) return;
                    currentPhotos = photos != null ? photos : new ArrayList<>();
                    renderPhotos();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (isShown(recipe)) photosStatusLabel.setText("No se han podido cargar las fotos. " + UserText.error(ex));
                });
            }
        });
    }

    private void renderPhotos() {
        photosList.getChildren().setAll(currentPhotos.stream().map(this::buildPhotoNode).toList());
        photosStatusLabel.setText(currentPhotos.isEmpty() ? "Sin fotos todavía. Se añaden en «Más acciones»." : "");
        renderOrigin();
        showCover();
    }

    private Node buildPhotoNode(RecipeDtos.RecipePhotoResponse photo) {
        RecipeThumbnail thumb = new RecipeThumbnail(context, 132, 98, 10);
        thumb.show(photo.thumbnailUrl() != null && !photo.thumbnailUrl().isBlank() ? photo.thumbnailUrl() : photo.url(),
                currentRecipe.title());

        MenuItem deleteItem = action("Eliminar foto", () -> deletePhoto(photo));
        ContextMenu menu = new ContextMenu(deleteItem);
        DialogStyler.apply(menu);
        thumb.setOnContextMenuRequested(e -> menu.show(thumb, e.getScreenX(), e.getScreenY()));

        VBox box = new VBox(4, thumb);
        if (photo.caption() != null && !photo.caption().isBlank()) {
            Label caption = new Label(photo.caption());
            caption.getStyleClass().add("recipe-meta");
            caption.setMaxWidth(132);
            caption.setWrapText(true);
            box.getChildren().add(caption);
        }
        return box;
    }

    private void chooseAndUploadPhoto() {
        if (currentRecipe == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Añadir foto");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Imágenes (JPG, PNG, WebP)", "*.jpg", "*.jpeg", "*.png", "*.webp")
        );
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        String contentType = contentType(file);
        addPhotoItem.setDisable(true);
        photosStatusLabel.setText("Subiendo foto...");

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().uploadPhoto(familyId(recipe), recipe.id(), file, contentType, null);
                Platform.runLater(() -> {
                    addPhotoItem.setDisable(false);
                    loadAndRenderPhotos();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    addPhotoItem.setDisable(false);
                    photosStatusLabel.setText("No se ha podido subir la foto. " + UserText.imageError(ex));
                });
            }
        });
    }

    private void deletePhoto(RecipeDtos.RecipePhotoResponse photo) {
        if (currentRecipe == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        photosStatusLabel.setText("Eliminando foto...");

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().deletePhoto(familyId(recipe), recipe.id(), photo.id());
                Platform.runLater(this::loadAndRenderPhotos);
            } catch (Exception ex) {
                Platform.runLater(() -> photosStatusLabel.setText("No se ha podido eliminar la foto. " + UserText.error(ex)));
            }
        });
    }

    // ── Valoraciones (estrellas 1-5, punto 9 del roadmap) ────────────────────

    private void loadAndRenderRatings() {
        if (currentRecipe == null) return;
        RecipeDtos.RecipeDto recipe = currentRecipe;
        if (ratingsBox.getChildren().isEmpty()) ratingsStatusLabel.setText("Cargando valoraciones…");

        Thread.ofVirtual().start(() -> {
            try {
                var ratings = context.getRecipeRepository().loadRatings(recipe.id());
                Platform.runLater(() -> {
                    if (!isShown(recipe)) return;
                    renderRatings(ratings);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (isShown(recipe)) ratingsStatusLabel.setText("No se han podido cargar las valoraciones. " + UserText.error(ex));
                });
            }
        });
    }

    private void renderRatings(List<RecipeDtos.RecipeRatingResponse> ratings) {
        ratingsBox.getChildren().clear();
        ratingsStatusLabel.setText("");
        String myUserId = context.getSession().getUserId();

        RecipeDtos.RecipeRatingResponse myRating = null;
        List<RecipeDtos.RecipeRatingResponse> others = new ArrayList<>();
        double sum = 0;
        for (var rating : ratings) {
            sum += rating.stars();
            if (rating.userId() != null && rating.userId().equals(myUserId)) {
                myRating = rating;
            } else {
                others.add(rating);
            }
        }
        renderAverage(ratings.isEmpty() ? 0 : sum / ratings.size(), ratings.size());

        ratingsBox.getChildren().add(buildMyRatingEditor(myRating));

        for (var rating : others) {
            VBox box = new VBox(2);
            box.getStyleClass().add("rating-box");
            Label author = new Label(rating.userDisplayName() != null ? rating.userDisplayName() : "Alguien de la familia");
            author.getStyleClass().add("rating-author");
            HBox header = new HBox(10, author, stars(rating.stars()));
            header.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(header);
            if (rating.comment() != null && !rating.comment().isBlank()) {
                Label comment = new Label(rating.comment());
                comment.setWrapText(true);
                comment.getStyleClass().add("step-desc");
                box.getChildren().add(comment);
            }
            ratingsBox.getChildren().add(box);
        }
    }

    /** Editor de la valoracion propia: 5 estrellas clicables + comentario opcional. */
    private Node buildMyRatingEditor(RecipeDtos.RecipeRatingResponse myRating) {
        VBox editor = new VBox(6);
        editor.getStyleClass().add("rating-box");

        Label title = new Label("Tu valoración");
        title.getStyleClass().add("rating-author");

        int[] selected = {myRating != null ? myRating.stars() : 0};
        HBox starsRow = new HBox(2);
        List<Button> starButtons = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            int value = i;
            Button star = Pizarra.iconButton(Icon.STAR, UserText.count(value, "estrella", "estrellas"), () -> {
                selected[0] = value;
                paintStars(starButtons, value);
            });
            star.getStyleClass().add("star-button");
            starButtons.add(star);
        }
        paintStars(starButtons, selected[0]);
        starsRow.getChildren().setAll(starButtons);

        TextField commentField = new TextField(myRating != null && myRating.comment() != null ? myRating.comment() : "");
        commentField.setPromptText("Comentario (opcional)");

        Button saveBtn = new Button(myRating == null ? "Valorar" : "Actualizar");
        saveBtn.getStyleClass().add("action-button-secondary");
        RecipeDtos.RecipeRatingResponse existing = myRating;
        saveBtn.setOnAction(e -> {
            if (selected[0] < 1) {
                ratingsStatusLabel.setText("Selecciona entre 1 y 5 estrellas.");
                return;
            }
            String comment = commentField.getText().trim();
            String commentOrNull = comment.isBlank() ? null : comment;
            saveBtn.setDisable(true);
            RecipeDtos.RecipeDto recipe = currentRecipe;
            Thread.ofVirtual().start(() -> {
                try {
                    if (existing == null) {
                        context.getRecipeRepository().createRating(recipe.id(), selected[0], commentOrNull);
                    } else {
                        context.getRecipeRepository().updateRating(recipe.id(), existing.id(), selected[0], commentOrNull);
                    }
                    Platform.runLater(this::loadAndRenderRatings);
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        saveBtn.setDisable(false);
                        ratingsStatusLabel.setText("No se ha podido guardar la valoración.");
                    });
                }
            });
        });

        HBox actions = new HBox(8, saveBtn);
        if (myRating != null) {
            Button removeBtn = new Button("Eliminar");
            removeBtn.getStyleClass().addAll("action-button-secondary", "delete-button");
            removeBtn.setOnAction(e -> {
                removeBtn.setDisable(true);
                RecipeDtos.RecipeDto recipe = currentRecipe;
                Thread.ofVirtual().start(() -> {
                    try {
                        context.getRecipeRepository().deleteRating(recipe.id(), existing.id());
                        Platform.runLater(this::loadAndRenderRatings);
                    } catch (Exception ex) {
                        Platform.runLater(() -> {
                            removeBtn.setDisable(false);
                            ratingsStatusLabel.setText("No se ha podido eliminar la valoración.");
                        });
                    }
                });
            });
            actions.getChildren().add(removeBtn);
        }

        editor.getChildren().addAll(title, starsRow, commentField, actions);
        return editor;
    }

    private static void paintStars(List<Button> buttons, int stars) {
        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).setGraphic(Pizarra.icon(Icon.STAR, 26, i < stars ? "star-on" : "star-off"));
        }
    }

    private static HBox stars(int stars) {
        HBox row = new HBox(3);
        for (int i = 1; i <= 5; i++) row.getChildren().add(Pizarra.icon(Icon.STAR, 18, i <= stars ? "star-on" : "star-off"));
        row.setAccessibleText(stars + " de 5 estrellas");
        return row;
    }

    /** «★★★★★ 4,9 · 12 valoraciones», bajo el título. Sin valoraciones no se dice nada. */
    private void renderAverage(double value, int count) {
        average.getChildren().clear();
        if (count > 0) {
            Label text = new Label(String.format(Locale.forLanguageTag("es"), "%.1f · %s", value,
                    UserText.count(count, "valoración", "valoraciones")));
            text.getStyleClass().add("rating-average");
            HBox.setMargin(text, new Insets(0, 0, 0, 6));
            average.getChildren().addAll(stars((int) Math.round(value)), text);
        }
        showIfAny(average);
    }

    // ── Busqueda web simple (punto 8 del roadmap, sin backend ni IA) ──────────

    private void openWebSearch() {
        if (currentRecipe == null) return;
        String query = java.net.URLEncoder.encode("receta " + currentRecipe.title(), StandardCharsets.UTF_8);
        String url = "https://www.google.com/search?q=" + query;
        Thread.ofVirtual().start(() -> {
            try {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    say("No se pudo abrir el navegador.");
                });
            }
        });
    }

    // ── Cooking mode ──────────────────────────────────────────────────────────

    private void openCookingMode() {
        if (currentRecipe == null) return;
        String recipeId = currentRecipe.id();
        List<CookingView.Ingredient> ingredients = currentIngredients.stream().map(ingredient -> new CookingView.Ingredient(
                ingredient.id(), ingredient.name(), RecipeKitchen.quantityLabel(quantityOf(ingredient), ingredient.unit()),
                ingredient.note())).toList();
        CookingView.open(getScene().getWindow(), currentRecipe.title(), currentSteps, ingredients, servings, ready, (id, now) -> {
            if (currentRecipe == null || !recipeId.equals(currentRecipe.id())) return; // aquí ya hay otra receta
            if (now) ready.add(id);
            else ready.remove(id);
            renderIngredients();
        });
    }

    // ── Favorito ──────────────────────────────────────────────────────────────

    /** Un favorito ha cambiado aquí, en las fichas o en otro dispositivo. */
    void favoritesChanged() {
        if (currentRecipe != null) {
            paintHeart(favBtn, context.getFavoriteRepository().findByRecipeId(currentRecipe.id()).isPresent());
        }
    }

    static void paintHeart(Button heart, boolean favorite) {
        if (Objects.equals(heart.getProperties().put("favorite", favorite), favorite)) return;
        heart.setGraphic(Pizarra.icon(favorite ? Icon.HEART : Icon.HEART_OUTLINE, 22, favorite ? "icon-primary" : "icon-muted"));
        Pizarra.name(heart, favorite ? "Quitar de favoritas" : "Añadir a favoritas");
    }

    /** La caché se cambia en el hilo de JavaFX, y con eso se repintan los corazones de las fichas y del detalle. */
    static void toggleFavorite(AppContext context, String recipeId, Button heart, Consumer<String> onError) {
        var favorites = context.getFavoriteRepository();
        var existing = favorites.findByRecipeId(recipeId);
        String family = context.getSession().getFamilyId();
        heart.setDisable(true);
        Thread.ofVirtual().start(() -> {
            try {
                if (existing.isPresent()) favorites.remove(existing.get().id());
                var added = existing.isPresent() ? null : favorites.add(recipeId);
                Platform.runLater(() -> {
                    heart.setDisable(false);
                    if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                    if (added != null) favorites.getCache().replaceOrAdd(added, f -> recipeId.equals(f.recipeId()));
                    else favorites.getCache().replaceAll(favorites.getCache().getItems().stream()
                            .filter(f -> !recipeId.equals(f.recipeId())).toList());
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    heart.setDisable(false);
                    onError.accept("No se ha podido cambiar el favorito. " + UserText.error(ex));
                });
            }
        });
    }

    /** Lo que se pidió de una receta no abre nada si ya se ha salido, cambiado de pantalla o abierto otra. */
    private boolean stillShows(RecipeDtos.RecipeDto recipe) {
        return getScene() != null && currentRecipe != null && recipe.id().equals(currentRecipe.id());
    }

    // ── Edit ──────────────────────────────────────────────────────────────────

    private void openEditForm() {
        if (currentRecipe == null) return;
        RecipeDtos.RecipeDto recipe = currentRecipe;
        say("Cargando datos para editar...");

        Thread.ofVirtual().start(() -> {
            try {
                var ingredients = context.getRecipeRepository().loadIngredients(recipe.id());
                var steps = context.getRecipeRepository().loadSteps(recipe.id());
                Platform.runLater(() -> {
                    if (!stillShows(recipe)) return;
                    say(null);
                    var dialog = RecipeFormDialog.forEdit(
                            getScene().getWindow(), context,
                            recipe, ingredients, steps,
                            updated -> {
                                load(updated);
                                onRecipeChanged.run();
                            }
                    );
                    dialog.show();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    say("No se pudieron cargar los datos.");
                });
            }
        });
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    private void confirmDelete() {
        if (currentRecipe == null) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Eliminar receta");
        confirm.setHeaderText("¿Eliminar \"" + currentRecipe.title() + "\"?");
        confirm.setContentText("Esta acción no se puede deshacer.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);

        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) doDelete();
        });
    }

    private void doDelete() {
        String recipeId = currentRecipe.id();
        say("Eliminando...");

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().delete(recipeId);
                Platform.runLater(() -> {
                    if (currentRecipe != null && recipeId.equals(currentRecipe.id())) showEmpty();
                    onRecipeChanged.run();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    say("No se ha podido eliminar la receta. " + UserText.error(ex));
                });
            }
        });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void copyToClipboard() {
        if (currentRecipe == null) return;
        var sb = new StringBuilder();

        sb.append("🍳  ").append(currentRecipe.title()).append("\n");

        // Meta
        var meta = new ArrayList<String>();
        if (currentRecipe.servings() != null) meta.add(currentRecipe.servings() + " porciones");
        int totalMin = (currentRecipe.prepMinutes() != null ? currentRecipe.prepMinutes() : 0)
                     + (currentRecipe.cookMinutes() != null ? currentRecipe.cookMinutes() : 0);
        if (totalMin > 0) meta.add(totalMin + " min");
        if (currentRecipe.difficulty() != null) meta.add(UserText.difficulty(currentRecipe.difficulty()));
        if (!meta.isEmpty()) sb.append(String.join("  ·  ", meta)).append("\n");

        if (currentRecipe.description() != null && !currentRecipe.description().isBlank()) {
            sb.append("\n").append(currentRecipe.description()).append("\n");
        }

        // Ingredients
        if (!currentIngredients.isEmpty()) {
            sb.append("\n🥗  Ingredientes\n");
            for (var ing : currentIngredients) {
                sb.append("• ").append(ing.name());
                if (ing.quantity() != null) {
                    sb.append("  —  ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
                    if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
                }
                sb.append("\n");
            }
        }

        // Steps
        if (!currentSteps.isEmpty()) {
            sb.append("\n👨‍🍳  Preparación\n");
            int num = 1;
            for (var step : currentSteps) {
                sb.append(num++).append(". ").append(step.instruction());
                if (step.timerMinutes() != null) sb.append("  [").append(step.timerMinutes()).append(" min]");
                sb.append("\n");
            }
        }

        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString().trim());
        Clipboard.getSystemClipboard().setContent(content);
        say("Receta copiada al portapapeles ✓");
    }

    private void openCopyToFamilyDialog() {
        if (currentRecipe == null) return;
        RecipeDtos.RecipeDto recipe = currentRecipe;
        copyFamilyItem.setDisable(true);
        say("Cargando familias...");
        String sourceFamilyId = familyId(recipe);

        Thread.ofVirtual().start(() -> {
            try {
                FamilyDtos.FamilyResponse[] families = context.getFamilyRepository().loadMyFamilies();
                List<FamilyTarget> targets = java.util.Arrays.stream(families)
                        .filter(family -> family.id() != null && !family.id().equals(sourceFamilyId))
                        .filter(family -> isWritableRole(family.role()))
                        .map(family -> new FamilyTarget(family.id(), family.name(), family.role()))
                        .toList();
                Platform.runLater(() -> showCopyToFamilyDialog(recipe, targets));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    copyFamilyItem.setDisable(false);
                    say("No se pudieron cargar las familias.");
                });
            }
        });
    }

    private void showCopyToFamilyDialog(RecipeDtos.RecipeDto recipe, List<FamilyTarget> targets) {
        copyFamilyItem.setDisable(false);
        if (!stillShows(recipe)) return;
        if (targets.isEmpty()) {
            say("No hay otra familia donde puedas crear recetas.");
            return;
        }

        ComboBox<FamilyTarget> targetBox = new ComboBox<>();
        targetBox.getItems().setAll(targets);
        targetBox.getSelectionModel().selectFirst();
        targetBox.setMaxWidth(Double.MAX_VALUE);

        VBox content = new VBox(10,
                new Label("Familia destino"),
                targetBox,
                new Label("Se copiarán la receta y sus fotos (título, descripción, tiempos, ingredientes y pasos). Las valoraciones no se copian."));
        content.setPrefWidth(420);

        Dialog<FamilyTarget> dialog = new Dialog<>();
        dialog.setTitle("Copiar receta a otra familia");
        dialog.setHeaderText(recipe.title());
        dialog.initOwner(getScene().getWindow());
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(dialog);
        dialog.setResultConverter(button -> button == ButtonType.OK
                ? targetBox.getSelectionModel().getSelectedItem()
                : null);
        dialog.showAndWait().ifPresent(target -> copyRecipeToFamily(recipe, target));
    }

    private void copyRecipeToFamily(RecipeDtos.RecipeDto recipe, FamilyTarget target) {
        copyFamilyItem.setDisable(true);
        say("Copiando receta...");
        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().copyToFamily(recipe, target.id());
                Platform.runLater(() -> {
                    copyFamilyItem.setDisable(false);
                    say("Receta y fotos copiadas a " + target.name() + ".");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    copyFamilyItem.setDisable(false);
                    say("No se pudo copiar la receta.");
                });
            }
        });
    }

    private boolean isWritableRole(String role) {
        if (role == null) return false;
        String normalized = role.trim().toUpperCase(java.util.Locale.ROOT);
        return "OWNER".equals(normalized) || "ADMIN".equals(normalized);
    }

    private void exportToFile() {
        if (currentRecipe == null) return;

        var sb = new StringBuilder();
        sb.append("🍳  ").append(currentRecipe.title()).append("\n");

        var meta = new java.util.ArrayList<String>();
        if (currentRecipe.servings() != null) meta.add(currentRecipe.servings() + " porciones");
        int totalMin = (currentRecipe.prepMinutes() != null ? currentRecipe.prepMinutes() : 0)
                     + (currentRecipe.cookMinutes() != null ? currentRecipe.cookMinutes() : 0);
        if (totalMin > 0) meta.add(totalMin + " min");
        if (currentRecipe.difficulty() != null) meta.add(UserText.difficulty(currentRecipe.difficulty()));
        if (!meta.isEmpty()) sb.append(String.join("  ·  ", meta)).append("\n");

        if (currentRecipe.description() != null && !currentRecipe.description().isBlank()) {
            sb.append("\n").append(currentRecipe.description()).append("\n");
        }

        if (!currentIngredients.isEmpty()) {
            sb.append("\n🥗  Ingredientes\n");
            for (var ing : currentIngredients) {
                sb.append("• ").append(ing.name());
                if (ing.quantity() != null) {
                    sb.append("  —  ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
                    if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
                }
                sb.append("\n");
            }
        }

        if (!currentSteps.isEmpty()) {
            sb.append("\n👨‍🍳  Preparación\n");
            int num = 1;
            for (var step : currentSteps) {
                sb.append(num++).append(". ").append(step.instruction());
                if (step.timerMinutes() != null) sb.append("  [").append(step.timerMinutes()).append(" min]");
                sb.append("\n");
            }
        }

        String text = sb.toString().trim();
        String safeTitle = currentRecipe.title().replaceAll("[\\\\/:*?\"<>|]", "_").trim();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar receta");
        chooser.setInitialFileName(safeTitle + ".txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texto plano", "*.txt"));
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) return;

        try {
            Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
            say("Receta exportada: " + file.getName() + " ✓");
        } catch (Exception ex) {
            say("No se ha podido exportar. " + UserText.error(ex));
        }
    }

    private void exportToPdf() {
        if (currentRecipe == null) return;

        String safeTitle = currentRecipe.title().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar receta como PDF");
        chooser.setInitialFileName(safeTitle + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) return;

        say("Exportando PDF...");

        Thread.ofVirtual().start(() -> {
            try (PDDocument document = new PDDocument()) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);

                PDType1Font titleFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
                PDType1Font textFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                float y = 760;

                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    y = writeLine(content, currentRecipe.title(), titleFont, 18, 50, y);
                    y -= 10;

                    String meta = buildMeta(currentRecipe);
                    if (!meta.isBlank()) {
                        y = writeLine(content, meta, textFont, 12, 50, y);
                        y -= 18;
                    }

                    y = writeLine(content, "🥗 Ingredientes", titleFont, 14, 50, y);
                    for (var ing : currentIngredients) {
                        y = writeLine(content, "• " + ingredientText(ing), textFont, 12, 62, y);
                    }

                    y -= 12;
                    y = writeLine(content, "👨‍🍳 Pasos", titleFont, 14, 50, y);
                    int stepNumber = 1;
                    for (var step : currentSteps) {
                        String text = stepNumber++ + ". " + step.instruction();
                        if (step.timerMinutes() != null) text += " [" + step.timerMinutes() + " min]";
                        y = writeLine(content, text, textFont, 12, 62, y);
                    }
                }

                document.save(file);
                Platform.runLater(() -> {
                    say("PDF exportado: " + file.getName() + " ✓");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    say("No se ha podido exportar el PDF. " + UserText.error(ex));
                });
            }
        });
    }

    private float writeLine(PDPageContentStream content, String text, PDType1Font font, int size, float x, float y) throws java.io.IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(pdfSafeText(text));
        content.endText();
        return y - size - 6;
    }

    private String ingredientText(RecipeDtos.RecipeIngredientDto ing) {
        var sb = new StringBuilder(ing.name());
        if (ing.quantity() != null) {
            sb.append(" - ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
            if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
        }
        return sb.toString();
    }

    private String pdfSafeText(String text) {
        if (text == null) return "";
        return text.replace("🥗", "")
                .replace("👨‍🍳", "")
                .replace("•", "-")
                .replace("—", "-")
                .trim();
    }

    private static Label noDataLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("no-data-label");
        return l;
    }

    private String familyId(RecipeDtos.RecipeDto recipe) {
        return recipe.familyId() != null ? recipe.familyId() : context.getSession().getFamilyId();
    }

    private String contentType(File file) {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private String buildMeta(RecipeDtos.RecipeDto r) {
        StringBuilder sb = new StringBuilder();
        if (r.servings() != null) sb.append(r.servings()).append(" personas  ");
        if (r.prepMinutes() != null) sb.append("Prep: ").append(r.prepMinutes()).append(" min  ");
        if (r.cookMinutes() != null) sb.append("Cocción: ").append(r.cookMinutes()).append(" min  ");
        if (r.difficulty() != null) sb.append(UserText.difficulty(r.difficulty()));
        String creator = creatorLabel(r);
        if (creator != null) sb.append("  ·  Por ").append(creator);
        return sb.toString().trim();
    }

    static String creatorLabel(RecipeDtos.RecipeDto r) {
        return r.createdByDisplayName() != null && !r.createdByDisplayName().isBlank()
                ? r.createdByDisplayName()
                : null;
    }

    private record FamilyTarget(String id, String name, String role) {
        @Override
        public String toString() {
            return name != null && !name.isBlank() ? name : "Familia";
        }
    }
}
