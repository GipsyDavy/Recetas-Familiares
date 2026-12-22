package org.gipsybuho.recetasfamiliares.ui;

import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShoppingListViewTest {

    @Test
    void sinConexionLaCargaSeExplicaSinDetallesTecnicos() {
        ApiException offline = new ApiException(0, "Network error: Failed to connect to localhost/127.0.0.1:8080");

        assertEquals("No hay conexión. Comprueba la red y prueba de nuevo.", ShoppingListView.loadErrorText(offline));
    }

    @Test
    void unFalloDelServidorAlCargarNoMuestraSuMensaje() {
        assertEquals("No se han podido cargar los datos. Prueba de nuevo.",
                ShoppingListView.loadErrorText(new ApiException(500, "Internal Server Error")));
        assertEquals("No se han podido cargar los datos. Prueba de nuevo.",
                ShoppingListView.loadErrorText(new IllegalStateException("detalle interno")));
    }

    /** JavaFX no falla con un color inexistente: avisa en el registro y pinta en negro. */
    @Test
    void losEstilosDelCodigoSoloUsanColoresDefinidos() throws IOException {
        Set<String> defined = matches(Files.readString(Path.of("src/main/resources/style.css")), "(recetas-[a-z-]+):");
        Set<String> unknown = new TreeSet<>();
        for (Path file : javaSources()) {
            for (String style : matches(Files.readString(file), "-fx-[a-z-]+:\\s*(-?[a-z]+(?:-[a-z]+)+)\\s*;")) {
                if (!defined.contains(style)) unknown.add(file.getFileName() + ": " + style);
            }
        }
        assertTrue(unknown.isEmpty(), "Colores que no existen en style.css: " + unknown);
    }

    private static List<Path> javaSources() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            return files.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }

    private static Set<String> matches(String text, String regex) {
        return Pattern.compile(regex).matcher(text).results()
                .map((MatchResult m) -> m.group(1)).collect(Collectors.toCollection(TreeSet::new));
    }
}
