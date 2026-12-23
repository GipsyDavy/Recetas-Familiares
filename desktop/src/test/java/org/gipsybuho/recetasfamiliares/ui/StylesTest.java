package org.gipsybuho.recetasfamiliares.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo que se puede comprobar de los estilos leyendo los archivos, sin arrancar JavaFX. */
class StylesTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path SOURCES = Path.of("src/main/java");

    /** Texto y todos los fondos sobre los que se escribe con él. */
    private static final Map<String, List<String>> TEXT_ON = Map.ofEntries(
            Map.entry("recetas-text-primary", List.of("recetas-bg", "recetas-surface", "recetas-surface-alt", "recetas-surface-var",
                    "recetas-form-bg", "recetas-header-bg", "recetas-cell-selected")),
            Map.entry("recetas-text-second", List.of("recetas-bg", "recetas-surface", "recetas-surface-alt", "recetas-surface-var",
                    "recetas-form-bg", "recetas-cell-selected")),
            Map.entry("recetas-text-body", List.of("recetas-bg", "recetas-surface", "recetas-surface-alt")),
            Map.entry("recetas-text-muted", List.of("recetas-bg", "recetas-surface", "recetas-surface-alt", "recetas-form-bg")),
            Map.entry("recetas-sidebar-fg", List.of("recetas-sidebar-bg", "recetas-sidebar-hdr")),
            Map.entry("recetas-sidebar-active", List.of("recetas-sidebar-bg")),
            Map.entry("recetas-on-kraft", List.of("recetas-kraft")),
            Map.entry("recetas-on-active", List.of("recetas-active")),
            Map.entry("recetas-primary", List.of("recetas-bg", "recetas-surface")),
            Map.entry("recetas-primary-fg", List.of("recetas-primary", "recetas-primary-hover")),
            Map.entry("recetas-error", List.of("recetas-bg", "recetas-surface", "recetas-error-bg")));

    @Test
    void everyThemeReachesReadableContrast() throws IOException {
        Map<String, String> base = colors(RESOURCES.resolve("style.css"));
        List<String> poor = new ArrayList<>();
        List<Path> themes = files(RESOURCES.resolve("themes"), ".css");
        assertEquals(34, themes.size());
        themes.add(RESOURCES.resolve("style.css"));
        for (Path theme : themes) {
            Map<String, String> palette = new HashMap<>(base);
            palette.putAll(colors(theme));
            TEXT_ON.forEach((text, backgrounds) -> backgrounds.forEach(background -> {
                double ratio = contrast(palette.get(text), palette.get(background));
                if (ratio < 4.5) {
                    poor.add("%s: %s sobre %s %.2f".formatted(theme.getFileName(), text, background, ratio));
                }
            }));
        }
        assertEquals(List.of(), poor);
    }

    /** Un color mal escrito no avisa al compilar: JavaFX se queja al pintar y deja el control sin él. */
    @Test
    void everyColorUsedInTheStylesIsDefined() throws IOException {
        String css = withoutComments(RESOURCES.resolve("style.css"));
        Set<String> used = new TreeSet<>();
        Matcher values = Pattern.compile(":([^;{}]+);").matcher(css);
        while (values.find()) {
            Matcher name = Pattern.compile("recetas-[\\w-]+").matcher(values.group(1));
            while (name.find()) used.add(name.group());
        }
        used.removeAll(colors(RESOURCES.resolve("style.css")).keySet());
        Matcher derived = Pattern.compile("(recetas-[\\w-]+)\\s*:").matcher(css);
        while (derived.find()) used.remove(derived.group(1));
        assertEquals(Set.of(), used);
    }

    /** Una clase sin regla deja el control con los colores claros de JavaFX en mitad de un tema oscuro. */
    @Test
    void everyStyleClassUsedByAScreenExists() throws IOException {
        Set<String> defined = new TreeSet<>();
        Matcher rules = Pattern.compile("([^{}]+)\\{").matcher(withoutComments(RESOURCES.resolve("style.css")));
        while (rules.find()) {
            Matcher name = Pattern.compile("\\.([\\w-]+)").matcher(rules.group(1));
            while (name.find()) defined.add(name.group(1));
        }
        Set<String> missing = new TreeSet<>();
        Pattern use = Pattern.compile("getStyleClass\\(\\)\\.(?:add|addAll|setAll)\\(([^;]*)\\)");
        for (Path source : files(SOURCES, ".java")) {
            Matcher call = use.matcher(Files.readString(source));
            while (call.find()) {
                Matcher literal = Pattern.compile("\"([\\w-]+)\"").matcher(call.group(1));
                while (literal.find()) {
                    String name = literal.group(1);
                    boolean prefix = name.endsWith("-") && defined.stream().anyMatch(d -> d.startsWith(name));
                    if (!prefix && !defined.contains(name)) missing.add(source.getFileName() + " " + name);
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    /** Un color escrito en la pantalla no cambia con el tema. */
    @Test
    void screensDoNotFixColors() throws IOException {
        Pattern color = Pattern.compile("\"[^\"]*#[0-9a-fA-F]{6}\\b|-fx-text-fill: (white|black)");
        List<String> fixed = new ArrayList<>();
        for (Path source : files(SOURCES, ".java")) {
            List<String> lines = Files.readAllLines(source);
            for (int i = 0; i < lines.size(); i++) {
                if (color.matcher(lines.get(i)).find()) fixed.add(source.getFileName() + ":" + (i + 1));
            }
        }
        assertEquals(List.of(), fixed);
    }

    /** Los mensajes de las excepciones son técnicos y en inglés: se traducen con UserText.error. */
    @Test
    void screensDoNotShowExceptionMessages() throws IOException {
        // Los chats y los miembros son otro sprint, el 4.2.
        Set<String> pending = Set.of("ChatView.java", "PrivateChatView.java", "FamilyMembersView.java");
        List<String> shown = new ArrayList<>();
        for (Path source : files(SOURCES.resolve("org/gipsybuho/recetasfamiliares/ui"), ".java")) {
            String name = source.getFileName().toString();
            if (name.equals("UserText.java") || pending.contains(name)) continue;
            List<String> lines = Files.readAllLines(source);
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains(".getMessage()")) shown.add(name + ":" + (i + 1));
            }
        }
        assertEquals(List.of(), shown);
    }

    /** Los controles sin regla propia toman estos colores: sin ellos salen claros con cualquier tema. */
    @Test
    void javaFxDefaultsFollowTheTheme() throws IOException {
        String css = withoutComments(RESOURCES.resolve("style.css"));
        String root = css.substring(css.indexOf(".root"), css.indexOf('}'));
        for (String token : List.of("-fx-base", "-fx-background", "-fx-control-inner-background", "-fx-accent")) {
            assertFalse(root.lines().noneMatch(line -> line.strip().startsWith(token + ":") && line.contains("recetas-")), token);
        }
    }

    /** JavaFX los deja casi del color del fondo: el texto de ayuda y un selector que no se puede usar. */
    @Test
    void hintsAndTheOnlyFamilyCanBeRead() throws IOException {
        String css = withoutComments(RESOURCES.resolve("style.css")).replaceAll("\\s+", " ");
        assertTrue(css.contains(" .text-input { -fx-prompt-text-fill: recetas-text-muted; }"));
        assertTrue(css.contains(" .family-selector:disabled, .family-selector:disabled .list-cell { -fx-opacity: 1; }"));
    }

    private static List<Path> files(Path folder, String extension) throws IOException {
        try (Stream<Path> found = Files.walk(folder)) {
            return new ArrayList<>(found.filter(f -> f.toString().endsWith(extension)).sorted().toList());
        }
    }

    private static String withoutComments(Path css) throws IOException {
        return Files.readString(css).replaceAll("(?s)/\\*.*?\\*/", "");
    }

    private static Map<String, String> colors(Path css) throws IOException {
        Map<String, String> colors = new HashMap<>();
        Matcher token = Pattern.compile("(recetas-[\\w-]+)\\s*:\\s*#([0-9a-fA-F]{6})").matcher(withoutComments(css));
        while (token.find()) colors.put(token.group(1), token.group(2));
        return colors;
    }

    private static double contrast(String one, String other) {
        double a = luminance(one);
        double b = luminance(other);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(String hex) {
        double[] weights = {0.2126, 0.7152, 0.0722};
        double total = 0;
        for (int i = 0; i < 3; i++) {
            double channel = Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16) / 255.0;
            total += weights[i] * (channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4));
        }
        return total;
    }
}
