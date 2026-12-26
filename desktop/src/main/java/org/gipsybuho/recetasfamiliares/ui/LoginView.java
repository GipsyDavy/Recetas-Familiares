package org.gipsybuho.recetasfamiliares.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.core.ServerConfig;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

public class LoginView extends ScrollPane {

    private final AppContext context;
    private final Runnable onLoginSuccess;
    private final VBox content = new VBox();

    private final TextField displayNameField = new TextField();
    private final TextField emailField    = new TextField();
    private final TextField familyNameField = new TextField();
    private final TextField serverUrlField = new TextField();
    private final PasswordField passwordField   = new PasswordField();
    private final TextField passwordVisible     = new TextField();
    private final Button loginButton = new Button("Iniciar sesión");
    private final Button modeSwitchButton = new Button("Crear cuenta");
    private final Hyperlink forgotPasswordLink = new Hyperlink("¿Has olvidado tu contraseña?");
    private final Hyperlink serverLink = new Hyperlink("Cambiar de servidor");
    private final Label errorLabel   = new Label();
    private final Label formTitle = new Label("Entrar");
    private final VBox displayNameRow = row("Tu nombre", displayNameField);
    private final VBox familyNameRow = row("Nombre de la familia", familyNameField);
    private final VBox serverRow = row("Dirección del servidor", serverUrlField);
    private boolean showingPassword  = false;
    private boolean registerMode = false;

    public LoginView(AppContext context, Runnable onLoginSuccess) {
        this.context = context;
        this.onLoginSuccess = onLoginSuccess;
        build();
    }

    private void build() {
        DesktopScroll.configurePage(this, content);
        content.getStyleClass().add("login-view");
        content.setAlignment(Pos.CENTER);
        content.setFillWidth(true);
        content.setPadding(new Insets(28));
        setContent(content);

        // ── Pizarra con el nombre ─────────────────────────────────────────────
        Label title = new Label("Recetas\nFamiliares");
        title.getStyleClass().add("login-chalk");
        title.setMinHeight(Region.USE_PREF_SIZE);
        Label subtitle = new Label("Tu cocina familiar, siempre contigo");
        subtitle.getStyleClass().add("board-text");
        subtitle.setWrapText(true);
        VBox written = new VBox(18, title, subtitle);
        written.setAlignment(Pos.CENTER_LEFT);
        written.setPadding(new Insets(40));
        StackPane board = Pizarra.framedBoard(written);
        board.setMinWidth(340);
        board.setPrefWidth(460);
        HBox.setHgrow(board, Priority.ALWAYS);

        // ── Email field ───────────────────────────────────────────────────────
        displayNameField.getStyleClass().add("login-field");
        displayNameField.setMaxWidth(Double.MAX_VALUE);
        show(displayNameRow, false);
        displayNameField.setOnAction(e -> doSubmit());

        emailField.setPromptText("tucorreo@ejemplo.com");
        emailField.getStyleClass().add("login-field");
        emailField.setMaxWidth(Double.MAX_VALUE);
        emailField.setOnAction(e -> doSubmit());

        familyNameField.getStyleClass().add("login-field");
        familyNameField.setMaxWidth(Double.MAX_VALUE);
        show(familyNameRow, false);
        familyNameField.setOnAction(e -> doSubmit());

        serverUrlField.setText(ServerConfig.getBaseUrl());
        serverUrlField.setPromptText(ServerConfig.DEFAULT_API_BASE_URL);
        serverUrlField.getStyleClass().add("login-field");
        serverUrlField.setMaxWidth(Double.MAX_VALUE);
        serverUrlField.setEditable(!ServerConfig.hasSystemOverride());
        serverUrlField.setOnAction(e -> doSubmit());
        Tooltip.install(serverUrlField, new Tooltip(ServerConfig.hasSystemOverride()
                ? "Servidor fijado por parámetro de arranque"
                : "Solo si tu familia usa un servidor propio"));
        // Si no es el de siempre se ve: quien entra tiene que saber a quién da su contraseña.
        show(serverRow, !ServerConfig.getBaseUrl().equals(ServerConfig.DEFAULT_API_BASE_URL));
        serverLink.visibleProperty().bind(serverRow.visibleProperty().not());
        serverLink.managedProperty().bind(serverLink.visibleProperty());
        serverLink.setOnAction(e -> {
            show(serverRow, true);
            serverUrlField.requestFocus();
        });

        // ── Password field with show/hide toggle ──────────────────────────────
        passwordField.setAccessibleText("Contraseña");
        passwordField.getStyleClass().add("login-field");
        passwordField.setMaxWidth(Double.MAX_VALUE);
        passwordField.setOnAction(e -> doSubmit());

        passwordVisible.setAccessibleText("Contraseña");
        passwordVisible.getStyleClass().add("login-field");
        passwordVisible.setMaxWidth(Double.MAX_VALUE);
        passwordVisible.setVisible(false);
        passwordVisible.setManaged(false);
        passwordVisible.setOnAction(e -> doSubmit());

        // Keep both fields in sync
        passwordField.textProperty().addListener((obs, old, val) -> {
            if (!showingPassword) passwordVisible.setText(val);
        });
        passwordVisible.textProperty().addListener((obs, old, val) -> {
            if (showingPassword) passwordField.setText(val);
        });

        Button toggleBtn = new Button("", Pizarra.icon(Pizarra.Icon.EYE, 20, "icon-muted"));
        toggleBtn.getStyleClass().add("login-toggle-btn");
        toggleBtn.setAccessibleText("Mostrar u ocultar la contraseña");
        Tooltip.install(toggleBtn, new Tooltip("Mostrar u ocultar la contraseña"));
        toggleBtn.setOnAction(e -> togglePassword(toggleBtn));

        // Stack password fields + toggle button in a single row
        StackPane pwStack = new StackPane(passwordField, passwordVisible, toggleBtn);
        StackPane.setAlignment(toggleBtn, Pos.CENTER_RIGHT);
        StackPane.setMargin(toggleBtn, new Insets(0, 6, 0, 0));
        pwStack.getStyleClass().add("login-password-stack");
        pwStack.setMaxWidth(Double.MAX_VALUE);

        // ── Login button ──────────────────────────────────────────────────────
        loginButton.getStyleClass().add("login-button");
        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.setDefaultButton(true);
        loginButton.setOnAction(e -> doSubmit());

        modeSwitchButton.getStyleClass().add("login-mode-switch");
        modeSwitchButton.setMaxWidth(Double.MAX_VALUE);
        modeSwitchButton.setOnAction(e -> setRegisterMode(!registerMode));

        forgotPasswordLink.setOnAction(e -> {
            forgotPasswordLink.setVisited(false);
            PasswordResetDialog.show(getScene() != null ? getScene().getWindow() : null,
                    context.getAuthRepository(), emailField.getText());
        });

        // ── Error label ───────────────────────────────────────────────────────
        errorLabel.getStyleClass().add("login-error");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        errorLabel.setWrapText(true);
        errorLabel.setMaxWidth(Double.MAX_VALUE);

        // ── Formulario, sobre papel ───────────────────────────────────────────
        formTitle.getStyleClass().add("login-title");
        VBox card = new VBox(14, formTitle, displayNameRow, row("Correo electrónico", emailField), familyNameRow,
                row("Contraseña", pwStack), serverRow, errorLabel, loginButton, modeSwitchButton,
                new VBox(4, forgotPasswordLink, serverLink));
        card.getStyleClass().add("login-card");
        card.setAlignment(Pos.CENTER_LEFT);
        card.setFillWidth(true);
        card.setMinWidth(400);
        card.setPrefWidth(420);

        HBox sheet = new HBox(28, board, card);
        sheet.setMaxWidth(980);
        sheet.setMinHeight(Region.USE_PREF_SIZE);
        content.getChildren().add(sheet);

        // ── Entry animation (FadeIn + slight scale-up) ────────────────────────
        if (MotionPreferences.isReducedMotion()) {
            card.setOpacity(1.0);
            card.setScaleX(1.0);
            card.setScaleY(1.0);
        } else {
            card.setOpacity(0);
            card.setScaleX(0.97);
            card.setScaleY(0.97);

            FadeTransition fade = new FadeTransition(Duration.millis(400), card);
            fade.setFromValue(0.0);
            fade.setToValue(1.0);

            ScaleTransition scale = new ScaleTransition(Duration.millis(300), card);
            scale.setFromX(0.97);
            scale.setFromY(0.97);
            scale.setToX(1.0);
            scale.setToY(1.0);
            scale.setInterpolator(Interpolator.EASE_OUT);

            new ParallelTransition(fade, scale).play();
        }
    }

    private static VBox row(String name, Node field) {
        Label label = new Label(name);
        label.getStyleClass().add("login-label");
        label.setLabelFor(field);
        return new VBox(5, label, field);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private void setRegisterMode(boolean enabled) {
        registerMode = enabled;
        formTitle.setText(enabled ? "Crear cuenta" : "Entrar");
        show(displayNameRow, enabled);
        show(familyNameRow, enabled);
        loginButton.setText(enabled ? "Crear cuenta" : "Iniciar sesión");
        modeSwitchButton.setText(enabled ? "Ya tengo cuenta" : "Crear cuenta");
        forgotPasswordLink.setVisible(!enabled);
        forgotPasswordLink.setManaged(!enabled);
        hideError();
        if (enabled) {
            displayNameField.requestFocus();
        } else {
            emailField.requestFocus();
        }
    }

    private void togglePassword(Button btn) {
        showingPassword = !showingPassword;
        if (showingPassword) {
            passwordVisible.setText(passwordField.getText());
            passwordField.setVisible(false);
            passwordField.setManaged(false);
            passwordVisible.setVisible(true);
            passwordVisible.setManaged(true);
            btn.setGraphic(Pizarra.icon(Pizarra.Icon.EYE_OFF, 20, "icon-muted"));
            passwordVisible.requestFocus();
            passwordVisible.positionCaret(passwordVisible.getText().length());
        } else {
            passwordField.setText(passwordVisible.getText());
            passwordVisible.setVisible(false);
            passwordVisible.setManaged(false);
            passwordField.setVisible(true);
            passwordField.setManaged(true);
            btn.setGraphic(Pizarra.icon(Pizarra.Icon.EYE, 20, "icon-muted"));
            passwordField.requestFocus();
            passwordField.positionCaret(passwordField.getText().length());
        }
    }

    private void doSubmit() {
        if (loginButton.isDisabled()) {
            return; // ya se está entrando: Intro en una casilla cambiaría el servidor con la respuesta de este en camino
        }
        String displayName = displayNameField.getText().trim();
        String email    = emailField.getText().trim();
        String familyName = familyNameField.getText().trim();
        String password = showingPassword ? passwordVisible.getText() : passwordField.getText();

        if (email.isBlank() || password.isBlank()) {
            showError("Por favor, introduce tu correo y contraseña.");
            return;
        }
        if (registerMode && (displayName.isBlank() || familyName.isBlank())) {
            showError("Completa tu nombre y el nombre de la familia.");
            return;
        }
        if (registerMode && password.length() < 12) {
            showError("La contraseña debe tener al menos 12 caracteres.");
            return;
        }
        AppSession.Entry entry = context.getSession().startEntry(); // antes de cambiar el servidor
        if (!ServerConfig.hasSystemOverride()) {
            try {
                ServerConfig.saveUserBaseUrl(serverUrlField.getText());
                serverUrlField.setText(ServerConfig.getBaseUrl());
            } catch (IllegalArgumentException ex) {
                show(serverRow, true); // si no, no se ve qué hay que corregir
                showError(UserText.error(ex));
                return;
            }
        }

        loginButton.setDisable(true);
        modeSwitchButton.setDisable(true);
        hideError();
        boolean createAccount = registerMode;

        Thread.ofVirtual().start(() -> {
            try {
                AppSession.Scope who = createAccount
                        ? context.getAuthRepository().register(entry, email, displayName, password, familyName)
                        : context.getAuthRepository().login(entry, email, password);
                context.getFamilyRepository().detectAndSaveRole(who);
                // El login no devuelve el avatar (AuthUserResponse no lo incluye), asi
                // que la barra lateral se quedaria con las iniciales hasta abrir el
                // perfil. fetchMe lo guarda en la sesion; si falla, se sigue entrando.
                try {
                    context.getUserRepository().fetchMe(who);
                } catch (Exception ignored) {
                    // Sin conexion al perfil: iniciales. No es motivo para fallar el login.
                }
                Platform.runLater(() -> {
                    if (context.getSession().isCurrent(who)) {
                        onLoginSuccess.run();
                    } else {
                        letRetry(UserText.SESSION_OVER);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> letRetry(errorMessage(ex, createAccount)));
            }
        });
    }

    private void letRetry(String message) {
        loginButton.setDisable(false);
        modeSwitchButton.setDisable(false);
        showError(message);
    }

    private String errorMessage(Exception ex, boolean createAccount) {
        if (ex instanceof ApiException apiEx) {
            if (apiEx.getHttpStatus() == 0 || apiEx.getHttpStatus() == 429) {
                return UserText.error(ex);
            }
            if (apiEx.getHttpStatus() == 409) {
                return "Ese correo ya está registrado.";
            }
            if (apiEx.getHttpStatus() == 400 && createAccount) {
                return "Revisa los datos de la cuenta.";
            }
        }
        return createAccount
                ? "No se pudo crear la cuenta."
                : "No se pudo iniciar sesión. Verifica tus datos.";
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
