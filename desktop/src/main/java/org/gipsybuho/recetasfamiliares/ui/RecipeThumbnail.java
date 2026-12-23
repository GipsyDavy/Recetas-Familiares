package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeBook;

import java.io.ByteArrayInputStream;
import java.util.Objects;

/**
 * Miniatura de portada de receta, reutilizable en cualquier vista.
 *
 * Nace de RecipeCell, que era el unico sitio con esta logica: al llevarla a mas
 * listados hacia falta una sola implementacion del guard de url, del presupuesto
 * de imagen y del fade, en vez de una copia por vista.
 *
 * La descarga la hace ImageCache, que a su vez usa ApiClient.fetchImage: NUNCA
 * construir aqui un cliente HTTP propio, porque las urls salen de la base de datos
 * y el token solo debe viajar al origen del backend.
 */
public final class RecipeThumbnail extends StackPane {

    /** Tamaño usado en las fichas del recetario. */
    public static final double CARD_SIZE = 84;
    /** Tamaño usado en listados: inicio y búsqueda global. */
    public static final double LIST_SIZE = 56;
    /** Tamaño usado en las celdas del menú semanal, más compactas que un listado. */
    public static final double MENU_SIZE = 40;

    private static final double FADE_MILLIS = 150;

    private final AppContext context;
    private final double width;
    private final double height;
    private final ImageView thumb = new ImageView();
    private final StackPane drawing = new StackPane();
    private RecipeBook.Sketch drawn;

    /**
     * Url de la carga en curso. Si el nodo se reutiliza -- celda reciclada de una
     * ListView, o vista que se vuelve a pintar -- el resultado viejo se descarta en
     * vez de pintar la foto de otra receta.
     */
    private String pendingUrl;

    public RecipeThumbnail(AppContext context, double size) {
        this(context, size, size, 8);
    }

    public RecipeThumbnail(AppContext context, double width, double height, double cornerRadius) {
        this.context = context;
        this.width = width;
        this.height = height;

        thumb.setFitWidth(width);
        thumb.setFitHeight(height);
        thumb.setSmooth(true);

        Rectangle clip = new Rectangle(width, height);
        clip.setArcWidth(cornerRadius * 2);
        clip.setArcHeight(cornerRadius * 2);
        setClip(clip);
        getStyleClass().add("board-slate");

        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        getChildren().addAll(drawing, Pizarra.chalkWear(), thumb);
    }

    /**
     * Pinta la portada de esa url. Con null o vacío queda la pizarra con un dibujo a tiza del plato, que
     * es lo que corresponde a una receta sin fotos. Llamar en el JavaFX Application
     * Thread: la red se hace dentro, en un hilo virtual.
     */
    public void show(String url, String title) {
        boolean shown = Objects.equals(pendingUrl, url) && thumb.getImage() != null;
        if (!shown) {
            thumb.setImage(null);
            thumb.setOpacity(0);
        }
        RecipeBook.Sketch sketch = RecipeBook.sketchFor(title == null ? "" : title);
        if (sketch != drawn) {
            drawn = sketch;
            drawing.getChildren().setAll(Pizarra.sketch(sketch, Math.min(width, height) * 0.8));
        }
        if (!shown) {
            load(url);
        }
    }

    /** Cambia la portada por otra de la misma receta sin dejar el hueco vacío mientras llega. */
    public void swap(String url) {
        if (!Objects.equals(pendingUrl, url)) {
            load(url);
        }
    }

    private void load(String url) {
        pendingUrl = url;
        if (url == null || url.isBlank()) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            byte[] bytes = context.getImageCache().fetch(url);
            if (bytes == null) {
                return;
            }
            Image image = new Image(new ByteArrayInputStream(bytes), 0, Math.max(width, height) * 2, true, true);
            Platform.runLater(() -> {
                if (!Objects.equals(pendingUrl, url) || image.isError()) {
                    return;
                }
                thumb.setImage(image);
                thumb.setViewport(centered(image));
                if (MotionPreferences.isReducedMotion() || thumb.getOpacity() == 1) {
                    thumb.setOpacity(1);
                } else {
                    FadeTransition fade = new FadeTransition(Duration.millis(FADE_MILLIS), thumb);
                    fade.setFromValue(0);
                    fade.setToValue(1);
                    fade.play();
                }
            });
        });
    }

    /** Descarta la carga en vuelo y vuelve a la pizarra. */
    public void clear() {
        show(null, null);
    }

    /** La parte central de la foto con la proporción del hueco, para llenarlo sin deformarla. */
    private Rectangle2D centered(Image image) {
        double scale = Math.min(image.getWidth() / width, image.getHeight() / height);
        double w = width * scale;
        double h = height * scale;
        return new Rectangle2D((image.getWidth() - w) / 2, (image.getHeight() - h) / 2, w, h);
    }
}
