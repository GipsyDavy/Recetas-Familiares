package org.gipsybuho.recetasfamiliares.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Shear;
import org.gipsybuho.recetasfamiliares.ui.state.RecipeKitchen;

import java.time.LocalDate;
import java.util.List;

/** Lo que comparten el chat familiar y los privados: lo de los demás va en papel, y lo propio, escrito en pizarra. */
final class ChatSheet {

    private static final double FACE = 38;
    private static final double PICTURE_WIDTH = 240;
    private static final double PICTURE_HEIGHT = 170;

    /** {@code first}: el primero de varios seguidos de la misma persona, que lleva su nombre y sus iniciales. */
    record Message(boolean mine, boolean first, String author, List<Node> pictures, String text, boolean deleted,
                   String time, List<MenuItem> actions) {}

    private ChatSheet() {}

    /** Cabecera: el nombre del chat, su estado y las acciones. */
    static HBox head(Label title, Label status, MenuItem... actions) {
        title.getStyleClass().add("book-title");
        title.setMinHeight(Region.USE_PREF_SIZE);
        status.getStyleClass().add("chat-status");
        HBox head = new HBox(14, title, status, spacer(), more("Más acciones del chat", List.of(actions)));
        head.setAlignment(Pos.CENTER_LEFT);
        head.setPadding(new Insets(0, 0, 12, 0));
        return head;
    }

    static HBox day(LocalDate day) {
        String name = RecipeKitchen.dayLabel(day.toString(), LocalDate.now());
        Label tag = new Label(Character.toUpperCase(name.charAt(0)) + name.substring(1));
        tag.getStyleClass().add("chat-day");
        HBox row = new HBox(tag);
        row.setAlignment(Pos.CENTER);
        row.setPadding(new Insets(14, 0, 6, 0));
        return row;
    }

    static HBox row(Message message) {
        VBox note = new VBox(4);
        note.getStyleClass().add(message.mine() ? "chat-bubble-mine" : "chat-bubble-other");
        note.setMaxWidth(520);
        if (!message.mine() && message.first()) {
            note.getChildren().add(label(message.author(), "chat-author"));
        }
        note.getChildren().addAll(message.pictures());
        if (message.text() != null) {
            Label body = label(message.text(), message.mine() ? "chat-body-mine" : "chat-body");
            body.setWrapText(true);
            if (message.deleted()) body.getStyleClass().add("chat-deleted");
            note.getChildren().add(body);
        }
        note.getChildren().add(label(message.time(), message.mine() ? "chat-time-mine" : "chat-time"));

        HBox row = new HBox(8, note);
        row.setFillHeight(false);
        row.setAlignment(message.mine() ? Pos.CENTER_RIGHT : Pos.TOP_LEFT);
        row.setPadding(new Insets(message.first() ? 8 : 0, 0, 0, 0));
        if (!message.mine()) {
            Region face = message.first() ? Pizarra.face(message.author(), FACE) : new Region();
            face.setMinWidth(FACE);
            row.getChildren().addFirst(face);
        }
        if (!message.actions().isEmpty()) {
            row.getChildren().addFirst(more("Editar o eliminar este mensaje", message.actions()));
            ContextMenu menu = menu(message.actions());
            note.setOnContextMenuRequested(e -> {
                e.consume();
                menu.show(note, e.getScreenX(), e.getScreenY());
            });
        }
        return row;
    }

    /** Reserva a la foto el sitio que va a ocupar, para que al llegar no mueva los mensajes. */
    static void fitPicture(Region frame, Integer width, Integer height) {
        double w = PICTURE_WIDTH;
        double h = PICTURE_HEIGHT;
        if (width != null && height != null && width > 0 && height > 0) {
            double scale = Math.min(w / width, h / height);
            w = Math.max(60, width * scale);
            h = Math.max(40, height * scale);
        }
        frame.setMinSize(w, h);
        frame.setPrefSize(w, h);
        frame.setMaxSize(w, h);
    }

    /** Pizarra enmarcada que dice por qué no hay ninguna conversación a la vista. */
    static Node board(String title, Label reason) {
        Label heading = new Label(title);
        heading.getStyleClass().add("board-title");
        heading.setWrapText(true);
        heading.setMinHeight(Region.USE_PREF_SIZE);
        heading.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva
        reason.getStyleClass().add("board-text");
        reason.setWrapText(true);
        reason.setMinHeight(Region.USE_PREF_SIZE);
        VBox writing = new VBox(12, heading, reason);
        writing.setPadding(new Insets(24, 32, 30, 32));
        return Pizarra.framedBoard(writing);
    }

    private static Button more(String name, List<MenuItem> actions) {
        // Un MenuItem solo puede estar en un menú: el del botón y el del clic derecho llevan cada uno el suyo
        ContextMenu menu = menu(actions);
        Button button = Pizarra.iconButton(Pizarra.Icon.MORE, name, () -> { });
        button.setOnAction(e -> menu.show(button, Side.BOTTOM, 0, 4));
        return button;
    }

    private static ContextMenu menu(List<MenuItem> actions) {
        ContextMenu menu = new ContextMenu();
        for (MenuItem action : actions) {
            MenuItem copy = new MenuItem(action.getText());
            copy.getStyleClass().addAll(action.getStyleClass());
            copy.setOnAction(action.getOnAction());
            menu.getItems().add(copy);
        }
        DialogStyler.apply(menu);
        return menu;
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }
}
