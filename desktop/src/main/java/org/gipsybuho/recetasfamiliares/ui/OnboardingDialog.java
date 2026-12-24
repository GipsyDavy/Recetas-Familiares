package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Shear;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.List;
import java.util.prefs.Preferences;

/**
 * Guia de bienvenida de primer arranque (UX-8/UX-13). Se muestra una sola vez;
 * el usuario puede saltarla en cualquier paso.
 */
final class OnboardingDialog {

    private record Step(String title, String body) {}

    private static final List<Step> STEPS = List.of(
        new Step("Bienvenido a Recetas Familiares",
            "El recetario de casa: las recetas, la despensa, el menú y la lista de la compra, " +
            "iguales en el ordenador y en el móvil de toda la familia."),
        new Step("Recetas y modo cocina",
            "Crea recetas con ingredientes, pasos y fotos. Al cocinar, pulsa " +
            "«Cocinar» para el modo pantalla completa: navega con ← y →, " +
            "controla el temporizador con Espacio y sal con Esc."),
        new Step("Despensa y caducidades",
            "Apunta lo que hay en casa, cuánto queda y cuándo caduca. " +
            "Te avisamos de lo que está a punto de pasarse y de lo que se acaba."),
        new Step("Menú semanal y compra",
            "Elige qué se come cada día y apunta lo que falta en una lista que ve toda la familia. " +
            "Para encontrar cualquier cosa, Ctrl+F.")
    );

    private static final Preferences PREFS = Preferences.userRoot().node("recetas/ui");
    private static final String SEEN_KEY = "onboardingSeen";

    private OnboardingDialog() {}

    static void showIfFirstRun(Window owner) {
        if (PREFS.getBoolean(SEEN_KEY, false)) return;
        show(owner);
    }

    /** Reabre la guia bajo demanda (Ajustes), aunque ya se haya visto. */
    static void showAgain(Window owner) {
        show(owner);
    }

    /** Ofrece el tema Pizarra enseñándolo: el aviso sale ya con sus colores. Cierto si lo acepta. */
    static boolean offerPizarra(Window owner) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Colores nuevos");
        ButtonType keep = new ButtonType("Seguir como está", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType change = new ButtonType("Poner la pizarra", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(keep, change);

        Label title = boardTitle();
        title.setText("Estrenamos pizarra");
        Label body = boardText();
        body.setText("La aplicación tiene colores nuevos: pizarra, madera y papel de cocina. "
                + "Puedes ponerlos ahora, o cuando quieras en Ajustes > Apariencia.");
        VBox writing = new VBox(12, title, body);
        writing.setPrefWidth(560);
        dialog.getDialogPane().setContent(board(writing));
        DialogStyler.apply(dialog);

        ThemeManager themes = ThemeManager.getInstance();
        String sheet = themes.stylesheetFor(ThemeManager.AppTheme.PIZARRA, themes.loadMode());
        dialog.getDialogPane().getStylesheets().removeIf(s -> s.contains("/themes/"));
        if (sheet != null) dialog.getDialogPane().getStylesheets().add(sheet);
        return dialog.showAndWait().filter(change::equals).isPresent();
    }

    private static Label boardTitle() {
        Label title = new Label();
        title.getStyleClass().add("board-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        return title;
    }

    private static Label boardText() {
        Label text = new Label();
        text.getStyleClass().add("board-text");
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        return text;
    }

    private static StackPane board(VBox writing) {
        writing.setPadding(new Insets(26, 32, 26, 34));
        StackPane content = new StackPane(Pizarra.framedBoard(writing));
        content.setPadding(new Insets(16, 16, 6, 16));
        return content;
    }

    private static void show(Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Bienvenida");

        ButtonType skipType = new ButtonType("Saltar", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType backType = new ButtonType("Anterior", ButtonBar.ButtonData.BACK_PREVIOUS);
        ButtonType nextType = new ButtonType("Siguiente", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(skipType, backType, nextType);

        Label titleLabel = boardTitle();
        Label bodyLabel = boardText();

        // Rayas de cuenta, como en una pizarra de bar: una por paso, en amarillo las andadas.
        HBox tally = new HBox(9);
        for (int i = 0; i < STEPS.size(); i++) {
            Region stroke = new Region();
            stroke.getStyleClass().add("onboarding-stroke");
            stroke.setRotate(i % 2 == 0 ? 5 : 3);
            tally.getChildren().add(stroke);
        }
        tally.setAccessibleRole(AccessibleRole.TEXT);

        Region space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        VBox writing = new VBox(12, titleLabel, bodyLabel, space, tally);
        writing.setPrefSize(560, 260);
        dialog.getDialogPane().setContent(board(writing));
        DialogStyler.apply(dialog);

        Button backBtn = (Button) dialog.getDialogPane().lookupButton(backType);
        Button nextBtn = (Button) dialog.getDialogPane().lookupButton(nextType);
        nextBtn.setMinWidth(Region.USE_PREF_SIZE);

        int[] index = {0};
        Runnable render = () -> {
            Step step = STEPS.get(index[0]);
            titleLabel.setText(step.title());
            bodyLabel.setText(step.body());
            for (int i = 0; i < tally.getChildren().size(); i++) {
                List<String> stroke = tally.getChildren().get(i).getStyleClass();
                stroke.remove("onboarding-stroke-done");
                if (i <= index[0]) stroke.add("onboarding-stroke-done");
            }
            tally.setAccessibleText("Paso " + (index[0] + 1) + " de " + STEPS.size());
            backBtn.setDisable(index[0] == 0);
            nextBtn.setText(index[0] == STEPS.size() - 1 ? "Empezar" : "Siguiente");
        };
        render.run();

        // Navegacion interna: consumir el evento evita que el dialogo se cierre
        nextBtn.addEventFilter(ActionEvent.ACTION, e -> {
            if (index[0] < STEPS.size() - 1) {
                index[0]++;
                render.run();
                fade(writing);
                e.consume();
            }
        });
        backBtn.addEventFilter(ActionEvent.ACTION, e -> {
            if (index[0] > 0) {
                index[0]--;
                render.run();
                fade(writing);
            }
            e.consume();
        });

        if (MotionPreferences.isReducedMotion()) {
            dialog.getDialogPane().setOpacity(1.0);
            dialog.getDialogPane().setScaleX(1.0);
            dialog.getDialogPane().setScaleY(1.0);
        } else {
            dialog.getDialogPane().setOpacity(0);
            dialog.setOnShown(e -> {
                var pane = dialog.getDialogPane();
                pane.setOpacity(1);
                ScaleTransition scale = new ScaleTransition(Duration.millis(200), pane);
                scale.setFromX(0.95); scale.setFromY(0.95);
                scale.setToX(1.0);    scale.setToY(1.0);
                scale.play();
            });
        }

        dialog.showAndWait();
        PREFS.putBoolean(SEEN_KEY, true);
    }

    private static void fade(VBox content) {
        if (MotionPreferences.isReducedMotion()) {
            content.setOpacity(1.0);
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(200), content);
        fade.setFromValue(0.4);
        fade.setToValue(1.0);
        fade.play();
    }
}
