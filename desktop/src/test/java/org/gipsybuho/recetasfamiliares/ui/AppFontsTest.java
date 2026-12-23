package org.gipsybuho.recetasfamiliares.ui;

import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppFontsTest {

    /** Si un estilo pide una letra que no va empaquetada, JavaFX pone la del sistema sin avisar. */
    @Test
    void losEstilosSoloPidenLetrasEmpaquetadas() throws Exception {
        Set<String> packaged = new HashSet<>();
        for (String file : AppFonts.FILES) {
            try (InputStream in = AppFonts.class.getResourceAsStream(file)) {
                assertNotNull(in, file);
                packaged.add(Font.createFont(Font.TRUETYPE_FONT, in).getFamily());
            }
        }
        assertTrue(packaged.contains(AppFonts.TEXT));

        Set<String> asked = new HashSet<>();
        var matcher = Pattern.compile("-fx-font-family:\\s*([^;]+);").matcher(
                Files.readString(Path.of(AppFonts.class.getResource("/style.css").toURI())));
        while (matcher.find()) {
            asked.add(matcher.group(1).replace("\"", "").trim());
        }
        assertEquals(packaged, asked);
    }
}
