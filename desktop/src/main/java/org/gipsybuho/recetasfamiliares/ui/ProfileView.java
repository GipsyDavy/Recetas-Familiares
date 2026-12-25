package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.transform.Shear;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.core.FamilyRole;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.File;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Vista de perfil (UX-5), accesible a todos los roles: avatar, nombre editable,
 * email, familia con rol y stats familiares con fallback local.
 */
public class ProfileView extends ScrollPane {

    private static final int AVATAR_SIZE = 104;
    private static final int FAMILY_AVATAR_SIZE = 48;

    private final AppContext context;
    private final Stage stage;
    private final Runnable onUserInfoChanged;
    private final java.util.function.Consumer<String> onStatus;
    private final Runnable onAccountDeleted;

    private final StackPane avatarSlot = new StackPane();
    private final Label nameLabel = new Label();
    private final Label emailLabel = new Label();
    private final Label familyLabel = new Label();
    private final Label roleBadge = new Label();
    private final FlowPane statsSection = new FlowPane(12, 10);
    private final VBox rankingSection = new VBox(4);
    private final Label verificationLabel = new Label();
    private final FlowPane verificationActions = new FlowPane(10, 10);
    private final StackPane familyAvatarSlot = new StackPane();
    private final Button changeFamilyPhotoBtn = new Button("Cambiar imagen del grupo");
    // Solo FX thread: invalida cargas antiguas del avatar de familia
    private int familyAvatarLoadGeneration = 0;
    // Solo se toca en FX thread: invalida cargas de avatar antiguas que lleguen tarde
    private int avatarLoadGeneration = 0;
    private boolean closed = false;

    public ProfileView(AppContext context, Stage stage, Runnable onUserInfoChanged,
                       java.util.function.Consumer<String> onStatus, Runnable onAccountDeleted) {
        this.context = context;
        this.stage = stage;
        AppSession.Scope mine = context.getSession().scope();
        this.onUserInfoChanged = () -> { // lo que acaba tras salir no cambia ni cuenta nada a la persona siguiente
            if (context.getSession().isCurrent(mine)) {
                onUserInfoChanged.run();
            }
        };
        this.onStatus = text -> { // que la sesión ha caducado sí se cuenta, mientras se siga viendo esta ventana
            if (!closed && (context.getSession().isCurrent(mine) || !context.getSession().isLoggedIn())) {
                onStatus.accept(text);
            }
        };
        this.onAccountDeleted = onAccountDeleted;
        build();
    }

    /** Se ha salido o se ha cambiado de familia: lo que acabe después ya no se cuenta. */
    public void shutdown() {
        closed = true;
    }

    private void build() {
        setFitToWidth(true);
        setFitToHeight(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("paper-scroll");

        VBox page = new VBox(32, buildIdentity(), buildFamily(), buildRanking(), buildAccount());
        page.setPadding(new Insets(28, 34, 34, 34));
        page.getStyleClass().add("recipe-paper");
        page.setMinHeight(Region.USE_PREF_SIZE); // que ruede, y no que encoja los textos
        setContent(page);
    }

    private HBox buildIdentity() {
        fix(avatarSlot, AVATAR_SIZE);
        nameLabel.getStyleClass().add("profile-name");
        nameLabel.setWrapText(true);
        nameLabel.setMinHeight(Region.USE_PREF_SIZE);
        HBox nameRow = new HBox(4, nameLabel, Pizarra.iconButton(Pizarra.Icon.EDIT, "Cambiar el nombre", this::editDisplayName));
        nameRow.setAlignment(Pos.CENTER_LEFT);
        emailLabel.getStyleClass().add("recipe-meta");

        Button changePhotoBtn = new Button("Cambiar la foto");
        changePhotoBtn.getStyleClass().add("text-button");
        changePhotoBtn.setOnAction(e -> chooseAndUploadAvatar());
        VBox.setMargin(changePhotoBtn, new Insets(4, 0, 0, -10)); // su texto, a plomo con el nombre

        VBox text = new VBox(nameRow, emailLabel, changePhotoBtn);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(22, avatarSlot, text);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private VBox buildFamily() {
        fix(familyAvatarSlot, FAMILY_AVATAR_SIZE);
        familyLabel.getStyleClass().add("recipe-cell-title");
        familyLabel.setWrapText(true);
        roleBadge.getStyleClass().add("recipe-meta");
        VBox familyDetails = new VBox(familyLabel, roleBadge);
        familyDetails.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(familyDetails, Priority.ALWAYS);

        changeFamilyPhotoBtn.getStyleClass().add("text-button");
        changeFamilyPhotoBtn.setMinWidth(Region.USE_PREF_SIZE);
        changeFamilyPhotoBtn.setOnAction(e -> chooseAndUploadFamilyAvatar());
        showRole();

        HBox familyRow = new HBox(14, familyAvatarSlot, familyDetails, changeFamilyPhotoBtn);
        familyRow.setAlignment(Pos.CENTER_LEFT);
        return new VBox(14, RecipeDetailView.sectionHead("Tu familia", null), familyRow, statsSection);
    }

    private Node buildRanking() {
        Label title = new Label("Ranking de recetas");
        title.getStyleClass().add("board-dish");
        title.getTransforms().add(new Shear(-0.18, 0, 0, 26)); // Vollkorn va sin su cursiva: se inclina, como en «Hoy»
        VBox writing = new VBox(12, title, rankingSection);
        writing.setPadding(new Insets(20, 26, 22, 28));
        return Pizarra.framedBoard(writing);
    }

    private VBox buildAccount() {
        verificationLabel.getStyleClass().add("settings-muted");
        verificationLabel.setWrapText(true);

        Button sendVerificationBtn = new Button("Enviar correo de verificación");
        sendVerificationBtn.getStyleClass().add("action-button-secondary");
        sendVerificationBtn.setOnAction(e -> requestEmailVerification(sendVerificationBtn));

        Button haveCodeBtn = new Button("Ya tengo el código");
        haveCodeBtn.getStyleClass().add("action-button-secondary");
        haveCodeBtn.setOnAction(e -> confirmEmailVerification());

        verificationActions.getChildren().setAll(sendVerificationBtn, haveCodeBtn);
        verificationActions.setVisible(false);
        verificationActions.setManaged(false);

        Label dangerLabel = new Label("Eliminar tu cuenta borra tu acceso y anonimiza tus datos personales. "
                + "Esta acción no se puede deshacer.");
        dangerLabel.getStyleClass().add("settings-muted");
        dangerLabel.setWrapText(true);

        Button deleteAccountBtn = new Button("Eliminar cuenta");
        deleteAccountBtn.getStyleClass().add("danger-button");
        deleteAccountBtn.setOnAction(e -> confirmDeleteAccount());

        VBox account = new VBox(10, RecipeDetailView.sectionHead("Tu cuenta", null),
                verificationLabel, verificationActions, dangerLabel, deleteAccountBtn);
        VBox.setMargin(dangerLabel, new Insets(14, 0, 0, 0));
        return account;
    }

    private static void fix(Region slot, double size) {
        slot.setMinSize(size, size);
        slot.setPrefSize(size, size);
        slot.setMaxSize(size, size);
    }

    // ── Data ──────────────────────────────────────────────────────────────────

    /** Solo quien administra la familia puede cambiar su foto. */
    public void showRole() {
        boolean isAdmin = context.getSession().isAdmin();
        changeFamilyPhotoBtn.setVisible(isAdmin);
        changeFamilyPhotoBtn.setManaged(isAdmin);
        updateRoleBadge(null);
    }

    public void refresh() {
        String displayName = context.getSession().getDisplayName();
        String cleanName = displayName != null ? displayName.trim() : "";
        nameLabel.setText(cleanName.isBlank() ? "Sin nombre" : cleanName);
        emailLabel.setText(context.getSession().getEmail() != null ? context.getSession().getEmail() : "");
        renderAvatar(cleanName);

        updateRoleBadge(null);
        familyLabel.setText("Cargando…");
        loadFamilyInfo();
        loadVerificationState();
    }

    /** Consulta /users/me para saber si el correo esta verificado (CRIT-2). */
    private void loadVerificationState() {
        verificationLabel.setText("Comprobando tu correo…");
        verificationActions.setVisible(false);
        verificationActions.setManaged(false);
        AppSession.Scope scope = context.getSession().scope();
        Thread.ofVirtual().start(() -> {
            try {
                var me = context.getUserRepository().fetchMe(scope);
                Platform.runLater(() -> {
                    if (me.emailVerified()) {
                        verificationLabel.setText("Tu correo está verificado: podrás recuperar la cuenta si olvidas la contraseña.");
                    } else {
                        verificationLabel.setText("Tu correo aún no está verificado. "
                                + "Verifícalo para poder recuperar tu cuenta si olvidas la contraseña.");
                        verificationActions.setVisible(true);
                        verificationActions.setManaged(true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() ->
                        verificationLabel.setText("Sin conexión no se puede saber si tu correo está verificado."));
            }
        });
    }

    private void renderAvatar(String displayName) {
        String avatarUrl = context.getSession().getAvatarUrl();
        int generation = ++avatarLoadGeneration;
        if (avatarUrl == null || avatarUrl.isBlank()) {
            avatarSlot.getChildren().setAll(initialsNode(displayName));
            return;
        }
        // Carga autenticada en segundo plano: /uploads/** requiere JWT (SEC-3)
        avatarSlot.getChildren().setAll(initialsNode(displayName));
        Thread.ofVirtual().start(() -> {
            try {
                byte[] bytes = context.getApiClient().fetchImage(avatarUrl);
                Image image = new Image(new java.io.ByteArrayInputStream(bytes),
                        AVATAR_SIZE, AVATAR_SIZE, true, true);
                Platform.runLater(() -> {
                    if (generation != avatarLoadGeneration) return; // llegó tarde: hay carga más nueva
                    ImageView imageView = new ImageView(image);
                    imageView.setFitWidth(AVATAR_SIZE);
                    imageView.setFitHeight(AVATAR_SIZE);
                    imageView.setPreserveRatio(false);
                    StackPane pane = new StackPane(imageView);
                    pane.setPrefSize(AVATAR_SIZE, AVATAR_SIZE);
                    pane.setClip(new Circle(AVATAR_SIZE / 2.0, AVATAR_SIZE / 2.0, AVATAR_SIZE / 2.0));
                    avatarSlot.getChildren().setAll(pane);
                });
            } catch (Exception ignored) {
                // Sin avatar remoto: quedan las iniciales
            }
        });
    }

    private Node initialsNode(String displayName) {
        return displayName != null && !displayName.isBlank()
                ? chalkCircle(new Label(initials(displayName)), AVATAR_SIZE, "profile-initials")
                : chalkCircle(Pizarra.icon(Pizarra.Icon.PERSON, 54), AVATAR_SIZE, null);
    }

    /** Sin foto: un redondel de pizarra, con las iniciales en tiza. */
    private static StackPane chalkCircle(Node inside, double size, String textClass) {
        if (textClass != null) inside.getStyleClass().add(textClass);
        StackPane circle = new StackPane(inside);
        circle.getStyleClass().add("profile-slate");
        fix(circle, size);
        return circle;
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

    /** Badge de rol: usa el rol de la API si llega; si no, el de la sesión. */
    private void updateRoleBadge(String apiRole) {
        FamilyRole role = context.getSession().getFamilyRole();
        if (apiRole != null && !apiRole.isBlank()) {
            try {
                role = FamilyRole.valueOf(apiRole.toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // Rol desconocido de la API: se conserva el de sesión
            }
        }
        roleBadge.setText(role != null ? role.displayName() : "");
        boolean hasRole = role != null;
        roleBadge.setVisible(hasRole);
        roleBadge.setManaged(hasRole);
        roleBadge.setAccessibleText(hasRole ? "Rol familiar: " + role.displayName() : null);
    }

    /**
     * Carga familia, rol y stats de forma consistente: la familia elegida
     * (la de sesión o, si no coincide, la primera) aporta nombre, rol e id
     * para stats, evitando mezclar fuentes cuando la sesión está incompleta.
     */
    private void loadFamilyInfo() {
        Thread.ofVirtual().start(() -> {
            try {
                FamilyDtos.FamilyResponse[] families = context.getFamilyRepository().loadMyFamilies();
                String sessionFamilyId = context.getSession().getFamilyId();
                FamilyDtos.FamilyResponse match = null;
                for (FamilyDtos.FamilyResponse family : families) {
                    if (family.id() != null && family.id().equals(sessionFamilyId)) {
                        match = family;
                        break;
                    }
                }
                if (match == null && families.length > 0) match = families[0];
                FamilyDtos.FamilyResponse selected = match;
                Platform.runLater(() -> {
                    if (selected == null) {
                        familyLabel.setText("Sin familia");
                        statsSection.getChildren().clear();
                        rankingSection.getChildren().clear();
                        return;
                    }
                    familyLabel.setText(selected.name() != null ? selected.name() : "Sin nombre");
                    updateRoleBadge(selected.role());
                    renderFamilyAvatar(selected.name(), selected.avatarUrl());
                    loadFamilyStats(selected.id());
                    loadRecipeRanking(selected.id());
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    familyLabel.setText("Familia no disponible sin conexión");
                    loadFamilyStats(context.getSession().getFamilyId());
                    loadRecipeRanking(context.getSession().getFamilyId());
                });
            }
        });
    }

    /** Imagen del grupo familiar (punto 15 del roadmap); fallback a inicial del nombre. */
    private void renderFamilyAvatar(String familyName, String avatarUrl) {
        int generation = ++familyAvatarLoadGeneration;
        StackPane fallback = familyName != null && !familyName.isBlank()
                ? chalkCircle(new Label(String.valueOf(Character.toUpperCase(familyName.charAt(0)))), FAMILY_AVATAR_SIZE, "profile-initial")
                : chalkCircle(Pizarra.icon(Pizarra.Icon.PERSON, 26), FAMILY_AVATAR_SIZE, null);
        familyAvatarSlot.getChildren().setAll(fallback);
        if (avatarUrl == null || avatarUrl.isBlank()) return;
        // Carga autenticada en segundo plano: /uploads/** requiere JWT (SEC-3)
        Thread.ofVirtual().start(() -> {
            try {
                byte[] bytes = context.getApiClient().fetchImage(avatarUrl);
                Image image = new Image(new java.io.ByteArrayInputStream(bytes),
                        FAMILY_AVATAR_SIZE, FAMILY_AVATAR_SIZE, true, true);
                Platform.runLater(() -> {
                    if (generation != familyAvatarLoadGeneration) return;
                    ImageView imageView = new ImageView(image);
                    imageView.setFitWidth(FAMILY_AVATAR_SIZE);
                    imageView.setFitHeight(FAMILY_AVATAR_SIZE);
                    imageView.setPreserveRatio(false);
                    StackPane pane = new StackPane(imageView);
                    pane.setMinSize(FAMILY_AVATAR_SIZE, FAMILY_AVATAR_SIZE);
                    pane.setPrefSize(FAMILY_AVATAR_SIZE, FAMILY_AVATAR_SIZE);
                    pane.setMaxSize(FAMILY_AVATAR_SIZE, FAMILY_AVATAR_SIZE);
                    double radius = FAMILY_AVATAR_SIZE / 2.0;
                    pane.setClip(new Circle(radius, radius, radius));
                    familyAvatarSlot.getChildren().setAll(pane);
                });
            } catch (Exception ignored) {
                // Queda la inicial del nombre
            }
        });
    }

    private void chooseAndUploadFamilyAvatar() {
        AppSession.Scope scope = context.getSession().scope(); // con el diálogo abierto puede cambiar
        if (scope.familyId() == null) {
            if (!context.getSession().isLoggedIn()) onStatus.accept(UserText.SESSION_OVER);
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar imagen del grupo familiar");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Imágenes (JPG, PNG, WebP)", "*.jpg", "*.jpeg", "*.png", "*.webp"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        if (file.length() > 8L * 1024 * 1024) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "El tamaño máximo permitido es 8 MB.");
            alert.setTitle("Archivo demasiado grande");
            alert.setHeaderText(null);
            DialogStyler.apply(alert);
            alert.showAndWait();
            return;
        }
        changeFamilyPhotoBtn.setDisable(true);
        Thread.ofVirtual().start(() -> {
            try {
                var updated = context.getFamilyRepository().uploadAvatar(scope, file);
                Platform.runLater(() -> {
                    changeFamilyPhotoBtn.setDisable(false);
                    renderFamilyAvatar(updated.name(), updated.avatarUrl());
                    onStatus.accept("Imagen del grupo actualizada");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    changeFamilyPhotoBtn.setDisable(false);
                    onStatus.accept("No se ha podido subir la imagen del grupo. " + UserText.imageError(ex));
                });
            }
        });
    }

    private void loadFamilyStats(String familyId) {
        statsSection.getChildren().clear();
        if (familyId == null) {
            renderLocalStats();
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                var stats = context.getFamilyRepository().loadStats(familyId);
                Platform.runLater(() -> renderStats(stats));
            } catch (Exception ex) {
                Platform.runLater(this::renderLocalStats);
            }
        });
    }

    private void renderStats(FamilyDtos.FamilyStatsResponse stats) {
        statsSection.getChildren().clear();
        if (stats == null) return;
        statsSection.getChildren().addAll(
                Pizarra.factTag(UserText.count((int) stats.totalRecipes(), "receta", "recetas")),
                Pizarra.factTag(UserText.count((int) stats.totalMembers(), "miembro", "miembros")),
                Pizarra.factTag(stats.totalStockItems() + " en la despensa"));
        addLastChange(stats.lastActivityAt());
    }

    private void addLastChange(String instant) {
        String day = UserText.day(instant, ZonedDateTime.now());
        if (day != null) statsSection.getChildren().add(Pizarra.factTag("Último cambio: " + day));
    }

    /** Fallback local mínimo cuando /stats falla (mismo criterio que DashboardView). */
    private void renderLocalStats() {
        statsSection.getChildren().clear();
        List<RecipeDtos.RecipeDto> cachedRecipes = context.getRecipeRepository().getCache().getItems()
                .stream()
                .filter(recipe -> !recipe.deleted())
                .toList();
        if (cachedRecipes.isEmpty()) return;
        statsSection.getChildren().add(Pizarra.factTag(UserText.count(cachedRecipes.size(), "receta", "recetas")));
        addLastChange(cachedRecipes.stream().map(RecipeDtos.RecipeDto::updatedAt).filter(Objects::nonNull)
                .max(String::compareTo).orElse(null));
    }

    private void loadRecipeRanking(String familyId) {
        rankingSection.getChildren().clear();
        if (familyId == null || familyId.isBlank()) return;
        rankingSection.getChildren().add(boardLine("Cargando…"));
        Thread.ofVirtual().start(() -> {
            try {
                var ranking = context.getFamilyRepository().loadRecipeRanking(familyId);
                Platform.runLater(() -> renderRecipeRanking(ranking));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    rankingSection.getChildren().clear();
                    rankingSection.getChildren().add(boardLine("Sin conexión no se puede ver."));
                });
            }
        });
    }

    private void renderRecipeRanking(FamilyDtos.UserRecipeRankingResponse[] ranking) {
        rankingSection.getChildren().clear();
        if (ranking == null || ranking.length == 0) {
            rankingSection.getChildren().add(boardLine("Aún no hay recetas que contar."));
            return;
        }
        int limit = Math.min(ranking.length, 10);
        for (int i = 0; i < limit; i++) {
            rankingSection.getChildren().add(rankingRow(ranking[i]));
        }
    }

    private HBox rankingRow(FamilyDtos.UserRecipeRankingResponse item) {
        Label rank = new Label(String.valueOf(item.rank()));
        rank.getStyleClass().add("board-dish");
        if (item.rank() == 1) rank.getStyleClass().add("board-now");
        rank.setMinWidth(30);

        Label name = new Label(item.displayName() != null ? item.displayName() : "Sin nombre");
        name.getStyleClass().add("board-day");
        name.setWrapText(true);
        Label meta = boardLine(UserText.count((int) item.recipesCreated(), "receta", "recetas") + " · "
                + UserText.count((int) item.ratingsReceived(), "valoración", "valoraciones")
                + " · " + averageText(item.averageStars()));
        VBox text = new VBox(-2, name, meta);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label score = new Label(item.score() + " puntos");
        score.getStyleClass().add("board-label");
        score.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(10, rank, text, score);
        row.setPadding(new Insets(4, 0, 4, 0));
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private Label boardLine(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("board-muted");
        label.setWrapText(true);
        return label;
    }

    private String averageText(Double averageStars) {
        if (averageStars == null) return "sin media";
        return "media " + String.format(Locale.getDefault(), "%.1f", averageStars);
    }

    // ── Acciones ──────────────────────────────────────────────────────────────

    private void chooseAndUploadAvatar() {
        AppSession.Scope scope = context.getSession().scope();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar foto de perfil");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Imágenes (JPG, PNG, WebP)", "*.jpg", "*.jpeg", "*.png", "*.webp"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        // Allowlist en cliente: el filtro del chooser es orientativo; la validación real vive en backend
        String lowerName = file.getName().toLowerCase();
        if (!(lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png") || lowerName.endsWith(".webp"))) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Formato no permitido. Usa JPG, PNG o WebP.");
            alert.setTitle("Formato no válido");
            alert.setHeaderText(null);
            DialogStyler.apply(alert);
            alert.showAndWait();
            return;
        }
        if (file.length() > 8L * 1024 * 1024) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "El tamaño máximo permitido es 8 MB.");
            alert.setTitle("Archivo demasiado grande");
            alert.setHeaderText(null);
            DialogStyler.apply(alert);
            alert.showAndWait();
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                context.getUserRepository().uploadAvatar(scope, file);
                Platform.runLater(() -> {
                    if (!context.getSession().isCurrent(scope)) return;
                    refresh();
                    onUserInfoChanged.run();
                    onStatus.accept("Foto de perfil actualizada");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> onStatus.accept("No se ha podido subir la foto. " + UserText.imageError(ex)));
            }
        });
    }

    private void requestEmailVerification(Button trigger) {
        String email = context.getSession().getEmail();
        if (email == null || email.isBlank()) {
            onStatus.accept("No hay correo en la sesión.");
            return;
        }
        trigger.setDisable(true);
        Thread.ofVirtual().start(() -> {
            try {
                context.getAuthRepository().requestEmailVerification(email);
                Platform.runLater(() -> {
                    trigger.setDisable(false);
                    onStatus.accept("Correo de verificación enviado. Revisa tu bandeja de entrada.");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    trigger.setDisable(false);
                    onStatus.accept("No se pudo enviar el correo de verificación.");
                });
            }
        });
    }

    private void confirmEmailVerification() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Verificar correo");
        dialog.setHeaderText(null);
        dialog.setContentText("Código del correo:");
        DialogStyler.apply(dialog);
        dialog.showAndWait().ifPresent(token -> {
            if (token.isBlank()) return;
            Thread.ofVirtual().start(() -> {
                try {
                    context.getAuthRepository().confirmEmailVerification(token);
                    Platform.runLater(() -> {
                        onStatus.accept("Correo verificado correctamente.");
                        loadVerificationState();
                    });
                } catch (Exception ex) {
                    Platform.runLater(() ->
                            onStatus.accept("El código no es válido o ha caducado."));
                }
            });
        });
    }

    private void confirmDeleteAccount() {
        AppSession.Scope scope = context.getSession().scope();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Eliminar cuenta");
        dialog.initOwner(stage);

        Label warning = new Label("Vas a eliminar tu cuenta de forma permanente. "
                + "Perderás el acceso y tus datos personales se anonimizarán. "
                + "Escribe tu contraseña para confirmar.");
        warning.setWrapText(true);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Contraseña actual");

        VBox content = new VBox(12, warning, passwordField);
        content.setPrefWidth(380);
        dialog.getDialogPane().setContent(content);

        ButtonType deleteType = new ButtonType("Eliminar cuenta", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(deleteType, ButtonType.CANCEL);
        DialogStyler.apply(dialog);
        Button deleteBtn = (Button) dialog.getDialogPane().lookupButton(deleteType);
        deleteBtn.getStyleClass().add("danger-button");
        deleteBtn.disableProperty().bind(passwordField.textProperty().isEmpty());

        dialog.showAndWait().ifPresent(result -> {
            if (result != deleteType) return;
            String password = passwordField.getText();
            Thread.ofVirtual().start(() -> {
                try {
                    context.getAuthRepository().deleteAccount(scope, password);
                    Platform.runLater(onAccountDeleted);
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        String message = (ex instanceof org.gipsybuho.recetasfamiliares.api.ApiException apiEx
                                && apiEx.getHttpStatus() == 403)
                                ? "Contraseña incorrecta."
                                : "No se pudo eliminar la cuenta.";
                        onStatus.accept(message);
                    });
                }
            });
        });
    }

    private void editDisplayName() {
        AppSession.Scope scope = context.getSession().scope();
        String current = context.getSession().getDisplayName();
        TextInputDialog dialog = new TextInputDialog(current != null ? current : "");
        dialog.setTitle("Editar nombre");
        dialog.setHeaderText(null);
        dialog.setContentText("Nombre:");
        DialogStyler.apply(dialog);
        dialog.showAndWait().ifPresent(newName -> {
            if (newName.isBlank()) return;
            Thread.ofVirtual().start(() -> {
                try {
                    context.getUserRepository().updateDisplayName(scope, newName.trim());
                    Platform.runLater(() -> {
                        if (!context.getSession().isCurrent(scope)) return;
                        refresh();
                        onUserInfoChanged.run();
                        onStatus.accept("Nombre actualizado");
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> onStatus.accept("No se ha podido cambiar el nombre. " + UserText.error(ex)));
                }
            });
        });
    }
}
