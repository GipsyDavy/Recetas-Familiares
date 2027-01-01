package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/** Piezas de la Pizarra de Obrador (DESIGN.md §7). Los colores salen de style.css. */
final class Pizarra {

    /** Iconos de Material Symbols (Apache 2.0), en una hoja de 24 × 24. */
    enum Icon {
        HEART("M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"),
        HEART_OUTLINE("M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z"),
        EDIT("M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"),
        MORE("M6 10c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"),
        PLAY("M8 5v14l11-7z"),
        STAR("M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z"),
        CLOCK("M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z"),
        TIMER("M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z"),
        SEARCH("M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"),
        PLUS("M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"),
        MINUS("M19 13H5v-2h14v2z"),
        PREVIOUS("M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z"),
        NEXT("M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"),
        BACK("M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"),
        FORWARD("M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z"),
        AFTER("M19 15l-6 6-1.42-1.42L15.17 16H4V4h2v10h9.17l-3.59-3.58L13 9l6 6z"),
        PAUSE("M6 19h4V5H6v14zm8-14v14h4V5h-4z"),
        LIST("M4 10.5c-.83 0-1.5.67-1.5 1.5s.67 1.5 1.5 1.5 1.5-.67 1.5-1.5-.67-1.5-1.5-1.5zm0-6c-.83 0-1.5.67-1.5 1.5S3.17 7.5 4 7.5 5.5 6.83 5.5 6 4.83 4.5 4 4.5zm0 12c-.83 0-1.5.68-1.5 1.5s.68 1.5 1.5 1.5 1.5-.68 1.5-1.5-.67-1.5-1.5-1.5zM7 19h14v-2H7v2zm0-6h14v-2H7v2zm0-8v2h14V5H7z"),
        REFRESH("M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46C19.54 15.03 20 13.57 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6 0-1.01.25-1.97.7-2.8L5.24 7.74C4.46 8.97 4 10.43 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z"),
        PIN("M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z"),
        PERSON("M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z"),
        PALETTE("M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"),
        SERVER("M20 13H4c-.55 0-1 .45-1 1v6c0 .55.45 1 1 1h16c.55 0 1-.45 1-1v-6c0-.55-.45-1-1-1zM7 19c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zM20 3H4c-.55 0-1 .45-1 1v6c0 .55.45 1 1 1h16c.55 0 1-.45 1-1V4c0-.55-.45-1-1-1zM7 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"),
        INFO("M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"),
        COMPUTER("M21 2H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h7v2H8v2h8v-2h-2v-2h7c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H3V4h18v12z"),
        BOOK("M21 5c-1.11-.35-2.33-.5-3.5-.5-1.95 0-4.05.4-5.5 1.5-1.45-1.1-3.55-1.5-5.5-1.5S2.45 4.9 1 6v14.65c0 .25.25.5.5.5.1 0 .15-.05.25-.05C3.1 20.45 5.05 20 6.5 20c1.95 0 4.05.4 5.5 1.5 1.35-.85 3.8-1.5 5.5-1.5 1.65 0 3.35.3 4.75 1.05.1.05.15.05.25.05.25 0 .5-.25.5-.5V6c-.6-.45-1.25-.75-2-1zm0 13.5c-1.1-.35-2.3-.5-3.5-.5-1.7 0-4.15.65-5.5 1.5V8c1.35-.85 3.8-1.5 5.5-1.5 1.2 0 2.4.15 3.5.5v11.5z"),
        CALENDAR("M19 4h-1V2h-2v2H8V2H6v2H5c-1.11 0-1.99.9-1.99 2L3 20c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 16H5V10h14v10zm0-12H5V6h14v2zM9 14H7v-2h2v2zm4 0h-2v-2h2v2zm4 0h-2v-2h2v2zm-8 4H7v-2h2v2zm4 0h-2v-2h2v2zm4 0h-2v-2h2v2z"),
        FRIDGE("M18 2.01L6 2c-1.1 0-2 .89-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.11-.9-1.99-2-1.99zM18 20H6v-9.02h12V20zm0-11H6V4h12v5zM8 5h2v3H8zm0 7h2v5H8z"),
        CHATS("M15 4v7H5.17L4 12.17V4h11m1-2H3c-.55 0-1 .45-1 1v14l4-4h10c.55 0 1-.45 1-1V3c0-.55-.45-1-1-1zm5 4h-2v9H6v2c0 .55.45 1 1 1h11l4 4V7c0-.55-.45-1-1-1z"),
        CLOUD_DONE("M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM10 17l-3.5-3.5 1.41-1.41L10 14.17 15.18 9l1.41 1.41L10 17z"),
        CLOUD_OFF("M19.35 10.04C18.67 6.59 15.64 4 12 4c-1.48 0-2.85.43-4.01 1.17l1.46 1.46C10.21 6.23 11.08 6 12 6c3.04 0 5.5 2.46 5.5 5.5v.5H19c1.66 0 3 1.34 3 3 0 1.13-.64 2.11-1.56 2.62l1.45 1.45C23.16 18.16 24 16.68 24 15c0-2.64-2.05-4.78-4.65-4.96zM3 5.27l2.75 2.74C2.56 8.15 0 10.77 0 14c0 3.31 2.69 6 6 6h11.73l2 2L21 20.73 4.27 4 3 5.27zM7.73 10l8 8H6c-2.21 0-4-1.79-4-4s1.79-4 4-4h1.73z"),
        HELP("M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 17h-2v-2h2v2zm2.07-7.75l-.9.92C13.45 12.9 13 13.5 13 15h-2v-.5c0-1.1.45-2.1 1.17-2.83l1.24-1.26c.37-.36.59-.86.59-1.41 0-1.1-.9-2-2-2s-2 .9-2 2H8c0-2.21 1.79-4 4-4s4 1.79 4 4c0 .88-.36 1.68-.93 2.25z"),
        LOGOUT("M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"),
        IMAGE("M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"),
        EXPAND("M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z"),
        EYE("M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"),
        EYE_OFF("M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"),
        BASKET("M17.21 9l-4.38-6.56c-.19-.28-.51-.42-.83-.42-.32 0-.64.14-.83.43L6.79 9H2c-.55 0-1 .45-1 1 0 .09.01.18.04.27l2.54 9.27c.23.84 1 1.46 1.92 1.46h13c.92 0 1.69-.62 1.93-1.46l2.54-9.27L23 10c0-.55-.45-1-1-1h-4.79zM9 9l3-4.4L15 9H9zm3 8c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"),
        CLOSE("M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z");

        private final String path;

        Icon(String path) {
            this.path = path;
        }
    }

    private Pizarra() {}

    /** Icono de {@code size} píxeles. El color lo pone la clase CSS: {@code icon} toma el de la letra que lo rodea. */
    static StackPane icon(Icon icon, double size, String... styleClasses) {
        SVGPath path = new SVGPath();
        path.setContent(icon.path);
        path.setFill(null); // hasta que llegan los estilos; si no, asoma un instante en negro
        path.getStyleClass().add("icon");
        path.getStyleClass().addAll(styleClasses);
        Rectangle sheet = new Rectangle(24, 24); // el hueco del icono, para que todos midan lo mismo
        sheet.setOpacity(0);
        Group drawing = new Group(sheet, path);
        drawing.setScaleX(size / 24);
        drawing.setScaleY(size / 24);
        StackPane box = new StackPane(new Group(drawing));
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }

    /** Botón de solo icono. Sin rótulo a la vista, necesita ayuda y nombre para el lector de pantalla. */
    static Button iconButton(Icon icon, String name, Runnable action) {
        Button button = new Button();
        button.getStyleClass().add("icon-button");
        button.setGraphic(icon(icon, 20));
        button.setOnAction(e -> action.run());
        name(button, name);
        return button;
    }

    static void name(Button button, String name) {
        Tooltip tip = button.getTooltip() == null ? new Tooltip() : button.getTooltip();
        tip.setText(name);
        tip.setShowDelay(Duration.millis(400));
        button.setTooltip(tip);
        button.setAccessibleText(name);
    }

    /** Persona sin foto: un redondel de pizarra con sus iniciales en tiza. */
    static StackPane face(String name, double size) {
        String initials = Arrays.stream(name == null ? new String[0] : name.trim().split("\\s+"))
                .filter(word -> !word.isEmpty()).limit(2)
                .map(word -> word.substring(0, word.offsetByCodePoints(0, 1)).toUpperCase())
                .collect(Collectors.joining());
        Node inside;
        if (initials.isEmpty()) {
            inside = icon(Icon.PERSON, size * 0.52);
        } else {
            inside = new Label(initials);
            inside.getStyleClass().add(size > 60 ? "profile-initials" : "face-initials");
        }
        StackPane face = new StackPane(inside);
        face.getStyleClass().add("profile-slate");
        face.setMinSize(size, size);
        face.setPrefSize(size, size);
        face.setMaxSize(size, size);
        return face;
    }

    // ── Tiza ──────────────────────────────────────────────────────────────────

    private static final int TILE = 192;
    private static final Map<Color, Image> WEAR = new HashMap<>();

    /**
     * Lo que le falta a la tiza: vetas inclinadas y grano del color de la pizarra, por encima de lo escrito. Sobre la
     * pizarra vacía no se ven. La letra conserva siempre al menos un 47 % de su color.
     */
    static Region chalkWear() {
        Region wear = new Region();
        wear.setMouseTransparent(true);
        Region slate = new Region(); // de aquí sale el color de la pizarra del tema que haya puesto
        slate.getStyleClass().add("board-slate");
        slate.setVisible(false);
        slate.backgroundProperty().addListener((obs, old, background) -> {
            if (background == null || background.getFills().isEmpty()) return;
            if (background.getFills().getFirst().getFill() instanceof Color color) {
                BackgroundSize half = new BackgroundSize(TILE / 2.0, TILE / 2.0, false, false, false, false);
                wear.setBackground(new Background(new BackgroundImage(WEAR.computeIfAbsent(color, Pizarra::wearTile),
                        BackgroundRepeat.REPEAT, BackgroundRepeat.REPEAT, BackgroundPosition.DEFAULT, half)));
            }
        });
        StackPane layer = new StackPane(slate, wear);
        layer.setMouseTransparent(true);
        return layer;
    }

    /** El ruido se repite sin costura porque cada octava da la vuelta al llegar al borde. La semilla es fija. */
    private static Image wearTile(Color slate) {
        double[] patch = octave(8, 1);
        double[] streak = octave(2, 2);
        Random dust = new Random(3);
        int rgb = (int) Math.round(slate.getRed() * 255) << 16 | (int) Math.round(slate.getGreen() * 255) << 8
                | (int) Math.round(slate.getBlue() * 255);
        int[] pixels = new int[TILE * TILE];
        for (int i = 0; i < pixels.length; i++) {
            int x = i % TILE;
            int y = i / TILE;
            // x + y inclina la veta; x - y / 4 no cerraría en el borde
            double worn = 0.45 * at(patch, 8, x, y) + 0.35 * at(streak, 2, x + y, y) + 0.2 * dust.nextDouble();
            double kept = Math.clamp((worn - 0.27) / 0.2, 0, 1);
            pixels[i] = (int) (135 * (1 - kept)) << 24 | rgb;
        }
        WritableImage tile = new WritableImage(TILE, TILE);
        tile.getPixelWriter().setPixels(0, 0, TILE, TILE, PixelFormat.getIntArgbInstance(), pixels, 0, TILE);
        return tile;
    }

    private static double[] octave(int cell, int seed) {
        // Grano de un dibujo: tiene que salir siempre igual, no ser impredecible
        // nosemgrep: java.lang.security.audit.crypto.weak-random.weak-random
        return new Random(seed).doubles((long) (TILE / cell) * (TILE / cell)).toArray();
    }

    private static double at(double[] values, int cell, double x, double y) {
        int cells = TILE / cell;
        int cx = (int) Math.floor(x / cell);
        int cy = (int) Math.floor(y / cell);
        double fx = x / cell - cx;
        double fy = y / cell - cy;
        double top = value(values, cells, cx, cy) * (1 - fx) + value(values, cells, cx + 1, cy) * fx;
        double bottom = value(values, cells, cx, cy + 1) * (1 - fx) + value(values, cells, cx + 1, cy + 1) * fx;
        return top * (1 - fy) + bottom * fy;
    }

    private static double value(double[] values, int cells, int x, int y) {
        return values[Math.floorMod(y, cells) * cells + Math.floorMod(x, cells)];
    }

    /** Pizarra con marco de roble. Todo lo de {@code content} se ve escrito con tiza. */
    static StackPane framedBoard(Node content) {
        StackPane slate = new StackPane(content, chalkWear());
        slate.getStyleClass().addAll("board-slate", "board-inner");
        StackPane frame = new StackPane(slate);
        frame.getStyleClass().add("board-frame");
        return frame;
    }

    /** Línea a pulso de lado a lado. */
    static Region chalkLine(String styleClass) {
        SVGPath line = new SVGPath();
        line.setFill(null);
        line.getStyleClass().addAll("chalk-stroke", styleClass);
        line.setManaged(false);
        Region box = new Region() {
            {
                getChildren().add(line);
                widthProperty().addListener((obs, old, w) -> line.setContent(curve(w.doubleValue(), 5, 2)));
            }
        };
        box.setMinHeight(10);
        box.setPrefHeight(10);
        box.setMouseTransparent(true);
        return box;
    }

    /** Recuadro a pulso en oro de tiza, a la medida de lo que rodea. */
    static Region handBox() {
        SVGPath line = new SVGPath();
        line.setFill(null);
        line.getStyleClass().addAll("chalk-stroke", "chalk-stroke-gold");
        line.setManaged(false);
        Region box = new Region() {
            {
                getChildren().add(line);
                layoutBoundsProperty().addListener((obs, old, b) -> {
                    double w = b.getWidth();
                    double h = b.getHeight();
                    line.setContent("M6 3C%s 1 %s 2 %s 3C%s %s %s %s %s %sC%s %s %s %s 7 %sC4 %s 3 %s 6 3Z".formatted(
                            w * 0.33, w * 0.67, w - 6,
                            w - 3, h * 0.35, w - 4, h * 0.66, w - 7, h - 3,
                            w * 0.67, h - 1, w * 0.33, h - 2, h - 3,
                            h * 0.66, h * 0.33));
                });
            }
        };
        box.setMouseTransparent(true);
        return box;
    }

    private static String curve(double width, double y, double bend) {
        return "M0 %s C%s %s %s %s %s %s".formatted(y + bend / 3, width * 0.27, y - bend, width * 0.55, y + bend, width, y - bend / 2);
    }

    /** Dibujo a tiza para una receta sin foto, en una hoja de 64 × 64. */
    static Node sketch(RecipeBook.Sketch sketch, double size) {
        Group drawing = new Group();
        Rectangle sheet = new Rectangle(64, 64);
        sheet.setOpacity(0);
        drawing.getChildren().add(sheet);
        switch (sketch) {
            case RING -> drawing.getChildren().addAll(
                    ring(32, 34, 20), ring(32, 34, 8),
                    stroke("M22 22L24 23M38 18L40 17M45 30L47 31M20 42L18 43M41 46L42 48M30 52L32 52", true));
            case POT -> drawing.getChildren().addAll(
                    stroke("M14 35A18 21 0 0 0 50 35M11 35L53 35M7 40L13 40M51 40L57 40", false),
                    stroke("M24 28C20 23 28 18 24 12M32 28C28 23 36 18 32 12M40 28C36 23 44 18 40 12", true));
            case PLATE -> drawing.getChildren().addAll(
                    ring(32, 33, 16), ring(32, 33, 9),
                    stroke("M8 16L8 50M5 16L5 24M11 16L11 24M5 26L11 26M56 16L56 50M56 16C60 20 60 28 56 32", false),
                    stroke("M29 31L31 30M34 35L36 36M30 37L31 37", true));
        }
        drawing.setScaleX(size / 64);
        drawing.setScaleY(size / 64);
        return new Group(drawing);
    }

    private static Shape ring(double x, double y, double radius) {
        Circle circle = new Circle(x, y, radius);
        circle.setFill(null);
        circle.getStyleClass().add("chalk-stroke");
        return circle;
    }

    private static Shape stroke(String path, boolean gold) {
        SVGPath line = new SVGPath();
        line.setContent(path);
        line.setFill(null);
        line.getStyleClass().add("chalk-stroke");
        if (gold) line.getStyleClass().add("chalk-stroke-gold");
        return line;
    }

    // ── Etiquetas de cartón ───────────────────────────────────────────────────

    /** Etiqueta que filtra: la elegida pasa a pizarra. */
    static ToggleButton filterTag(String text, Icon icon) {
        ToggleButton tag = new ToggleButton(text);
        tag.getStyleClass().setAll("kraft-tag", "filter-tag");
        tag.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
        HBox graphic = new HBox(8, eyelet());
        if (icon != null) graphic.getChildren().add(icon(icon, 18));
        tag.setGraphic(graphic);
        cutAsTag(tag);
        return tag;
    }

    /** Dato de una receta. No se toca. */
    static Label factTag(String text) {
        Label tag = new Label(text, new HBox(eyelet()));
        tag.getStyleClass().addAll("kraft-tag", "fact-tag");
        cutAsTag(tag);
        return tag;
    }

    /** El ojal por el que pasaría la cuerda. */
    static Node eyelet() {
        Region hole = new Region();
        hole.getStyleClass().add("eyelet");
        hole.setMinSize(9, 9);
        hole.setMaxSize(9, 9);
        StackPane box = new StackPane(hole);
        return box;
    }

    /** Punta a la izquierda y el resto recto. Se recorta a medida para que la punta no se estire con el texto. */
    private static void cutAsTag(Region tag) {
        tag.setScaleShape(false);
        tag.setCenterShape(false);
        tag.layoutBoundsProperty().addListener((obs, old, box) -> {
            double tip = box.getHeight() / 3;
            SVGPath cut = new SVGPath();
            cut.setContent("M%s 0H%sV%sH%sL0 %sZ".formatted(tip, box.getWidth(), box.getHeight(), tip, box.getHeight() / 2));
            tag.setShape(cut);
        });
    }

    // ── Lo que se tacha ───────────────────────────────────────────────────────

    /**
     * Fila que se marca entera y se tacha. Lo escrito en {@code line} va encima del botón: lo que no sea a su vez un
     * botón tiene que dejar pasar el ratón.
     */
    static final class CheckRow extends StackPane {

        private static final PseudoClass READY = PseudoClass.getPseudoClass("ready");

        final ToggleButton check = new ToggleButton();

        /** {@code strikeEnd}: lo que se deja sin tachar a la derecha, para no pasar por encima de los botones. */
        CheckRow(HBox line, boolean done, String spoken, double strikeEnd) {
            Strike strike = new Strike();
            StackPane.setMargin(strike, new Insets(0, strikeEnd, 0, 28));
            check.getStyleClass().setAll("ingredient-check");
            check.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            check.setAccessibleRole(AccessibleRole.CHECK_BOX);
            check.setAccessibleText(spoken);
            check.setSelected(done);
            getStyleClass().add("ingredient-row");
            getChildren().addAll(check, line, strike);
            pseudoClassStateChanged(READY, done);
            strike.set(done, false);
            check.selectedProperty().addListener((obs, before, now) -> {
                pseudoClassStateChanged(READY, now);
                strike.set(now, true);
            });
        }

        static Region ring() {
            Region ring = new Region();
            ring.getStyleClass().add("check-ring");
            ring.setMinSize(18, 18);
            ring.setMaxSize(18, 18);
            ring.setMouseTransparent(true);
            return ring;
        }
    }

    /** Raya de tiza que tacha lo marcado, de izquierda a derecha. Va encima de la fila, a su mismo tamaño. */
    static final class Strike extends Region {

        private final SVGPath thick = new SVGPath();
        private final SVGPath rough = new SVGPath();
        private final SVGPath loose = new SVGPath();
        private final Rectangle shown = new Rectangle(0, 0);
        private boolean struck;

        Strike() {
            thick.getStyleClass().addAll("strike", "strike-thick");
            rough.getStyleClass().addAll("strike", "strike-rough");
            loose.getStyleClass().addAll("strike", "strike-loose");
            for (SVGPath line : new SVGPath[]{thick, rough, loose}) line.setManaged(false);
            getChildren().addAll(thick, rough, loose);
            setMouseTransparent(true);
            setClip(shown);
            layoutBoundsProperty().addListener((obs, old, box) -> {
                double w = box.getWidth();
                double y = box.getHeight() / 2;
                thick.setContent(curve(w, y, 1.6));
                rough.setContent(curve(w, y - 1.3, 2));
                loose.setContent(curve(w, y + 1.4, 1.4));
                shown.setHeight(box.getHeight());
                if (struck) shown.setWidth(w);
            });
        }

        void set(boolean value, boolean animated) {
            if (struck == value) return;
            struck = value;
            double to = value ? getWidth() : 0;
            if (!animated || !value || MotionPreferences.isReducedMotion()) {
                shown.setWidth(to);
                return;
            }
            new Timeline(new KeyFrame(Duration.millis(240), new KeyValue(shown.widthProperty(), to, Interpolator.EASE_OUT))).play();
        }
    }
}
