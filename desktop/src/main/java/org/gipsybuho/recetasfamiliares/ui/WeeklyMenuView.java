package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.MenuPlan;
import org.gipsybuho.recetasfamiliares.ui.state.MenuPlan.Slot;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;
import org.gipsybuho.recetasfamiliares.ui.state.ShoppingSuggestions;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** La semana entera escrita en una pizarra, con hoy recuadrado en oro. El mes se ve igual, en pequeño. */
public class WeeklyMenuView extends ScrollPane {

    /** En el orden del día. */
    private static final List<String> MEALS = List.of("BREAKFAST", "LUNCH", "SNACK", "DINNER");
    private static final Locale SPANISH = Locale.forLanguageTag("es");
    private static final DateTimeFormatter LONG_DAY = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", SPANISH);
    private static final int MONTH_DISHES = 3;
    private static final int RECIPE_CACHE_PAGE_SIZE = 100;
    private static final String GENERATE = "Generar lista de la compra";
    private static final ButtonType OPEN_EXISTING = new ButtonType("Abrir lista", ButtonBar.ButtonData.OK_DONE);
    private static final ButtonType CREATE_ANOTHER = new ButtonType("Crear otra", ButtonBar.ButtonData.OTHER);

    private final AppContext context;
    private final Runnable onSync;
    private final Consumer<RecipeDto> onOpenRecipe;
    private final Consumer<ShoppingListDto> onOpenShoppingList;
    private final BooleanSupplier selected;
    private final Consumer<String> statusBar;

    private final VBox content = new VBox();
    private final GridPane grid = new GridPane();
    private final Label periodLabel = new Label();
    private final Label statusLabel = new Label();
    private final Button retryBtn = new Button("Reintentar");
    private final Button todayBtn = new Button("Hoy");
    private final Button previousBtn = Pizarra.iconButton(Icon.PREVIOUS, "Semana anterior", () -> move(-1));
    private final Button nextBtn = Pizarra.iconButton(Icon.NEXT, "Semana siguiente", () -> move(1));
    private final ToggleButton weekBtn = new ToggleButton("Semana");
    private final ToggleButton monthBtn = new ToggleButton("Mes");
    private final Button shoppingBtn = new Button(GENERATE, Pizarra.icon(Icon.BASKET, 18));

    private LocalDate weekStart = currentMonday();
    private YearMonth month = YearMonth.now();
    private boolean monthView;
    /** Sube con cada carga: la respuesta de una semana que ya no se mira no se pinta. */
    private int round;
    /** Lo que hay escrito ahora: otra familia u otras fechas empiezan con la pizarra limpia. */
    private String written;

    public WeeklyMenuView(AppContext context, Runnable onSync, Consumer<RecipeDto> onOpenRecipe,
                          Consumer<ShoppingListDto> onOpenShoppingList, BooleanSupplier selected, Consumer<String> statusBar) {
        this.context = context;
        this.onSync = onSync;
        this.onOpenRecipe = onOpenRecipe;
        this.onOpenShoppingList = onOpenShoppingList;
        this.selected = selected;
        this.statusBar = statusBar;
        build();
    }

    // ── Construcción ──────────────────────────────────────────────────────────

    private void build() {
        DesktopScroll.configurePage(this, content);
        content.getStyleClass().add("menu-view");
        content.setSpacing(14);
        content.setPadding(new Insets(24, 28, 28, 28));
        setContent(content);

        Label title = new Label("Menú semanal");
        title.getStyleClass().add("book-title");
        title.setMinWidth(Region.USE_PREF_SIZE);
        shoppingBtn.getStyleClass().add("action-button-primary");
        shoppingBtn.setMinWidth(Region.USE_PREF_SIZE);
        shoppingBtn.setTooltip(new Tooltip("Junta los ingredientes de lo planificado esta semana"));
        shoppingBtn.managedProperty().bind(shoppingBtn.visibleProperty());
        shoppingBtn.setOnAction(e -> generateShoppingList());
        HBox head = new HBox(10, title, spacer(), shoppingBtn, segments(), moreActions());
        head.setAlignment(Pos.CENTER_LEFT);

        periodLabel.getStyleClass().add("menu-period");
        todayBtn.getStyleClass().add("text-button");
        todayBtn.setOnAction(e -> {
            weekStart = currentMonday();
            month = YearMonth.now();
            refresh();
        });
        todayBtn.managedProperty().bind(todayBtn.visibleProperty());
        HBox period = new HBox(2, previousBtn, periodLabel, nextBtn, todayBtn);
        period.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(periodLabel, new Insets(0, 6, 0, 6));

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);
        retryBtn.getStyleClass().add("text-button");
        retryBtn.setOnAction(e -> refresh());
        retryBtn.managedProperty().bind(retryBtn.visibleProperty());
        retryBtn.setVisible(false);
        HBox status = new HBox(8, statusLabel, retryBtn);
        status.setAlignment(Pos.CENTER_LEFT);
        FlowPane dates = new FlowPane(16, 4, period, status);
        dates.setRowValignment(javafx.geometry.VPos.CENTER);

        grid.setPadding(new Insets(12, 18, 12, 18));
        StackPane board = Pizarra.framedBoard(grid);
        content.getChildren().addAll(head, dates, board);
    }

    private HBox segments() {
        weekBtn.setOnAction(e -> show(false));
        monthBtn.setOnAction(e -> show(true));
        weekBtn.getStyleClass().setAll("segment", "segment-first");
        monthBtn.getStyleClass().setAll("segment", "segment-last");
        weekBtn.setSelected(true);
        for (ToggleButton segment : List.of(weekBtn, monthBtn)) segment.setMinWidth(Region.USE_PREF_SIZE);
        return new HBox(weekBtn, monthBtn);
    }

    private Button moreActions() {
        MenuItem sync = new MenuItem("Traer los últimos cambios");
        sync.setOnAction(e -> onSync.run());
        MenuItem export = new MenuItem("Guardar la semana en un archivo de texto…");
        export.setOnAction(e -> exportWeek());
        ContextMenu menu = new ContextMenu(sync, export);
        DialogStyler.apply(menu);
        Button more = Pizarra.iconButton(Icon.MORE, "Más acciones", () -> { });
        more.setOnAction(e -> menu.show(more, Side.BOTTOM, 0, 4));
        return more;
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    // ── Fechas ────────────────────────────────────────────────────────────────

    /** Cada vista abre por donde iba la otra. */
    private void show(boolean asMonth) {
        if (asMonth != monthView) {
            monthView = asMonth;
            if (asMonth) {
                month = YearMonth.from(weekStart.plusDays(3)); // el mes con más días de esa semana
            } else if (YearMonth.now().equals(month)) {
                weekStart = currentMonday();
            } else {
                weekStart = month.atDay(1).with(DayOfWeek.MONDAY);
            }
            refresh();
        }
        weekBtn.setSelected(!monthView);
        monthBtn.setSelected(monthView);
    }

    private void move(int step) {
        if (monthView) month = month.plusMonths(step);
        else weekStart = weekStart.plusWeeks(step);
        refresh();
    }

    private void openWeekOf(LocalDate day) {
        monthView = false;
        weekStart = day.with(DayOfWeek.MONDAY);
        weekBtn.setSelected(true);
        monthBtn.setSelected(false);
        refresh();
    }

    // ── Carga ─────────────────────────────────────────────────────────────────

    public void refresh() {
        int started = ++round;
        boolean asMonth = monthView;
        LocalDate monday = weekStart;
        YearMonth shownMonth = month;
        String family = context.getSession().getFamilyId();

        periodLabel.setText(asMonth ? MenuPlan.monthLabel(shownMonth) : MenuPlan.weekLabel(monday));
        todayBtn.setVisible(asMonth ? !YearMonth.now().equals(shownMonth) : !currentMonday().equals(monday));
        showRole();
        Pizarra.name(previousBtn, asMonth ? "Mes anterior" : "Semana anterior");
        Pizarra.name(nextBtn, asMonth ? "Mes siguiente" : "Semana siguiente");
        say("Cargando…", false);
        String asked = family + (asMonth ? shownMonth : monday);
        if (!asked.equals(written)) { // al recargar lo mismo se deja lo escrito hasta que llegue lo nuevo
            written = asked;
            if (asMonth) writeMonth(shownMonth, null);
            else writeWeek(monday, null);
        }

        Thread.ofVirtual().start(() -> {
            loadRecipes(family);
            try {
                List<MenuItemDto> items = new ArrayList<>();
                for (LocalDate week : asMonth ? MenuPlan.mondaysOf(shownMonth) : List.of(monday)) {
                    items.addAll(context.getMenuRepository().loadForWeek(week));
                }
                onScreen(started, family, () -> {
                    if (asMonth) writeMonth(shownMonth, items);
                    else writeWeek(monday, items);
                    long dishes = items.stream()
                            .filter(item -> !asMonth || item.plannedDate() != null && item.plannedDate().startsWith(shownMonth.toString()))
                            .count();
                    say(dishes == 0 ? "Sin nada planificado todavía" : UserText.count((int) dishes, "plato planificado", "platos planificados"),
                            false);
                });
            } catch (Exception ex) {
                onScreen(started, family, () -> say("No se ha podido cargar el menú. " + UserText.error(ex), true));
            }
        });
    }

    /** La lista se hace de una semana, y el servidor solo se la acepta a quien administra la familia. */
    void showRole() {
        shoppingBtn.setVisible(!monthView && context.getSession().isAdmin());
    }

    private void onScreen(int started, String family, Runnable action) {
        Platform.runLater(() -> {
            if (started == round && Objects.equals(family, context.getSession().getFamilyId())) action.run();
        });
    }

    private void say(String text, boolean canRetry) {
        statusLabel.setText(text);
        retryBtn.setVisible(canRetry);
    }

    /**
     * Las recetas se piden aquí porque al abrir el menú sin haber pasado por el recetario no hay ninguna descargada: harían
     * falta para poner el nombre vivo de cada plato y para abrirlo. Si falla, el menú se escribe igual con el título guardado.
     * Hace red: nunca en el hilo de JavaFX.
     */
    private void loadRecipes(String family) {
        try {
            var page = context.getRecipeRepository().loadPage(family, 0, RECIPE_CACHE_PAGE_SIZE);
            Platform.runLater(() -> {
                if (!Objects.equals(family, context.getSession().getFamilyId())) return;
                context.getRecipeRepository().getCache().mergeById(page.items(), RecipeDto::id, RecipeDto::deleted);
            });
        } catch (Exception ignored) {
            // Se lee con el título que se guardó al planificar
        }
    }

    // ── La semana ─────────────────────────────────────────────────────────────

    /** Con {@code items} a null aún no se sabe qué hay: ni platos ni huecos. */
    private void writeWeek(LocalDate monday, List<MenuItemDto> items) {
        startBoard(118, MEALS.size());
        for (int m = 0; m < MEALS.size(); m++) {
            Label meal = new Label(UserText.meal(MEALS.get(m)));
            meal.getStyleClass().add("board-label");
            GridPane.setMargin(meal, new Insets(4, 8, 8, 10));
            grid.add(meal, m + 1, 0);
        }
        Map<Slot, List<MenuItemDto>> plan = MenuPlan.bySlot(items == null ? List.of() : items);
        for (int d = 0; d < 7; d++) {
            LocalDate day = monday.plusDays(d);
            boolean today = day.equals(LocalDate.now());
            grid.add(rowGround(today, d < 6), 0, d + 1, MEALS.size() + 1, 1);

            Label name = new Label(capitalized(day.getDayOfWeek().getDisplayName(TextStyle.FULL, SPANISH)));
            name.getStyleClass().add("board-day");
            Label number = new Label(String.valueOf(day.getDayOfMonth()));
            number.getStyleClass().add("board-muted");
            if (today) for (Label label : List.of(name, number)) label.getStyleClass().add("board-now");
            VBox date = new VBox(-2, name, number);
            date.setAlignment(Pos.CENTER_LEFT);
            date.setPadding(new Insets(10, 6, 10, 10));
            date.setMinHeight(76);
            grid.add(date, 0, d + 1);

            for (int m = 0; items != null && m < MEALS.size(); m++) {
                String meal = MEALS.get(m);
                List<MenuItemDto> dishes = plan.getOrDefault(new Slot(day, meal), List.of());
                VBox cell = new VBox(2);
                cell.setAlignment(Pos.CENTER_LEFT);
                cell.setPadding(new Insets(6, 0, 6, 0));
                for (MenuItemDto dish : dishes) cell.getChildren().add(dishButton(dish, day, meal));
                if (dishes.isEmpty()) cell.getChildren().add(gapButton(day, meal));
                grid.add(cell, m + 1, d + 1);
            }
        }
    }

    private void startBoard(double firstColumn, int equalColumns) {
        grid.getChildren().clear();
        grid.getColumnConstraints().clear();
        if (firstColumn > 0) {
            ColumnConstraints first = new ColumnConstraints(firstColumn);
            grid.getColumnConstraints().add(first);
        }
        for (int i = 0; i < equalColumns; i++) {
            ColumnConstraints column = new ColumnConstraints(0, 100, Double.MAX_VALUE);
            column.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(column);
        }
    }

    /** Raya fina bajo cada día; hoy, recuadrado a pulso. */
    private static Region rowGround(boolean today, boolean line) {
        if (today) return Pizarra.handBox();
        Region ground = new Region();
        if (line) ground.getStyleClass().add("board-rule");
        return ground;
    }

    private Node dishButton(MenuItemDto dish, LocalDate day, String meal) {
        String title = RecipeBook.dishTitle(dish, recipes());
        Button button = new Button(title);
        button.getStyleClass().addAll("board-row", "board-plan");
        button.setWrapText(true);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAccessibleText(slotName(day, meal) + ": " + title);
        button.setOnAction(e -> dishActions(dish, title, day, meal).show(button, Side.BOTTOM, 8, 0));
        if (dish.note() == null || dish.note().isBlank() || dish.note().strip().equals(title)) return button;
        Label note = new Label(dish.note().strip());
        note.getStyleClass().add("board-small");
        note.setWrapText(true);
        note.setPadding(new Insets(0, 8, 2, 10));
        return new VBox(-2, button, note);
    }

    private ContextMenu dishActions(MenuItemDto dish, String title, LocalDate day, String meal) {
        ContextMenu menu = new ContextMenu();
        RecipeDto recipe = recipes().stream().filter(r -> r.id().equals(dish.recipeId())).findFirst().orElse(null);
        if (recipe != null) {
            MenuItem open = new MenuItem("Abrir la receta");
            open.setOnAction(e -> onOpenRecipe.accept(recipe));
            menu.getItems().add(open);
        }
        MenuItem another = new MenuItem("Añadir otro plato");
        another.setOnAction(e -> chooseDish(day, meal));
        MenuItem remove = new MenuItem("Quitar del menú");
        remove.setOnAction(e -> confirmRemove(dish, title, day, meal));
        menu.getItems().addAll(another, remove);
        DialogStyler.apply(menu);
        return menu;
    }

    /** Hueco sin planificar: raya discontinua, como la que se deja en una pizarra para rellenar luego. */
    private Button gapButton(LocalDate day, String meal) {
        Line dash = new Line(0, 0, 46, 0);
        dash.getStyleClass().add("board-gap");
        Button button = new Button();
        button.setGraphic(dash);
        button.getStyleClass().addAll("board-row", "board-plan");
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setMinHeight(38);
        Pizarra.name(button, slotName(day, meal) + ", sin planificar. Elegir receta");
        button.getTooltip().setText("Elegir receta");
        button.setOnAction(e -> chooseDish(day, meal));
        return button;
    }

    // ── El mes ────────────────────────────────────────────────────────────────

    private void writeMonth(YearMonth shownMonth, List<MenuItemDto> items) {
        startBoard(0, 7);
        for (int d = 0; d < 7; d++) {
            Label name = new Label(capitalized(DayOfWeek.of(d + 1).getDisplayName(TextStyle.SHORT, SPANISH)));
            name.getStyleClass().add("board-label");
            GridPane.setMargin(name, new Insets(2, 6, 6, 10));
            grid.add(name, d, 0);
        }
        Map<Slot, List<MenuItemDto>> plan = MenuPlan.bySlot(items == null ? List.of() : items);
        int row = 1;
        for (LocalDate monday : MenuPlan.mondaysOf(shownMonth)) {
            for (int d = 0; d < 7; d++) {
                LocalDate day = monday.plusDays(d);
                if (YearMonth.from(day).equals(shownMonth)) grid.add(monthDay(day, plan), d, row);
            }
            row++;
        }
    }

    private Node monthDay(LocalDate day, Map<Slot, List<MenuItemDto>> plan) {
        boolean today = day.equals(LocalDate.now());
        Label number = new Label(String.valueOf(day.getDayOfMonth()));
        number.getStyleClass().add("board-day");
        if (today) number.getStyleClass().add("board-now");
        VBox text = new VBox(1, number);
        List<String> titles = MEALS.stream().flatMap(meal -> plan.getOrDefault(new Slot(day, meal), List.of()).stream())
                .map(dish -> RecipeBook.dishTitle(dish, recipes())).toList();
        for (String title : titles.stream().limit(titles.size() == MONTH_DISHES + 1 ? MONTH_DISHES + 1 : MONTH_DISHES).toList()) {
            Label dish = new Label(title);
            dish.getStyleClass().add("board-small");
            text.getChildren().add(dish);
        }
        if (titles.size() > MONTH_DISHES + 1) {
            Label more = new Label("y " + (titles.size() - MONTH_DISHES) + " más");
            more.getStyleClass().add("board-small");
            text.getChildren().add(more);
        }
        text.setPadding(new Insets(5, 8, 8, 10));
        text.setMinHeight(104);
        text.setMouseTransparent(true);

        Button button = new Button(); // cubre el día entero; lo escrito va encima
        button.getStyleClass().add("board-row");
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(day.format(LONG_DAY) + ": " + (titles.isEmpty() ? "sin planificar" : String.join(", ", titles))
                + ". Abrir su semana");
        button.setOnAction(e -> openWeekOf(day));
        StackPane cell = new StackPane(rowGround(today, true), button, text);
        StackPane.setAlignment(text, Pos.TOP_LEFT);
        return cell;
    }

    // ── Cambios ───────────────────────────────────────────────────────────────

    private void chooseDish(LocalDate day, String meal) {
        String family = context.getSession().getFamilyId();
        RecipePicker.choose(context, capitalized(slotName(day, meal))).ifPresent(recipe -> {
            if (!Objects.equals(family, context.getSession().getFamilyId())) return;
            change("Añadiendo…", "No se ha podido añadir al menú. ",
                    () -> context.getMenuRepository().assign(recipe.id(), day, meal));
        });
    }

    private void confirmRemove(MenuItemDto dish, String title, LocalDate day, String meal) {
        ButtonType remove = new ButtonType("Quitar", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Se quita de " + slotName(day, meal) + ". La receta no se borra.", remove, ButtonType.CANCEL);
        alert.setTitle("Quitar del menú");
        alert.setHeaderText("¿Quitar «" + title + "» del menú?");
        DialogStyler.apply(alert);
        alert.showAndWait().filter(answer -> answer == remove).ifPresent(answer ->
                change("Quitando…", "No se ha podido quitar del menú. ", () -> context.getMenuRepository().remove(dish.id())));
    }

    private interface Change {
        void run() throws Exception;
    }

    private void change(String doing, String failed, Change change) {
        String family = context.getSession().getFamilyId();
        say(doing, false);
        Thread.ofVirtual().start(() -> {
            try {
                change.run();
                Platform.runLater(() -> {
                    if (Objects.equals(family, context.getSession().getFamilyId())) refresh();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (Objects.equals(family, context.getSession().getFamilyId())) say(failed + UserText.error(ex), false);
                });
            }
        });
    }

    // ── Lista de la compra ─────────────────────────────────────────────────────

    /** Cómo ha acabado: la que ya había, la que se acaba de hacer, o ninguna si la semana no tiene recetas. */
    private record WeekList(ShoppingListDto existing, ShoppingListDto created) {}

    private void generateShoppingList() {
        makeShoppingList(context.getShoppingListRepository().scope(), weekStart, false);
    }

    /**
     * De una vez en segundo plano, para que irse a otro apartado no la deje sin hacer. Con {@code another} se hace aunque la
     * semana ya tenga la suya, y con la cuenta que la pidió antes de preguntar.
     */
    private void makeShoppingList(ShoppingListRepository.Scope scope, LocalDate monday, boolean another) {
        shoppingBtn.setDisable(true);
        shoppingBtn.setText("Preparando la lista…");
        ShoppingListRepository lists = context.getShoppingListRepository();
        Thread.ofVirtual().start(() -> {
            Runnable end;
            try {
                WeekList made = weekList(lists, scope, monday, another);
                end = () -> showShoppingList(scope, monday, made);
            } catch (Exception ex) {
                String text = ShoppingListView.errorText(ex, "No hay conexión; la lista no se ha generado. Prueba de nuevo.",
                        "No se ha podido generar la lista. Prueba de nuevo.");
                end = () -> tellAboutList(monday, text);
            }
            Runnable shown = end;
            Platform.runLater(() -> {
                shoppingBtn.setDisable(false);
                shoppingBtn.setText(GENERATE);
                if (scope.generation() == lists.generation()) shown.run(); // si no, es ya otra familia u otra persona
            });
        });
    }

    private WeekList weekList(ShoppingListRepository lists, ShoppingListRepository.Scope scope, LocalDate monday, boolean another) {
        if (context.getMenuRepository().loadForWeek(monday).stream().noneMatch(item -> item.recipeId() != null)) {
            return new WeekList(null, null);
        }
        ShoppingListDto existing = another ? null : ShoppingSuggestions.listOfWeek(lists.loadAllForSure(scope), monday).orElse(null);
        return new WeekList(existing, existing != null ? null
                : lists.generateFromMenu(scope, monday, monday.plusDays(6), ShoppingSuggestions.menuListName(monday)));
    }

    private void showShoppingList(ShoppingListRepository.Scope scope, LocalDate monday, WeekList made) {
        if (made.created() != null) {
            if (watching(monday)) onOpenShoppingList.accept(made.created());
            else tellAboutList(monday, "La lista de la compra ya está hecha. La tienes en Compra.");
        } else if (made.existing() == null) {
            tellAboutList(monday, (inWeek(monday) ? "Esta" : "Esa") + " semana no tiene recetas. Añade alguna al menú y vuelve a probar.");
        } else if (!watching(monday)) {
            tellAboutList(monday, "Esa semana ya tiene lista de la compra. La tienes en Compra.");
        } else {
            ButtonType choice = askAboutExisting(made.existing());
            if (choice == CREATE_ANOTHER) makeShoppingList(scope, monday, true);
            else if (choice == OPEN_EXISTING) onOpenShoppingList.accept(made.existing());
        }
    }

    /** En el propio menú si se sigue en esa semana, aunque haya un diálogo encima; si no, en la barra de abajo, que se ve siempre. */
    private void tellAboutList(LocalDate monday, String text) {
        if (inWeek(monday)) say(text, false);
        else statusBar.accept(text);
    }

    /** Si sigue esperando la lista. Si no, abrirla la sacaría de lo que esté haciendo. */
    private boolean watching(LocalDate monday) {
        return inWeek(monday) && !dialogOpen();
    }

    /** Al irse a otro apartado, el menú sigue en la ventana mientras se desvanece: no basta con mirar si está puesto. */
    private boolean inWeek(LocalDate monday) {
        return selected.getAsBoolean() && getScene() != null && !monthView && monday.equals(weekStart);
    }

    /** Mientras se elige un plato, por ejemplo: ni se pregunta encima ni se cambia de pantalla por detrás. */
    private static boolean dialogOpen() {
        return Window.getWindows().stream()
                .anyMatch(w -> w instanceof Stage dialog && dialog.getModality() != Modality.NONE && dialog.isShowing());
    }

    private ButtonType askAboutExisting(ShoppingListDto list) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Si añades recetas al menú, la lista que ya tienes no cambia sola.",
                ButtonType.CANCEL, CREATE_ANOTHER, OPEN_EXISTING);
        alert.setTitle("Lista de la compra");
        alert.setHeaderText("Ya hay una lista de esta semana: «" + list.name() + "»");
        ((Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        DialogStyler.apply(alert);
        return alert.showAndWait().orElse(ButtonType.CANCEL);
    }

    // ── Guardar en un archivo ─────────────────────────────────────────────────

    private void exportWeek() {
        LocalDate monday = weekStart;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar el menú de la semana");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texto (*.txt)", "*.txt"));
        chooser.setInitialFileName("menu_semanal_" + monday + ".txt");
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) return;
        List<RecipeDto> recipes = List.copyOf(recipes());

        Thread.ofVirtual().start(() -> {
            try {
                String text = weekAsText(monday, context.getMenuRepository().loadForWeek(monday), recipes);
                Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
                Platform.runLater(() -> say("Menú guardado en " + file.getName(), false));
            } catch (Exception ex) {
                Platform.runLater(() -> say("No se ha podido guardar el menú. " + UserText.error(ex), false));
            }
        });
    }

    private static String weekAsText(LocalDate monday, List<MenuItemDto> items, List<RecipeDto> recipes) {
        Map<Slot, List<MenuItemDto>> plan = MenuPlan.bySlot(items);
        StringBuilder text = new StringBuilder("Menú semanal: ").append(MenuPlan.weekLabel(monday)).append("\n")
                .append("=".repeat(50)).append("\n\n");
        for (int d = 0; d < 7; d++) {
            LocalDate day = monday.plusDays(d);
            StringBuilder meals = new StringBuilder();
            for (String meal : MEALS) {
                for (MenuItemDto dish : plan.getOrDefault(new Slot(day, meal), List.of())) {
                    meals.append("  ").append(UserText.meal(meal)).append(": ").append(RecipeBook.dishTitle(dish, recipes)).append("\n");
                }
            }
            if (!meals.isEmpty()) text.append(capitalized(day.format(LONG_DAY))).append(":\n").append(meals).append("\n");
        }
        return text.toString();
    }

    // ── Ayudas ────────────────────────────────────────────────────────────────

    private List<RecipeDto> recipes() {
        return context.getRecipeRepository().getCache().getItems();
    }

    /** «la comida del lunes 14 de diciembre». */
    private static String slotName(LocalDate day, String meal) {
        String name = UserText.meal(meal).toLowerCase(SPANISH);
        return (meal.equals("BREAKFAST") ? "el " : "la ") + name + " del " + day.format(LONG_DAY);
    }

    private static String capitalized(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(SPANISH) + text.substring(1);
    }

    private static LocalDate currentMonday() {
        return LocalDate.now().with(DayOfWeek.MONDAY);
    }
}
