package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository;
import org.gipsybuho.recetasfamiliares.ui.state.ChatLog;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Panel de una conversacion privada 1:1, embebido en {@link ConversationsView}.
 * Mismo patron que {@link ChatView} pero sin ChatSocket propio: la conexion en
 * tiempo real es la compartida de {@code ChatRepository} (una sola por sesion).
 */
public class PrivateChatView extends VBox {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter DAY_YEAR_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final double NEAR_BOTTOM_THRESHOLD = 0.95;
    static final String CHOOSE = "Selecciona una conversación para leerla.";
    private static final ButtonType SAVE_BUTTON_TYPE =
            new ButtonType("Guardar", ButtonBar.ButtonData.OTHER);

    private final AppContext context;
    private final Consumer<String> onStatus;

    private final Label headerLabel = new Label();
    private final Label statusLabel = new Label();
    private final VBox messagesBox = new VBox(8);
    private final ScrollPane scrollPane = new ScrollPane();
    private final Button loadOlderBtn = new Button("Cargar mensajes anteriores");
    private final Label emptyState = buildEmptyState();
    private final TextArea input = new TextArea();
    private final Button attachBtn = new Button("Imagen");
    private final Button sendBtn = new Button("Enviar");
    private final Label charCounter = new Label();

    private final ChatLog<PrivateChatDtos.PrivateMessage> log = ChatLog.privateChat();

    private String conversationId;
    private boolean sending = false;
    private boolean hasMoreOlder = false;
    private String nextBefore = null;
    private String myUserId;
    private final PauseTransition retry = new PauseTransition(Duration.seconds(10));
    private boolean loadFailed = false;
    private boolean open = false;
    private boolean closed = false; // esta vista ya no se usa: la sustituye otra
    /** Lo que se estaba escribiendo a cada persona: al cambiar de conversación no puede acabar en otra. */
    private final Map<String, Draft> drafts = new HashMap<>();
    /** Cambia con cada letra: solo se quita lo enviado si nadie ha escrito desde entonces. */
    private Object draft = new Object();

    private record Draft(String text, Object id) {}

    public PrivateChatView(AppContext context, Consumer<String> onStatus) {
        this.context = context;
        this.onStatus = onStatus;
        this.myUserId = context.getSession().getUserId();
        build();
        showEmpty(CHOOSE);
    }

    private void build() {
        retry.setOnFinished(e -> loadInitialHistory());
        getStyleClass().add("chat-view");
        setPadding(new Insets(24));
        setSpacing(0);

        headerLabel.getStyleClass().add("view-header");
        statusLabel.getStyleClass().add("chat-status");

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        MenuButton menu = new MenuButton("Opciones");
        menu.getStyleClass().add("action-button-secondary");
        MenuItem exportItem = new MenuItem("Exportar chat");
        exportItem.setOnAction(e -> exportChat());
        MenuItem clearItem = new MenuItem("Borrar chat para mí");
        clearItem.setOnAction(e -> confirmClear());
        menu.getItems().addAll(exportItem, clearItem);

        HBox headerRow = new HBox(12, headerLabel, statusLabel, headerSpacer, menu);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.setPadding(new Insets(0, 0, 16, 0));

        loadOlderBtn.getStyleClass().add("action-button-secondary");
        loadOlderBtn.setMaxWidth(Double.MAX_VALUE);
        loadOlderBtn.setVisible(false);
        loadOlderBtn.setManaged(false);
        loadOlderBtn.setOnAction(e -> loadOlder());

        messagesBox.getStyleClass().add("chat-messages");
        messagesBox.setPadding(new Insets(4, 8, 4, 8));
        messagesBox.setFillWidth(true);

        VBox scrollContent = new VBox(8, loadOlderBtn, messagesBox);
        VBox.setVgrow(messagesBox, Priority.ALWAYS);

        scrollPane.setContent(scrollContent);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("chat-scroll");
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setMinHeight(0);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        input.setPromptText("Escribe un mensaje...");
        input.setWrapText(true);
        input.setPrefRowCount(1);
        input.setMaxHeight(120);
        input.getStyleClass().add("chat-input");
        HBox.setHgrow(input, Priority.ALWAYS);
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::handleInputKey);
        input.textProperty().addListener((obs, old, val) -> {
            draft = new Object();
            updateCharCounter(val);
        });

        attachBtn.getStyleClass().add("action-button-secondary");
        attachBtn.setOnAction(e -> chooseAndSendImage());

        sendBtn.getStyleClass().add("action-button-primary");
        sendBtn.setDefaultButton(false);
        sendBtn.setOnAction(e -> sendMessage());

        HBox inputRow = new HBox(10, attachBtn, input, sendBtn);
        inputRow.setAlignment(Pos.BOTTOM_LEFT);
        inputRow.setPadding(new Insets(12, 0, 0, 0));

        charCounter.getStyleClass().add("chat-char-counter");
        charCounter.setVisible(false);
        charCounter.setManaged(false);
        HBox counterRow = new HBox(charCounter);
        counterRow.setAlignment(Pos.CENTER_RIGHT);

        getChildren().addAll(headerRow, scrollPane, inputRow, counterRow);
    }

    private Label buildEmptyState() {
        Label label = new Label();
        label.getStyleClass().add("chat-empty");
        label.setWrapText(true);
        label.setMaxWidth(420);
        label.setAlignment(Pos.CENTER);
        VBox.setMargin(label, new Insets(48, 24, 48, 24));
        return label;
    }

    // ── Ciclo de vida (invocado desde ConversationsView) ───────────────────────

    /** Sin conversación: el panel dice por qué y no deja escribir. */
    public void showEmpty(String reason) {
        retry.stop();
        changeConversation(null);
        headerLabel.setText("Chat privado");
        emptyState.setText(reason);
        statusLabel.setText("");
        log.clear();
        hasMoreOlder = false;
        updateLoadOlderBtn();
        renderMessages();
        setDisableComposer(true);
    }

    /** Abre esta conversacion: suscribe el socket compartido y carga el historial. */
    public void open(PrivateChatDtos.PrivateConversation conversation) {
        // Los callbacks del socket llegan en hilos de OkHttp (ver ChatSocket): hay que
        // marshalizar al hilo de JavaFX antes de tocar el scene graph, igual que ChatView.
        context.getChatRepository().setConversationMessageListener(
                message -> Platform.runLater(() -> onRealtimeMessage(message)));
        var socket = context.getChatRepository().activeSocket();
        if (socket != null) {
            socket.subscribeConversation(conversation.conversationId());
        }
        context.getChatRepository().setActiveConversation(conversation.conversationId());

        changeConversation(conversation.conversationId());
        emptyState.setText("Escribe el primer mensaje para empezar la conversación.");
        open = true;
        loadFailed = false;
        headerLabel.setText(conversation.otherUserDisplayName() != null
                ? conversation.otherUserDisplayName() : "Conversación");
        statusLabel.setText("");
        log.clear();
        hasMoreOlder = false;
        nextBefore = null;
        updateLoadOlderBtn();
        setDisableComposer(false);
        loadInitialHistory();
        renderMessages(); // que no sigan a la vista los mensajes de la anterior
    }

    /** Se llama al cerrar Conversaciones o cambiar de familia: libera el socket compartido. */
    public void close() {
        open = false;
        log.stopLoading(); // la respuesta que falte ya no pide nada más
        updateLoadOlderBtn();
        retry.stop();
        var socket = context.getChatRepository().activeSocket();
        if (socket != null) {
            socket.unsubscribeConversation();
        }
        context.getChatRepository().setActiveConversation(null);
        context.getChatRepository().setConversationMessageListener(null);
    }

    /** Se cambia de cuenta, de familia o de servidor: no queda nada de lo que había a la vista ni a medias. */
    public void shutdown() {
        closed = true;
        showEmpty(CHOOSE);
        drafts.clear();
    }

    private void changeConversation(String next) {
        if (Objects.equals(conversationId, next)) {
            return;
        }
        if (conversationId != null) {
            drafts.put(conversationId, new Draft(input.getText(), draft));
        }
        conversationId = next;
        Draft saved = drafts.get(next);
        input.setText(saved == null ? "" : saved.text());
        draft = saved == null ? new Object() : saved.id();
    }

    /** Lo enviado ya no es un borrador, tampoco si entretanto se ha pasado a otra conversación. */
    private void clearDraft(String targetConversation, Object sent) {
        if (!targetConversation.equals(conversationId)) {
            drafts.computeIfPresent(targetConversation, (id, draft) -> draft.id() == sent ? null : draft);
        } else if (draft == sent) {
            input.clear();
        }
    }

    private void setDisableComposer(boolean disable) {
        input.setDisable(disable);
        attachBtn.setDisable(disable || sending);
        sendBtn.setDisable(disable || sending);
    }

    // ── Carga de historial ─────────────────────────────────────────────────────

    private void loadInitialHistory() {
        Object asked = conversationId == null || !open ? null : log.startLoading();
        if (asked == null) {
            return;
        }
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        retry.stop();
        statusLabel.setText("Cargando...");
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessageHistory page =
                        privateChatRepository().loadHistory(scope, targetConversation, null, PrivateChatRepository.PAGE_SIZE);
                Platform.runLater(() -> {
                    boolean follow = !log.isLoaded() || scrollPane.getVvalue() >= NEAR_BOTTOM_THRESHOLD;
                    if (!log.finishLoading(asked, page.items() != null ? page.items() : List.of(), page.hasMore())) {
                        return;
                    }
                    loadFailed = false;
                    hasMoreOlder = page.hasMore();
                    nextBefore = page.nextBefore();
                    updateLoadOlderBtn();
                    renderMessages();
                    statusLabel.setText("");
                    if (follow) {
                        scrollToBottom();
                    }
                    askIfNeeded();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!log.failLoading(asked)) {
                        return;
                    }
                    statusLabel.setText("No se ha podido cargar el chat");
                    if (!loadFailed) { // se dice una vez, no en cada intento
                        onStatus.accept("No se ha podido cargar la conversación. " + UserText.error(ex));
                    }
                    loadFailed = true;
                    if (open) {
                        retry.playFromStart();
                    }
                });
            }
        });
    }

    /** Ha llegado algo que solo el servidor sabe si se ve. */
    private void askIfNeeded() {
        if (log.needsHistory()) {
            loadInitialHistory();
        }
    }

    private void loadOlder() {
        Object asked = !hasMoreOlder || nextBefore == null || conversationId == null ? null : log.startLoading();
        if (asked == null) {
            return;
        }
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        loadOlderBtn.setDisable(true);
        final String before = nextBefore;
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessageHistory page =
                        privateChatRepository().loadHistory(scope, targetConversation, before, PrivateChatRepository.PAGE_SIZE);
                Platform.runLater(() -> {
                    if (!log.finishLoading(asked, page.items() != null ? page.items() : List.of(), page.hasMore())) {
                        return;
                    }
                    loadOlderBtn.setDisable(false);
                    hasMoreOlder = page.hasMore();
                    nextBefore = page.nextBefore();
                    updateLoadOlderBtn();
                    renderMessages();
                    askIfNeeded();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!log.failLoading(asked)) {
                        return;
                    }
                    loadOlderBtn.setDisable(false);
                    onStatus.accept("No se han podido cargar los mensajes anteriores. " + UserText.error(ex));
                });
            }
        });
    }

    // ── Tiempo real ─────────────────────────────────────────────────────────────

    private void onRealtimeMessage(PrivateChatDtos.PrivateMessage message) {
        if (message == null || message.id() == null || !message.conversationId().equals(conversationId)) {
            return;
        }
        boolean nearBottom = scrollPane.getVvalue() >= NEAR_BOTTOM_THRESHOLD;
        if (log.receive(message)) {
            renderMessages();
            boolean mine = isMine(message);
            if (mine || nearBottom) {
                scrollToBottom();
            }
        }
        askIfNeeded();
    }

    // ── Envio ────────────────────────────────────────────────────────────────────

    private void handleInputKey(KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER && !event.isShiftDown()) {
            event.consume();
            sendMessage();
        }
    }

    private void sendMessage() {
        if (sending || conversationId == null) {
            return;
        }
        String text = input.getText() == null ? "" : input.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > PrivateChatRepository.MAX_BODY_LENGTH) {
            onStatus.accept("El mensaje supera el límite de " + PrivateChatRepository.MAX_BODY_LENGTH + " caracteres.");
            return;
        }
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        Object sent = draft;
        Object history = log.history();
        setSending(true);
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessage saved = privateChatRepository().send(scope, targetConversation, text);
                Platform.runLater(() -> {
                    setSending(false);
                    clearDraft(targetConversation, sent);
                    if (!targetConversation.equals(conversationId)) {
                        return;
                    }
                    if (log.sent(history, saved)) {
                        renderMessages();
                        scrollToBottom();
                    }
                    askIfNeeded();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    setSending(false);
                    onStatus.accept("No se ha podido enviar el mensaje. " + UserText.sendError(ex));
                });
            }
        });
    }

    private void chooseAndSendImage() {
        if (sending || conversationId == null) {
            return;
        }
        String caption = input.getText() == null ? "" : input.getText().trim();
        if (caption.length() > PrivateChatRepository.MAX_BODY_LENGTH) {
            onStatus.accept("El mensaje supera el límite de " + PrivateChatRepository.MAX_BODY_LENGTH + " caracteres.");
            return;
        }
        String targetConversation = conversationId; // con el diálogo abierto puede cerrarse
        AppSession.Scope scope = context.getSession().scope();
        Object sent = draft;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Enviar imagen");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Imágenes (JPG, PNG, WebP)", "*.jpg", "*.jpeg", "*.png", "*.webp"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null || closed) {
            return;
        }
        Object history = log.history();
        setSending(true);
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessage saved = privateChatRepository().sendImage(scope, targetConversation, caption, file);
                Platform.runLater(() -> {
                    setSending(false);
                    clearDraft(targetConversation, sent);
                    if (!targetConversation.equals(conversationId)) {
                        return;
                    }
                    if (log.sent(history, saved)) {
                        renderMessages();
                        scrollToBottom();
                    }
                    askIfNeeded();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    setSending(false);
                    onStatus.accept("No se ha podido enviar la imagen. " + UserText.imageError(ex));
                });
            }
        });
    }

    // ── Edicion / borrado individual ─────────────────────────────────────────────

    private void showEditDialog(PrivateChatDtos.PrivateMessage message) {
        if (!isOwnMutableMessage(message) || message.body() == null || message.body().isBlank()) {
            return;
        }
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Editar mensaje");
        dialog.setHeaderText("Actualiza el texto del mensaje.");

        TextArea editor = new TextArea(message.body());
        editor.setWrapText(true);
        editor.setPrefRowCount(4);
        editor.setMaxWidth(420);

        ButtonType saveType = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(saveType, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(editor);
        DialogStyler.apply(dialog);

        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        Runnable updateSaveState = () -> {
            String text = editor.getText() == null ? "" : editor.getText().trim();
            saveButton.setDisable(text.isEmpty()
                    || text.equals(message.body())
                    || text.length() > PrivateChatRepository.MAX_BODY_LENGTH);
        };
        editor.textProperty().addListener((obs, old, value) -> updateSaveState.run());
        updateSaveState.run();

        dialog.setResultConverter(type -> type == saveType ? editor.getText() : null);
        dialog.showAndWait()
                .map(String::trim)
                .filter(text -> !text.isEmpty())
                .ifPresent(text -> editMessage(message, text));
    }

    private void editMessage(PrivateChatDtos.PrivateMessage message, String body) {
        if (conversationId == null) {
            return;
        }
        onStatus.accept("Guardando mensaje...");
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessage updated =
                        privateChatRepository().edit(scope, targetConversation, message.id(), body);
                Platform.runLater(() -> {
                    if (!targetConversation.equals(conversationId)) {
                        return;
                    }
                    if (log.receive(updated)) {
                        renderMessages();
                    }
                    askIfNeeded();
                    onStatus.accept("Mensaje editado.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido editar el mensaje. " + UserText.messageError(ex)));
            }
        });
    }

    private void confirmDeleteMessage(PrivateChatDtos.PrivateMessage message) {
        if (!isOwnMutableMessage(message)) {
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Eliminar mensaje");
        confirm.setHeaderText("¿Eliminar este mensaje?");
        confirm.setContentText("Se mostrará como mensaje eliminado.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);
        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) {
                deleteMessage(message);
            }
        });
    }

    private void deleteMessage(PrivateChatDtos.PrivateMessage message) {
        if (conversationId == null) {
            return;
        }
        onStatus.accept("Eliminando mensaje...");
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessage updated = privateChatRepository().delete(scope, targetConversation, message.id());
                Platform.runLater(() -> {
                    if (!targetConversation.equals(conversationId)) {
                        return;
                    }
                    if (log.receive(updated)) {
                        renderMessages();
                    }
                    askIfNeeded();
                    onStatus.accept("Mensaje eliminado.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido eliminar el mensaje. " + UserText.messageError(ex)));
            }
        });
    }

    // ── Exportar / borrar ─────────────────────────────────────────────────────────

    private void exportChat() {
        if (conversationId == null) {
            return;
        }
        onStatus.accept("Exportando conversación...");
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                PrivateChatDtos.PrivateMessageExport export = privateChatRepository().export(scope, targetConversation);
                String text = buildExportText(export);
                Platform.runLater(() -> {
                    if (closed) {
                        return; // ya puede haber otra persona delante
                    }
                    ClipboardContent content = new ClipboardContent();
                    content.putString(text);
                    Clipboard.getSystemClipboard().setContent(content);
                    onStatus.accept("Conversación copiada al portapapeles ("
                            + UserText.count(export.totalMessages(), "mensaje", "mensajes") + ").");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido exportar la conversación. " + UserText.error(ex)));
            }
        });
    }

    private String buildExportText(PrivateChatDtos.PrivateMessageExport export) {
        StringBuilder builder = new StringBuilder("Conversación privada\n\n");
        if (export.messages() != null) {
            for (PrivateChatDtos.PrivateMessage message : export.messages()) {
                List<PrivateChatDtos.PrivateAttachment> attachments = message.attachmentsOrEmpty();
                String body = message.body() != null ? message.body() : attachments.isEmpty() ? "(mensaje eliminado)" : "";
                builder.append('[').append(formatTime(message.createdAt())).append("] ")
                        .append(message.authorDisplayName()).append(": ")
                        .append(body);
                if (!attachments.isEmpty()) {
                    if (!body.isBlank()) {
                        builder.append(' ');
                    }
                    builder.append('[').append(UserText.count(attachments.size(), "imagen", "imágenes")).append(']');
                }
                builder.append('\n');
            }
        }
        return builder.toString();
    }

    private void confirmClear() {
        if (conversationId == null) {
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Borrar chat para ti");
        confirm.setHeaderText("¿Borrar tu historial de esta conversación?");
        confirm.setContentText("Se ocultará tu historial. El otro participante conserva el suyo. "
                + "Esta acción no se puede deshacer.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);
        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) {
                doClear();
            }
        });
    }

    private void doClear() {
        if (conversationId == null) {
            return;
        }
        String targetConversation = conversationId;
        AppSession.Scope scope = context.getSession().scope();
        onStatus.accept("Borrando conversación...");
        Thread.ofVirtual().start(() -> {
            try {
                privateChatRepository().clear(scope, targetConversation);
                Platform.runLater(() -> {
                    if (!targetConversation.equals(conversationId)) {
                        return;
                    }
                    log.emptied();
                    hasMoreOlder = false;
                    nextBefore = null;
                    updateLoadOlderBtn();
                    loadInitialHistory(); // puede haber mensajes posteriores al borrado
                    renderMessages();
                    onStatus.accept("Conversación borrada para ti.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido borrar la conversación. " + UserText.error(ex)));
            }
        });
    }

    // ── Render ─────────────────────────────────────────────────────────────────────

    private void renderMessages() {
        messagesBox.getChildren().clear();
        if (log.messages().isEmpty()) {
            if (conversationId == null || log.isLoaded()) { // aún no se sabe si está vacía
                messagesBox.getChildren().add(emptyState);
            }
            return;
        }
        for (PrivateChatDtos.PrivateMessage message : log.messages()) {
            messagesBox.getChildren().add(buildBubbleRow(message));
        }
    }

    private HBox buildBubbleRow(PrivateChatDtos.PrivateMessage message) {
        boolean mine = isMine(message);

        VBox bubble = new VBox(6);
        bubble.getStyleClass().add(mine ? "chat-bubble-mine" : "chat-bubble-other");
        bubble.setMaxWidth(440);
        if (isOwnMutableMessage(message)) {
            ContextMenu menu = buildMessageMenu(message);
            bubble.setOnContextMenuRequested(e -> {
                e.consume();
                menu.show(bubble, e.getScreenX(), e.getScreenY());
            });
            HBox actions = new HBox(buildMessageMenuButton(message));
            actions.setAlignment(Pos.CENTER_RIGHT);
            bubble.getChildren().add(actions);
        }

        if (!mine) {
            Label author = new Label(safe(message.authorDisplayName()));
            author.getStyleClass().add("chat-author");
            bubble.getChildren().add(author);
        }

        List<PrivateChatDtos.PrivateAttachment> attachments = message.attachmentsOrEmpty();
        for (PrivateChatDtos.PrivateAttachment attachment : attachments) {
            bubble.getChildren().add(buildAttachmentNode(attachment));
        }

        String bodyText = message.body() != null && !message.body().isBlank() ? message.body() : null;
        String visibleText = message.deleted() ? "(mensaje eliminado)" : bodyText;
        if (visibleText != null) {
            Label body = new Label(visibleText);
            body.setWrapText(true);
            body.getStyleClass().add(mine ? "chat-body-mine" : "chat-body");
            bubble.getChildren().add(body);
        }

        Label time = new Label(formatBubbleTime(message.createdAt()));
        time.getStyleClass().add(mine ? "chat-time-mine" : "chat-time");
        bubble.getChildren().add(time);

        HBox row = new HBox(bubble);
        row.setFillHeight(false);
        row.setAlignment(mine ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        return row;
    }

    private MenuButton buildMessageMenuButton(PrivateChatDtos.PrivateMessage message) {
        MenuButton button = new MenuButton("...");
        button.getStyleClass().add("action-button-secondary");
        button.getItems().addAll(buildMessageMenuItems(message));
        return button;
    }

    private ContextMenu buildMessageMenu(PrivateChatDtos.PrivateMessage message) {
        ContextMenu menu = new ContextMenu();
        menu.getItems().addAll(buildMessageMenuItems(message));
        DialogStyler.apply(menu);
        return menu;
    }

    private List<MenuItem> buildMessageMenuItems(PrivateChatDtos.PrivateMessage message) {
        List<MenuItem> items = new ArrayList<>();
        if (message.body() != null && !message.body().isBlank()) {
            MenuItem editItem = new MenuItem("Editar");
            editItem.setOnAction(e -> showEditDialog(message));
            items.add(editItem);
        }
        MenuItem deleteItem = new MenuItem("Eliminar");
        deleteItem.setOnAction(e -> confirmDeleteMessage(message));
        items.add(deleteItem);
        return items;
    }

    private StackPane buildAttachmentNode(PrivateChatDtos.PrivateAttachment attachment) {
        StackPane frame = new StackPane();
        frame.getStyleClass().add("chat-attachment-frame");
        frame.setMinSize(240, 170);
        frame.setPrefSize(240, 170);
        frame.setMaxSize(240, 170);

        Label loading = new Label("Cargando imagen...");
        loading.getStyleClass().add("chat-attachment-placeholder");
        frame.getChildren().add(loading);

        String url = attachment.thumbnailUrl() != null && !attachment.thumbnailUrl().isBlank()
                ? attachment.thumbnailUrl()
                : attachment.url();
        if (url == null || url.isBlank()) {
            loading.setText("Imagen no disponible");
            return frame;
        }

        Thread.ofVirtual().start(() -> {
            try {
                byte[] bytes = context.getApiClient().fetchImage(url);
                Image image = new Image(new ByteArrayInputStream(bytes), 240, 170, true, true);
                Platform.runLater(() -> {
                    ImageView imageView = new ImageView(image);
                    imageView.setFitWidth(240);
                    imageView.setFitHeight(170);
                    imageView.setPreserveRatio(true);
                    imageView.setSmooth(true);
                    frame.getChildren().setAll(imageView);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> loading.setText("Imagen no disponible"));
            }
        });

        String originalUrl = attachment.url();
        if (originalUrl != null && !originalUrl.isBlank()) {
            frame.setCursor(Cursor.HAND);
            Tooltip.install(frame, new Tooltip("Ver imagen completa"));
            frame.setOnMouseClicked(e -> openAttachmentViewer(attachment));
        }
        return frame;
    }

    private void openAttachmentViewer(PrivateChatDtos.PrivateAttachment attachment) {
        String url = attachment.url();
        if (url == null || url.isBlank()) {
            return;
        }
        Dialog<Void> dialog = new Dialog<>();
        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }
        dialog.setTitle("Imagen de la conversación");
        dialog.getDialogPane().getButtonTypes().addAll(SAVE_BUTTON_TYPE, ButtonType.CLOSE);

        StackPane content = new StackPane();
        content.setPrefSize(720, 520);
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(48, 48);
        content.getChildren().add(spinner);
        dialog.getDialogPane().setContent(content);

        Button saveButton = (Button) dialog.getDialogPane().lookupButton(SAVE_BUTTON_TYPE);
        saveButton.setDisable(true);
        final byte[][] loaded = new byte[1][];
        saveButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            if (loaded[0] != null) {
                saveAttachmentToDisk(attachment, loaded[0]);
            }
        });

        final boolean[] closed = {false};
        dialog.setOnHidden(e -> closed[0] = true);

        Thread.ofVirtual().start(() -> {
            try {
                byte[] bytes = context.getApiClient().fetchImage(url);
                Platform.runLater(() -> {
                    if (closed[0]) {
                        return;
                    }
                    Image image = new Image(new ByteArrayInputStream(bytes), 700, 480, true, true);
                    if (image.isError()) {
                        content.getChildren().setAll(viewerErrorLabel());
                        return;
                    }
                    ImageView view = new ImageView(image);
                    view.setPreserveRatio(true);
                    view.setSmooth(true);
                    view.setFitWidth(700);
                    view.setFitHeight(480);
                    content.getChildren().setAll(view);
                    loaded[0] = bytes;
                    saveButton.setDisable(false);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!closed[0]) {
                        content.getChildren().setAll(viewerErrorLabel());
                    }
                });
            }
        });

        dialog.showAndWait();
    }

    private Label viewerErrorLabel() {
        Label label = new Label("No se ha podido cargar la imagen");
        label.getStyleClass().add("chat-attachment-placeholder");
        return label;
    }

    private void saveAttachmentToDisk(PrivateChatDtos.PrivateAttachment attachment, byte[] bytes) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar imagen");
        String extension = extensionForContentType(attachment.contentType());
        chooser.setInitialFileName("recetas-dm-" + System.currentTimeMillis() + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagen", "*" + extension));
        File target = getScene() != null
                ? chooser.showSaveDialog(getScene().getWindow())
                : chooser.showSaveDialog(null);
        if (target == null) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                Files.write(target.toPath(), bytes);
                Platform.runLater(() -> onStatus.accept("Imagen guardada en " + target.getName()));
            } catch (IOException ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido guardar la imagen."));
            }
        });
    }

    private static String extensionForContentType(String contentType) {
        if (contentType == null) {
            return ".jpg";
        }
        String normalized = contentType.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("png")) {
            return ".png";
        }
        if (normalized.contains("webp")) {
            return ".webp";
        }
        return ".jpg";
    }

    private boolean isMine(PrivateChatDtos.PrivateMessage message) {
        return myUserId != null && myUserId.equals(message.authorUserId());
    }

    private boolean isOwnMutableMessage(PrivateChatDtos.PrivateMessage message) {
        return message != null && !message.deleted() && isMine(message);
    }

    private void scrollToBottom() {
        Platform.runLater(() -> scrollPane.setVvalue(1.0));
    }

    private void updateLoadOlderBtn() {
        loadOlderBtn.setVisible(hasMoreOlder);
        loadOlderBtn.setManaged(hasMoreOlder);
        loadOlderBtn.setDisable(false);
    }

    private void setSending(boolean isSending) {
        this.sending = isSending;
        sendBtn.setDisable(isSending || conversationId == null);
        attachBtn.setDisable(isSending || conversationId == null);
    }

    private void updateCharCounter(String value) {
        int length = value == null ? 0 : value.length();
        boolean nearLimit = length >= PrivateChatRepository.MAX_BODY_LENGTH - 160;
        charCounter.setText(length + "/" + PrivateChatRepository.MAX_BODY_LENGTH);
        charCounter.setVisible(nearLimit);
        charCounter.setManaged(nearLimit);
    }

    private PrivateChatRepository privateChatRepository() {
        return context.getPrivateChatRepository();
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }

    private static String formatTime(String iso) {
        ZonedDateTime local = parseLocal(iso);
        return local != null ? local.format(TIME_FORMAT) : safe(iso);
    }

    private static String formatBubbleTime(String iso) {
        ZonedDateTime local = parseLocal(iso);
        if (local == null) {
            return safe(iso);
        }
        String time = local.format(TIME_FORMAT);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        LocalDate day = local.toLocalDate();
        if (day.isEqual(today)) {
            return time;
        }
        if (day.isEqual(today.minusDays(1))) {
            return "Ayer · " + time;
        }
        String datePart = day.getYear() == today.getYear()
                ? day.format(DAY_FORMAT)
                : day.format(DAY_YEAR_FORMAT);
        return datePart + " · " + time;
    }

    private static ZonedDateTime parseLocal(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(iso).atZone(ZoneId.systemDefault());
        } catch (RuntimeException ignored) {
        }
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
