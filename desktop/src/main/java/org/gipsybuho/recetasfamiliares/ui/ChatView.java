package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.ChatSocket;
import org.gipsybuho.recetasfamiliares.api.dto.ChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository;
import org.gipsybuho.recetasfamiliares.ui.state.ChatLog;
import org.gipsybuho.recetasfamiliares.ui.state.PendingEdits;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Chat familiar (fase 1) para Desktop. Paridad con Android: historial paginado
 * por REST, envio por REST y recepcion en tiempo real via WebSocket/STOMP con el
 * mismo backend. Borrado y exportacion son por usuario (no globales).
 *
 * Ciclo de vida ligado a la navegacion: {@link #onShown()} abre la conexion y
 * carga historial; {@link #onHidden()} cierra el socket. Los callbacks del
 * socket llegan en hilos de OkHttp y se marshalizan al hilo de JavaFX.
 */
public class ChatView extends VBox {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final double NEAR_BOTTOM_THRESHOLD = 0.95;
    private static final ButtonType SAVE_BUTTON_TYPE =
            new ButtonType("Guardar", ButtonBar.ButtonData.OTHER);

    private final AppContext context;
    private final Consumer<String> onStatus;

    private final Label statusLabel = new Label();
    private final VBox messagesBox = new VBox(8);
    private final ScrollPane scrollPane = new ScrollPane();
    private final Button loadOlderBtn = new Button("Cargar mensajes anteriores");
    private final Label emptyState = buildEmptyState();
    private final TextArea input = new TextArea();
    private final Button attachBtn =
            Pizarra.iconButton(Pizarra.Icon.IMAGE, "Enviar una imagen", this::chooseAndSendImage);
    private final Button sendBtn = new Button("Enviar");
    private final Label charCounter = new Label();

    // Estado en orden ascendente (el mas antiguo primero) para renderizar arriba->abajo.
    private final ChatLog<ChatDtos.ChatMessage> log = ChatLog.family();

    private ChatSocket socket;
    private boolean starting = false;
    private boolean expelled = false; // ya no se está en la familia: no se conecta ni se carga nada más
    private boolean closed = false; // esta vista ya no se usa: la sustituye otra
    private boolean connected = false;
    private boolean sending = false;
    private boolean hasMoreOlder = false;
    private String nextBefore = null;
    private boolean viewActive = false;
    private final Set<String> unread = new HashSet<>();
    /** Llegados sin saber aún quién es la persona: contarlos ya contaría los suyos. */
    private final Set<String> undecided = new LinkedHashSet<>();
    private boolean askingWho = false;
    /** Lo que espera a la consulta en curso de quién es la persona: con una basta para todos. */
    private final List<Runnable> waitingWho = new ArrayList<>();
    private final PendingEdits pendingEdits = new PendingEdits(this::versionOf);
    private final PauseTransition connectRetry = new PauseTransition(Duration.seconds(10));
    private final PauseTransition whoRetry = new PauseTransition(Duration.seconds(10));
    private java.util.function.IntConsumer unreadListener;
    private final PauseTransition retry = new PauseTransition(Duration.seconds(10));
    private String myUserId;
    /** Cambia con cada letra: solo se vacía el campo si nadie ha escrito desde que se envió. */
    private Object draft = new Object();

    /** La cuenta y la familia de esta pantalla. No cambian: al cambiar de familia o de cuenta se crea otra. */
    private final AppSession.Scope scope;

    public ChatView(AppContext context, Consumer<String> onStatus) {
        this.context = context;
        this.scope = context.getSession().scope();
        this.onStatus = text -> { // lo que acaba tras salir o cambiar de familia ya no se cuenta; que la sesión ha caducado, sí
            if (!closed && (context.getSession().isCurrent(scope) || !context.getSession().isLoggedIn())) {
                onStatus.accept(text);
            }
        };
        this.myUserId = context.getChatRepository().myUserId();
        build();
    }

    // ── Build ────────────────────────────────────────────────────────────────

    private final MenuItem exportItem = new MenuItem("Exportar chat");
    private final MenuItem clearItem = new MenuItem("Borrar chat para mí…");

    private void build() {
        retry.setOnFinished(e -> loadInitialHistory());
        whoRetry.setOnFinished(e -> askWho());
        connectRetry.setOnFinished(e -> startRealtime());
        getStyleClass().add("chat-view");
        setPadding(new Insets(24, 28, 20, 28));
        setSpacing(0);

        updateStatusLabel();
        exportItem.setOnAction(e -> exportChat());
        clearItem.getStyleClass().add("danger-item");
        clearItem.setOnAction(e -> confirmClear());
        HBox headerRow = ChatSheet.head(new Label("Chat familiar"), statusLabel, exportItem, clearItem);

        loadOlderBtn.getStyleClass().add("action-button-secondary");
        loadOlderBtn.setMaxWidth(Double.MAX_VALUE);
        loadOlderBtn.setVisible(false);
        loadOlderBtn.setManaged(false);
        loadOlderBtn.setOnAction(e -> loadOlder());

        messagesBox.getStyleClass().add("chat-messages");
        messagesBox.setPadding(new Insets(0, 10, 12, 2));
        messagesBox.setFillWidth(true);

        VBox scrollContent = new VBox(8, loadOlderBtn, messagesBox);
        VBox.setVgrow(messagesBox, Priority.ALWAYS);

        scrollPane.setContent(scrollContent);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("chat-scroll");
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // Sin esto, el VBox no encoge el area de mensajes por debajo de su alto
        // preferido al redimensionar la ventana, y empuja la barra de entrada
        // fuera del area visible (item 22 del roadmap).
        scrollPane.setMinHeight(0);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // ── Barra de entrada ────────────────────────────────────────────────────
        input.setPromptText("Escribe un mensaje...");
        input.setWrapText(true);
        input.setPrefRowCount(1);
        // Tope de crecimiento vertical: a partir de ahi aparece scroll dentro del campo.
        input.setMaxHeight(120);
        input.getStyleClass().add("chat-input");
        HBox.setHgrow(input, Priority.ALWAYS);
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::handleInputKey);
        input.textProperty().addListener((obs, old, val) -> {
            draft = new Object();
            updateCharCounter(val);
        });

        attachBtn.getStyleClass().add("square-button");

        sendBtn.getStyleClass().add("action-button-primary");
        sendBtn.setDefaultButton(false);
        sendBtn.setOnAction(e -> sendMessage());

        sendBtn.setMinSize(Region.USE_PREF_SIZE, 46);
        HBox inputRow = new HBox(10, attachBtn, input, sendBtn);
        inputRow.setAlignment(Pos.BOTTOM_LEFT);
        inputRow.setPadding(new Insets(12, 0, 0, 0));

        charCounter.getStyleClass().add("chat-char-counter");
        charCounter.setVisible(false);
        charCounter.setManaged(false);
        HBox counterRow = new HBox(charCounter);
        counterRow.setAlignment(Pos.CENTER_RIGHT);

        getChildren().addAll(headerRow, scrollPane, inputRow, counterRow);
        renderMessages();
    }

    private Label buildEmptyState() {
        Label label = new Label(
                "Aún no hay mensajes. Este es el chat privado de tu familia: "
                        + "escribe el primero para coordinar la cocina.");
        label.getStyleClass().add("chat-empty");
        label.setWrapText(true);
        label.setMaxWidth(420);
        label.setAlignment(Pos.CENTER);
        VBox.setMargin(label, new Insets(48, 24, 48, 24));
        return label;
    }

    // ── Ciclo de vida (invocado desde MainWindow) ──────────────────────────────

    /** La vista pasa a ser visible: limpia no leidos y asegura la conexion. */
    public void onShown() {
        viewActive = true;
        resetUnread();
        startRealtime();
    }

    /**
     * Abre la conexion en tiempo real y carga el historial. Idempotente.
     * La conexion permanece abierta aunque la vista no este visible, para
     * poder contar mensajes no leidos y avisar en la sidebar.
     */
    public void startRealtime() {
        if (socket != null || starting || expelled) {
            return;
        }
        starting = true;
        setConnected(false);
        ensureUserIdThen(() -> {
            starting = false;
            if (expelled) { // tarda en saberse quién es: entretanto puede haber salido
                return;
            }
            if (knowsMyself()) {
                socket = context.getChatRepository().openRealtime(
                        message -> Platform.runLater(() -> onRealtimeMessage(message)),
                        isConnected -> Platform.runLater(() -> setConnected(isConnected)));
                if (socket == null) {
                    statusLabel.setText("Sin familia en la sesión");
                }
            } else if (context.getSession().isLoggedIn()) { // pediría los avisos de nadie, y el servidor cortaría una y otra vez
                connectRetry.playFromStart();
            }
            loadInitialHistory();
        });
    }

    /** La vista deja de ser visible; la conexion sigue abierta para el aviso de no leidos. */
    public void onHidden() {
        viewActive = false;
    }

    /** Lo que se está escribiendo y lo cambiado que no consta como guardado, cada texto con su sitio delante. */
    public List<String> unsentTexts() {
        List<String> texts = new ArrayList<>();
        if (input.getText() != null && !input.getText().isBlank()) {
            texts.add("Chat familiar\n" + input.getText().strip());
        }
        texts.addAll(pendingEdits.texts());
        return texts;
    }

    /** Ya no se está en la familia: el servidor lo rechazaría todo una y otra vez. Lo escrito sigue ahí, y esta vista ya no pide nada más. */
    public void disconnect() {
        expelled = true;
        if (socket != null) {
            socket.disconnect();
            socket = null;
        }
    }

    /** Cierra la conexión en tiempo real al sustituir esta vista o salir. Lo que falte por llegar ya no pide nada. */
    public void shutdown() {
        closed = true;
        log.stopLoading();
        disconnect();
        retry.stop();
        setConnected(false);
        viewActive = false;
        resetUnread();
        log.clear();
        hasMoreOlder = false;
        nextBefore = null;
        updateLoadOlderBtn();
        renderMessages();
        input.clear();
        pendingEdits.clear();
        input.setDisable(true);
        setSending(sending);
        exportItem.setDisable(true);
        clearItem.setDisable(true);
    }

    /** Listener del contador de mensajes no leidos (badge de la sidebar). */
    public void setUnreadListener(java.util.function.IntConsumer listener) {
        this.unreadListener = listener;
    }

    private void resetUnread() {
        undecided.clear();
        whoRetry.stop();
        if (!unread.isEmpty()) {
            unread.clear();
            notifyUnread();
        }
    }

    /** Deja de contar lo que ya no se puede leer: lo eliminado y lo de antes de vaciar el chat, que puede llegar tarde. */
    private void forgetHiddenUnread() {
        undecided.removeIf(this::isGone);
        if (unread.removeIf(this::isGone)) {
            notifyUnread();
        }
    }

    /** Mientras se vuelve a cargar tras vaciar, lo que no está puede ser posterior: aún no se sabe. */
    private boolean isGone(String messageId) {
        ChatDtos.ChatMessage message = log.latest(messageId);
        return message == null ? log.isLoaded() : message.deleted();
    }

    /** Lo nuevo de otros miembros, si no se está mirando el chat. */
    private void countUnread(List<ChatDtos.ChatMessage> messages) {
        if (viewActive || closed || messages.isEmpty()) {
            return;
        }
        if (!knowsMyself()) {
            messages.forEach(message -> undecided.add(message.id())); // hasta saber si son propios
            askWho();
            return;
        }
        boolean added = false;
        for (ChatDtos.ChatMessage message : messages) {
            if (!message.deleted() && !isMine(message)) {
                added |= unread.add(message.id());
            }
        }
        if (added) {
            notifyUnread();
        }
    }

    /** Una consulta cada vez, y con espera si la anterior ha fallado. */
    private void askWho() {
        if (askingWho || whoRetry.getStatus() == Animation.Status.RUNNING || undecided.isEmpty() || expelled) {
            return;
        }
        askingWho = true;
        ensureUserIdThen(this::countUndecided);
    }

    /** Los que se han visto, o ya no se pueden leer, han salido de la espera. Si no se ha podido saber, se repite. */
    private void countUndecided() {
        askingWho = false;
        if (knowsMyself()) {
            List<ChatDtos.ChatMessage> messages =
                    undecided.stream().map(log::latest).filter(Objects::nonNull).toList();
            messages.forEach(message -> undecided.remove(message.id())); // los demás esperan al historial
            countUnread(messages);
        } else if (!undecided.isEmpty() && !expelled) {
            whoRetry.playFromStart();
        }
    }

    private void notifyUnread() {
        if (unreadListener != null) {
            unreadListener.accept(unread.size());
        }
    }

    private boolean knowsMyself() {
        return myUserId != null && !myUserId.isBlank();
    }

    private void ensureUserIdThen(Runnable afterReady) {
        if (knowsMyself()) {
            afterReady.run();
            return;
        }
        waitingWho.add(afterReady);
        if (waitingWho.size() > 1) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            String resolved = null;
            try {
                resolved = context.getUserRepository().fetchMe(scope).id();
            } catch (Exception ignored) {
                // Sin userId: los mensajes propios se mostraran alineados a la izquierda.
            }
            final String finalResolved = resolved;
            Platform.runLater(() -> {
                if (closed) {
                    return;
                }
                if (finalResolved != null) {
                    myUserId = finalResolved;
                    // Si ya hubiera mensajes pintados, recolocar burbujas propias.
                    if (!log.messages().isEmpty()) {
                        renderMessages();
                    }
                }
                List<Runnable> ready = List.copyOf(waitingWho);
                waitingWho.clear();
                ready.forEach(Runnable::run);
            });
        });
    }

    // ── Carga de historial ─────────────────────────────────────────────────────

    private void loadInitialHistory() {
        Object asked = expelled ? null : log.startLoading();
        if (asked == null) {
            return;
        }
        retry.stop();
        statusLabel.setText("Cargando...");
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatHistory page =
                        context.getChatRepository().loadHistory(scope, null, ChatRepository.PAGE_SIZE);
                Platform.runLater(() -> {
                    boolean follow = !log.isLoaded() || scrollPane.getVvalue() >= NEAR_BOTTOM_THRESHOLD;
                    List<ChatDtos.ChatMessage> items = page.items() != null ? page.items() : List.of();
                    List<ChatDtos.ChatMessage> newOnes = log.newOnes(items);
                    if (!log.finishLoading(asked, items, page.hasMore())) {
                        return;
                    }
                    forgetHiddenUnread();
                    countUnread(newOnes); // el historial puede adelantarse al aviso
                    askWho(); // y resolver lo que esperaba a esta carga
                    hasMoreOlder = page.hasMore();
                    nextBefore = page.nextBefore();
                    updateLoadOlderBtn();
                    renderMessages();
                    updateStatusLabel();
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
                    String reason = UserText.error(ex, context.getSession().isLoggedIn());
                    if (log.isNewFailure(reason)) {
                        onStatus.accept("No se ha podido cargar el chat. " + reason);
                    }
                    if (socket != null && context.getSession().isLoggedIn()) {
                        retry.playFromStart();
                    }
                });
            }
        });
    }

    /** Ha llegado algo que solo el servidor sabe si se ve. */
    private void askIfNeeded() {
        if (log.needsHistory() && retry.getStatus() != Animation.Status.RUNNING) { // si ha fallado, ya se repetirá
            loadInitialHistory();
        }
    }

    private void loadOlder() {
        Object asked = expelled || !hasMoreOlder || nextBefore == null ? null : log.startLoading();
        if (asked == null) {
            return;
        }
        loadOlderBtn.setDisable(true);
        final String before = nextBefore;
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatHistory page =
                        context.getChatRepository().loadHistory(scope, before, ChatRepository.PAGE_SIZE);
                Platform.runLater(() -> {
                    if (!log.finishLoading(asked, page.items() != null ? page.items() : List.of(), page.hasMore())) {
                        return;
                    }
                    loadOlderBtn.setDisable(false);
                    forgetHiddenUnread();
                    hasMoreOlder = page.hasMore();
                    nextBefore = page.nextBefore();
                    updateLoadOlderBtn();
                    renderMessages();
                    updateStatusLabel();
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

    private void onRealtimeMessage(ChatDtos.ChatMessage message) {
        if (closed || message == null || message.id() == null) {
            return;
        }
        // Solo cuentan como no leidos los mensajes NUEVOS de otros miembros
        // recibidos con la vista oculta (las ediciones/borrados reutilizan id).
        boolean isNew = log.isNew(message);
        boolean changed = log.receive(message);
        if (isNew) {
            countUnread(List.of(message));
        }
        forgetHiddenUnread(); // puede ser el aviso de que se ha eliminado
        boolean nearBottom = scrollPane.getVvalue() >= NEAR_BOTTOM_THRESHOLD;
        if (changed) {
            renderMessages();
            updateStatusLabel();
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
        if (sending || closed) {
            return;
        }
        String text = input.getText() == null ? "" : input.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > ChatRepository.MAX_BODY_LENGTH) {
            onStatus.accept("El mensaje supera el límite de " + ChatRepository.MAX_BODY_LENGTH + " caracteres.");
            return;
        }
        Object history = log.history();
        Object sent = draft;
        setSending(true);
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatMessage saved = context.getChatRepository().send(scope, text);
                Platform.runLater(() -> {
                    setSending(false);
                    clearDraft(sent);
                    if (closed) {
                        return;
                    }
                    // El eco por WS llegara despues; el dedupe por id evita duplicar.
                    if (log.sent(history, saved)) {
                        renderMessages();
                        updateStatusLabel();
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
        if (sending || closed) {
            return;
        }
        Object sent = draft;
        String caption = input.getText() == null ? "" : input.getText().trim();
        if (caption.length() > ChatRepository.MAX_BODY_LENGTH) {
            onStatus.accept("El mensaje supera el límite de " + ChatRepository.MAX_BODY_LENGTH + " caracteres.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Enviar imagen al chat");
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
                ChatDtos.ChatMessage saved = context.getChatRepository().sendImage(scope, caption, file);
                Platform.runLater(() -> {
                    setSending(false);
                    clearDraft(sent);
                    if (closed) {
                        return;
                    }
                    if (log.sent(history, saved)) {
                        renderMessages();
                        updateStatusLabel();
                        scrollToBottom();
                    }
                    askIfNeeded();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    setSending(false);
                    // Sin exponer detalles tecnicos del error al usuario.
                    onStatus.accept("No se ha podido enviar la imagen. " + UserText.imageError(ex));
                });
            }
        });
    }

    private void clearDraft(Object sent) {
        if (draft == sent) {
            input.clear();
        }
    }

    // ── Edicion / borrado individual ─────────────────────────────────────────────

    private void showEditDialog(ChatDtos.ChatMessage message) {
        if (!isOwnMutableMessage(message) || message.body() == null || message.body().isBlank()) {
            return;
        }
        if (pendingEdits.isSaving(message.id())) {
            onStatus.accept("Aún se está guardando el cambio anterior de ese mensaje. Espera un momento.");
            return;
        }
        if (pendingEdits.isEmptying(message.familyId())) {
            onStatus.accept("Se está borrando el chat. Espera un momento para cambiar mensajes.");
            return;
        }
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Editar mensaje");
        dialog.setHeaderText("Actualiza el texto del mensaje.");

        TextArea editor = new TextArea(pendingEdits.textOr(message.id(), message.body()));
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
                    || text.length() > ChatRepository.MAX_BODY_LENGTH);
        };
        editor.textProperty().addListener((obs, old, value) -> updateSaveState.run());
        updateSaveState.run();

        dialog.setResultConverter(type -> { // antes de que se cierre: al cerrarse, la pantalla puede cambiar
            if (type != saveType) {
                pendingEdits.forget(message.id());
                return null;
            }
            pendingEdits.keep(message.familyId(), message.id(), editor.getText().trim(), "Chat familiar · mensaje que cambiabas");
            return editor.getText();
        });
        dialog.showAndWait()
                .map(String::trim)
                .filter(text -> !text.isEmpty())
                .ifPresent(text -> editMessage(message, text));
    }

    private long versionOf(String messageId) {
        ChatDtos.ChatMessage message = log.latest(messageId);
        return message == null ? 0 : message.syncVersion();
    }

    private void editMessage(ChatDtos.ChatMessage message, String body) {
        if (expelled) {
            return; // con el diálogo abierto ha dejado de estar en la familia: se le enseña para que lo copie
        }
        pendingEdits.saving(message.id());
        onStatus.accept("Guardando mensaje...");
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatMessage updated = context.getChatRepository().edit(scope, message.id(), body);
                Platform.runLater(() -> {
                    pendingEdits.saved(message.id());
                    if (closed) {
                        return;
                    }
                    if (log.receive(updated)) {
                        renderMessages();
                        updateStatusLabel();
                    }
                    askIfNeeded();
                    onStatus.accept("Mensaje editado.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    pendingEdits.failed(message.id());
                    onStatus.accept("No se ha podido editar el mensaje. " + UserText.messageError(ex) + " Si lo vuelves a editar, sigue ahí lo que cambiaste.");
                });
            }
        });
    }

    private void confirmDeleteMessage(ChatDtos.ChatMessage message) {
        if (!isOwnMutableMessage(message)) {
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Eliminar mensaje");
        confirm.setHeaderText("¿Eliminar este mensaje?");
        confirm.setContentText("Se mostrará como mensaje eliminado para todos los miembros.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);
        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) {
                deleteMessage(message);
            }
        });
    }

    private void deleteMessage(ChatDtos.ChatMessage message) {
        if (closed) {
            return;
        }
        onStatus.accept("Eliminando mensaje...");
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatMessage updated = context.getChatRepository().delete(scope, message.id());
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    if (log.receive(updated)) {
                        renderMessages();
                        updateStatusLabel();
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
        onStatus.accept("Exportando chat...");
        Thread.ofVirtual().start(() -> {
            try {
                ChatDtos.ChatExport export = context.getChatRepository().export(scope);
                String text = buildExportText(export);
                Platform.runLater(() -> {
                    if (closed) {
                        return; // ya puede haber otra persona delante
                    }
                    ClipboardContent content = new ClipboardContent();
                    content.putString(text);
                    Clipboard.getSystemClipboard().setContent(content);
                    onStatus.accept("Chat copiado al portapapeles ("
                            + UserText.count(export.totalMessages(), "mensaje", "mensajes") + ").");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido exportar el chat. " + UserText.error(ex)));
            }
        });
    }

    private String buildExportText(ChatDtos.ChatExport export) {
        StringBuilder builder = new StringBuilder("Chat familiar\n\n");
        if (export.messages() != null) {
            for (ChatDtos.ChatMessage message : export.messages()) {
                List<ChatDtos.ChatAttachment> attachments = message.attachmentsOrEmpty();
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
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Borrar chat para ti");
        confirm.setHeaderText("¿Borrar tu historial de este chat?");
        confirm.setContentText("Se ocultará tu historial en este chat. Los demás miembros "
                + "conservarán el suyo. Esta acción no se puede deshacer.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);
        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) {
                doClear();
            }
        });
    }

    private void doClear() {
        if (closed) {
            return; // vaciaría el chat de la otra familia
        }
        if (!pendingEdits.emptying(scope.familyId())) {
            return;
        }
        onStatus.accept("Borrando chat...");
        Thread.ofVirtual().start(() -> {
            try {
                context.getChatRepository().clear(scope);
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    pendingEdits.emptied(scope.familyId());
                    log.emptied();
                    hasMoreOlder = false;
                    nextBefore = null;
                    updateLoadOlderBtn();
                    loadInitialHistory(); // puede haber mensajes posteriores al borrado
                    renderMessages();
                    onStatus.accept("Chat borrado para ti.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    pendingEdits.notEmptied(scope.familyId());
                    onStatus.accept("No se ha podido borrar el chat. " + UserText.error(ex));
                });
            }
        });
    }

    // ── Render ─────────────────────────────────────────────────────────────────────

    private void renderMessages() {
        messagesBox.getChildren().clear();
        if (log.messages().isEmpty()) {
            if (log.isLoaded()) { // aún no se sabe si está vacío
                messagesBox.getChildren().add(emptyState);
            }
            return;
        }
        LocalDate day = null;
        String author = null;
        for (ChatDtos.ChatMessage message : log.messages()) {
            ZonedDateTime sent = parseLocal(message.createdAt());
            if (sent != null && !sent.toLocalDate().equals(day)) {
                day = sent.toLocalDate();
                author = null;
                messagesBox.getChildren().add(ChatSheet.day(day));
            }
            messagesBox.getChildren().add(buildBubbleRow(message, !Objects.equals(author, message.authorUserId())));
            author = message.authorUserId();
        }
    }

    private HBox buildBubbleRow(ChatDtos.ChatMessage message, boolean first) {
        List<Node> pictures = new ArrayList<>();
        message.attachmentsOrEmpty().forEach(attachment -> pictures.add(buildAttachmentNode(attachment)));
        String text = message.deleted() ? "Mensaje eliminado"
                : message.body() != null && !message.body().isBlank() ? message.body() : null;
        return ChatSheet.row(new ChatSheet.Message(isMine(message), first, safe(message.authorDisplayName()), pictures,
                text, message.deleted(), formatTime(message.createdAt()),
                isOwnMutableMessage(message) ? buildMessageMenuItems(message) : List.of()));
    }

    private List<MenuItem> buildMessageMenuItems(ChatDtos.ChatMessage message) {
        List<MenuItem> items = new ArrayList<>();
        if (message.body() != null && !message.body().isBlank()) {
            MenuItem editItem = new MenuItem("Editar");
            editItem.setOnAction(e -> showEditDialog(message));
            items.add(editItem);
        }
        MenuItem deleteItem = new MenuItem("Eliminar…");
        deleteItem.getStyleClass().add("danger-item");
        deleteItem.setOnAction(e -> confirmDeleteMessage(message));
        items.add(deleteItem);
        return items;
    }

    private StackPane buildAttachmentNode(ChatDtos.ChatAttachment attachment) {
        StackPane frame = new StackPane();
        frame.getStyleClass().add("chat-attachment-frame");
        ChatSheet.fitPicture(frame, attachment.width(), attachment.height());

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
                    imageView.setFitWidth(frame.getMaxWidth());
                    imageView.setFitHeight(frame.getMaxHeight());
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

    /**
     * Abre la imagen original a tamano completo en un dialogo modal, con opcion
     * de guardarla en disco. Los bytes se descargan una sola vez con el cliente
     * autenticado (SEC-3) y se reutilizan para el guardado.
     */
    private void openAttachmentViewer(ChatDtos.ChatAttachment attachment) {
        String url = attachment.url();
        if (url == null || url.isBlank()) {
            return;
        }
        Dialog<Void> dialog = new Dialog<>();
        if (getScene() != null) {
            dialog.initOwner(getScene().getWindow());
        }
        dialog.setTitle("Imagen del chat");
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
        // Guardar no debe cerrar el visor.
        saveButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            if (loaded[0] != null) {
                saveAttachmentToDisk(attachment, loaded[0]);
            }
        });

        // Si el usuario cierra el visor antes de que termine la descarga, no
        // tocar nodos ya descartados.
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

    private void saveAttachmentToDisk(ChatDtos.ChatAttachment attachment, byte[] bytes) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar imagen");
        String extension = extensionForContentType(attachment.contentType());
        chooser.setInitialFileName("recetas-chat-" + System.currentTimeMillis() + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagen", "*" + extension));
        File target = getScene() != null
                ? chooser.showSaveDialog(getScene().getWindow())
                : chooser.showSaveDialog(null);
        if (target == null) {
            return;
        }
        // La escritura a disco no debe bloquear el hilo de JavaFX.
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

    private boolean isMine(ChatDtos.ChatMessage message) {
        return myUserId != null && myUserId.equals(message.authorUserId());
    }

    private boolean isOwnMutableMessage(ChatDtos.ChatMessage message) {
        return message != null && !message.deleted() && isMine(message);
    }

    private void scrollToBottom() {
        // Tras el layout de los nodos recien anadidos.
        Platform.runLater(() -> scrollPane.setVvalue(1.0));
    }

    private void updateLoadOlderBtn() {
        loadOlderBtn.setVisible(hasMoreOlder);
        loadOlderBtn.setManaged(hasMoreOlder);
        loadOlderBtn.setDisable(false);
    }

    private void setConnected(boolean isConnected) {
        this.connected = isConnected;
        updateStatusLabel();
    }

    private void setSending(boolean isSending) {
        this.sending = isSending;
        sendBtn.setDisable(isSending || closed);
        attachBtn.setDisable(isSending || closed);
    }

    private void updateStatusLabel() {
        if (closed) {
            statusLabel.setText("Chat cerrado: ya no estás en esta familia");
            return;
        }
        String connectivity = connected ? "En línea" : "Sin conexión en tiempo real";
        statusLabel.setText(connectivity + "  ·  " + UserText.count(log.messages().size(), "mensaje", "mensajes"));
    }

    private void updateCharCounter(String value) {
        int length = value == null ? 0 : value.length();
        boolean nearLimit = length >= ChatRepository.MAX_BODY_LENGTH - 160;
        charCounter.setText(length + "/" + ChatRepository.MAX_BODY_LENGTH);
        charCounter.setVisible(nearLimit);
        charCounter.setManaged(nearLimit);
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }

    /** Hora simple (HH:mm) para la exportacion en texto. */
    private static String formatTime(String iso) {
        ZonedDateTime local = parseLocal(iso);
        return local != null ? local.format(TIME_FORMAT) : safe(iso);
    }

    private static ZonedDateTime parseLocal(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(iso).atZone(ZoneId.systemDefault());
        } catch (RuntimeException ignored) {
            // Formato con offset explicito.
        }
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
