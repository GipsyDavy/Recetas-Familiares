package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.ui.state.PrivateUnread;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * Conversaciones privadas: con quién se habla, a la izquierda; a la derecha, los mensajes de la elegida
 * o, si no hay ninguna, la pizarra.
 */
public class ConversationsView extends HBox {

    private final AppContext context;
    private final Runnable onSync;
    private final ListView<PrivateChatDtos.PrivateConversation> listView = new ListView<>();
    private final PrivateChatView detailView;
    private final Label statusLabel = new Label();
    private final Button refreshBtn =
            Pizarra.iconButton(Pizarra.Icon.REFRESH, "Actualizar las conversaciones", this::refresh);

    private final PrivateUnread privateUnread = new PrivateUnread();
    private IntConsumer onUnread = total -> {};
    private boolean shown = false;
    private static final String CLOSED = "Chats cerrados: ya no estás en esta familia";
    private boolean expelled; // no se pide nada más
    private Object opening;
    private Object listAsked;
    /** La que enseña el panel. No siempre es la fila marcada: desde Miembros se abre sin pasar por la lista. */
    private PrivateChatDtos.PrivateConversation current;
    private boolean markingRow = false;

    /** La cuenta y la familia de esta pantalla. No cambian: al cambiar de familia o de cuenta se crea otra. */
    private final AppSession.Scope scope;

    public ConversationsView(AppContext context, Runnable onSync) {
        this.context = context;
        this.scope = context.getSession().scope();
        this.onSync = onSync;
        this.detailView = new PrivateChatView(context, this::setStatus);
        build();
    }

    private void build() {
        Label header = new Label("Privados");
        header.getStyleClass().add("book-title");
        header.setMinWidth(Region.USE_PREF_SIZE);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox head = new HBox(2, header, space, refreshBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        listView.getStyleClass().add("recipe-list");
        Label nobody = new Label("Aún no hay conversaciones. En «Miembros», abre la ficha de alguien y envíale un mensaje.");
        nobody.getStyleClass().add("chat-empty");
        nobody.setWrapText(true);
        nobody.setPadding(new Insets(0, 16, 0, 16));
        listView.setPlaceholder(nobody);
        listView.setCellFactory(lv -> new ConversationCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, conversation) -> {
            if (conversation != null && !markingRow) {
                openConversation(conversation);
            }
        });

        statusLabel.getStyleClass().add("status-label");

        statusLabel.setWrapText(true);
        VBox.setVgrow(listView, Priority.ALWAYS);
        VBox.setMargin(listView, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        VBox column = new VBox(14, head, statusLabel, listView);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        column.minWidthProperty().bind(widthProperty().multiply(0.34).map(w -> Math.clamp(w.doubleValue(), 280, 400)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        HBox.setHgrow(detailView, Priority.ALWAYS);
        detailView.setMinWidth(0);
        getChildren().addAll(column, detailView);
    }

    /** Al entrar en esta pantalla o al pulsar «Actualizar»: vuelve a abrir la conversación que hubiera. */
    public void refresh() {
        shown = true;
        if (expelled) {
            statusLabel.setText(CLOSED);
            return;
        }
        if (current != null) {
            detailView.open(current);
        }
        loadList();
    }

    private void loadList() {
        Object asked = new Object();
        listAsked = asked;
        Set<String> known = privateUnread.conversations();
        statusLabel.setText("Cargando...");
        Thread.ofVirtual().start(() -> {
            try {
                var conversations = context.getPrivateChatRepository().listConversations(scope);
                Platform.runLater(() -> {
                    if (!shown || listAsked != asked) {
                        return; // una lista anterior puede no traer la que se acaba de abrir
                    }
                    statusLabel.setText(UserText.count(conversations.length, "conversación", "conversaciones"));
                    listed(known, conversations);
                    if (!showRows(conversations)) {
                        leaveCurrent("Esta conversación ya no está disponible.");
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (listAsked == asked) {
                        statusLabel.setText("No se han podido cargar las conversaciones. " + UserText.error(ex));
                    }
                });
            }
        });
    }

    /** Pinta la lista y marca la fila de la conversación abierta, sin volver a abrirla. false si no está. */
    private boolean showRows(PrivateChatDtos.PrivateConversation[] conversations) {
        markingRow = true;
        listView.getItems().setAll(conversations);
        listView.getSelectionModel().clearSelection();
        for (var conversation : conversations) {
            if (current != null && conversation.conversationId().equals(current.conversationId())) {
                listView.getSelectionModel().select(conversation);
            }
        }
        markingRow = false;
        return current == null || listView.getSelectionModel().getSelectedItem() != null;
    }

    /** Cierra la conversación abierta, si la hay, y el panel dice por qué no enseña ninguna. */
    private void leaveCurrent(String reason) {
        current = null;
        listView.getSelectionModel().clearSelection();
        detailView.close();
        detailView.showEmpty(reason);
    }

    /**
     * Abre (creando si hace falta) la conversacion con otro miembro. Llamado desde Miembros.
     * Mientras tanto no queda abierta la anterior: se podría escribir a quien no es.
     */
    public void openWith(String otherUserId) {
        if (expelled) {
            leaveCurrent(CLOSED);
            return;
        }
        leaveCurrent("Abriendo la conversación...");
        Object asked = new Object();
        opening = asked;
        Thread.ofVirtual().start(() -> {
            try {
                var conversation = context.getPrivateChatRepository().createOrGetConversation(scope, otherUserId);
                Platform.runLater(() -> {
                    if (opening != asked) {
                        return; // ya se ha salido o se ha elegido otra
                    }
                    openConversation(conversation);
                    if (shown) { // si aún está apareciendo, la pide refresh
                        loadList();
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (opening == asked) {
                        opening = null;
                        detailView.showEmpty("No se ha podido abrir la conversación. " + UserText.error(ex));
                    }
                });
            }
        });
    }

    private void openConversation(PrivateChatDtos.PrivateConversation conversation) {
        opening = null;
        current = conversation;
        if (shown) { // si aún está apareciendo, la abre refresh
            detailView.open(conversation);
        }
    }

    /** Recibe cuántos mensajes hay sin leer en las conversaciones de esta familia. */
    public void setUnreadListener(IntConsumer listener) {
        onUnread = listener;
    }

    /** Sin leer de todas las familias de la persona, por conversación. Las que no se conozcan se buscan en la lista de esta. */
    public void updateUnread(Map<String, Integer> unreadByConversation) {
        Set<String> unknown = privateUnread.update(unreadByConversation);
        listView.refresh();
        announceUnread();
        if (unknown.isEmpty()) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                var conversations = context.getPrivateChatRepository().listConversations(scope);
                Platform.runLater(() -> listed(unknown, conversations));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    privateUnread.unresolved(unknown);
                    announceUnread();
                });
            }
        });
    }

    private void listed(Set<String> asked, PrivateChatDtos.PrivateConversation[] conversations) {
        privateUnread.listed(asked, Arrays.stream(conversations)
                .map(PrivateChatDtos.PrivateConversation::conversationId).toList());
        announceUnread();
    }

    private void announceUnread() {
        if (scope.equals(context.getSession().scope())) { // si no, el menú es ya de otra familia o de otra persona
            onUnread.accept(privateUnread.total());
        }
    }

    /** Se llama al salir de esta pantalla: cierra la conversación abierta, y lo que falte por llegar no la reabre. */
    public void onHidden() {
        shown = false;
        opening = null;
        detailView.close();
        if (current == null) {
            detailView.showEmpty(PrivateChatView.CHOOSE); // lo que se estuviera abriendo ya no se abre
        }
    }

    public List<String> unsentTexts() {
        return detailView.unsentTexts();
    }

    /** Ya no se está en la familia: lo que falte por llegar no abre nada, y no se pide más. Lo escrito sigue ahí. */
    public void disconnect() {
        expelled = true;
        opening = null;
        listAsked = null;
        detailView.disconnect();
    }

    /** Se cambia de cuenta, de familia o de servidor: esta pantalla ya no se usa. */
    public void shutdown() {
        onUnread = total -> {}; // si se vuelve a la misma familia, los avisos los da la pantalla nueva
        disconnect();
        onHidden();
        current = null;
        statusLabel.setText(CLOSED);
        listView.getItems().clear();
        detailView.shutdown();
    }

    private void setStatus(String message) {
        statusLabel.setText(message);
    }

    private final class ConversationCell extends ListCell<PrivateChatDtos.PrivateConversation> {
        @Override
        protected void updateItem(PrivateChatDtos.PrivateConversation conversation, boolean empty) {
            super.updateItem(conversation, empty);
            if (empty || conversation == null) {
                setText(null);
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            String who = conversation.otherUserDisplayName();
            Label title = new Label(who != null ? who : "Conversación");
            List<String> spoken = new ArrayList<>(List.of(title.getText()));
            title.getStyleClass().add("recipe-cell-title");
            VBox writing = new VBox(1, title);
            writing.setAlignment(Pos.CENTER_LEFT);
            writing.setMinWidth(0);
            HBox.setHgrow(writing, Priority.ALWAYS);
            if (conversation.lastMessagePreview() != null && !conversation.lastMessagePreview().isBlank()) {
                Label preview = new Label(conversation.lastMessagePreview().strip().replaceAll("\\s+", " "));
                preview.getStyleClass().add("recipe-cell-meta");
                spoken.add(preview.getText());
                writing.getChildren().add(preview);
            }
            HBox card = new HBox(12, Pizarra.face(who, 44), writing);
            card.setAlignment(Pos.CENTER_LEFT);
            int unread = privateUnread.of(conversation.conversationId());
            if (unread > 0) {
                Label mark = new Label(unread > 9 ? "9+" : String.valueOf(unread));
                mark.getStyleClass().add("paper-mark");
                mark.setMinWidth(Region.USE_PREF_SIZE);
                spoken.add(1, UserText.count(unread, "mensaje sin leer", "mensajes sin leer"));
                card.getChildren().add(mark);
            }
            card.setPrefWidth(0); // la ficha no se ensancha con el texto
            card.getStyleClass().add("recipe-cell");
            card.setPadding(new Insets(10, 14, 10, 12));
            setGraphic(card);
            setText(null);
            setAccessibleText(String.join(", ", spoken));
        }
    }
}
