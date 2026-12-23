package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.BooleanBinding;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.FavoriteDtos.FavoriteRecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.Filters;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeListState;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/** El recetario: las fichas a la izquierda y, al lado, la receta abierta o la pizarra de hoy. */
public class RecipeListView extends HBox {

    private static final int PAGE_SIZE = 30;

    private final AppContext context;
    private final ObservableList<RecipeDto> shown = FXCollections.observableArrayList();
    private final VBox column = new VBox(14);
    private final ListView<RecipeDto> listView = new ListView<>(shown);
    private final TodayBoard today;
    private final RecipeDetailView detailView;
    private final TextField searchField = new TextField();
    private final Label statusLabel = new Label();
    private final ToggleButton allTag = Pizarra.filterTag("Todas", null);
    private final ToggleButton favoritesTag = Pizarra.filterTag("Favoritas", Icon.HEART_OUTLINE);
    private final ToggleButton easyTag = Pizarra.filterTag("Fácil", null);
    private final ToggleButton quickTag = Pizarra.filterTag("30 min o menos", null);
    private final ComboBox<RecipeBook.Order> orderBox = new ComboBox<>(FXCollections.observableArrayList(RecipeBook.Order.values()));
    private final Button loadMoreBtn = new Button("Cargar más recetas");
    private final Button todayBtn = new Button("Hoy");
    private final VBox skeletonPane = buildSkeletonPane();
    private Timeline skeletonShimmer;

    private final RecipeListState state = new RecipeListState();
    private Filters filters = Filters.NONE;
    private long totalInServer;
    private boolean loadingFirst;
    private boolean loadingMore;
    private boolean loadFailed;
    /** Sube con cada recarga: la respuesta de una anterior ya no vale. */
    private int round;
    /** Mientras se recarga la lista, la selección se pierde sin que nadie haya elegido otra receta. */
    private boolean replacingItems;
    private boolean openedFromSearch;

    public RecipeListView(AppContext context, Runnable onPlan) {
        this.context = context;
        this.today = new TodayBoard(this::openFromBoard, onPlan);
        this.detailView = new RecipeDetailView(context, this::refresh, today);
        build();
    }

    private void build() {
        getStyleClass().add("recipe-list-view");

        Label title = new Label("Recetario");
        title.getStyleClass().add("book-title");
        title.setMinWidth(Region.USE_PREF_SIZE);
        todayBtn.getStyleClass().add("text-button");
        todayBtn.setMinWidth(Region.USE_PREF_SIZE);
        todayBtn.setAccessibleText("Volver a la pizarra de hoy");
        todayBtn.setOnAction(e -> closeRecipe());
        Button newRecipeBtn = Pizarra.iconButton(Icon.PLUS, "Nueva receta", this::openNewRecipeForm);
        newRecipeBtn.getStyleClass().add("icon-button-primary");
        HBox head = new HBox(6, title, spacer(), todayBtn, newRecipeBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Buscar receta");
        searchField.getStyleClass().addAll("search-field", "book-search");
        searchField.textProperty().addListener((obs, old, query) -> setFilters(filters.withQuery(query)));
        StackPane searchIcon = Pizarra.icon(Icon.SEARCH, 22, "icon-muted");
        searchIcon.setMouseTransparent(true);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 14));
        StackPane search = new StackPane(searchField, searchIcon);
        search.setAlignment(Pos.CENTER_LEFT);

        allTag.setOnAction(e -> setFilters(new Filters(filters.query(), false, null, false, filters.order())));
        favoritesTag.setOnAction(e -> setFilters(
                new Filters(filters.query(), !filters.favorites(), filters.difficulty(), filters.quick(), filters.order())));
        easyTag.setOnAction(e -> setFilters(
                new Filters(filters.query(), filters.favorites(), filters.difficulty() == null ? "EASY" : null, filters.quick(), filters.order())));
        quickTag.setOnAction(e -> setFilters(
                new Filters(filters.query(), filters.favorites(), filters.difficulty(), !filters.quick(), filters.order())));
        FlowPane tags = new FlowPane(9, 9, allTag, favoritesTag, easyTag, quickTag);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        orderBox.getStyleClass().add("order-box");
        orderBox.setValue(filters.order());
        orderBox.setAccessibleText("Orden de las recetas");
        orderBox.valueProperty().addListener((obs, old, order) -> setFilters(
                new Filters(filters.query(), filters.favorites(), filters.difficulty(), filters.quick(), order)));
        HBox count = new HBox(8, statusLabel, orderBox);
        count.setAlignment(Pos.CENTER_LEFT);

        listView.getStyleClass().add("recipe-list");
        listView.setCellFactory(lv -> new RecipeCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, recipe) -> {
            if (replacingItems) return;
            openedFromSearch = false;
            if (recipe != null) detailView.load(recipe);
            else detailView.showEmpty();
            updateTodayBtn();
        });
        skeletonPane.setVisible(false);
        skeletonPane.setMouseTransparent(true);
        StackPane cards = new StackPane(listView, skeletonPane);
        VBox.setVgrow(cards, Priority.ALWAYS);
        VBox.setMargin(cards, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        // La lista sale de las cachés: se rehace sola tras sincronizar o cambiar un favorito
        context.getRecipeRepository().getCache().getItems().addListener((ListChangeListener<RecipeDto>) change -> showFiltered());
        context.getFavoriteRepository().getCache().getItems().addListener((ListChangeListener<FavoriteRecipeDto>) change -> {
            detailView.favoritesChanged();
            showFiltered();
            listView.refresh();
        });

        loadMoreBtn.getStyleClass().add("action-button-secondary");
        loadMoreBtn.setMaxWidth(Double.MAX_VALUE);
        loadMoreBtn.setOnAction(e -> loadNextPage());

        VBox column = this.column;
        column.getChildren().setAll( head, search, tags, count, cards, loadMoreBtn);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        // 452 de la maqueta; en una ventana pequeña cede sitio a la receta
        column.minWidthProperty().bind(widthProperty().multiply(0.4).map(w -> Math.clamp(w.doubleValue(), 345, 452)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        HBox.setHgrow(detailView, Priority.ALWAYS);
        getChildren().addAll(column, detailView);

        detailView.showEmpty();
        updateTodayBtn();
        setFilters(filters);
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    // ── Abrir y cerrar ────────────────────────────────────────────────────────

    /** Abre la receta elegida en la búsqueda, aunque no esté en la página cargada. */
    public void open(RecipeDto recipe) {
        searchField.clear();
        openedFromSearch = true;
        detailView.load(recipe);
        select(recipe, true);
        updateTodayBtn();
    }

    private void openFromBoard(RecipeDto recipe) {
        detailView.load(recipe);
        select(recipe, true);
        updateTodayBtn();
    }

    private void closeRecipe() {
        replacingItems = true;
        listView.getSelectionModel().clearSelection();
        replacingItems = false;
        openedFromSearch = false;
        detailView.showEmpty();
        updateTodayBtn();
    }

    private void updateTodayBtn() {
        todayBtn.setVisible(detailView.shownRecipe() != null);
    }

    private void select(RecipeDto recipe, boolean scroll) {
        replacingItems = true;
        listView.getSelectionModel().clearSelection();
        for (int i = 0; recipe != null && i < shown.size(); i++) {
            if (recipe.id().equals(shown.get(i).id())) {
                listView.getSelectionModel().select(i);
                if (scroll) listView.scrollTo(i);
                break;
            }
        }
        replacingItems = false;
    }

    // ── Filtros ───────────────────────────────────────────────────────────────

    private void setFilters(Filters next) {
        filters = next;
        allTag.setSelected(!next.narrowed());
        favoritesTag.setSelected(next.favorites());
        easyTag.setSelected(next.difficulty() != null);
        quickTag.setSelected(next.quick());
        loadFailed = false;
        showFiltered();
    }

    /** Rehace las fichas sin cerrar la receta que se está viendo ni mover la lista si no cambia nada. */
    private void showFiltered() {
        List<RecipeDto> all = context.getRecipeRepository().getCache().getItems();
        Set<String> favorites = context.getFavoriteRepository().getCache().getItems().stream()
                .map(FavoriteRecipeDto::recipeId).collect(Collectors.toSet());
        List<RecipeDto> next = filters.apply(all, favorites);
        if (!shown.equals(next)) {
            replacingItems = true;
            shown.setAll(next);
            replacingItems = false;
            select(detailView.shownRecipe(), false);
        }
        today.render(all);
        updateStatus();
        // El recetario llega por páginas: buscar, filtrar u ordenar solo lo descargado daría un resultado a medias
        boolean needsAll = filters.needsWholeBook() || today.waitsFor(all);
        if (needsAll && state.hasMore() && !loadingFirst && !loadingMore && !loadFailed) loadNextPage();
    }

    private void updateStatus() {
        boolean more = state.hasMore();
        boolean plain = !filters.needsWholeBook();
        loadMoreBtn.setVisible(more && (plain || loadFailed));
        loadMoreBtn.setManaged(loadMoreBtn.isVisible());
        loadMoreBtn.setDisable(loadingMore);
        loadMoreBtn.setText(loadFailed ? "Reintentar" : state.loadMoreText());
        if (loadingFirst) {
            statusLabel.setText("Cargando…");
        } else if (loadFailed) {
            statusLabel.setText("No se han podido cargar todas las recetas.");
        } else if (more && !plain) {
            statusLabel.setText("Buscando en todo el recetario…");
        } else {
            long count = more ? totalInServer : shown.size();
            statusLabel.setText(UserText.count((int) count, "receta", "recetas"));
        }
        listView.setPlaceholder(loadingFirst || more && !plain ? new Region() : emptyState());
    }

    private Region emptyState() {
        if (loadFailed) {
            return emptyState("No se han podido cargar las recetas", "Comprueba la conexión y prueba otra vez.", "Reintentar", this::refresh);
        }
        if (!filters.query().isBlank()) {
            return emptyState("Sin resultados para «" + filters.query().strip() + "»", "Prueba con otra palabra del título.", null, null);
        }
        if (filters.narrowed()) {
            return emptyState("Ninguna receta cumple esos filtros", "Pulsa «Todas» para volver a verlas.", null, null);
        }
        return emptyState("Sin recetas aún", "Empieza a guardar las recetas de tu familia y construid vuestro recetario.",
                "Crear la primera receta", this::openNewRecipeForm);
    }

    private static Region emptyState(String title, String text, String actionText, Runnable action) {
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

    // ── Carga ─────────────────────────────────────────────────────────────────

    public void refresh() {
        int started = ++round;
        loadingFirst = true;
        loadingMore = false;
        loadFailed = false;
        state.reset();
        updateStatus();
        if (shown.isEmpty()) startSkeletonShimmer();
        String family = context.getSession().getFamilyId();
        if (!Objects.equals(family, boardFamily)) {
            if (boardFamily != null) closeRecipe();
            boardFamily = family;
            today.clear();
            today.render(List.of());
        }
        Thread.ofVirtual().start(() -> {
            try {
                var page = context.getRecipeRepository().loadPage(family, 0, PAGE_SIZE);
                onScreen(started, family, () -> {
                    loadingFirst = false;
                    totalInServer = page.totalItems();
                    state.onFirstPageLoaded(page.totalPages());
                    stopSkeletonShimmer();
                    showFirstPage(RecipeListState.firstPage(page.items()));
                });
            } catch (Exception ex) {
                onScreen(started, family, () -> {
                    loadingFirst = false;
                    loadFailed = true;
                    stopSkeletonShimmer();
                    updateStatus();
                });
            }
        });
        loadAround(started, family);
    }

    /** Familia de la que habla la pizarra: la de otra no se enseña ni un momento. */
    private String boardFamily;

    /** Menú y despensa para la pizarra, y favoritos. Si algo falla, el recetario se ve igual. */
    private void loadAround(int started, String family) {
        var favoriteCache = context.getFavoriteRepository().getCache();
        List<FavoriteRecipeDto> before = List.copyOf(favoriteCache.getItems());
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Thread.ofVirtual().start(() -> {
            List<MenuItemDto> menu = orNull(() -> context.getMenuRepository().loadForWeek(monday));
            List<StockItemDto> stock = orNull(() -> context.getStockRepository().load());
            List<FavoriteRecipeDto> favorites = orNull(() -> context.getFavoriteRepository().loadAll(family));
            onScreen(started, family, () -> {
                today.show(menu, stock);
                // Si entretanto se ha marcado o ha sincronizado algo, eso es más nuevo que esta respuesta
                if (favorites != null && before.equals(favoriteCache.getItems())) favoriteCache.replaceAll(favorites);
                showFiltered();
            });
        });
    }

    private static <T> T orNull(Callable<T> call) {
        try {
            return call.call();
        } catch (Exception ex) {
            return null;
        }
    }

    /** Lo que llega tarde, tras otra recarga o con otra familia puesta, se descarta. */
    private void onScreen(int started, String family, Runnable change) {
        Platform.runLater(() -> {
            if (started == round && Objects.equals(family, context.getSession().getFamilyId())) change.run();
        });
    }

    private void showFirstPage(List<RecipeDto> items) {
        RecipeDto open = detailView.shownRecipe();
        // La que venía de otra página no falta porque la hayan borrado: sincronizar no se la quita a quien la lee
        boolean fromLaterPage = open != null && context.getRecipeRepository().getCache().getItems().stream()
                .skip(PAGE_SIZE).anyMatch(recipe -> open.id().equals(recipe.id()));
        context.getRecipeRepository().getCache().replaceAll(items);
        showFiltered();
        RecipeDto kept = RecipeListState.afterRefresh(items, open, openedFromSearch || fromLaterPage);
        openedFromSearch |= kept != null && fromLaterPage;
        if (kept != null) {
            detailView.load(kept);
            select(kept, true);
        } else {
            closeRecipe();
        }
    }

    /** Al añadir otra página la lista no se mueve de donde estaba, y la receta abierta es la misma. */
    private void loadNextPage() {
        loadingMore = true;
        loadFailed = false;
        updateStatus();
        int started = round;
        int nextPage = state.nextPage();
        String family = context.getSession().getFamilyId();
        Thread.ofVirtual().start(() -> {
            try {
                var page = context.getRecipeRepository().loadPage(family, nextPage, PAGE_SIZE);
                onScreen(started, family, () -> {
                    loadingMore = false;
                    totalInServer = page.totalItems();
                    state.onNextPageLoaded(nextPage, page.totalPages());
                    context.getRecipeRepository().getCache().replaceAll(RecipeListState.appendPage(
                            context.getRecipeRepository().getCache().getItems(), page.items()));
                    showFiltered();
                });
            } catch (Exception ex) {
                onScreen(started, family, () -> {
                    loadingMore = false;
                    loadFailed = true;
                    updateStatus();
                });
            }
        });
    }

    private void openNewRecipeForm() {
        RecipeFormDialog.forCreate(getScene().getWindow(), context, created -> {
            openedFromSearch = true; // recién escrita: se queda abierta aunque el orden la deje fuera de la página
            detailView.load(created);
            updateTodayBtn();
            refresh();
        }).show();
    }

    // ── Espera ────────────────────────────────────────────────────────────────

    private static VBox buildSkeletonPane() {
        VBox pane = new VBox(16);
        pane.setPadding(new Insets(4, 8, 0, 8));
        for (int i = 0; i < 4; i++) {
            Region card = new Region();
            card.getStyleClass().add("recipe-cell");
            card.setMinHeight(104);
            pane.getChildren().add(card);
        }
        return pane;
    }

    private void startSkeletonShimmer() {
        stopSkeletonShimmer();
        skeletonPane.setVisible(true);
        skeletonPane.setOpacity(0.55);
        if (MotionPreferences.isReducedMotion()) return;
        skeletonShimmer = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(skeletonPane.opacityProperty(), 0.35)),
                new KeyFrame(Duration.millis(900), new KeyValue(skeletonPane.opacityProperty(), 0.75))
        );
        skeletonShimmer.setAutoReverse(true);
        skeletonShimmer.setCycleCount(Timeline.INDEFINITE);
        skeletonShimmer.play();
    }

    private void stopSkeletonShimmer() {
        if (skeletonShimmer != null) skeletonShimmer.stop();
        skeletonShimmer = null;
        skeletonPane.setVisible(false);
    }

    // ── Ficha ─────────────────────────────────────────────────────────────────

    private class RecipeCell extends ListCell<RecipeDto> {

        private final RecipeThumbnail thumb = new RecipeThumbnail(context, RecipeThumbnail.CARD_SIZE);
        private final Label title = new Label();
        private final Label origin = new Label();
        private final Label time = new Label();
        private final Label difficulty = new Label();
        private final Button heart = Pizarra.iconButton(Icon.HEART_OUTLINE, "Añadir a favoritas", this::toggleFavorite);
        private final HBox card;

        RecipeCell() {
            title.getStyleClass().add("recipe-cell-title");
            title.setMaxHeight(54); // dos líneas
            origin.getStyleClass().add("recipe-cell-meta");
            time.getStyleClass().add("recipe-cell-meta");
            time.setGraphic(Pizarra.icon(Icon.CLOCK, 17, "icon-muted"));
            time.setGraphicTextGap(5);
            time.setMinWidth(Region.USE_PREF_SIZE);
            difficulty.getStyleClass().add("recipe-cell-meta");
            HBox facts = new HBox(12, time, difficulty);
            facts.setAlignment(Pos.CENTER_LEFT);
            VBox.setMargin(facts, new Insets(5, 0, 0, 0));
            VBox texts = new VBox(2, title, origin, facts);
            texts.setMinWidth(0);
            HBox.setHgrow(texts, Priority.ALWAYS);
            card = new HBox(12, thumb, texts, heart);
            card.getStyleClass().add("recipe-cell");
            card.setPrefHeight(RecipeThumbnail.CARD_SIZE + 20);
            // En una columna estrecha, el título entero vale más que saber de quién es
            BooleanBinding narrow = column.widthProperty().lessThan(420);
            title.wrapTextProperty().bind(narrow);
            origin.visibleProperty().bind(narrow.not());
            origin.managedProperty().bind(origin.visibleProperty());
            setPrefWidth(0); // la ficha mide lo que la columna; un título largo se recorta
        }

        private void toggleFavorite() {
            RecipeDetailView.toggleFavorite(context, getItem().id(), heart, statusLabel::setText);
        }

        @Override
        protected void updateItem(RecipeDto recipe, boolean empty) {
            super.updateItem(recipe, empty);
            if (empty || recipe == null) {
                thumb.clear();
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            String author = RecipeDetailView.creatorLabel(recipe);
            boolean photo = recipe.coverThumbnailUrl() != null && !recipe.coverThumbnailUrl().isBlank();
            List<String> about = new ArrayList<>();
            if (author != null) about.add("De " + author);
            if (!photo) about.add(author == null ? "Sin foto todavía" : "sin foto todavía");
            String minutes = RecipeBook.totalTime(recipe);
            title.setText(recipe.title());
            origin.setText(String.join(" · ", about));
            time.setText(minutes == null ? "" : minutes);
            time.setVisible(minutes != null);
            time.setManaged(minutes != null);
            difficulty.setText(UserText.difficulty(recipe.difficulty()));
            boolean favorite = context.getFavoriteRepository().findByRecipeId(recipe.id()).isPresent();
            RecipeDetailView.paintHeart(heart, favorite);
            thumb.show(recipe.coverThumbnailUrl(), recipe.title());
            setGraphic(card);
            setAccessibleText(String.join(", ", recipe.title(), origin.getText(), time.getText(), difficulty.getText()));
        }
    }
}
