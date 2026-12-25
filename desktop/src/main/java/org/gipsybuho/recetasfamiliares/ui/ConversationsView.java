package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.Map;

/**
 * Bandeja de conversaciones privadas: lista a la izquierda, panel de mensajes
 * de la conversacion seleccionada a la derecha. Mismo patron que RecipeListView
 * + RecipeDetailView (ver addendum 2026-07-22 de la spec de chat privado).
 */
public class ConversationsView extends ScrollPane {

    private final AppContext context;
    private final Runnable onSync;
    private final SplitPane splitPane = new SplitPane();
    private final ListView<PrivateChatDtos.PrivateConversation> listView = new ListView<>();
    private final PrivateChatView detailView;
    private final Label statusLabel = new Label();
    private final Button refreshBtn = new Button("Actualizar");

    private Map<String, Integer> unreadByConversation = Map.of();
    private boolean shown = false;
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
        DesktopScroll.configurePage(this, splitPane);
        splitPane.getStyleClass().add("recipe-list-view");
        setContent(splitPane);

        Label header = new Label("Conversaciones");
        header.getStyleClass().add("view-header");

        refreshBtn.getStyleClass().add("action-button-secondary");
        refreshBtn.setMaxWidth(Double.MAX_VALUE);
        refreshBtn.setOnAction(e -> refresh());

        listView.getStyleClass().add("recipe-list");
        listView.setPlaceholder(new Label("Sin conversaciones todavía."));
        listView.setCellFactory(lv -> new ConversationCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, conversation) -> {
            if (conversation != null && !markingRow) {
                openConversation(conversation);
            }
        });

        statusLabel.getStyleClass().add("status-label");

        VBox leftPanel = new VBox(10, header, refreshBtn, listView, statusLabel);
        leftPanel.setPadding(new Insets(16));
        VBox.setVgrow(listView, Priority.ALWAYS);
        leftPanel.setMinWidth(280);
        leftPanel.setMaxWidth(340);

        splitPane.getItems().addAll(leftPanel, detailView);
        splitPane.setDividerPositions(0.35);
    }

    /** Al entrar en esta pantalla o al pulsar «Actualizar»: vuelve a abrir la conversación que hubiera. */
    public void refresh() {
        shown = true;
        if (current != null) {
            detailView.open(current);
        }
        loadList();
    }

    private void loadList() {
        Object asked = new Object();
        listAsked = asked;
        statusLabel.setText("Cargando...");
        Thread.ofVirtual().start(() -> {
            try {
                var conversations = context.getPrivateChatRepository().listConversations(scope);
                Platform.runLater(() -> {
                    if (!shown || listAsked != asked) {
                        return; // una lista anterior puede no traer la que se acaba de abrir
                    }
                    statusLabel.setText(UserText.count(conversations.length, "conversación", "conversaciones"));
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

    /** Actualiza los contadores de no-leidos mostrados en cada fila (badge de la sidebar por conversacion). */
    public void updateUnread(Map<String, Integer> unreadByConversation) {
        this.unreadByConversation = unreadByConversation;
        listView.refresh();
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

    /** Se cambia de cuenta, de familia o de servidor: esta pantalla ya no se usa. */
    public void shutdown() {
        onHidden();
        current = null;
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
                return;
            }
            Label title = new Label(conversation.otherUserDisplayName() != null
                    ? conversation.otherUserDisplayName() : "Conversación");
            title.getStyleClass().add("recipe-cell-title");
            Label preview = new Label(conversation.lastMessagePreview() != null
                    ? conversation.lastMessagePreview() : "");
            preview.getStyleClass().add("recipe-cell-meta");
            VBox textBox = new VBox(3, title, preview);
            HBox.setHgrow(textBox, Priority.ALWAYS);

            HBox row = new HBox(8, textBox);
            Integer unread = unreadByConversation.get(conversation.conversationId());
            if (unread != null && unread > 0) {
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                Label badge = new Label(unread > 9 ? "9+" : String.valueOf(unread));
                badge.getStyleClass().add("profile-role-badge");
                row.getChildren().addAll(spacer, badge);
            }
            row.getStyleClass().add("recipe-cell");
            setGraphic(row);
            setText(null);
        }
    }
}
