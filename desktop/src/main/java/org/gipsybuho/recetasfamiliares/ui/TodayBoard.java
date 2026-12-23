package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Shear;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.MenuDtos.MenuItemDto;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook.TodayMeal;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** La pizarra «Hoy»: qué toca comer y qué gastar pronto. Se ve mientras no hay una receta abierta. */
final class TodayBoard extends StackPane {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("es"));
    private static final int SOON_SHOWN = 4;

    private final Consumer<RecipeDto> onOpen;
    private final Runnable onPlan;
    private final VBox writing = new VBox();
    private List<MenuItemDto> menu = List.of();
    private List<StockItemDto> stock = List.of();
    private List<RecipeDto> recipes = List.of();
    private boolean narrow;

    TodayBoard(Consumer<RecipeDto> onOpen, Runnable onPlan) {
        this.onOpen = onOpen;
        this.onPlan = onPlan;
        writing.setPadding(new Insets(24, 32, 26, 32));
        StackPane board = Pizarra.framedBoard(writing);
        board.setMaxSize(620, Region.USE_PREF_SIZE);
        Label hint = new Label("Elige una receta y se abre aquí, con sus ingredientes y sus pasos.");
        hint.getStyleClass().add("recipe-meta");
        hint.setWrapText(true);
        VBox column = new VBox(20, board, hint);
        column.setAlignment(Pos.TOP_CENTER);
        column.setPadding(new Insets(32, 34, 28, 34));
        getChildren().add(column);
        setAlignment(Pos.TOP_CENTER);
        widthProperty().addListener((obs, old, width) -> {
            boolean tight = width.doubleValue() < 480;
            if (tight == narrow) return;
            narrow = tight;
            Platform.runLater(() -> render(this.recipes)); // dentro del reparto de la ventana no se pintaría
        });
    }

    /** Null deja lo que ya se veía: sin red, mejor lo último conocido que una pizarra en blanco. */
    void show(List<MenuItemDto> menu, List<StockItemDto> stock) {
        if (menu != null) this.menu = menu;
        if (stock != null) this.stock = stock;
    }

    void clear() {
        menu = List.of();
        stock = List.of();
    }

    /** Hoy hay un plato cuya receta aún no se ha descargado: sin ella no se puede abrir desde la pizarra. */
    boolean waitsFor(List<RecipeDto> recipes) {
        String today = LocalDateTime.now().toLocalDate().toString();
        return menu.stream().anyMatch(dish -> !dish.deleted() && dish.recipeId() != null && dish.plannedDate() != null
                && dish.plannedDate().startsWith(today) && recipes.stream().noneMatch(r -> dish.recipeId().equals(r.id())));
    }

    void render(List<RecipeDto> recipes) {
        this.recipes = recipes;
        LocalDateTime now = LocalDateTime.now();
        Label title = new Label("Hoy");
        title.getStyleClass().add("board-title");
        title.setAccessibleRole(AccessibleRole.TEXT);
        title.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva: se inclina, como en Android
        Label date = new Label(now.format(DAY));
        date.getStyleClass().add("board-muted");
        HBox head = narrow ? new HBox(title) : new HBox(title, spacer(), date);
        head.setAlignment(Pos.BASELINE_LEFT);
        VBox.setMargin(head, new Insets(0, 0, narrow ? 0 : 10, 4));
        writing.getChildren().setAll(head);
        if (narrow) {
            VBox.setMargin(date, new Insets(0, 0, 10, 4));
            writing.getChildren().add(date);
        }
        RecipeBook.todayMeals(menu, recipes, now).forEach(meal -> writing.getChildren().add(mealRow(meal)));

        List<RecipeBook.UseSoon> soon = RecipeBook.useSoon(stock, now.toLocalDate());
        if (soon.isEmpty()) return;
        Region line = Pizarra.chalkLine("chalk-stroke-faint");
        VBox.setMargin(line, new Insets(12, 0, 12, 0));
        Label soonTitle = new Label("Gastar pronto");
        soonTitle.getStyleClass().add("board-label");
        VBox.setMargin(soonTitle, new Insets(0, 0, 6, 0));
        writing.getChildren().addAll(line, soonTitle);
        for (RecipeBook.UseSoon item : soon.stream().limit(SOON_SHOWN).toList()) {
            Label name = new Label(item.name());
            name.getStyleClass().add("board-text");
            Label when = new Label(item.when());
            when.getStyleClass().add("board-muted");
            when.setMinWidth(Region.USE_PREF_SIZE);
            HBox row = new HBox(12, name, spacer(), when);
            row.setAlignment(Pos.BASELINE_LEFT);
            row.setPadding(new Insets(4, 0, 4, 0));
            writing.getChildren().add(row);
        }
        if (soon.size() > SOON_SHOWN) {
            Label more = new Label("y " + (soon.size() - SOON_SHOWN) + " más en la despensa");
            more.getStyleClass().add("board-muted");
            writing.getChildren().add(more);
        }
    }

    private Node mealRow(TodayMeal meal) {
        Label label = new Label(meal.label());
        label.getStyleClass().add("board-label");
        label.setMinWidth(92);
        HBox line = new HBox(12, label);
        line.setAlignment(Pos.CENTER_LEFT);
        Pane row = narrow ? new VBox(2, line) : line; // sin sitio al lado, el plato va debajo
        if (meal.title() == null) {
            Label plan = new Label("Sin planificar");
            plan.getStyleClass().add("board-empty");
            row.getChildren().add(plan);
        } else {
            Label dish = new Label(meal.title());
            dish.getStyleClass().add("board-dish");
            dish.setWrapText(true);
            VBox written = new VBox(dish);
            if (meal.now()) written.getChildren().add(Pizarra.chalkLine("chalk-stroke-gold"));
            HBox.setHgrow(written, Priority.SOMETIMES);
            row.getChildren().add(written);
        }
        if (meal.now()) label.getStyleClass().add("board-now");
        if (meal.time() != null) {
            Label time = new Label(meal.time());
            time.getStyleClass().add("board-muted");
            time.setMinWidth(Region.USE_PREF_SIZE);
            line.getChildren().addAll(spacer(), time);
        }
        Runnable action = meal.title() == null ? onPlan : meal.recipe() != null ? () -> onOpen.accept(meal.recipe()) : null;
        if (action == null) {
            row.setPadding(new Insets(8, 4, 8, 4));
            return row;
        }
        row.setPadding(new Insets(8, 4, 8, 4));
        row.setMouseTransparent(true);
        Button button = new Button(); // cubre la fila entera; lo escrito va encima
        button.getStyleClass().add("board-row");
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(meal.title() == null
                ? meal.label() + ", sin planificar. Abrir el menú de la semana"
                : meal.label() + ": " + meal.title());
        button.setOnAction(e -> action.run());
        return new StackPane(button, row);
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }
}
