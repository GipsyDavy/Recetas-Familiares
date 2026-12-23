package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.transform.Shear;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;
import org.gipsybuho.recetasfamiliares.core.SoundEffect;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.KitchenTimer;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/** Modo cocina: la ventana entera es una pizarra con un paso cada vez. */
public class CookingView {

    /** Ingrediente con la cantidad ya calculada para las raciones elegidas. */
    record Ingredient(String id, String name, String amount, String note) {}

    private static final PseudoClass NARROW = PseudoClass.getPseudoClass("narrow");
    private static final double WIDE = 1100;
    /** Con más pasos, las rayas de cuenta se juntan para caber. */
    private static final int LOOSE_TALLY = 14;

    private final Stage stage = new Stage();
    private final String recipeTitle;
    private final List<RecipeDtos.RecipeStepDto> steps;

    private int index;
    private KitchenTimer timer;
    private final Timeline clock = new Timeline(new KeyFrame(Duration.seconds(1), e -> second()));
    /** Tecla que sigue pulsada: mantenerla no salta varios pasos. */
    private KeyCode held;

    private final BorderPane board = new BorderPane();
    private final HBox tally = new HBox();
    private final Label stepNumber = new Label();
    private final Label stepCount = new Label();
    private final Label instruction = new Label();
    private final ScrollPane writing = new ScrollPane();
    private final Label ending = new Label();
    private final HBox next = new HBox(10);
    private final Label nextText = new Label();
    private final Button previousBtn = new Button("Anterior");
    private final Button nextBtn = new Button();

    private final Circle ring = new Circle();
    private final Arc ringLeft = new Arc();
    private final Label time = new Label();
    private final Label timeTotal = new Label();
    private final Button timerBtn = new Button();
    private final VBox timerBox = buildTimer();

    static void open(Window owner, String recipeTitle, List<RecipeDtos.RecipeStepDto> steps, List<Ingredient> ingredients,
                     int servings, Set<String> ready, BiConsumer<String, Boolean> onReady) {
        CookingView view = new CookingView(recipeTitle, steps);
        view.build(owner, view.buildIngredients(ingredients, servings, ready, onReady));
        view.stage.show();
        view.stage.setMaximized(true);
    }

    private CookingView(String recipeTitle, List<RecipeDtos.RecipeStepDto> steps) {
        this.recipeTitle = recipeTitle;
        this.steps = steps == null ? List.of() : List.copyOf(steps);
        clock.setCycleCount(Animation.INDEFINITE);
    }

    // ── Montaje ───────────────────────────────────────────────────────────────

    private void build(Window owner, Node ingredients) {
        board.setTop(buildTop(ingredients));
        board.setCenter(buildStep());
        board.setBottom(buildBottom());
        board.getStyleClass().addAll("board-slate", "cook-board");
        board.widthProperty().addListener((obs, old, width) -> fit(width.doubleValue()));
        fit(WIDE);

        StackPane frame = new StackPane(board);
        frame.getStyleClass().add("cook-frame");
        Scene scene = new Scene(frame, 1100, 720);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        ThemeManager.getInstance().applyCurrentTheme(scene);
        // En fase de captura: los atajos funcionan aunque el foco esté en un botón
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        scene.addEventFilter(KeyEvent.KEY_RELEASED, e -> held = null);

        stage.initOwner(owner);
        stage.setTitle("Modo cocina — " + recipeTitle);
        stage.setMinWidth(760);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.setOnHidden(e -> clock.stop());
        show(0);
    }

    private Node buildTop(Node ingredients) {
        Button exit = Pizarra.iconButton(Icon.CLOSE, "Salir del modo cocina (Esc)", stage::close);
        Label title = new Label(recipeTitle);
        title.getStyleClass().add("cook-muted");
        title.setMinWidth(0);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        ToggleButton tag = Pizarra.filterTag("Ingredientes", Icon.LIST);
        tag.setMinWidth(Region.USE_PREF_SIZE);
        tag.selectedProperty().addListener((obs, old, open) -> board.setRight(open ? ingredients : null));
        HBox top = new HBox(8, exit, title, space, tag);
        top.setAlignment(Pos.CENTER_LEFT);

        tally.setSpacing(steps.size() > LOOSE_TALLY ? 3 : 8);
        for (int i = 0; i < steps.size(); i++) {
            Region mark = new Region();
            mark.setMinSize(0, 8);
            mark.setPrefSize(0, 8);
            HBox.setHgrow(mark, Priority.ALWAYS);
            tally.getChildren().add(mark);
        }
        VBox box = new VBox(16, top, tally);
        box.setPadding(new Insets(16, 26, 0, 18));
        VBox.setMargin(tally, new Insets(0, 0, 0, 14));
        return box;
    }

    private Node buildStep() {
        stepNumber.getStyleClass().add("cook-step");
        stepNumber.getTransforms().add(new Shear(-0.18, 0, 0, 30)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        stepCount.getStyleClass().add("cook-muted");
        HBox heading = new HBox(12, stepNumber, stepCount);
        heading.setAlignment(Pos.BASELINE_LEFT);
        instruction.getStyleClass().add("cook-instruction");
        instruction.setWrapText(true);
        instruction.setMinHeight(Region.USE_PREF_SIZE);
        instruction.setMaxWidth(980);
        VBox text = new VBox(10, heading, instruction);
        text.setPadding(new Insets(0, 12, 12, 0));
        // Un paso largo se desplaza: nunca se corta ni tapa el temporizador
        writing.setContent(text);
        writing.setFitToWidth(true);
        writing.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        writing.setFocusTraversable(false);
        writing.getStyleClass().add("bare-scroll");

        ending.getStyleClass().add("cook-ending");
        ending.getTransforms().add(new Shear(-0.18, 0, 0, 40));
        ending.setWrapText(true);
        timerBox.managedProperty().bind(timerBox.visibleProperty());
        StackPane written = new StackPane(writing, ending, Pizarra.chalkWear());
        written.setMinSize(0, 0);
        HBox.setHgrow(written, Priority.ALWAYS);
        HBox step = new HBox(40, written, timerBox);
        step.setPadding(new Insets(22, 34, 8, 34));
        step.setMinSize(0, 0);
        return step;
    }

    private VBox buildTimer() {
        ring.setFill(null);
        ring.getStyleClass().addAll("chalk-stroke", "cook-ring");
        ringLeft.setFill(null);
        ringLeft.setStartAngle(90);
        ringLeft.getStyleClass().addAll("chalk-stroke", "chalk-stroke-gold", "cook-ring-left");
        time.getStyleClass().add("cook-time");
        timeTotal.getStyleClass().add("cook-muted");
        VBox reading = new VBox(-6, time, timeTotal);
        reading.setAlignment(Pos.CENTER);
        StackPane dial = new StackPane(new Group(ring, ringLeft), reading, Pizarra.chalkWear());

        Button more = chalkButton("1 min", Icon.PLUS);
        more.setAccessibleText("Un minuto más");
        more.setOnAction(e -> {
            timer.addMinute();
            showTimer();
        });
        timerBtn.getStyleClass().add("cook-button");
        timerBtn.setMinWidth(Region.USE_PREF_SIZE);
        timerBtn.setTooltip(tip("Empezar o parar (Espacio)"));
        timerBtn.setOnAction(e -> toggleTimer());
        HBox buttons = new HBox(10, more, timerBtn);
        buttons.setAlignment(Pos.CENTER);
        VBox box = new VBox(18, dial, buttons);
        box.setAlignment(Pos.CENTER);
        box.setMinWidth(Region.USE_PREF_SIZE);
        return box;
    }

    private Node buildBottom() {
        nextText.getStyleClass().add("cook-next");
        nextText.setWrapText(true);
        nextText.setMaxHeight(50); // dos líneas
        Label after = new Label("Después:");
        after.getStyleClass().addAll("cook-next", "cook-next-label");
        after.setMinWidth(Region.USE_PREF_SIZE);
        next.getChildren().addAll(Pizarra.icon(Icon.AFTER, 24, "icon-muted"), after, nextText);
        next.setAlignment(Pos.CENTER_LEFT);
        Label keys = new Label("← → cambiar de paso  ·  Espacio temporizador  ·  Esc salir");
        keys.getStyleClass().add("cook-keys");
        VBox hints = new VBox(8, next, keys);
        hints.setAlignment(Pos.CENTER_LEFT);
        hints.setMinWidth(0);
        HBox.setHgrow(hints, Priority.ALWAYS);

        previousBtn.getStyleClass().addAll("cook-button", "cook-big");
        previousBtn.setGraphic(Pizarra.icon(Icon.BACK, 22));
        previousBtn.setTooltip(tip("Paso anterior (←)"));
        previousBtn.setOnAction(e -> go(index - 1));
        nextBtn.getStyleClass().addAll("cook-button", "cook-big", "cook-fill");
        nextBtn.setGraphic(Pizarra.icon(Icon.FORWARD, 22));
        nextBtn.setContentDisplay(ContentDisplay.RIGHT);
        nextBtn.setTooltip(tip("Siguiente (→ o Intro)"));
        nextBtn.setOnAction(e -> forward());
        for (Button button : List.of(previousBtn, nextBtn)) button.setMinWidth(Region.USE_PREF_SIZE);
        HBox bottom = new HBox(14, hints, previousBtn, nextBtn);
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(12, 28, 26, 32));
        return bottom;
    }

    /** Los ingredientes sin salir del paso, con las mismas raciones y lo ya tachado. */
    private Node buildIngredients(List<Ingredient> ingredients, int servings, Set<String> ready, BiConsumer<String, Boolean> onReady) {
        Label people = new Label(servings > 0 ? UserText.count(servings, "ración", "raciones") : "");
        people.setMinWidth(Region.USE_PREF_SIZE);
        VBox page = new VBox(RecipeDetailView.sectionHead("Ingredientes", people));
        page.getStyleClass().add("recipe-paper");
        page.setPadding(new Insets(18, 20, 20, 20));
        if (ingredients.isEmpty()) {
            Label none = new Label("Esta receta aún no tiene ingredientes.");
            none.getStyleClass().add("recipe-meta");
            none.setWrapText(true);
            page.getChildren().add(none);
        }
        for (Ingredient ingredient : ingredients) {
            Text name = new Text(ingredient.name());
            name.getStyleClass().add("ingredient-item");
            TextFlow text = new TextFlow(name);
            boolean noted = ingredient.note() != null && !ingredient.note().isBlank();
            if (noted) {
                Text note = new Text(" · " + ingredient.note().strip());
                note.getStyleClass().add("ingredient-note");
                text.getChildren().add(note);
            }
            text.setMinWidth(0);
            text.setMaxHeight(Region.USE_PREF_SIZE);
            HBox.setHgrow(text, Priority.ALWAYS);
            Label amount = new Label(ingredient.amount());
            amount.getStyleClass().add("ingredient-quantity");
            amount.setMinWidth(Region.USE_PREF_SIZE);
            HBox line = new HBox(14, Pizarra.CheckRow.ring(), text, amount);
            line.setAlignment(Pos.CENTER_LEFT);
            line.setMouseTransparent(true);
            Pizarra.CheckRow row = new Pizarra.CheckRow(line, ready.contains(ingredient.id()),
                    ingredient.name() + ", " + ingredient.amount() + (noted ? ", " + ingredient.note().strip() : ""), -4);
            row.check.selectedProperty().addListener((obs, old, now) -> onReady.accept(ingredient.id(), now));
            page.getChildren().add(row);
        }
        ScrollPane sheet = new ScrollPane(page);
        sheet.setFitToWidth(true);
        sheet.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sheet.getStyleClass().addAll("paper-scroll", "cook-sheet");
        sheet.setPrefWidth(340);
        BorderPane.setMargin(sheet, new Insets(18, 26, 0, 0));
        return sheet;
    }

    private static Button chalkButton(String text, Icon icon) {
        Button button = new Button(text, Pizarra.icon(icon, 20));
        button.getStyleClass().add("cook-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
    }

    private static Tooltip tip(String text) {
        Tooltip tip = new Tooltip(text);
        tip.setShowDelay(Duration.millis(400));
        return tip;
    }

    private void fit(double width) {
        boolean narrow = width < WIDE;
        board.pseudoClassStateChanged(NARROW, narrow);
        double radius = narrow ? 92 : 128;
        ring.setRadius(radius);
        ringLeft.setRadiusX(radius);
        ringLeft.setRadiusY(radius);
    }

    // ── Pasos ─────────────────────────────────────────────────────────────────

    private boolean finished() {
        return index >= steps.size();
    }

    private void onKey(KeyEvent e) {
        KeyCode key = e.getCode();
        boolean repeated = key == held;
        switch (key) {
            case LEFT -> { if (!repeated) go(index - 1); }
            case RIGHT -> { if (!repeated && !finished()) go(index + 1); }
            case ENTER -> { if (!repeated) forward(); }
            case UP -> writing.setVvalue(writing.getVvalue() - 0.25);
            case DOWN -> writing.setVvalue(writing.getVvalue() + 0.25);
            case ESCAPE -> stage.close();
            case SPACE -> {
                // Quien llega a un botón con el tabulador lo pulsa con Espacio; si no, Espacio es del temporizador
                Node focused = board.getScene().getFocusOwner();
                if (timer == null || focused != timerBtn && focused instanceof ButtonBase && focused.isFocusVisible()) return;
                if (!repeated) toggleTimer();
            }
            default -> { return; }
        }
        held = key;
        e.consume();
    }

    private void forward() {
        if (finished()) stage.close();
        else go(index + 1);
    }

    /** {@code to} igual al número de pasos es «terminada». */
    private void go(int to) {
        if (to < 0 || to > steps.size() || to == index) return;
        SoundPlayer.play(SoundEffect.STEP);
        show(to);
        if (MotionPreferences.isReducedMotion()) return;
        FadeTransition fade = new FadeTransition(Duration.millis(250), finished() ? ending : writing);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();
    }

    private void show(int to) {
        index = to;
        boolean done = finished();
        RecipeDtos.RecipeStepDto step = done ? null : steps.get(index);

        for (int i = 0; i < tally.getChildren().size(); i++) {
            tally.getChildren().get(i).getStyleClass().setAll(i < index ? "tally-done" : i == index ? "tally-now" : "tally-left");
        }
        writing.setVisible(!done);
        writing.setVvalue(0);
        ending.setVisible(done);
        ending.setText(steps.isEmpty() ? "Esta receta aún no tiene pasos" : "¡Buen provecho!");
        if (!done) {
            stepNumber.setText("Paso " + (index + 1));
            stepCount.setText("de " + steps.size());
            instruction.setText(step.instruction() == null ? "" : step.instruction().strip());
        }
        String after = index + 1 < steps.size() ? steps.get(index + 1).instruction() : null;
        next.setVisible(after != null && !after.isBlank());
        if (next.isVisible()) nextText.setText(after.strip().replaceAll("\\s+", " "));

        previousBtn.setVisible(index > 0);
        nextBtn.setText(done ? "Cerrar" : index == steps.size() - 1 ? "Terminar" : "Siguiente");
        nextBtn.getGraphic().setVisible(index < steps.size() - 1);
        nextBtn.getGraphic().setManaged(index < steps.size() - 1);

        clock.stop();
        timer = step == null || step.timerMinutes() == null || step.timerMinutes() <= 0 ? null : new KitchenTimer(step.timerMinutes());
        timerBox.setVisible(timer != null);
        if (timer != null) showTimer();
    }

    // ── Temporizador ──────────────────────────────────────────────────────────

    private void toggleTimer() {
        timer.toggle();
        if (timer.running()) clock.playFromStart();
        else clock.stop();
        showTimer();
    }

    private void second() {
        if (timer.tick()) {
            clock.stop();
            SoundPlayer.play(SoundEffect.TIMER);
        }
        showTimer();
    }

    private void showTimer() {
        boolean done = timer.done();
        ringLeft.setLength(360.0 * timer.left() / timer.total());
        ringLeft.setVisible(!done);
        ring.getStyleClass().remove("chalk-stroke-gold");
        time.getStyleClass().remove("cook-time-done");
        if (done) {
            ring.getStyleClass().add("chalk-stroke-gold");
            time.getStyleClass().add("cook-time-done");
        }
        time.setText(done ? "¡Listo!" : KitchenTimer.clock(timer.left()));
        timeTotal.setText("de " + KitchenTimer.clock(timer.total()));
        timerBtn.setText(timer.action());
        timerBtn.setGraphic(Pizarra.icon(timer.running() ? Icon.PAUSE : done ? Icon.REFRESH : Icon.PLAY, 20));
    }
}
