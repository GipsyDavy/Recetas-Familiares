package org.gipsybuho.recetasfamiliares.ui;

import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.List;

/** Letras de la aplicación (DESIGN.md). Van empaquetadas, con su licencia SIL OFL al lado. */
final class AppFonts {

    static final String TEXT = "Libre Franklin";
    static final String TITLE = "Vollkorn";

    static final List<String> FILES =
            List.of("/fonts/libre_franklin_regular.ttf", "/fonts/libre_franklin_bold.ttf", "/fonts/vollkorn_bold.ttf");

    private AppFonts() {}

    /**
     * Antes de crear la primera escena: los estilos las piden por su nombre. Si alguna no se pudiera cargar,
     * JavaFX usa la letra del sistema.
     */
    static void load() {
        FILES.forEach(file -> Font.loadFont(AppFonts.class.getResourceAsStream(file), 14));
        measureEmoji(TEXT, FontWeight.NORMAL);
        measureEmoji(TEXT, FontWeight.BOLD);
        measureEmoji(TITLE, FontWeight.BOLD);
    }

    /**
     * JavaFX 21 dibuja otras letras la primera vez que un {@link Text} combina una letra propia con un emoji compuesto,
     * como el del título de Miembros. Medirlo antes, sin enseñarlo, lo evita.
     */
    private static void measureEmoji(String family, FontWeight weight) {
        Text sample = new Text("👨‍👩‍👧 a");
        sample.setFont(Font.font(family, weight, 14));
        sample.getLayoutBounds();
    }
}
