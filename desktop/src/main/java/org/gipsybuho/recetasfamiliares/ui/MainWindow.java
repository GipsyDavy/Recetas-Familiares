package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.Circle;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Shear;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.core.AppVersion;
import org.gipsybuho.recetasfamiliares.core.SoundEffect;
import org.gipsybuho.recetasfamiliares.core.SoundLevel;
import org.gipsybuho.recetasfamiliares.core.FamilyRole;
import org.gipsybuho.recetasfamiliares.core.ServerConfig;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

public class MainWindow {

    private static final String THEME_CARD_TRANSITION_KEY = "themeCardScaleTransition";
    private static final String SETTINGS_TAB_APPEARANCE = "appearance";
    private static final String SETTINGS_TAB_PROFILE = "profile";

    private final Stage stage;
    private final AppContext context;
    private final BorderPane root = new BorderPane();
    private DashboardView dashboardView;
    private RecipeListView recipeListView;
    private StockView stockView;
    private WeeklyMenuView weeklyMenuView;
    private ShoppingListView shoppingListView;
    private NotesView notesView;
    private ChatView chatView;
    private GlobalSearchView searchResultsView;
    private FamilyMembersView familyMembersView;
    private ConversationsView conversationsView;
    private ProfileView profileView;
    private ListView<SettingsPage> settingsList;
    private String activeView = "dashboard";
    private String activeSettingsTab = SETTINGS_TAB_APPEARANCE;
    private boolean navigating = false;
    private boolean updatingFamilySelector = false;
    private ComboBox<FamilyChoice> familySelector;
    private Label familySelectorStatus;
    private int familiesAsked;
    private int familiesShown;
    /** De quién es la ventana principal: uno nuevo cada vez que se entra, el mismo al cambiar de familia, y null mientras se ve la entrada. */
    private Object visit;
    private Button btnDashboard, btnRecipes, btnStock, btnMenu, btnShopping, btnNotes, btnChat,
            btnConversations, btnSettings, btnMembers;
    private SequentialTransition themeTransition;
    private FadeTransition centerTransition;
    private final TextField globalSearch = new TextField();
    private final Label statusBar = new Label("");

    public MainWindow(Stage stage, AppContext context) {
        this.stage = stage;
        this.context = context;
    }

    public void show() {
        AppFonts.load();
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(root, Math.min(1400, screen.getWidth() - 40), Math.min(860, screen.getHeight() - 60));
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        ThemeManager.getInstance().attach(scene);
        applySavedTypography();

        stage.setTitle("Recetas Familiares");
        stage.setScene(scene);
        // Sin minimo, la ventana se encoge sin limite y varias pantallas
        // (sidebar 200px + contenido) quedan con campos inalcanzables (item 22).
        stage.setMinWidth(960);
        stage.setMinHeight(600);
        statusBar.getStyleClass().add("status-bar");
        root.setBottom(statusBar);
        statusBar.managedProperty().bind(statusBar.textProperty().isNotEmpty());
        BorderPane.setMargin(statusBar, new Insets(0, 12, 4, 12));
        stage.show();
        scene.setOnKeyPressed((KeyEvent e) -> {
            if (visit == null) {
                return; // entrando puede haber ya sesión, pero las pantallas son aún de quien estaba antes
            }
            if (e.isControlDown() && e.getCode() == KeyCode.F) {
                globalSearch.requestFocus();
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.COMMA
                    && context.getSession().isLoggedIn()) {
                openSettingsTab(activeSettingsTab);
                e.consume();
            } else if (e.getCode() == KeyCode.F1 && context.getSession().isLoggedIn()) {
                HelpDialog.show(stage, activeHelpTopic());
                e.consume();
            }
        });

        if (context.getSession().isLoggedIn()) {
            showMain();
            refreshPersistedRole();
        } else {
            showLogin();
        }

        // Una sola vez por arranque, y no dentro de showMain(), que se vuelve a
        // llamar al iniciar sesion y al cambiar de familia. El endpoint es
        // publico, asi que tambien avisa con la pantalla de login delante.
        UpdateNotificationService.checkInBackground(context, stage);
    }

    // ── Login ────────────────────────────────────────────────────────────────

    /** Al acabar de borrar la cuenta. Puede tardar: si la ventana ya no es la de entonces, no hay nada que mostrar. */
    private void showLoginFrom(Object from) {
        if (visit == from) {
            showLogin();
        }
    }

    private void showLogin() {
        visit = null;
        statusBar.setText("");
        closeViews();
        closeOtherWindows();
        context.clearFamilyScopedCaches();
        LoginView loginView = new LoginView(context, () -> {
            showMain();
            triggerInitialSync();
        });
        root.setLeft(null);
        setCenterNow(loginView);
    }

    // ── Main shell ───────────────────────────────────────────────────────────

    private void showMain() {
        if (visit == null) {
            visit = new Object();
            statusBar.setText("");
        }
        Object mine = visit;
        AppSession.Scope scope = context.getSession().scope();
        Consumer<String> status = text -> { // lo que acaba tras salir no se le cuenta a la persona siguiente
            if (visit == mine) {
                setStatus(text);
            }
        };
        closeViews(); // las de la ventana anterior, si la había
        dashboardView = new DashboardView(context, this::triggerSync,
                () -> navigateTo("recipes"),
                () -> navigateTo("stock"),
                () -> navigateTo("notes"));
        recipeListView = new RecipeListView(context, () -> navigateTo("menu"));
        stockView = new StockView(context, this::triggerSync, status);
        weeklyMenuView = new WeeklyMenuView(context, this::triggerSync,
                recipe -> { navigateTo("recipes"); recipeListView.open(recipe); });
        shoppingListView = new ShoppingListView(context, this::triggerSync);
        notesView = new NotesView(context, this::triggerSync);
        chatView = new ChatView(context, status);
        chatView.setUnreadListener(this::updateChatBadge);
        // Conexion en segundo plano desde el login: permite avisar en la
        // sidebar de mensajes nuevos aunque el chat no este abierto.
        chatView.startRealtime();
        conversationsView = new ConversationsView(context, this::triggerSync);
        // El ping de inbox llega en hilo de OkHttp (ver ChatSocket): marshalizar al
        // hilo de JavaFX antes de tocar la sidebar, igual que chatView.setUnreadListener.
        context.getChatRepository().setInboxListener(
                unread -> runIfStill(scope, () -> updatePrivateChatBadge(unread)));
        // El ping de actividad llega en hilo de OkHttp (ver ChatSocket): marshalizar al
        // hilo de JavaFX antes de tocar la sidebar, igual que los listeners anteriores.
        context.getChatRepository().setActivityListener(
                sections -> runIfStill(scope, () -> updateActivityBadges(sections)));
        profileView = new ProfileView(context, stage, this::refreshUserCard, status,
                () -> showLoginFrom(mine));
        settingsList = null;
        activeSettingsTab = SETTINGS_TAB_APPEARANCE;
        familyMembersView = new FamilyMembersView(context, this::reloadFamilyChoices, this::openConversationWith);

        VBox sidebar = buildSidebar();
        root.setLeft(sidebar);
        navigateTo("dashboard");
        OnboardingDialog.showIfFirstRun(stage);
        if (ThemeManager.getInstance().takePizarraOffer() && OnboardingDialog.offerPizarra(stage)) {
            ThemeManager.getInstance().applyTheme(ThemeManager.AppTheme.PIZARRA, ThemeManager.getInstance().loadMode());
        }
        loadInitialActivity();
    }

    /**
     * Snapshot inicial de secciones con actividad no vista (Recetas/Stock/Notas), en hilo de
     * fondo para no bloquear el arranque de la ventana principal (mismo patron que
     * refreshPersistedRole/triggerInitialSync).
     */
    private void loadInitialActivity() {
        AppSession.Scope scope = context.getSession().scope();
        if (scope.familyId() == null) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                var activity = context.getFamilyRepository().loadActivity(scope.familyId());
                java.util.Set<String> unseen = new java.util.HashSet<>();
                if (activity.recipe()) unseen.add("RECIPE");
                if (activity.note()) unseen.add("NOTE");
                if (activity.stock()) unseen.add("STOCK");
                runIfStill(scope, () -> updateActivityBadges(unseen));
            } catch (ApiException ignored) {
                // Sin bloquear el arranque de la ventana si esta llamada falla; el
                // WebSocket de actividad (setActivityListener) sigue activo igualmente.
            }
        });
    }

    /** Marca una seccion de actividad como vista: local al instante, REST en segundo plano. */
    private void markSectionSeen(String section) {
        context.getChatRepository().markSectionSeenLocally(section);
        AppSession.Scope scope = context.getSession().scope();
        if (scope.familyId() == null) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                context.getFamilyRepository().markSectionSeen(scope, section);
            } catch (ApiException ignored) {
                // Best-effort: si falla, el proximo fetch de loadActivity() lo corrige.
            }
        });
    }

    private void refreshPersistedRole() {
        FamilyRole before = context.getSession().getFamilyRole();
        boolean managed = context.getSession().isAdmin();
        String familyId = context.getSession().getFamilyId();
        ChatView asking = chatView; // showMain crea otra
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            context.getFamilyRepository().detectAndSaveRole(scope);
            FamilyRole after = context.getSession().getFamilyRole();
            if (!Objects.equals(before, after)) {
                Platform.runLater(() -> {
                    if (visit == null || chatView != asking || !context.getSession().isCurrent(scope)) {
                        return;
                    }
                    if (Objects.equals(familyId, context.getSession().getFamilyId())) {
                        // Solo lo que depende del rol: rehacer la ventana borraría lo que se esté escribiendo.
                        familyMembersView.showRole();
                        profileView.showRole();
                        reloadFamilyChoices();
                        if (managed != context.getSession().isAdmin() && "settings".equals(activeView)) {
                            refreshSettingsView(null); // pone o quita las pestañas de administración
                        }
                    } else {
                        showMain();
                    }
                });
            }
        });
    }

    private VBox buildSidebar() {
        VBox sidebar = new VBox();
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(220);
        sidebar.setMinWidth(200);

        Text appName = new Text("Recetas\nFamiliares");
        appName.getStyleClass().add("sidebar-title");
        VBox header = new VBox(appName);
        header.getStyleClass().add("sidebar-header");
        header.setPadding(new Insets(24, 16, 16, 16));

        globalSearch.setPromptText("Buscar en todo...");
        globalSearch.getStyleClass().add("search-field");
        globalSearch.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(globalSearch, new Insets(0, 8, 8, 8));
        globalSearch.textProperty().addListener((obs, old, query) -> {
            if (navigating) return;
            if (query == null || query.trim().length() < 2) {
                if (searchResultsView != null && root.getCenter() == searchResultsView) {
                    navigateTo(activeView);
                }
            } else {
                showSearchResults(query.trim());
            }
        });

        btnDashboard = sidebarButton("🏠  Inicio", "dashboard");
        btnRecipes   = sidebarButton("📖  Recetas", "recipes");
        btnStock     = sidebarButton("📦  Stock", "stock");
        btnMenu      = sidebarButton("📅  Menú semanal", "menu");
        btnShopping  = sidebarButton("🛒  Lista de la compra", "shopping");
        btnNotes     = sidebarButton("📝  Notas familiares", "notes");
        btnChat      = sidebarButton("💬  Chat familiar", "chat");
        btnConversations = sidebarButton("🔒  Chat privado", "conversations");
        btnSettings  = sidebarButton("⚙  Ajustes", "settings");
        btnSettings.setOnAction(e -> openSettingsTab(activeSettingsTab));
        Tooltip settingsTooltip = new Tooltip("Ajustes (Ctrl+,)");
        settingsTooltip.setShowDelay(Duration.millis(400));
        Tooltip.install(btnSettings, settingsTooltip);

        Button syncBtn = new Button("Sincronizar");
        syncBtn.getStyleClass().addAll("sidebar-nav-button", "sync-button");
        syncBtn.setMaxWidth(Double.MAX_VALUE);
        syncBtn.setOnAction(e -> triggerSync());

        Button logoutBtn = new Button("Cerrar sesión");
        logoutBtn.getStyleClass().addAll("sidebar-nav-button", "logout-button");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> {
            logoutBtn.setDisable(true); // salir dos veces cerraría también la sesión de quien entre
            doLogout();
        });

        Button exitBtn = new Button("Salir");
        exitBtn.getStyleClass().add("sidebar-nav-button");
        exitBtn.setMaxWidth(Double.MAX_VALUE);
        Tooltip exitTooltip = new Tooltip("Cerrar la aplicación (la sesión se conserva)");
        exitTooltip.setShowDelay(Duration.millis(400));
        Tooltip.install(exitBtn, exitTooltip);
        exitBtn.setOnAction(e -> {
            closeViews();
            Platform.exit();
        });

        Button helpBtn = new Button("❓  Ayuda");
        helpBtn.getStyleClass().add("sidebar-nav-button");
        helpBtn.setMaxWidth(Double.MAX_VALUE);
        Tooltip helpTooltip = new Tooltip("Ayuda (F1)");
        helpTooltip.setShowDelay(Duration.millis(400));
        Tooltip.install(helpBtn, helpTooltip);
        helpBtn.setOnAction(e -> HelpDialog.show(stage, activeHelpTopic()));

        VBox bottom = new VBox(8, helpBtn, syncBtn, logoutBtn, exitBtn);
        bottom.setPadding(new Insets(8, 16, 24, 16));

        HBox userCard = buildUserCard();

        // ── Navegacion desplazable: mantiene siempre accesibles las acciones ─
        VBox navigation = new VBox();
        navigation.getStyleClass().add("sidebar-navigation");
        navigation.getChildren().addAll(
                btnDashboard, btnRecipes, btnStock, btnMenu, btnShopping, btnNotes, btnChat,
                btnConversations, btnSettings);

        Separator membersSep = new Separator();
        VBox.setMargin(membersSep, new Insets(4, 16, 4, 16));
        btnMembers = sidebarButton("👨‍👩‍👧  Miembros", "members");
        navigation.getChildren().addAll(membersSep, btnMembers);

        ScrollPane navigationScroll = new ScrollPane(navigation);
        navigationScroll.getStyleClass().add("sidebar-navigation-scroll");
        navigationScroll.setFitToWidth(true);
        navigationScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        navigationScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        navigationScroll.setPannable(true);
        VBox.setVgrow(navigationScroll, Priority.ALWAYS);

        sidebar.getChildren().addAll(header, globalSearch, userCard, buildFamilySelector(),
                navigationScroll, bottom);
        return sidebar;
    }

    private Node buildFamilySelector() {
        Label label = new Label("Familia activa");
        label.getStyleClass().add("sidebar-user-email");

        ComboBox<FamilyChoice> selector = new ComboBox<>();
        familySelector = selector;
        selector.setMaxWidth(Double.MAX_VALUE);
        selector.setPromptText("Cargando...");
        selector.setDisable(true);
        selector.getStyleClass().addAll("search-field", "family-selector");

        Label status = new Label("");
        status.getStyleClass().add("sidebar-user-email");
        status.setWrapText(true);
        familySelectorStatus = status;

        selector.setOnAction(e -> {
            if (updatingFamilySelector) return;
            FamilyChoice selected = selector.getSelectionModel().getSelectedItem();
            if (selected != null && !Objects.equals(selected.id(), context.getSession().getFamilyId())) {
                // Cambio directo: es reversible y el aviso llega por la barra de estado.
                switchActiveFamily(selected);
            }
        });

        VBox box = new VBox(5, label, selector, status);
        box.setPadding(new Insets(0, 16, 12, 16));
        loadFamilyChoices(selector, status);
        return box;
    }

    private void loadFamilyChoices(ComboBox<FamilyChoice> selector, Label status) {
        AppSession.Scope scope = context.getSession().scope();
        int asked = ++familiesAsked;
        Thread.ofVirtual().start(() -> {
            try {
                var families = context.getFamilyRepository().loadMyFamilies();
                List<FamilyChoice> choices = new ArrayList<>();
                for (var family : families) {
                    choices.add(new FamilyChoice(family.id(), family.name(), family.role()));
                }
                Platform.runLater(() -> showFamilyChoices(selector, status, scope, choices, asked));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (familySelector != selector || asked < familiesShown) return;
                    if (!context.getSession().isLoggedIn()) {
                        selector.setPromptText("Sin sesión");
                    }
                    status.setText("No se han podido cargar tus familias. " + UserText.error(ex, context.getSession().isLoggedIn()));
                    selector.setDisable(true);
                });
            }
        });
    }

    /** Una lista puede esperar a que se cierre un diálogo, o llegar tarde: si ya se ha visto otra pedida después, no vale. */
    private void showFamilyChoices(ComboBox<FamilyChoice> selector, Label status, AppSession.Scope scope,
                                   List<FamilyChoice> choices, int asked) {
        if (visit == null || familySelector != selector || asked < familiesShown) return;
        familiesShown = asked;
        if (!context.getSession().isCurrent(scope)) {
            selector.setPromptText("Sin sesión");
            status.setText(UserText.SESSION_OVER);
            selector.setDisable(true);
            return;
        }
        FamilyChoice active = choices.stream()
                .filter(choice -> Objects.equals(choice.id(), scope.familyId()))
                .findFirst()
                .orElse(choices.isEmpty() ? null : choices.get(0));
        boolean changes = active != null && !Objects.equals(active.id(), context.getSession().getFamilyId());
        if (changes && afterDialog(() -> showFamilyChoices(selector, status, scope, choices, asked))) {
            return;
        }
        updatingFamilySelector = true;
        selector.getItems().setAll(choices);
        if (active != null) {
            selector.getSelectionModel().select(active);
            status.setText(roleText(active.role()));
        } else {
            status.setText("Sin familias disponibles.");
        }
        selector.setDisable(choices.size() < 2);
        updatingFamilySelector = false;

        if (changes) {
            switchActiveFamily(active);
        }
    }

    /** Lo que se escribe en un diálogo es para la familia de antes: si hay uno abierto, el cambio espera a que se cierre. */
    private boolean afterDialog(Runnable change) {
        for (Window window : Window.getWindows()) {
            if (window instanceof Stage dialog && dialog.getModality() != Modality.NONE && dialog.isShowing()) {
                dialog.showingProperty().addListener((obs, old, showing) -> {
                    if (!showing) {
                        Platform.runLater(change);
                    }
                });
                return true;
            }
        }
        return false;
    }

    /** Recarga el selector de familias del sidebar (p.ej. tras crear una familia). */
    private void reloadFamilyChoices() {
        if (familySelector != null && familySelectorStatus != null) {
            loadFamilyChoices(familySelector, familySelectorStatus);
        }
    }

    private void switchActiveFamily(FamilyChoice selected) {
        AppSession.Scope scope = context.getSession().scope();
        if (selected == null || Objects.equals(selected.id(), scope.familyId())) return;
        if (!context.switchActiveFamily(scope, selected.id(), parseFamilyRole(selected.role()))) {
            setStatus(UserText.SESSION_OVER);
            return;
        }
        // Sin fundido: mientras se siguiera viendo, lo que se pulsara en la pantalla anterior iría a la otra familia.
        root.setCenter(null);
        showMain();
        triggerInitialSync();
        setStatus("Familia activa: " + selected.name());
    }

    private void closeViews() {
        if (chatView != null) {
            chatView.shutdown();
        }
        if (conversationsView != null) {
            conversationsView.shutdown();
        }
        if (profileView != null) {
            profileView.shutdown();
        }
    }

    /** Diálogos, modo cocina y avisos enseñan datos de quien estaba. Cerrados así no aceptan nada. */
    private void closeOtherWindows() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != stage) {
                window.hide();
            }
        }
    }

    private HBox buildUserCard() {
        String displayName = context.getSession().getDisplayName();
        String email = context.getSession().getEmail();
        String cleanName = displayName != null ? displayName.trim() : "";

        Node avatarNode = buildAvatarNode(context.getSession().getAvatarUrl(), cleanName);

        HBox userCard = new HBox(10);
        userCard.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        userCard.setPadding(new Insets(8, 16, 10, 16));

        if (cleanName.isBlank()) {
            userCard.getChildren().add(avatarNode);
        } else {
            Label nameLabel = new Label(cleanName);
            nameLabel.getStyleClass().add("sidebar-user-name");

            Label emailLabel = new Label(truncateEmail(email));
            emailLabel.getStyleClass().add("sidebar-user-email");

            VBox textBox = new VBox(2, nameLabel, emailLabel);

            userCard.getChildren().addAll(avatarNode, textBox);
        }

        // UX-5: la card completa abre Perfil y cuenta dentro de Ajustes.
        userCard.getStyleClass().add("sidebar-user-card");
        userCard.setFocusTraversable(true);
        userCard.setAccessibleRole(AccessibleRole.BUTTON);
        userCard.setAccessibleText("Abrir Perfil y cuenta en Ajustes");
        Tooltip profileTooltip = new Tooltip("Abrir Perfil y cuenta en Ajustes");
        profileTooltip.setShowDelay(Duration.millis(400));
        Tooltip.install(userCard, profileTooltip);
        userCard.setOnMouseClicked(e -> openSettingsTab(SETTINGS_TAB_PROFILE));
        userCard.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                openSettingsTab(SETTINGS_TAB_PROFILE);
                e.consume();
            }
        });

        return userCard;
    }

    /** Reconstruye la user card del sidebar con fade tras cambiar nombre o avatar. */
    private void refreshUserCard() {
        VBox sidebar = (VBox) root.getLeft();
        if (sidebar == null) return;
        Node oldCard = sidebar.getChildren().get(2);
        HBox newCard = buildUserCard();
        if (MotionPreferences.isReducedMotion()) {
            newCard.setOpacity(1.0);
            sidebar.getChildren().set(2, newCard);
            return;
        }
        FadeTransition fadeOut = new FadeTransition(Duration.millis(180), oldCard);
        fadeOut.setFromValue(1.0);
        fadeOut.setToValue(0.0);
        fadeOut.setOnFinished(ev -> {
            sidebar.getChildren().set(2, newCard);
            newCard.setOpacity(0.0);
            FadeTransition fadeIn = new FadeTransition(Duration.millis(220), newCard);
            fadeIn.setFromValue(0.0);
            fadeIn.setToValue(1.0);
            fadeIn.play();
        });
        fadeOut.play();
    }

    private Node buildAvatarNode(String avatarUrl, String displayName) {
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            ImageView imageView = new ImageView();
            imageView.setFitWidth(40);
            imageView.setFitHeight(40);
            imageView.setPreserveRatio(false);
            // Carga autenticada en segundo plano: /uploads/** requiere JWT (SEC-3)
            Thread.ofVirtual().start(() -> {
                try {
                    byte[] bytes = context.getApiClient().fetchImage(avatarUrl);
                    Image image = new Image(new java.io.ByteArrayInputStream(bytes), 40, 40, true, true);
                    Platform.runLater(() -> imageView.setImage(image));
                } catch (Exception ignored) {
                    // Sin avatar remoto: queda el circulo vacio hasta recargar
                }
            });
            StackPane pane = new StackPane(imageView);
            pane.setPrefSize(40, 40);
            pane.setMinSize(40, 40);
            pane.setMaxSize(40, 40);
            pane.setClip(new Circle(20, 20, 20));
            return pane;
        }
        String text = (displayName != null && !displayName.isBlank()) ? initials(displayName) : "👤";
        Label label = new Label(text);
        label.getStyleClass().add("avatar-circle");
        label.setFont(Font.font("System", FontWeight.BOLD, 18));
        label.setAlignment(javafx.geometry.Pos.CENTER);
        return label;
    }

    private String initials(String displayName) {
        StringBuilder sb = new StringBuilder(2);
        for (String part : displayName.split("\\s+")) {
            if (!part.isBlank()) {
                sb.append(Character.toUpperCase(part.charAt(0)));
                if (sb.length() == 2) break;
            }
        }
        return sb.toString();
    }

    private String truncateEmail(String email) {
        if (email == null) return "";
        String cleanEmail = email.trim();
        return cleanEmail.length() > 24 ? cleanEmail.substring(0, 24) : cleanEmail;
    }

    private Button sidebarButton(String label, String view) {
        Button btn = new Button(label);
        btn.getStyleClass().add("sidebar-nav-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> navigateTo(view));
        VBox.setMargin(btn, new Insets(2, 8, 0, 8));
        return btn;
    }

    private void showSearchResults(String query) {
        if (searchResultsView == null) {
            searchResultsView = new GlobalSearchView(context,
                    recipe -> { navigateTo("recipes"); recipeListView.open(recipe); },
                    item -> { navigateTo("stock"); stockView.open(item); },
                    note -> { navigateTo("notes"); notesView.open(note); });
        }
        hideChats("");
        searchResultsView.search(query);
        setCenterNow(searchResultsView);
    }

    private void openConversationWith(String otherUserId) {
        conversationsView.openWith(otherUserId); // antes de entrar: al entrar se reabre la que hubiera
        navigateTo("conversations");
    }

    /** La conexion del chat familiar sigue viva: oculto, los mensajes entrantes cuentan como no leidos. */
    private void hideChats(String nextView) {
        if (chatView != null && !"chat".equals(nextView)) {
            chatView.onHidden();
        }
        if (conversationsView != null && !"conversations".equals(nextView)) {
            conversationsView.onHidden();
        }
    }

    private void navigateTo(String view) {
        if (!view.equals(activeView)) {
            SoundPlayer.play(SoundEffect.NAVIGATE);
        }
        navigating = true;
        activeView = view;
        globalSearch.clear();
        navigating = false;
        hideChats(view);
        updateActiveSidebarButton(view);
        if ("recipes".equals(view)) {
            markSectionSeen("RECIPE");
        } else if ("stock".equals(view)) {
            markSectionSeen("STOCK");
        } else if ("notes".equals(view)) {
            markSectionSeen("NOTE");
        }
        switch (view) {
            case "dashboard" -> {
                setCenterWithFade(dashboardView);
                dashboardView.refresh();
            }
            case "recipes" -> {
                setCenterWithFade(recipeListView);
                recipeListView.refresh();
            }
            case "stock" -> {
                setCenterWithFade(stockView);
                stockView.refresh();
            }
            case "menu" -> {
                setCenterWithFade(weeklyMenuView);
                weeklyMenuView.refresh();
            }
            case "shopping" -> {
                setCenterWithFade(shoppingListView);
                shoppingListView.refresh();
            }
            case "notes" -> {
                setCenterWithFade(notesView);
                notesView.refresh();
            }
            case "chat" -> {
                setCenterWithFade(chatView, chatView::onShown);
            }
            case "conversations" -> {
                setCenterWithFade(conversationsView, conversationsView::refresh);
            }
            case "members" -> {
                setCenterWithFade(familyMembersView);
                familyMembersView.refresh();
            }
            case "settings" -> setCenterWithFade(buildSettingsView());
        }
    }

    /** Lo que se deja en cola para la ventana puede ejecutarse cuando ya es de otra familia o de otra persona. */
    private void runIfStill(AppSession.Scope scope, Runnable change) {
        Platform.runLater(() -> {
            if (visit != null && scope.equals(context.getSession().scope())) {
                change.run();
            }
        });
    }

    public void setStatus(String msg) {
        Object mine = visit;
        Platform.runLater(() -> {
            if (visit == mine) {
                statusBar.setText(msg);
            }
        });
    }

    private void setCenterWithFade(Node nextNode) {
        setCenterWithFade(nextNode, () -> {});
    }

    /** onShown espera a que la pantalla esté puesta: si antes se va a otra, no se da por vista. */
    private void setCenterWithFade(Node nextNode, Runnable onShown) {
        Node prev = root.getCenter();
        if (MotionPreferences.isReducedMotion()) {
            setCenterNow(nextNode);
            onShown.run();
            return;
        }
        stopCenterTransition();
        if (prev == null) {
            fadeIn(nextNode, onShown);
            return;
        }
        centerTransition = new FadeTransition(Duration.millis(180), prev);
        centerTransition.setFromValue(prev.getOpacity());
        centerTransition.setToValue(0.0);
        centerTransition.setOnFinished(ev -> fadeIn(nextNode, onShown));
        centerTransition.play();
    }

    private void fadeIn(Node node, Runnable onShown) {
        root.setCenter(node);
        onShown.run();
        node.setOpacity(0.0);
        centerTransition = new FadeTransition(Duration.millis(180), node);
        centerTransition.setFromValue(0.0);
        centerTransition.setToValue(1.0);
        centerTransition.play();
    }

    private void setCenterNow(Node node) {
        stopCenterTransition();
        node.setOpacity(1.0);
        root.setCenter(node);
    }

    /** La pantalla que iba a aparecer ya no aparece: podría ser de quien acaba de salir. */
    private void stopCenterTransition() {
        if (centerTransition != null) {
            centerTransition.stop();
        }
    }

    // ── Sync ─────────────────────────────────────────────────────────────────

    private void triggerInitialSync() {
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                context.getSyncRepository().pull();
                runIfStill(scope, () ->
                    ExpiryNotificationService.showIfNeeded(
                        context.getStockRepository().getCache().getItems(), stage));
            } catch (Exception ignored) {
                // Silent fail on initial sync — UI still works offline
            }
        });
    }

    private void triggerSync() {
        Object mine = visit;
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                context.getSyncRepository().pull();
                runIfStill(scope, () -> {
                    if (root.getCenter() instanceof DashboardView) dashboardView.refresh();
                    else if (root.getCenter() instanceof RecipeListView) recipeListView.refresh();
                    else if (root.getCenter() instanceof StockView) stockView.refresh();
                    else if (root.getCenter() instanceof WeeklyMenuView) weeklyMenuView.refresh();
                    else if (root.getCenter() instanceof ShoppingListView) shoppingListView.refresh();
                    else if (root.getCenter() instanceof NotesView) notesView.refresh();
                    ExpiryNotificationService.showIfNeeded(
                        context.getStockRepository().getCache().getItems(), stage);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (visit == mine) {
                        showAlert("Error de sincronización", ShoppingListView.loadErrorText(ex));
                    }
                });
            }
        });
    }

    // ── Logout ───────────────────────────────────────────────────────────────

    private void updateActiveSidebarButton(String view) {
        Button[] navButtons = {btnDashboard, btnRecipes, btnStock, btnMenu, btnShopping,
                btnNotes, btnChat, btnConversations, btnSettings, btnMembers};
        for (Button btn : navButtons) {
            if (btn != null) btn.getStyleClass().remove("sidebar-nav-button-active");
        }
        Button active = switch (view) {
            case "dashboard" -> btnDashboard;
            case "recipes"   -> btnRecipes;
            case "stock"     -> btnStock;
            case "menu"      -> btnMenu;
            case "shopping"  -> btnShopping;
            case "notes"     -> btnNotes;
            case "chat"      -> btnChat;
            case "conversations" -> btnConversations;
            case "settings"  -> btnSettings;
            case "members"   -> btnMembers;
            default          -> null;
        };
        if (active != null) active.getStyleClass().add("sidebar-nav-button-active");
    }

    /** Badge de mensajes de chat no leidos en la sidebar. Llamado en el hilo JavaFX. */
    private void updateChatBadge(int unread) {
        if (btnChat == null) {
            return;
        }
        String base = "💬  Chat familiar";
        btnChat.setText(unread > 0 ? base + "  (" + (unread > 9 ? "9+" : unread) + ")" : base);
    }

    /** Badge de no-leidos del chat privado en la sidebar (suma de todas las conversaciones). */
    private void updatePrivateChatBadge(java.util.Map<String, Integer> unreadByConversation) {
        if (conversationsView != null) {
            conversationsView.updateUnread(unreadByConversation);
        }
        if (btnConversations == null) {
            return;
        }
        int total = unreadByConversation.values().stream().mapToInt(Integer::intValue).sum();
        String base = "🔒  Chat privado";
        btnConversations.setText(total > 0 ? base + "  (" + (total > 9 ? "9+" : total) + ")" : base);
    }

    /** Marca sin numero (punto) en Recetas/Stock/Notas cuando hay actividad familiar sin ver. */
    private void updateActivityBadges(java.util.Set<String> sectionsWithUnseenActivity) {
        applyActivityMark(btnRecipes, "📖  Recetas", sectionsWithUnseenActivity.contains("RECIPE"));
        applyActivityMark(btnStock, "📦  Stock", sectionsWithUnseenActivity.contains("STOCK"));
        applyActivityMark(btnNotes, "📝  Notas familiares", sectionsWithUnseenActivity.contains("NOTE"));
    }

    private void applyActivityMark(Button button, String baseText, boolean hasUnseenActivity) {
        if (button == null) {
            return;
        }
        button.setText(hasUnseenActivity ? baseText + "  ●" : baseText);
    }

    /** El servidor puede tardar en contestar: desde que se pulsa no queda a mano nada de quien sale. */
    private void doLogout() {
        AppSession.Scope scope = context.getSession().scope();
        Label wait = new Label("Cerrando sesión…");
        wait.getStyleClass().add("view-header");
        Node leaving = new StackPane(wait);
        visit = null;
        statusBar.setText("");
        closeViews();
        closeOtherWindows();
        root.setLeft(null);
        setCenterNow(leaving);
        Thread.ofVirtual().start(() -> {
            try {
                context.getAuthRepository().logout(scope);
            } finally { // sin menú ni pantalla, la entrada es la única salida
                Platform.runLater(() -> {
                    if (root.getCenter() == leaving) {
                        showLogin();
                    }
                });
            }
        });
    }

    private void showAlert(String title, String message) {
        SoundPlayer.play(SoundEffect.ERROR);
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        DialogStyler.apply(alert);
        alert.showAndWait();
    }

    private record SettingsPage(String key, Pizarra.Icon icon, String title, String summary, Supplier<Node> content) {}

    /** Los apartados en fichas y, a la derecha, el elegido sobre papel. Cada uno se monta al abrirlo. */
    private HBox buildSettingsView() {
        List<SettingsPage> pages = new ArrayList<>();
        pages.add(new SettingsPage(SETTINGS_TAB_APPEARANCE, Pizarra.Icon.PALETTE, "Apariencia",
                "Colores, letra, movimiento y sonido", this::buildAppearancePage));
        pages.add(new SettingsPage(SETTINGS_TAB_PROFILE, Pizarra.Icon.PERSON, "Perfil y cuenta",
                "Tu foto, tu familia y tu correo", () -> profileView));
        if (context.getSession().isAdmin()) {
            pages.add(new SettingsPage("server", Pizarra.Icon.SERVER, "Servidor",
                    "La dirección a la que se conecta", this::buildServerPage));
        }
        pages.add(new SettingsPage("about", Pizarra.Icon.INFO, "Acerca de",
                "Versión, actualizaciones y ayuda", this::buildAboutPage));
        if (context.getSession().isAdmin()) {
            pages.add(new SettingsPage("diagnostics", Pizarra.Icon.COMPUTER, "Diagnóstico",
                    "Datos del equipo y del servidor", this::buildDiagnosticsPage));
        }

        Label title = new Label("Ajustes");
        title.getStyleClass().add("book-title");
        ListView<SettingsPage> list = new ListView<>();
        settingsList = list;
        list.getItems().setAll(pages);
        list.getStyleClass().add("recipe-list");
        list.setCellFactory(l -> new SettingsCell());
        list.setAccessibleText("Apartados de los ajustes");
        VBox.setVgrow(list, Priority.ALWAYS);
        VBox.setMargin(list, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra
        VBox column = new VBox(14, title, list);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));

        StackPane side = new StackPane();
        side.setMinWidth(0);
        HBox.setHgrow(side, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((obs, previous, page) -> {
            if (page == null) return;
            activeSettingsTab = page.key();
            side.getChildren().setAll(page.content().get());
            if (SETTINGS_TAB_PROFILE.equals(page.key())) profileView.refresh();
        });
        list.getSelectionModel().select(pages.stream()
                .filter(page -> page.key().equals(activeSettingsTab)).findFirst().orElse(pages.getFirst()));

        HBox view = new HBox(column, side);
        column.minWidthProperty().bind(view.widthProperty().multiply(0.4).map(w -> Math.clamp(w.doubleValue(), 300, 380)));
        column.maxWidthProperty().bind(column.minWidthProperty());
        return view;
    }

    private static final class SettingsCell extends ListCell<SettingsPage> {
        @Override
        protected void updateItem(SettingsPage page, boolean empty) {
            super.updateItem(page, empty);
            setText(null);
            if (empty || page == null) {
                setGraphic(null);
                return;
            }
            Label title = new Label(page.title());
            title.getStyleClass().add("recipe-cell-title");
            Label summary = new Label(page.summary());
            summary.getStyleClass().add("recipe-cell-meta");
            summary.setWrapText(true);
            VBox text = new VBox(2, title, summary);
            text.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(14, Pizarra.icon(page.icon(), 26, "icon-muted"), text);
            row.getStyleClass().add("recipe-cell");
            row.getStyleClass().add("settings-cell");
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPrefWidth(0); // el ancho lo pone la lista: el resumen se parte en vez de cortarse
            setGraphic(row);
        }
    }

    private void openSettingsTab(String tabKey) {
        activeSettingsTab = tabKey;
        if (settingsList != null && settingsList.getScene() != null) {
            SettingsPage shown = settingsList.getSelectionModel().getSelectedItem();
            SettingsPage target = settingsList.getItems().stream()
                    .filter(page -> page.key().equals(tabKey)).findFirst().orElse(null);
            if (target != null) {
                if (target == shown && SETTINGS_TAB_PROFILE.equals(tabKey)) {
                    profileView.refresh();
                } else {
                    settingsList.getSelectionModel().select(target);
                }
                return;
            }
        }
        navigateTo("settings");
    }

    private String activeHelpTopic() {
        return "settings".equals(activeView) && SETTINGS_TAB_PROFILE.equals(activeSettingsTab)
                ? SETTINGS_TAB_PROFILE
                : activeView;
    }

    /** Una opcion de nivel de sonido. Al elegirla suena, para que se oiga lo que se activa. */
    private RadioButton soundLevelOption(
            ToggleGroup group, SoundLevel level, String label, String description) {
        RadioButton option = new RadioButton(label + " — " + description);
        option.setToggleGroup(group);
        option.setSelected(SoundPlayer.getLevel() == level);
        option.setOnAction(e -> {
            SoundPlayer.setLevel(level);
            SoundPlayer.play(SoundEffect.SUCCESS);
            setStatus("Sonido: " + label.toLowerCase(java.util.Locale.ROOT));
        });
        return option;
    }

    private ScrollPane buildAppearancePage() {
        // Tres niveles y no un interruptor: "todo o nada" hacia que quien
        // desactivaba el ruido de navegacion perdiera tambien los avisos utiles.
        ToggleGroup soundGroup = new ToggleGroup();
        RadioButton soundNone = soundLevelOption(
                soundGroup, SoundLevel.SILENCIO, "Silencio", "Ningún sonido.");
        RadioButton soundImportant = soundLevelOption(soundGroup, SoundLevel.IMPORTANTES,
                "Solo los importantes",
                "Guardado, error, borrado, avisos, temporizador y pasos de cocina.");
        RadioButton soundAll = soundLevelOption(soundGroup, SoundLevel.TODOS,
                "Todos", "Además, navegación y cambios de estado.");

        VBox soundRow = new VBox(6, soundNone, soundImportant, soundAll);
        soundRow.setAlignment(Pos.CENTER_LEFT);

        CheckBox reduceMotion = new CheckBox("Reducir movimiento");
        reduceMotion.setSelected(MotionPreferences.isReducedMotion());
        reduceMotion.setOnAction(e -> {
            MotionPreferences.setReducedMotion(reduceMotion.isSelected());
            setStatus(reduceMotion.isSelected()
                    ? "Animaciones reducidas"
                    : "Animaciones completas activadas");
        });
        HBox motionRow = new HBox(reduceMotion);
        motionRow.setAlignment(Pos.CENTER_LEFT);

        return settingsPaper(
                settingsSection("Colores", "Cambian al momento en toda la aplicación.", createThemeCards()),
                settingsSection("Claro u oscuro", "Como el sistema, o siempre igual.", createModeSelector()),
                settingsSection("Letra", "Los títulos conservan la suya.", createTypographySelector()),
                settingsSection("Movimiento", "Quita los cambios de tamaño y las transiciones.", motionRow),
                settingsSection("Sonido", null, soundRow),
                settingsSection("Así se ve", null, buildThemePreview()));
    }

    private ScrollPane buildServerPage() {
        return settingsPaper(settingsSection("Servidor",
                "Si cambias la dirección, tendrás que iniciar sesión de nuevo.", createServerConfigEditor()));
    }

    private VBox settingsSection(String title, String description, Node content) {
        VBox section = new VBox(8, RecipeDetailView.sectionHead(title, null));
        if (description != null) {
            Label text = new Label(description);
            text.getStyleClass().add("settings-muted");
            text.setWrapText(true);
            section.getChildren().add(text);
        }
        section.getChildren().add(content);
        return section;
    }

    private ScrollPane settingsPaper(Node... sections) {
        VBox page = new VBox(32, sections);
        page.setPadding(new Insets(28, 34, 34, 34));
        page.getStyleClass().add("recipe-paper");
        page.setMinHeight(Region.USE_PREF_SIZE); // que ruede, y no que encoja los textos
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("paper-scroll");
        return scroll;
    }

    private Node createThemeCards() {
        FlowPane cards = new FlowPane(10, 10);
        cards.getStyleClass().add("settings-theme-cards");
        ToggleGroup themeGroup = new ToggleGroup();
        for (ThemeManager.AppTheme theme : ThemeManager.AppTheme.values()) {
            cards.getChildren().add(createThemeCard(theme, themeGroup));
        }
        themeGroup.selectedToggleProperty().addListener((obs, previous, selected) -> {
            if (selected instanceof ToggleButton button
                    && button.getUserData() instanceof ThemeManager.AppTheme theme
                    && theme != ThemeManager.getInstance().loadTheme()) {
                applyThemeWithTransition(theme, ThemeManager.getInstance().loadMode(),
                        "Tema aplicado: " + theme.displayName(), themeControlId(theme));
            }
        });
        return cards;
    }

    private ToggleButton createThemeCard(ThemeManager.AppTheme theme, ToggleGroup themeGroup) {
        ToggleButton card = new ToggleButton();
        card.setToggleGroup(themeGroup);
        card.setUserData(theme);
        card.setId(themeControlId(theme));
        boolean active = theme == ThemeManager.getInstance().loadTheme();
        card.setSelected(active);
        card.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        card.getStyleClass().add("settings-theme-card");
        card.setGraphic(themeCardGraphic(theme));
        card.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        card.setAccessibleText(theme.displayName() + ". " + theme.description()
                + (theme.isFeatured() ? ". Tema principal" : ""));
        Tooltip tooltip = new Tooltip("Aplicar " + theme.displayName() + " · " + theme.description());
        tooltip.setShowDelay(Duration.millis(400));
        card.setTooltip(tooltip);
        card.setOnMouseEntered(e -> animateThemeCard(card, 1.015));
        card.setOnMouseExited(e -> animateThemeCard(card, 1.0));
        card.setOnAction(e -> {
            if (!card.isSelected()) {
                card.setSelected(true);
            }
        });
        return card;
    }

    private VBox themeCardGraphic(ThemeManager.AppTheme theme) {
        HBox previewStrip = new HBox();
        previewStrip.getStyleClass().add("settings-theme-preview-strip");
        ThemeManager.ThemeMode previewMode = theme.recommendedDark()
                ? ThemeManager.ThemeMode.DARK
                : ThemeManager.getInstance().loadMode();

        VBox sidebar = new VBox(4);
        sidebar.getStyleClass().add("settings-theme-mini-sidebar");
        for (int i = 0; i < 4; i++) {
            Region line = new Region();
            line.getStyleClass().add("settings-theme-mini-line");
            sidebar.getChildren().add(line);
        }

        VBox body = new VBox(5);
        body.getStyleClass().add("settings-theme-mini-body");
        body.getChildren().addAll(miniStripe("primary"), miniStripe("accent"), miniStripe("border"));
        HBox.setHgrow(body, Priority.ALWAYS);
        previewStrip.getChildren().addAll(sidebar, body);

        StackPane preview = new StackPane(previewStrip);
        preview.getStyleClass().add("root");
        updateThemePreview(preview, theme, previewMode);
        if (theme.isFeatured()) {
            Label badge = new Label("Principal");
            badge.getStyleClass().add("settings-theme-badge");
            StackPane.setAlignment(badge, Pos.TOP_RIGHT);
            StackPane.setMargin(badge, new Insets(5));
            preview.getChildren().add(badge);
        }

        Label name = new Label(theme.displayName());
        name.getStyleClass().add("settings-theme-card-name");
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);

        HBox heading = new HBox(name);
        heading.getStyleClass().add("settings-theme-card-heading");
        heading.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(preview, heading);
        box.getStyleClass().add("settings-theme-card-content");
        box.setFillWidth(true);
        return box;
    }

    private Region miniStripe(String role) {
        Region stripe = new Region();
        stripe.getStyleClass().add("settings-theme-mini-" + role);
        return stripe;
    }

    private Node createModeSelector() {
        ToggleGroup group = new ToggleGroup();
        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER_LEFT);

        ThemeManager.ThemeMode selectedMode = ThemeManager.getInstance().loadMode();
        for (ThemeManager.ThemeMode mode : List.of(
                ThemeManager.ThemeMode.SYSTEM,
                ThemeManager.ThemeMode.LIGHT,
                ThemeManager.ThemeMode.DARK)) {
            ToggleButton button = new ToggleButton(modeLabel(mode));
            button.getStyleClass().setAll("segment", switch (mode) {
                case SYSTEM -> "segment-first";
                case LIGHT -> "segment-middle";
                case DARK -> "segment-last";
            });
            button.setToggleGroup(group);
            button.setUserData(mode);
            button.setId(modeControlId(mode));
            button.setSelected(mode == selectedMode);
            button.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
            button.setAccessibleText("Modo de color " + modeLabel(mode));
            Tooltip tooltip = new Tooltip(modeTooltip(mode));
            tooltip.setShowDelay(Duration.millis(400));
            button.setTooltip(tooltip);
            button.setOnAction(e -> {
                if (!button.isSelected()) {
                    button.setSelected(true);
                }
            });
            row.getChildren().add(button);
        }
        group.selectedToggleProperty().addListener((obs, previous, selected) -> {
            if (selected instanceof ToggleButton button
                    && button.getUserData() instanceof ThemeManager.ThemeMode mode
                    && mode != ThemeManager.getInstance().loadMode()) {
                applyThemeWithTransition(ThemeManager.getInstance().loadTheme(), mode,
                        "Modo aplicado: " + modeLabel(mode), modeControlId(mode));
            }
        });
        return row;
    }

    private String modeLabel(ThemeManager.ThemeMode mode) {
        return switch (mode) {
            case SYSTEM -> "Sistema";
            case LIGHT -> "Claro";
            case DARK -> "Oscuro";
        };
    }

    private String modeTooltip(ThemeManager.ThemeMode mode) {
        return switch (mode) {
            case SYSTEM -> "Usar el modo claro u oscuro configurado en el sistema";
            case LIGHT -> "Mantener siempre la apariencia clara";
            case DARK -> "Mantener siempre la apariencia oscura";
        };
    }

    private String themeControlId(ThemeManager.AppTheme theme) {
        return "theme-" + theme.name();
    }

    private String modeControlId(ThemeManager.ThemeMode mode) {
        return "theme-mode-" + mode.name();
    }

    private void animateThemeCard(Node card, double scale) {
        Object running = card.getProperties().remove(THEME_CARD_TRANSITION_KEY);
        if (running instanceof ScaleTransition previous) {
            previous.stop();
        }
        if (MotionPreferences.isReducedMotion()) {
            card.setScaleX(1.0);
            card.setScaleY(1.0);
            return;
        }
        ScaleTransition transition = new ScaleTransition(Duration.millis(110), card);
        transition.setToX(scale);
        transition.setToY(scale);
        transition.setInterpolator(Interpolator.EASE_OUT);
        card.getProperties().put(THEME_CARD_TRANSITION_KEY, transition);
        transition.setOnFinished(e -> card.getProperties().remove(THEME_CARD_TRANSITION_KEY, transition));
        transition.play();
    }

    private void applyThemeWithTransition(ThemeManager.AppTheme theme,
                                          ThemeManager.ThemeMode mode,
                                          String status,
                                          String focusControlId) {
        if (themeTransition != null) {
            themeTransition.stop();
            themeTransition = null;
        }
        root.setOpacity(1.0);
        if (MotionPreferences.isReducedMotion()) {
            ThemeManager.getInstance().applyTheme(theme, mode);
            refreshSettingsView(focusControlId);
            setStatus(status);
            return;
        }

        FadeTransition fadeOut = new FadeTransition(Duration.millis(110), root);
        fadeOut.setFromValue(1.0);
        fadeOut.setToValue(0.78);
        fadeOut.setInterpolator(Interpolator.EASE_OUT);
        Object mine = visit;
        fadeOut.setOnFinished(e -> {
            ThemeManager.getInstance().applyTheme(theme, mode);
            if (visit == mine) { // si no, se ha salido mientras cambiaba
                refreshSettingsView(focusControlId);
                setStatus(status);
            }
        });

        FadeTransition fadeIn = new FadeTransition(Duration.millis(180), root);
        fadeIn.setFromValue(0.78);
        fadeIn.setToValue(1.0);
        fadeIn.setInterpolator(Interpolator.EASE_OUT);

        themeTransition = new SequentialTransition(fadeOut, fadeIn);
        themeTransition.setOnFinished(e -> {
            root.setOpacity(1.0);
            themeTransition = null;
        });
        themeTransition.play();
    }

    private void refreshSettingsView(String focusControlId) {
        if (!"settings".equals(activeView)) {
            return; // se ha ido a otra pantalla mientras cambiaba el tema
        }
        HBox settingsView = buildSettingsView();
        setCenterNow(settingsView);
        Platform.runLater(() -> {
            Node control = settingsView.lookup("#" + focusControlId);
            if (control != null) {
                control.requestFocus();
            }
        });
    }

    private Node createTypographySelector() {
        Preferences prefs = Preferences.userRoot().node("recetas/ui");
        ComboBox<String> fontCombo = new ComboBox<>();
        fontCombo.getItems().addAll(AppFonts.TEXT, "Segoe UI", "Arial", "Calibri", "Georgia", "Consolas", "Trebuchet MS", "Verdana");
        fontCombo.setValue(prefs.get("fontFamily", AppFonts.TEXT));
        fontCombo.getStyleClass().add("form-field");

        ComboBox<String> sizeCombo = new ComboBox<>();
        sizeCombo.getItems().addAll("Pequeño", "Normal", "Grande", "Muy grande");
        sizeCombo.setValue(prefs.get("fontSizeLabel", "Normal"));
        sizeCombo.getStyleClass().add("form-field");

        Button applyFont = new Button("Aplicar tipografía");
        applyFont.getStyleClass().add("action-button-primary");
        applyFont.setOnAction(e -> {
            prefs.put("fontFamily", fontCombo.getValue());
            prefs.put("fontSizeLabel", sizeCombo.getValue());
            prefs.putInt("fontSize", fontSizeFromLabel(sizeCombo.getValue()));
            applySavedTypography();
            setStatus("Tipografía aplicada correctamente");
        });

        GridPane grid = new GridPane();
        grid.getStyleClass().add("settings-typography");
        grid.setHgap(12);
        grid.setVgap(12);
        grid.add(new Label("Fuente:"), 0, 0);
        grid.add(fontCombo, 1, 0);
        grid.add(new Label("Tamaño:"), 0, 1);
        grid.add(sizeCombo, 1, 1);
        grid.add(applyFont, 1, 2);
        return grid;
    }

    /** La sesión se cierra antes de cambiar la dirección: nada de la de ahora puede salir hacia el servidor nuevo. */
    private boolean leaveBeforeChangingTo(String server) {
        if (backendUrl().equals(server)) {
            return false;
        }
        closeViews();
        context.getSession().clear();
        return true;
    }

    private Node createServerConfigEditor() {
        TextField serverUrl = new TextField(backendUrl());
        serverUrl.getStyleClass().add("form-field");
        serverUrl.setPromptText(ServerConfig.DEFAULT_API_BASE_URL);
        serverUrl.setMaxWidth(Double.MAX_VALUE);
        serverUrl.setDisable(ServerConfig.hasSystemOverride());

        Label status = new Label(ServerConfig.hasSystemOverride()
                ? "Servidor fijado por parámetro de arranque."
                : "");
        status.getStyleClass().add("settings-muted");
        status.setWrapText(true);

        Button save = new Button("Guardar servidor");
        save.getStyleClass().add("action-button-primary");
        save.setDisable(ServerConfig.hasSystemOverride());
        save.setOnAction(e -> {
            try {
                String after = ServerConfig.checkUserBaseUrl(serverUrl.getText());
                boolean leaving = leaveBeforeChangingTo(after);
                ServerConfig.saveUserBaseUrl(after);
                serverUrl.setText(after);
                if (leaving) {
                    showLogin();
                    setStatus("Servidor actualizado. Inicia sesión de nuevo.");
                } else {
                    setStatus("Servidor actualizado.");
                    status.setText("Servidor configurado: " + after);
                }
            } catch (IllegalArgumentException ex) {
                status.setText(UserText.error(ex));
                setStatus("Dirección de servidor no válida.");
            }
        });

        Button reset = new Button("Usar servidor por defecto");
        reset.getStyleClass().add("action-button-secondary");
        reset.setDisable(ServerConfig.hasSystemOverride());
        reset.setOnAction(e -> {
            String after = ServerConfig.DEFAULT_API_BASE_URL;
            boolean leaving = leaveBeforeChangingTo(after);
            ServerConfig.resetUserBaseUrl();
            serverUrl.setText(after);
            if (leaving) {
                showLogin();
                setStatus("Servidor restablecido. Inicia sesión de nuevo.");
            } else {
                setStatus("Servidor restablecido.");
                status.setText("Servidor configurado: " + after);
            }
        });

        FlowPane actions = new FlowPane(10, 10, save, reset);
        VBox box = new VBox(10, serverUrl, actions, status);
        box.setFillWidth(true);
        return box;
    }

    private VBox buildThemePreview() {
        ThemeManager.AppTheme theme = ThemeManager.getInstance().loadTheme();
        ThemeManager.ThemeMode mode = ThemeManager.getInstance().loadMode();
        Label title = new Label("Recetas Familiares");
        title.getStyleClass().add("settings-preview-title");

        Label nav1 = new Label("Inicio");
        nav1.getStyleClass().add("settings-preview-nav-active");
        Label nav2 = new Label("Recetas");
        nav2.getStyleClass().add("settings-preview-nav");
        VBox sidebar = new VBox(8, title, nav1, nav2);
        sidebar.getStyleClass().add("settings-preview-sidebar");

        Label cardTitle = new Label("Arroz familiar");
        cardTitle.getStyleClass().add("recipe-title-small");
        Label cardMeta = new Label("4 porciones · 35 min");
        cardMeta.getStyleClass().add("recipe-meta");
        Button primary = new Button("Guardar");
        primary.getStyleClass().add("action-button-primary");
        Button secondary = new Button("Cancelar");
        secondary.getStyleClass().add("action-button-secondary");
        HBox buttons = new HBox(8, primary, secondary);
        VBox card = new VBox(8, cardTitle, cardMeta, buttons);
        card.getStyleClass().add("settings-preview-card");

        VBox body = new VBox(10, card);
        body.getStyleClass().add("settings-preview-body");
        HBox sample = new HBox(sidebar, body);
        sample.getStyleClass().add("settings-preview-sample");
        HBox.setHgrow(body, Priority.ALWAYS);

        VBox preview = new VBox(sample);
        preview.getStyleClass().addAll("root", "settings-preview");
        updateThemePreview(preview, theme, mode);
        return preview;
    }

    private void updateThemePreview(Parent preview, ThemeManager.AppTheme theme, ThemeManager.ThemeMode mode) {
        preview.getStylesheets().setAll(
                Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        String themeSheet = ThemeManager.getInstance().stylesheetFor(
                theme != null ? theme : ThemeManager.AppTheme.PIZARRA,
                mode != null ? mode : ThemeManager.ThemeMode.SYSTEM);
        if (themeSheet != null) preview.getStylesheets().add(themeSheet);
    }

    private ScrollPane buildAboutPage() {
        Label name = new Label("Recetas Familiares");
        name.getStyleClass().add("board-title");
        name.setWrapText(true);
        name.setMinHeight(Region.USE_PREF_SIZE);
        name.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        Label what = new Label("El recetario de casa: lo que cocináis, lo que hay en la despensa y lo que toca esta semana.");
        what.getStyleClass().add("board-text");
        what.setWrapText(true);
        // Una sola fuente de verdad con el aviso de version nueva: si aqui se
        // leyera de otra forma, "Acerca de" y el aviso podrian discrepar.
        Label version = new Label("Versión " + AppVersion.current());
        version.getStyleClass().addAll("board-day", "board-now");
        VBox writing = new VBox(10, name, what, version);
        writing.setPadding(new Insets(22, 28, 26, 32));

        String[][] rows = {
                {"Creador", "Gipsybuho"},
                {"Año", "2026"},
                {"Tecnología", "JavaFX y Maven"},
                {"Tus datos", "En el servidor de la familia (PostgreSQL), compartidos con la aplicación de Android"}
        };
        HBox credits = new HBox(24, aboutInfoGrid(rows));
        HBox.setHgrow(credits.getChildren().getFirst(), Priority.ALWAYS);
        var logoUrl = getClass().getResource("/brand/gipsy-buho-logo.png");
        if (logoUrl != null) {
            ImageView logo = new ImageView(new Image(logoUrl.toExternalForm(), true));
            logo.setFitWidth(120);
            logo.setFitHeight(120);
            logo.setPreserveRatio(true);
            credits.getChildren().add(logo);
        }

        Label updateStatus = new Label("");
        updateStatus.getStyleClass().add("settings-muted");
        updateStatus.setWrapText(true);
        Button updateBtn = new Button("Buscar actualizaciones");
        updateBtn.getStyleClass().add("action-button-secondary");
        updateBtn.setOnAction(e -> {
            updateBtn.setDisable(true);
            Object mine = visit;
            UpdateNotificationService.checkNow(context, stage, () -> visit == mine, message -> {
                updateStatus.setText(message);
                setStatus(message);
                if (!message.startsWith("Buscando")) {
                    updateBtn.setDisable(false);
                }
            });
        });
        VBox updateRow = new VBox(8, updateBtn, updateStatus);

        Button helpCenterBtn = new Button("Abrir el centro de ayuda");
        helpCenterBtn.getStyleClass().add("action-button-secondary");
        helpCenterBtn.setOnAction(e -> HelpCenterDialog.show(stage));

        Button onboardingBtn = new Button("Ver guía de bienvenida");
        onboardingBtn.getStyleClass().add("action-button-secondary");
        onboardingBtn.setOnAction(e -> OnboardingDialog.showAgain(stage));
        FlowPane helpRow = new FlowPane(10, 10, helpCenterBtn, onboardingBtn);

        return settingsPaper(Pizarra.framedBoard(writing),
                settingsSection("Actualizaciones",
                        "Comprueba si hay una versión más nueva. La descarga se abre en el navegador: la aplicación no "
                                + "instala nada por su cuenta.",
                        updateRow),
                settingsSection("Ayuda",
                        "El centro de ayuda reúne todos los temas. Para la ayuda de la pantalla en la que estés, pulsa F1.",
                        helpRow),
                settingsSection("Quién la hace", null, credits));
    }

    private GridPane aboutInfoGrid(String[][] rows) {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);
        for (int i = 0; i < rows.length; i++) {
            Label key = new Label(rows[i][0]);
            key.getStyleClass().add("settings-about-key");
            Label value = new Label(rows[i][1]);
            value.getStyleClass().add("settings-about-value");
            value.setWrapText(true);
            value.setMinHeight(Region.USE_PREF_SIZE);
            key.setMinWidth(Region.USE_PREF_SIZE);
            GridPane.setValignment(key, VPos.TOP);
            grid.add(key, 0, i);
            grid.add(value, 1, i);
        }
        return grid;
    }

    private ScrollPane buildDiagnosticsPage() {
        Label backendStatus = new Label("");
        backendStatus.getStyleClass().add("settings-muted");
        backendStatus.setWrapText(true);
        VBox report = new VBox(26);
        loadDiagnostics(report);

        Button testBtn = new Button("Probar el servidor");
        testBtn.getStyleClass().add("action-button-primary");
        testBtn.setOnAction(e -> testBackend(backendStatus));

        Button refreshBtn = new Button("Volver a mirar");
        refreshBtn.getStyleClass().add("action-button-secondary");
        refreshBtn.setOnAction(e -> loadDiagnostics(report));

        Button copyBtn = new Button("Copiar el diagnóstico");
        copyBtn.getStyleClass().add("action-button-secondary");
        copyBtn.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(diagnosticText());
            Clipboard.getSystemClipboard().setContent(content);
            backendStatus.setText("Diagnóstico copiado.");
        });

        FlowPane actions = new FlowPane(10, 10, testBtn, refreshBtn, copyBtn);
        VBox head = settingsSection("Diagnóstico",
                "Para cuando algo falla: qué equipo es este y si el servidor responde.", actions);
        head.getChildren().add(backendStatus);
        return settingsPaper(head, report);
    }

    /** Preguntar por el equipo lanza programas de Windows y puede tardar: fuera del hilo de la ventana. */
    private void loadDiagnostics(VBox report) {
        Label waiting = new Label("Mirando el equipo…");
        waiting.getStyleClass().add("settings-muted");
        report.getChildren().setAll(waiting);
        Thread.ofVirtual().start(() -> {
            Map<String, String> os = wmicQuery("os", "get", "Caption,BuildNumber,OSArchitecture", "/format:value");
            Map<String, String> cpu = wmicQuery("cpu", "get", "Name,NumberOfCores,NumberOfLogicalProcessors,MaxClockSpeed", "/format:value");
            Map<String, String> gpu = wmicQuery("path", "win32_videocontroller", "get", "Caption,AdapterRAM", "/format:value");
            List<String[]> disks = diskRows();
            Platform.runLater(() -> report.getChildren().setAll(diagnosticSections(os, cpu, gpu, disks)));
        });
    }

    private List<Node> diagnosticSections(Map<String, String> osWmi, Map<String, String> cpuWmi,
                                          Map<String, String> gpuWmi, List<String[]> disks) {
        List<Node> sections = new ArrayList<>();
        List<String[]> equipo = new ArrayList<>();
        String computerName = System.getenv("COMPUTERNAME");
        if (computerName != null && !computerName.isBlank()) equipo.add(diagRow("Nombre del equipo", computerName));
        String osDisplay = osWmi.getOrDefault("Caption",
                System.getProperty("os.name", "Desconocido") + " " + System.getProperty("os.version", "")).trim();
        String osBuild = osWmi.get("BuildNumber");
        if (osBuild != null && !osBuild.isBlank()) osDisplay += " (compilación " + osBuild + ")";
        equipo.add(diagRow("Sistema operativo", osDisplay));
        equipo.add(diagRow("Arquitectura", osWmi.getOrDefault("OSArchitecture", System.getProperty("os.arch", ""))));
        var bounds = javafx.stage.Screen.getPrimary().getBounds();
        equipo.add(diagRow("Resolución de pantalla", (int) bounds.getWidth() + " × " + (int) bounds.getHeight() + " px"));
        sections.add(diagSection("Equipo", equipo));

        List<String[]> cpu = new ArrayList<>();
        String procId = System.getenv("PROCESSOR_IDENTIFIER");
        cpu.add(diagRow("Procesador", cpuWmi.getOrDefault("Name",
                procId != null ? procId : System.getProperty("os.arch", "")).trim()));
        String logical = cpuWmi.getOrDefault("NumberOfLogicalProcessors", String.valueOf(Runtime.getRuntime().availableProcessors()));
        String cores = cpuWmi.get("NumberOfCores");
        cpu.add(diagRow("Núcleos", cores == null ? logical + " lógicos" : cores + " físicos y " + logical + " lógicos"));
        String mhz = cpuWmi.get("MaxClockSpeed");
        if (mhz != null && !mhz.isBlank()) {
            try {
                cpu.add(diagRow("Frecuencia máxima", String.format("%.2f GHz", Integer.parseInt(mhz.trim()) / 1000.0)));
            } catch (NumberFormatException ignored) {
                cpu.add(diagRow("Frecuencia máxima", mhz.trim() + " MHz"));
            }
        }
        sections.add(diagSection("Procesador", cpu));

        List<String[]> ram = new ArrayList<>();
        try {
            com.sun.management.OperatingSystemMXBean osMx =
                    (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
            long total = osMx.getTotalMemorySize();
            long free = osMx.getFreeMemorySize();
            long used = total - free;
            ram.add(diagRow("Total", formatBytes(total)));
            ram.add(diagRow("En uso", formatBytes(used) + " (" + String.format("%.0f %%", (double) used / total * 100)
                    + "), quedan " + formatBytes(free)));
        } catch (Exception ex) {
            ram.add(diagRow("Memoria", "No disponible"));
        }
        sections.add(diagSection("Memoria", ram));
        if (!disks.isEmpty()) sections.add(diagSection("Almacenamiento", disks));

        String caption = gpuWmi.get("Caption");
        if (caption != null && !caption.isBlank()) {
            List<String[]> gpu = new ArrayList<>();
            gpu.add(diagRow("Tarjeta gráfica", caption.trim()));
            String vram = gpuWmi.get("AdapterRAM");
            if (vram != null && !vram.isBlank()) {
                try {
                    gpu.add(diagRow("Memoria gráfica", formatBytes(Long.parseLong(vram.trim()))));
                } catch (NumberFormatException ignored) {
                    gpu.add(diagRow("Memoria gráfica", vram.trim()));
                }
            }
            sections.add(diagSection("Gráficos", gpu));
        }

        List<String[]> app = new ArrayList<>();
        app.add(diagRow("Versión", AppVersion.current()));
        app.add(diagRow("Servidor", backendUrl()));
        app.add(diagRow("Sesión", context.getSession().isLoggedIn()
                ? "Abierta (" + nullSafe(context.getSession().getEmail()) + ")" : "Sin iniciar"));
        app.add(diagRow("Colores", ThemeManager.getInstance().loadTheme().displayName() + ", "
                + modeLabel(ThemeManager.getInstance().loadMode()).toLowerCase(java.util.Locale.ROOT)));
        app.add(diagRow("Java", System.getProperty("java.version", "?") + ", " + System.getProperty("java.vendor", "")));
        app.add(diagRow("JavaFX", System.getProperty("javafx.version", "No disponible")));
        sections.add(diagSection("Aplicación", app));
        return sections;
    }

    private List<String[]> diskRows() {
        List<String[]> disks = new ArrayList<>();
        try {
            for (FileStore store : FileSystems.getDefault().getFileStores()) {
                long total = store.getTotalSpace();
                if (total <= 0) continue;
                long free = store.getUsableSpace();
                disks.add(diagRow(store.name().isBlank() ? "Disco" : "Disco " + store.name(),
                        formatBytes(total) + ", quedan " + formatBytes(free)
                                + " (" + String.format("%.0f %%", (double) (total - free) / total * 100) + " en uso)"));
            }
        } catch (Exception ex) {
            disks.add(diagRow("Discos", "No disponible"));
        }
        return disks;
    }

    private VBox diagSection(String title, List<String[]> rows) {
        return settingsSection(title, null, aboutInfoGrid(rows.toArray(String[][]::new)));
    }

    private static String[] diagRow(String label, String value) {
        return new String[]{label, value};
    }

    private String diagnosticText() {
        return String.join(System.lineSeparator(),
                "Recetas Familiares - Diagnóstico",
                "Java: " + System.getProperty("java.version", "N/D"),
                "JavaFX: " + System.getProperty("javafx.version", "N/D"),
                "Sistema: " + System.getProperty("os.name", "N/D") + " "
                        + System.getProperty("os.version", "") + " " + System.getProperty("os.arch", ""),
                "Directorio: " + System.getProperty("user.dir", "N/D"),
                "Backend: " + backendUrl(),
                "Sesión: " + (context.getSession().isLoggedIn() ? "Activa" : "No iniciada"),
                "Tema: " + ThemeManager.getInstance().loadTheme().displayName()
                        + " / " + ThemeManager.getInstance().loadMode());
    }

    private Map<String, String> wmicQuery(String... args) {
        Map<String, String> result = new LinkedHashMap<>();
        try {
            String[] command = new String[args.length + 1];
            command[0] = "wmic";
            System.arraycopy(args, 0, command, 1, args.length);
            Process process = new ProcessBuilder(command).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        String key = line.substring(0, eq).trim();
                        String value = line.substring(eq + 1).trim();
                        if (!value.isEmpty() && !result.containsKey(key)) {
                            result.put(key, value);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            return result;
        }
        return result;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        if (bytes < 1024L * 1024 * 1024 * 1024) return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
        return String.format("%.2f TB", bytes / (1024.0 * 1024 * 1024 * 1024));
    }

    private String backendUrl() {
        return ServerConfig.getBaseUrl();
    }

    private String nullSafe(String value) {
        return value != null ? value : "";
    }

    private FamilyRole parseFamilyRole(String role) {
        if (role == null || role.isBlank()) {
            return FamilyRole.MEMBER;
        }
        try {
            return FamilyRole.valueOf(role.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return FamilyRole.MEMBER;
        }
    }

    private String roleText(String role) {
        FamilyRole parsed = parseFamilyRole(role);
        return switch (parsed) {
            case OWNER -> "Propietario";
            case ADMIN -> "Administrador";
            case MEMBER -> "Miembro";
        };
    }

    private record FamilyChoice(String id, String name, String role) {
        @Override
        public String toString() {
            return name != null && !name.isBlank() ? name : "Familia";
        }
    }

    private void testBackend(Label status) {
        status.setText("Probando backend...");
        Thread.ofVirtual().start(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) URI.create(backendUrl()).toURL().openConnection();
                connection.setConnectTimeout(2500);
                connection.setReadTimeout(2500);
                connection.setRequestMethod("GET");
                int code = connection.getResponseCode();
                Platform.runLater(() -> status.setText("Backend responde: HTTP " + code));
            } catch (Exception ex) {
                Platform.runLater(() -> status.setText("El servidor no responde. Comprueba la dirección y la red."));
            }
        });
    }

    private int fontSizeFromLabel(String label) {
        return switch (label) {
            case "Pequeño" -> 12;
            case "Grande" -> 15;
            case "Muy grande" -> 17;
            default -> 14;
        };
    }

    private void applySavedTypography() {
        Preferences prefs = Preferences.userRoot().node("recetas/ui");
        String family = prefs.get("fontFamily", AppFonts.TEXT);
        int size = prefs.getInt("fontSize", 14);
        root.setStyle("-fx-font-family: \"" + family + "\"; -fx-font-size: " + size + "px;");
    }
}
