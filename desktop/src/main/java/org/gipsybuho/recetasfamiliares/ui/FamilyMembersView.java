package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.transform.Shear;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.core.FamilyRole;
import org.gipsybuho.recetasfamiliares.ui.Pizarra.Icon;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** La familia: quiénes son, a la izquierda; a la derecha, la ficha de la persona elegida o la pizarra de la familia. */
public class FamilyMembersView extends HBox {

    private final AppContext context;
    private final Label statusLabel = new Label();
    private final Label familyLabel = new Label("Nuestra familia");
    private final Label roleLabel = new Label();
    private final Label onlineLabel = new Label();
    private final Label presenceLabel = new Label();
    private final ListView<MemberRow> listView = new ListView<>();
    private final StackPane sidePane = new StackPane();
    private final Button boardBtn = new Button("Familia");
    private final Button addBtn = Pizarra.iconButton(Icon.PLUS, "Añadir miembro", this::onAddMember);
    private final Button editBtn = new Button("Editar sus datos");
    private final Button changeRoleBtn = new Button("Cambiar rol");
    private final Button removeBtn = new Button("Expulsar");
    private final Button createFamilyBtn = new Button("Crear otra familia");
    private final Node board;
    private final Runnable onFamiliesChanged;
    private final Consumer<String> onMessageMember;

    /** La cuenta y la familia de esta pantalla. No cambian: al cambiar de familia o de cuenta se crea otra. */
    private final AppSession.Scope scope;
    private boolean replacingItems;

    public FamilyMembersView(AppContext context, Runnable onFamiliesChanged, Consumer<String> onMessageMember) {
        this.context = context;
        this.scope = context.getSession().scope();
        this.onFamiliesChanged = onFamiliesChanged;
        this.onMessageMember = onMessageMember;
        this.board = buildBoard();
        build();
        context.getChatRepository().setPresenceListener(online ->
                Platform.runLater(() -> applyPresence(online)));
        refresh();
    }

    private void build() {
        getStyleClass().add("stock-view");

        Label header = new Label("Miembros");
        header.getStyleClass().add("book-title");
        header.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.getStyleClass().add("text-button");
        boardBtn.setMinWidth(Region.USE_PREF_SIZE);
        boardBtn.setAccessibleText("Volver a la pizarra de la familia");
        boardBtn.setOnAction(e -> listView.getSelectionModel().clearSelection());
        Button refreshBtn = Pizarra.iconButton(Icon.REFRESH, "Actualizar los miembros", this::refresh);
        addBtn.getStyleClass().add("icon-button-primary");
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox head = new HBox(2, header, space, boardBtn, refreshBtn, addBtn);
        head.setAlignment(Pos.CENTER_LEFT);

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setWrapText(true);

        listView.getStyleClass().add("recipe-list");
        listView.setPlaceholder(new Label());
        listView.setCellFactory(lv -> new MemberCell());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, old, member) -> {
            if (!replacingItems) show(member);
        });
        VBox.setVgrow(listView, Priority.ALWAYS);
        VBox.setMargin(listView, new Insets(0, -8, 0, -8)); // las fichas llevan dentro el hueco de su sombra

        createFamilyBtn.getStyleClass().add("text-button");
        createFamilyBtn.setOnAction(e -> onCreateFamily());
        createFamilyBtn.setTooltip(new Tooltip("Crear una nueva familia; serás su propietario"));

        VBox column = new VBox(14, head, statusLabel, listView, createFamilyBtn);
        column.getStyleClass().add("book-column");
        column.setPadding(new Insets(24, 22, 16, 22));
        column.minWidthProperty().bind(widthProperty().multiply(0.4).map(w -> Math.clamp(w.doubleValue(), 362, 452)));
        column.maxWidthProperty().bind(column.minWidthProperty());

        editBtn.getStyleClass().add("action-button-secondary");
        editBtn.setTooltip(new Tooltip("Editar sus datos o su contraseña"));
        editBtn.setOnAction(e -> onEditMember());
        changeRoleBtn.getStyleClass().add("action-button-secondary");
        changeRoleBtn.setOnAction(e -> onChangeRole());
        removeBtn.getStyleClass().add("action-button-danger");
        removeBtn.setTooltip(new Tooltip("Dejará de ver esta familia"));
        removeBtn.setOnAction(e -> onRemoveMember());

        HBox.setHgrow(sidePane, Priority.ALWAYS);
        sidePane.setMinWidth(0);
        getChildren().addAll(column, sidePane);
        showRole();
    }

    // ── A la derecha ──────────────────────────────────────────────────────────

    private Node buildBoard() {
        familyLabel.getStyleClass().add("board-title");
        familyLabel.setWrapText(true);
        familyLabel.setMinHeight(Region.USE_PREF_SIZE);
        familyLabel.getTransforms().add(new Shear(-0.18, 0, 0, 40)); // Vollkorn va sin su cursiva
        roleLabel.getStyleClass().add("board-muted");
        Label now = new Label("En línea ahora");
        now.getStyleClass().add("board-label");
        VBox.setMargin(now, new Insets(18, 0, 2, 0));
        onlineLabel.getStyleClass().add("board-dish");
        onlineLabel.setWrapText(true);
        onlineLabel.setMinHeight(Region.USE_PREF_SIZE);
        VBox writing = new VBox(4, familyLabel, roleLabel, now, onlineLabel);
        writing.setPadding(new Insets(24, 32, 30, 32));
        VBox page = new VBox(Pizarra.framedBoard(writing));
        page.setPadding(new Insets(24, 28, 28, 28));
        return page;
    }

    /** La ficha de {@code member} o, sin nadie elegido, la pizarra. */
    private void show(MemberRow member) {
        boardBtn.setVisible(member != null);
        updateButtonStates(member);
        if (member == null) {
            sidePane.getChildren().setAll(board);
            return;
        }
        Label name = new Label(member.getDisplayName());
        name.getStyleClass().add("profile-name");
        name.setWrapText(true);
        name.setMinHeight(Region.USE_PREF_SIZE);
        Label role = new Label(member.getRoleLabel());
        role.getStyleClass().add("profile-role-badge");
        role.setMinWidth(Region.USE_PREF_SIZE);
        presenceLabel.getStyleClass().setAll("label", "recipe-meta");
        showPresence(member);
        FlowPane facts = new FlowPane(12, 4, role, presenceLabel);
        facts.setAlignment(Pos.CENTER_LEFT);
        Label email = new Label(member.getEmail());
        email.getStyleClass().add("recipe-meta");
        VBox.setMargin(email, new Insets(6, 0, 0, 0));
        VBox who = new VBox(2, name, facts, email);
        who.setAlignment(Pos.CENTER_LEFT);
        who.setMinWidth(0);
        HBox.setHgrow(who, Priority.ALWAYS);
        HBox head = new HBox(22, Pizarra.face(member.getDisplayName(), 104), who);
        head.setAlignment(Pos.CENTER_LEFT);

        VBox page = new VBox(24, head);
        if (!member.isSelf()) {
            Button message = new Button("Enviar mensaje", Pizarra.icon(Icon.CHATS, 20));
            message.getStyleClass().add("action-button-primary");
            message.setAccessibleText("Enviar mensaje privado a " + member.getDisplayName());
            message.setOnAction(e -> onMessageMember.accept(member.getUserId()));
            page.getChildren().add(message);
        }
        if (canManage(member)) {
            FlowPane actions = new FlowPane(10, 10, editBtn, changeRoleBtn, removeBtn);
            page.getChildren().add(new VBox(6,
                    RecipeDetailView.sectionHead("Gestionar", new Label("Solo administradores")), actions));
        }
        page.getStyleClass().add("recipe-paper");
        page.setPadding(new Insets(28, 34, 28, 34));
        ScrollPane paper = new ScrollPane(page);
        paper.setFitToWidth(true);
        paper.setFitToHeight(true);
        paper.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        paper.getStyleClass().add("paper-scroll");
        sidePane.getChildren().setAll(paper);
    }

    private void showPresence(MemberRow member) {
        presenceLabel.setText(member.isOnline() ? "En línea" : "Desconectado");
        presenceLabel.setGraphic(presenceDot(member));
    }

    private static Circle presenceDot(MemberRow member) {
        Circle dot = new Circle(5);
        dot.setFill(null); // hasta que llegan los estilos; si no, asoma un instante en negro
        dot.getStyleClass().add(member.isOnline() ? "presence-dot-online" : "presence-dot-offline");
        return dot;
    }

    /** Solo quien administra la familia puede gestionarla. Se llama también cuando cambia el rol. */
    public void showRole() {
        boolean isAdmin = context.getSession().isAdmin();
        for (Button button : List.of(addBtn, createFamilyBtn)) {
            button.setVisible(isAdmin);
            button.setManaged(isAdmin);
        }
        FamilyRole role = context.getSession().getFamilyRole();
        roleLabel.setText(role != null ? "Tu rol: " + role.displayName() : "");
        show(selected());
    }

    private MemberRow selected() {
        return listView.getSelectionModel().getSelectedItem();
    }

    // ── Datos ─────────────────────────────────────────────────────────────────

    public void refresh() {
        refresh("");
    }

    /** Por qué no se puede pedir nada, o null si se puede. */
    private String obstacle() {
        if (!context.getSession().isCurrent(scope)) return UserText.SESSION_OVER;
        return scope.familyId() == null || scope.familyId().isBlank() ? "Sin sesión de familia activa." : null;
    }

    /** {@code done} es lo que se acaba de hacer: se deja a la vista junto al recuento. */
    private void refresh(String done) {
        statusLabel.setText("Cargando miembros...");
        String obstacle = obstacle();
        if (obstacle != null) {
            showMembers(List.of());
            Platform.runLater(() -> statusLabel.setText(obstacle));
            return;
        }
        String familyId = scope.familyId();
        Thread.ofVirtual().start(() -> {
            try {
                FamilyDtos.FamilyResponse[] families = context.getFamilyRepository().loadMyFamilies();
                FamilyDtos.FamilyMemberResponse[] members = context.getFamilyRepository().loadMembers(familyId);
                Platform.runLater(() -> {
                    if (!context.getSession().isCurrent(scope)) {
                        statusLabel.setText(UserText.SESSION_OVER);
                        return;
                    }
                    familyLabel.setText(Arrays.stream(families)
                            .filter(family -> familyId.equals(family.id()) && family.name() != null)
                            .map(FamilyDtos.FamilyResponse::name)
                            .findFirst().orElse("Nuestra familia"));
                    String myEmail = context.getSession().getEmail();
                    showMembers(Arrays.stream(members)
                            .map(m -> new MemberRow(m.userId(), m.displayName(), m.email(), m.role(),
                                    myEmail != null && myEmail.equalsIgnoreCase(m.email())))
                            .toList());
                    showRole();
                    statusLabel.setText((done.isEmpty() ? "" : done + "  ·  ") + UserText.count(members.length, "miembro", "miembros"));
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    showMembers(List.of());
                    statusLabel.setText("No se han podido cargar los miembros. "
                            + UserText.error(ex, context.getSession().isCurrent(scope)));
                });
                return;
            }
            try {
                FamilyDtos.PresenceResponse presence = context.getFamilyRepository().loadPresence(familyId);
                Platform.runLater(() -> applyPresence(new HashSet<>(presence.onlineUserIds())));
            } catch (Exception ignored) {
                // Quién está en línea es secundario: la lista ya se ve.
            }
        });
    }

    /** Cambia la lista sin perder a quien estuviera elegido, si sigue en ella. */
    private void showMembers(List<MemberRow> members) {
        String chosen = selected() == null ? null : selected().getUserId();
        replacingItems = true;
        listView.getSelectionModel().clearSelection();
        listView.getItems().setAll(members);
        members.stream().filter(m -> m.getUserId().equals(chosen)).findFirst()
                .ifPresent(listView.getSelectionModel()::select);
        replacingItems = false;
        applyPresence(context.getChatRepository().lastOnlineUserIds());
        show(selected());
    }

    /** Aplica un snapshot de presencia a las filas ya cargadas. Llamado en el hilo JavaFX. */
    private void applyPresence(Set<String> onlineUserIds) {
        for (MemberRow row : listView.getItems()) {
            row.setOnline(onlineUserIds.contains(row.getUserId()));
        }
        listView.refresh();
        String online = listView.getItems().stream().filter(row -> row.isOnline() && !row.isSelf())
                .map(MemberRow::getDisplayName).collect(Collectors.joining(", "));
        onlineLabel.setText(online.isEmpty() ? "Nadie más" : online);
        if (selected() != null) {
            showPresence(selected());
        }
    }

    // ── Gestión ───────────────────────────────────────────────────────────────

    private void onChangeRole() {
        MemberRow selected = selected();
        if (selected == null) return;

        ChoiceDialog<RoleOption> dialog = new ChoiceDialog<>(
                "ADMIN".equalsIgnoreCase(selected.getRole()) ? RoleOption.MEMBER : RoleOption.ADMIN, List.of(RoleOption.ADMIN, RoleOption.MEMBER));
        dialog.setTitle("Cambiar rol");
        dialog.setHeaderText("Cambiar rol de " + selected.getDisplayName());
        dialog.setContentText("Un administrador puede gestionar a los miembros.\nNuevo rol:");
        DialogStyler.apply(dialog);

        Optional<RoleOption> result = dialog.showAndWait();
        result.ifPresent(newRole -> {
            statusLabel.setText("Cambiando rol...");
            editBtn.setDisable(true);
            changeRoleBtn.setDisable(true);
            removeBtn.setDisable(true);
            Thread.ofVirtual().start(() -> {
                try {
                    context.getFamilyRepository().updateMemberRole(scope, selected.getUserId(), newRole.name());
                    Platform.runLater(() -> {
                        refresh("Rol actualizado.");
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        statusLabel.setText("No se ha podido cambiar el rol. " + UserText.memberError(ex));
                        updateButtonStates(selected());
                    });
                }
            });
        });
    }

    private void onCreateFamily() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Crear familia");
        dialog.setHeaderText("Crear una nueva familia");
        dialog.setContentText("Nombre de la nueva familia:");
        DialogStyler.apply(dialog);

        Optional<String> result = dialog.showAndWait();
        result.map(String::trim).filter(name -> !name.isEmpty()).ifPresent(name -> {
            statusLabel.setText("Creando familia...");
            createFamilyBtn.setDisable(true);
            Thread.ofVirtual().start(() -> {
                try {
                    FamilyDtos.FamilyResponse created = context.getFamilyRepository().createFamily(scope, name);
                    Platform.runLater(() -> {
                        createFamilyBtn.setDisable(false);
                        statusLabel.setText("Familia creada: " + created.name()
                                + ". Cámbiala pulsando el nombre de la familia, arriba en el menú.");
                        // Si entretanto ha entrado otra persona, sus familias no han cambiado.
                        if (onFamiliesChanged != null && context.getSession().isCurrent(scope)) onFamiliesChanged.run();
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        createFamilyBtn.setDisable(false);
                        statusLabel.setText(createFamilyErrorMessage(ex));
                    });
                }
            });
        });
    }

    private String createFamilyErrorMessage(Exception ex) {
        return switch (ex instanceof ApiException api ? api.getHttpStatus() : -1) {
            case 403 -> "Necesitas ser propietario o administrador para crear familias.";
            case 400 -> "No se ha podido crear: revisa el nombre o has alcanzado el límite de familias.";
            default -> "No se ha podido crear la familia. " + UserText.error(ex);
        };
    }

    private void onEditMember() {
        MemberRow selected = selected();
        if (selected == null || !canManage(selected)) return;

        String obstacle = obstacle();
        if (obstacle != null) {
            statusLabel.setText(obstacle);
            return;
        }

        Dialog<EditForm> dialog = new Dialog<>();
        dialog.setTitle("Editar miembro");
        dialog.setHeaderText(selected.getDisplayName());

        ButtonType saveType = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        TextField nameField = new TextField(selected.getDisplayName());
        nameField.setMaxWidth(Double.MAX_VALUE);

        TextField emailField = new TextField(selected.getEmail());
        emailField.setMaxWidth(Double.MAX_VALUE);

        ChoiceBox<PasswordActionOption> passwordActionBox = new ChoiceBox<>();
        passwordActionBox.getItems().addAll(PasswordActionOption.NONE, PasswordActionOption.SEND_RESET, PasswordActionOption.SET_TEMPORARY);
        passwordActionBox.setValue(PasswordActionOption.NONE);
        passwordActionBox.setMaxWidth(Double.MAX_VALUE);

        PasswordField temporaryPasswordField = new PasswordField();
        temporaryPasswordField.setPromptText("Contraseña temporal");
        temporaryPasswordField.setMaxWidth(Double.MAX_VALUE);
        temporaryPasswordField.setDisable(true);
        passwordActionBox.valueProperty().addListener((obs, old, value) -> {
            boolean enabled = value == PasswordActionOption.SET_TEMPORARY;
            temporaryPasswordField.setDisable(!enabled);
            if (!enabled) {
                temporaryPasswordField.clear();
            }
        });

        Label error = new Label();
        error.getStyleClass().add("login-error");
        error.setVisible(false);
        error.setManaged(false);
        error.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(metaKey("Nombre:"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(metaKey("Correo:"), 0, 1);
        grid.add(emailField, 1, 1);
        grid.add(metaKey("Contraseña:"), 0, 2);
        grid.add(passwordActionBox, 1, 2);
        grid.add(metaKey("Temporal:"), 0, 3);
        grid.add(temporaryPasswordField, 1, 3);
        grid.add(error, 1, 4);
        ColumnConstraints keyCol = new ColumnConstraints();
        keyCol.setMinWidth(92);
        ColumnConstraints valueCol = new ColumnConstraints();
        valueCol.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(keyCol, valueCol);

        dialog.getDialogPane().setContent(grid);
        DialogStyler.apply(dialog);

        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String message = editValidationMessage(
                    nameField.getText(),
                    emailField.getText(),
                    passwordActionBox.getValue(),
                    temporaryPasswordField.getText());
            if (message != null) {
                error.setText(message);
                error.setVisible(true);
                error.setManaged(true);
                event.consume();
            }
        });

        dialog.setResultConverter(button -> {
            if (button != saveType) return null;
            PasswordActionOption action = passwordActionBox.getValue();
            String temporaryPassword = action == PasswordActionOption.SET_TEMPORARY
                    ? temporaryPasswordField.getText()
                    : null;
            return new EditForm(
                    nameField.getText().trim(),
                    emailField.getText().trim(),
                    action.apiValue(),
                    temporaryPassword
            );
        });

        dialog.showAndWait().ifPresent(form -> {
            statusLabel.setText("Actualizando miembro...");
            editBtn.setDisable(true);
            changeRoleBtn.setDisable(true);
            removeBtn.setDisable(true);
            Thread.ofVirtual().start(() -> {
                try {
                    context.getFamilyRepository().updateMember(
                            scope,
                            selected.getUserId(),
                            form.displayName(),
                            form.email(),
                            form.passwordAction(),
                            form.temporaryPassword());
                    Platform.runLater(() -> {
                        refresh("Datos guardados.");
                    });
                } catch (Exception ex) {
                    boolean changesEmail = !form.email().equalsIgnoreCase(selected.getEmail());
                    Platform.runLater(() -> {
                        statusLabel.setText("No se han podido guardar los datos. "
                                + (PasswordActionOption.SEND_RESET.apiValue().equals(form.passwordAction())
                                ? UserText.resetEmailError(ex, changesEmail)
                                : UserText.editMemberError(ex, changesEmail
                                        || PasswordActionOption.SET_TEMPORARY.apiValue().equals(form.passwordAction()))));
                        updateButtonStates(selected());
                    });
                }
            });
        });
    }

    private void onAddMember() {
        String obstacle = obstacle();
        if (obstacle != null) {
            statusLabel.setText(obstacle);
            return;
        }

        Dialog<InviteForm> dialog = new Dialog<>();
        dialog.setTitle("Añadir miembro");
        dialog.setHeaderText(null);

        ButtonType addType = new ButtonType("Añadir", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(addType, ButtonType.CANCEL);

        TextField emailField = new TextField();
        emailField.setPromptText("correo@ejemplo.com");
        emailField.setMaxWidth(Double.MAX_VALUE);

        TextField nameField = new TextField();
        nameField.setPromptText("Nombre visible");
        nameField.setMaxWidth(Double.MAX_VALUE);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Contraseña temporal");
        passwordField.setMaxWidth(Double.MAX_VALUE);

        ChoiceBox<RoleOption> roleBox = new ChoiceBox<>();
        roleBox.getItems().addAll(RoleOption.MEMBER, RoleOption.ADMIN);
        roleBox.setValue(RoleOption.MEMBER);
        roleBox.setMaxWidth(Double.MAX_VALUE);

        Label error = new Label();
        error.getStyleClass().add("login-error");
        error.setVisible(false);
        error.setManaged(false);
        error.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(metaKey("Correo:"), 0, 0);
        grid.add(emailField, 1, 0);
        grid.add(metaKey("Nombre:"), 0, 1);
        grid.add(nameField, 1, 1);
        grid.add(metaKey("Contraseña:"), 0, 2);
        grid.add(passwordField, 1, 2);
        grid.add(metaKey("Rol:"), 0, 3);
        grid.add(roleBox, 1, 3);
        grid.add(error, 1, 4);
        ColumnConstraints keyCol = new ColumnConstraints();
        keyCol.setMinWidth(92);
        ColumnConstraints valueCol = new ColumnConstraints();
        valueCol.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(keyCol, valueCol);

        dialog.getDialogPane().setContent(grid);
        DialogStyler.apply(dialog);

        Button addButton = (Button) dialog.getDialogPane().lookupButton(addType);
        addButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String message = inviteValidationMessage(
                    emailField.getText(), nameField.getText(), passwordField.getText());
            if (message != null) {
                error.setText(message);
                error.setVisible(true);
                error.setManaged(true);
                event.consume();
            }
        });

        dialog.setResultConverter(button -> {
            if (button != addType) return null;
            return new InviteForm(
                    emailField.getText().trim(),
                    nameField.getText().trim(),
                    passwordField.getText(),
                    roleBox.getValue().name()
            );
        });

        dialog.showAndWait().ifPresent(form -> {
            statusLabel.setText("Añadiendo miembro...");
            addBtn.setDisable(true);
            Thread.ofVirtual().start(() -> {
                try {
                    context.getFamilyRepository().inviteMember(
                            scope, form.email(), form.displayName(), form.password(), form.role());
                    Platform.runLater(() -> {
                        addBtn.setDisable(false);
                        refresh("Miembro añadido.");
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        addBtn.setDisable(false);
                        statusLabel.setText("No se ha podido añadir. " + UserText.memberError(ex));
                    });
                }
            });
        });
    }

    private String inviteValidationMessage(String email, String displayName, String password) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            return "Introduce un correo válido.";
        }
        if (displayName == null || displayName.isBlank()) {
            return "Introduce el nombre del nuevo miembro.";
        }
        if (password == null || password.length() < 12) {
            return "La contraseña debe tener al menos 12 caracteres.";
        }
        return null;
    }

    private String editValidationMessage(String displayName, String email, PasswordActionOption passwordAction, String temporaryPassword) {
        if (displayName == null || displayName.isBlank()) {
            return "Introduce el nombre del miembro.";
        }
        if (email == null || email.isBlank() || !email.contains("@")) {
            return "Introduce un correo válido.";
        }
        if (passwordAction == PasswordActionOption.SET_TEMPORARY
                && (temporaryPassword == null || temporaryPassword.length() < 12)) {
            return "La contraseña temporal debe tener al menos 12 caracteres.";
        }
        return null;
    }

    private void onRemoveMember() {
        MemberRow selected = selected();
        if (selected == null) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Expulsar miembro");
        confirm.setHeaderText("¿Expulsar a " + selected.getDisplayName() + " de la familia?");
        confirm.setContentText("Dejará de ver esta familia. Su cuenta no se borra y podrás volver a añadir a esta persona.");
        DialogStyler.apply(confirm);

        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            statusLabel.setText("Expulsando...");
            editBtn.setDisable(true);
            changeRoleBtn.setDisable(true);
            removeBtn.setDisable(true);
            Thread.ofVirtual().start(() -> {
                try {
                    context.getFamilyRepository().removeMember(scope, selected.getUserId());
                    Platform.runLater(() -> {
                        refresh(selected.getDisplayName() + " ya no está en la familia.");
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        statusLabel.setText("No se ha podido expulsar. " + UserText.memberError(ex));
                        updateButtonStates(selected());
                    });
                }
            });
        }
    }

    private void updateButtonStates(MemberRow selected) {
        if (selected == null || !canManage(selected)) {
            editBtn.setDisable(true);
            changeRoleBtn.setDisable(true);
            removeBtn.setDisable(true);
            return;
        }
        editBtn.setDisable(false);
        changeRoleBtn.setDisable(false);
        removeBtn.setDisable(false);
    }

    private boolean canManage(MemberRow selected) {
        if (selected == null || !context.getSession().isAdmin()) {
            return false;
        }
        return !"OWNER".equalsIgnoreCase(selected.getRole()) && !selected.isSelf();
    }

    private Label metaKey(String text) {
        Label lbl = new Label(text);
        lbl.getStyleClass().add("form-label");
        return lbl;
    }

    private record InviteForm(String email, String displayName, String password, String role) {}

    private record EditForm(String displayName, String email, String passwordAction, String temporaryPassword) {}

    /** Los que se pueden asignar. El nombre es el que espera el servidor. */
    private enum RoleOption {
        MEMBER, ADMIN;

        @Override
        public String toString() {
            return FamilyRole.valueOf(name()).displayName();
        }
    }

    private enum PasswordActionOption {
        NONE(null, "No cambiar"),
        SEND_RESET("SEND_RESET", "Enviar correo de recuperación"),
        SET_TEMPORARY("SET_TEMPORARY", "Definir temporal");

        private final String apiValue;
        private final String label;

        PasswordActionOption(String apiValue, String label) {
            this.apiValue = apiValue;
            this.label = label;
        }

        String apiValue() {
            return apiValue;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Ficha de una persona: sus iniciales, si está en línea y qué es en la familia. */
    private final class MemberCell extends ListCell<MemberRow> {

        private MemberCell() {
            setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !isEmpty() && canManage(getItem())) onEditMember();
            });
        }

        @Override
        protected void updateItem(MemberRow member, boolean empty) {
            super.updateItem(member, empty);
            setText(null);
            if (empty || member == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            Label name = new Label(member.getDisplayName());
            name.getStyleClass().add("recipe-cell-title");
            Label role = new Label(member.getRoleLabel());
            role.getStyleClass().add("recipe-cell-meta");
            VBox writing = new VBox(1, name, role);
            writing.setAlignment(Pos.CENTER_LEFT);
            writing.setMinWidth(0);
            HBox.setHgrow(writing, Priority.ALWAYS);
            Circle dot = presenceDot(member);
            Tooltip.install(dot, new Tooltip(member.isOnline() ? "En línea" : "Desconectado"));
            setAccessibleText(String.join(", ", name.getText(), role.getText(), member.isOnline() ? "en línea" : "desconectado"));
            HBox card = new HBox(12, Pizarra.face(member.getDisplayName(), 44), writing, dot);
            card.setAlignment(Pos.CENTER_LEFT);
            card.setPrefWidth(0); // la ficha no se ensancha con el texto
            card.getStyleClass().add("recipe-cell");
            card.setPadding(new Insets(10, 16, 10, 12));
            setGraphic(card);
        }
    }

    private static final class MemberRow {
        private final String userId;
        private final String displayName;
        private final String email;
        private final String role;
        private final boolean self;
        private boolean online;

        public MemberRow(String userId, String displayName, String email, String role, boolean self) {
            this.userId      = userId;
            this.displayName = displayName != null ? displayName : "—";
            this.email       = email != null ? email : "—";
            this.role        = role != null ? role : "MEMBER";
            this.self        = self;
        }

        public String getUserId()      { return userId; }
        public String getDisplayName() { return displayName; }
        public String getEmail()       { return email; }
        public String getRole()        { return role; }
        public boolean isSelf()        { return self; }
        public boolean isOnline()      { return online; }
        public void setOnline(boolean online) { this.online = online; }

        /** Lo que es en la familia, con «(Tú)» si es quien mira. */
        public String getRoleLabel() {
            String label = switch (role.toUpperCase()) {
                case "OWNER"  -> "Propietario";
                case "ADMIN"  -> "Administrador";
                default       -> "Miembro";
            };
            return self ? label + " (Tú)" : label;
        }
    }
}
