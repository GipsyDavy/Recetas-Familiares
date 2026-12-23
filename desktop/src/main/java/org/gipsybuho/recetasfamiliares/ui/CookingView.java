package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.core.SoundEffect;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;

import java.util.List;
import java.util.Objects;

/** Full-screen step-by-step cooking mode window. */
public class CookingView {

    private final Stage stage;
    private final RecipeDtos.RecipeDto recipe;
    private final List<RecipeDtos.RecipeStepDto> steps;

    private int currentIndex = 0;
    private Timeline countdownTimer;
    private int timerSecondsLeft = 0;
    private boolean timerRunning = false;
    private boolean finished = false;

    private final Label progressLabel  = new Label();
    private final ProgressBar progressBar = new ProgressBar(0);
    private final Label instructionLabel = new Label();
    private final VBox timerBox        = new VBox(10);
    private final Label timerValueLabel = new Label();
    private final Button toggleTimerBtn = new Button("▶  Iniciar");
    private final Button prevBtn        = new Button("← Anterior");
    private final Button nextBtn        = new Button("Siguiente →");

    // ── Factory ───────────────────────────────────────────────────────────────

    public static CookingView open(Window owner, RecipeDtos.RecipeDto recipe,
                                   List<RecipeDtos.RecipeStepDto> steps) {
        CookingView view = new CookingView(owner, recipe, steps);
        view.show();
        return view;
    }

    // ── Constructor ───────────────────────────────────────────────────────────

    private CookingView(Window owner, RecipeDtos.RecipeDto recipe,
                        List<RecipeDtos.RecipeStepDto> steps) {
        this.recipe = recipe;
        this.steps  = steps != null ? steps : List.of();
        this.stage  = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Modo Cocina — " + recipe.title());
        stage.setOnCloseRequest(e -> stopTimer());
        build();
    }

    // ── Show ──────────────────────────────────────────────────────────────────

    private void show() {
        stage.show();
        // Filtro en fase de captura: los atajos funcionan aunque el foco este en un boton
        stage.getScene().addEventFilter(KeyEvent.KEY_PRESSED, (KeyEvent e) -> {
            switch (e.getCode()) {
                case LEFT -> { prevStep(); e.consume(); }
                case RIGHT, ENTER -> {
                    // En pantalla final o sin pasos, avanzar equivale a cerrar
                    if (finished) { stopTimer(); stage.close(); } else nextStep();
                    e.consume();
                }
                case SPACE -> {
                    // Solo interceptar si hay temporizador; si no, dejar que
                    // Espacio active el boton enfocado (accesibilidad teclado)
                    if (timerBox.isVisible()) { onToggleTimer(); e.consume(); }
                }
                case ESCAPE -> { stopTimer(); stage.close(); e.consume(); }
                default -> {}
            }
        });
        stage.setMaximized(true);
        renderStep(0);
    }

    private static Tooltip shortcutTooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(400));
        return tooltip;
    }

    // ── Build UI ──────────────────────────────────────────────────────────────

    private void build() {
        // Top bar
        Button exitBtn = new Button("✕  Salir del modo cocina");
        exitBtn.getStyleClass().add("action-button-secondary");
        exitBtn.setTooltip(shortcutTooltip("Salir (Esc)"));
        exitBtn.setOnAction(e -> { stopTimer(); stage.close(); });

        Label titleLabel = new Label(recipe.title());
        titleLabel.getStyleClass().add("cooking-title");

        BorderPane topBar = new BorderPane();
        topBar.setLeft(exitBtn);
        topBar.setCenter(titleLabel);
        topBar.setPadding(new Insets(14, 24, 14, 24));
        topBar.getStyleClass().add("cooking-top-bar");
        BorderPane.setAlignment(exitBtn, Pos.CENTER_LEFT);
        BorderPane.setAlignment(titleLabel, Pos.CENTER);

        // Progress
        progressLabel.getStyleClass().add("cooking-progress");
        progressBar.getStyleClass().add("cooking-progress-bar");
        progressBar.setMaxWidth(560);
        progressBar.setPrefHeight(8);

        VBox progressBox = new VBox(8, progressLabel, progressBar);
        progressBox.setAlignment(Pos.CENTER);
        progressBox.setPadding(new Insets(8, 48, 0, 48));

        // Instruction (hero element)
        instructionLabel.setWrapText(true);
        instructionLabel.setTextAlignment(TextAlignment.CENTER);
        instructionLabel.setAlignment(Pos.CENTER);
        instructionLabel.getStyleClass().add("cooking-instruction");
        instructionLabel.setMaxWidth(760);

        StackPane instructionPane = new StackPane(instructionLabel);
        instructionPane.setAlignment(Pos.CENTER);
        instructionPane.setPadding(new Insets(16, 48, 16, 48));
        VBox.setVgrow(instructionPane, Priority.ALWAYS);

        // Timer
        timerValueLabel.getStyleClass().add("cooking-timer-value");
        timerValueLabel.setAlignment(Pos.CENTER);

        toggleTimerBtn.getStyleClass().add("action-button-primary");
        toggleTimerBtn.setTooltip(shortcutTooltip("Iniciar/Pausar temporizador (Espacio)"));
        toggleTimerBtn.setOnAction(e -> onToggleTimer());

        timerBox.getChildren().addAll(timerValueLabel, toggleTimerBtn);
        timerBox.setAlignment(Pos.CENTER);
        timerBox.setPadding(new Insets(18, 40, 18, 40));
        timerBox.getStyleClass().add("cooking-timer-box");
        timerBox.setMaxWidth(300);

        StackPane timerWrapper = new StackPane(timerBox);
        timerWrapper.setAlignment(Pos.CENTER);
        timerWrapper.setPadding(new Insets(0, 0, 8, 0));

        // Navigation
        prevBtn.getStyleClass().addAll("action-button-secondary", "cooking-nav-button");
        prevBtn.setTooltip(shortcutTooltip("Paso anterior (←)"));
        prevBtn.setOnAction(e -> prevStep());

        nextBtn.getStyleClass().addAll("action-button-primary", "cooking-nav-button");
        nextBtn.setTooltip(shortcutTooltip("Siguiente paso (→ o Enter)"));
        nextBtn.setOnAction(e -> nextStep());

        HBox navBar = new HBox(20, prevBtn, nextBtn);
        navBar.setAlignment(Pos.CENTER);
        navBar.setPadding(new Insets(8, 24, 8, 24));

        Label shortcutsHint = new Label("←  →  navegar     ·     Espacio  temporizador     ·     Esc  salir");
        shortcutsHint.getStyleClass().add("cooking-hint");
        HBox hintBar = new HBox(shortcutsHint);
        hintBar.setAlignment(Pos.CENTER);
        hintBar.setPadding(new Insets(0, 24, 20, 24));

        // Root
        VBox center = new VBox(20, progressBox, instructionPane, timerWrapper, navBar, hintBar);
        center.setAlignment(Pos.CENTER);
        VBox.setVgrow(instructionPane, Priority.ALWAYS);
        ScrollPane centerScroll = new ScrollPane(center);
        DesktopScroll.configurePage(centerScroll, center);
        centerScroll.getStyleClass().add("cooking-scroll");

        BorderPane root = new BorderPane();
        root.setTop(topBar);
        root.setCenter(centerScroll);
        root.getStyleClass().add("cooking-root");

        Scene scene = new Scene(root, 1100, 720);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        ThemeManager.getInstance().applyCurrentTheme(scene);
        stage.setScene(scene);
    }

    // ── Step rendering ────────────────────────────────────────────────────────

    private void renderStep(int index) {
        stopTimer();
        mark(timerBox, "cooking-timer-done", false);
        mark(instructionLabel, "cooking-instruction-done", false);

        if (steps.isEmpty()) {
            finished = true;
            progressLabel.setText("Sin pasos");
            progressBar.setProgress(1.0);
            instructionLabel.setText("Esta receta no tiene pasos registrados.");
            timerBox.setVisible(false); timerBox.setManaged(false);
            prevBtn.setDisable(true);
            nextBtn.setText("Cerrar");
            nextBtn.setOnAction(e -> { stopTimer(); stage.close(); });
            return;
        }

        if (index >= steps.size()) {
            finished = true;
            currentIndex = steps.size();
            progressLabel.setText("¡Receta completada!");
            progressBar.setProgress(1.0);
            mark(instructionLabel, "cooking-instruction-done", true);
            instructionLabel.setText("¡Buen provecho!");
            timerBox.setVisible(false); timerBox.setManaged(false);
            prevBtn.setDisable(false);
            nextBtn.setText("Cerrar");
            nextBtn.setOnAction(e -> { stopTimer(); stage.close(); });
            return;
        }

        finished = false;
        currentIndex = index;
        var step = steps.get(index);

        progressLabel.setText("Paso " + (index + 1) + " de " + steps.size());
        progressBar.setProgress((double) (index + 1) / steps.size());
        instructionLabel.setText(step.instruction() != null ? step.instruction() : "");

        prevBtn.setDisable(index == 0);
        boolean isLast = index == steps.size() - 1;
        nextBtn.setText(isLast ? "¡Finalizar!" : "Siguiente →");
        nextBtn.setOnAction(e -> nextStep());

        if (step.timerMinutes() != null && step.timerMinutes() > 0) {
            timerSecondsLeft = step.timerMinutes() * 60;
            timerRunning = false;
            updateTimerDisplay();
            updateTimerButton();
            timerBox.setVisible(true); timerBox.setManaged(true);
        } else {
            timerBox.setVisible(false); timerBox.setManaged(false);
        }
    }

    private static void mark(Region region, String styleClass, boolean on) {
        region.getStyleClass().remove(styleClass);
        if (on) region.getStyleClass().add(styleClass);
    }

    // ── Actions ───────────────────────────────────────────────────────────────

    private void prevStep() {
        if (currentIndex > 0) {
            stopTimer();
            SoundPlayer.play(SoundEffect.STEP);
            renderStep(currentIndex - 1);
        }
    }

    private void nextStep() {
        stopTimer();
        SoundPlayer.play(SoundEffect.STEP);
        renderStep(currentIndex < steps.size() - 1 ? currentIndex + 1 : steps.size());
    }

    private void onToggleTimer() {
        if (timerSecondsLeft <= 0) {
            // Reset
            var step = steps.get(currentIndex);
            if (step.timerMinutes() != null) timerSecondsLeft = step.timerMinutes() * 60;
            timerRunning = false;
            mark(timerBox, "cooking-timer-done", false);
            updateTimerDisplay();
            updateTimerButton();
            return;
        }
        if (timerRunning) stopTimer(); else startTimer();
    }

    private void startTimer() {
        stopTimer();
        timerRunning = true;
        updateTimerButton();
        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            timerSecondsLeft--;
            updateTimerDisplay();
            if (timerSecondsLeft <= 0) {
                timerRunning = false;
                countdownTimer = null;
                mark(timerBox, "cooking-timer-done", true);
                toggleTimerBtn.setText("↺  Reiniciar");
                SoundPlayer.play(SoundEffect.TIMER);
            }
        }));
        countdownTimer.setCycleCount(timerSecondsLeft);
        countdownTimer.play();
    }

    private void stopTimer() {
        timerRunning = false;
        if (countdownTimer != null) { countdownTimer.stop(); countdownTimer = null; }
        if (timerSecondsLeft > 0) updateTimerButton();
    }

    private void updateTimerDisplay() {
        int mm = timerSecondsLeft / 60;
        int ss = timerSecondsLeft % 60;
        timerValueLabel.setText(
            timerSecondsLeft > 0 ? String.format("⏱  %02d:%02d", mm, ss) : "⏱  ¡Listo!");
    }

    private void updateTimerButton() {
        if (timerSecondsLeft <= 0) {
            toggleTimerBtn.setText("↺  Reiniciar");
        } else {
            toggleTimerBtn.setText(timerRunning ? "⏸  Pausar" : "▶  Iniciar");
        }
    }
}
