package org.gipsybuho.recetasfamiliares.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;
import org.gipsybuho.recetasfamiliares.core.AppContext;
import org.gipsybuho.recetasfamiliares.ui.state.UserText;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class RecipeDetailView extends VBox {

    private final AppContext context;
    private final Runnable onRecipeChanged;   // called after edit or delete so list refreshes

    private final Text titleText = new Text();
    private final Text metaText = new Text();
    private final Text descText = new Text();
    private final VBox ingredientsList = new VBox(6);
    private final VBox stepsList = new VBox(10);
    private final HBox photosList = new HBox(10);
    private final Label photosStatusLabel = new Label();
    private final VBox ratingsBox = new VBox(10);
    private final Label ratingsStatusLabel = new Label();
    private final Label statusLabel = new Label();
    private final FlowPane actionBar = new FlowPane(10, 8);
    private final Button favBtn = new Button("♡  Favorito");
    private final Button addPhotoBtn = new Button("Añadir foto");
    private final Button copyFamilyBtn = new Button("Copiar a familia");

    private RecipeDtos.RecipeDto currentRecipe;
    private List<RecipeDtos.RecipeIngredientDto> currentIngredients = new ArrayList<>();
    private List<RecipeDtos.RecipeStepDto> currentSteps = new ArrayList<>();
    private List<RecipeDtos.RecipePhotoResponse> currentPhotos = new ArrayList<>();

    public RecipeDetailView(AppContext context, Runnable onRecipeChanged) {
        this.context = context;
        this.onRecipeChanged = onRecipeChanged;
        build();
    }

    private void build() {
        getStyleClass().add("detail-view");
        setSpacing(0);
        setPadding(new Insets(0));

        titleText.getStyleClass().add("recipe-title");
        metaText.getStyleClass().add("recipe-meta");
        descText.getStyleClass().add("recipe-desc");
        descText.setWrappingWidth(480);

        // Action bar (favorite + edit + delete) — hidden until a recipe is selected
        favBtn.getStyleClass().add("action-button-secondary");
        favBtn.setOnAction(e -> toggleFavorite());

        addPhotoBtn.getStyleClass().add("action-button-secondary");
        addPhotoBtn.setOnAction(e -> chooseAndUploadPhoto());

        Button cookingBtn = new Button("👨‍🍳  Modo Cocina");
        cookingBtn.getStyleClass().add("action-button-secondary");
        cookingBtn.setOnAction(e -> openCookingMode());

        Button webBtn = new Button("🌐  Buscar en la web");
        webBtn.getStyleClass().add("action-button-secondary");
        Tooltip webTooltip = new Tooltip("Buscar esta receta en el navegador");
        webTooltip.setShowDelay(javafx.util.Duration.millis(400));
        Tooltip.install(webBtn, webTooltip);
        webBtn.setOnAction(e -> openWebSearch());

        Button copyBtn = new Button("📋  Copiar");
        copyBtn.getStyleClass().add("action-button-secondary");
        copyBtn.setOnAction(e -> copyToClipboard());

        copyFamilyBtn.getStyleClass().add("action-button-secondary");
        Tooltip copyFamilyTooltip = new Tooltip("Crear una copia en otra familia");
        copyFamilyTooltip.setShowDelay(javafx.util.Duration.millis(400));
        Tooltip.install(copyFamilyBtn, copyFamilyTooltip);
        copyFamilyBtn.setOnAction(e -> openCopyToFamilyDialog());

        Button exportBtn = new Button("💾  Exportar");
        exportBtn.getStyleClass().add("action-button-secondary");
        exportBtn.setOnAction(e -> exportToFile());

        Button pdfBtn = new Button("📄  PDF");
        pdfBtn.getStyleClass().add("action-button-secondary");
        pdfBtn.setOnAction(e -> exportToPdf());

        Button editBtn = new Button("Editar");
        editBtn.getStyleClass().add("action-button-secondary");
        editBtn.setOnAction(e -> openEditForm());

        Button deleteBtn = new Button("Eliminar");
        deleteBtn.getStyleClass().addAll("action-button-secondary", "delete-button");
        deleteBtn.setOnAction(e -> confirmDelete());

        actionBar.setAlignment(Pos.CENTER_RIGHT);
        actionBar.getChildren().addAll(favBtn, addPhotoBtn, cookingBtn, webBtn, copyBtn, copyFamilyBtn, exportBtn, pdfBtn, editBtn, deleteBtn);
        actionBar.setPadding(new Insets(12, 16, 8, 16));
        actionBar.setVisible(false);
        actionBar.setManaged(false);

        Label ingLabel = new Label("Ingredientes");
        ingLabel.getStyleClass().add("section-header");

        Label stepsLabel = new Label("Pasos");
        stepsLabel.getStyleClass().add("section-header");

        Label photosLabel = new Label("Fotos");
        photosLabel.getStyleClass().add("section-header");

        photosList.setPadding(new Insets(4, 0, 4, 0));
        ScrollPane photosScroll = new ScrollPane(photosList);
        photosScroll.setFitToHeight(true);
        photosScroll.setFitToWidth(true);
        photosScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        photosScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        photosScroll.setPrefViewportHeight(110);
        photosScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        photosStatusLabel.getStyleClass().add("status-label");

        statusLabel.getStyleClass().add("status-label");
        statusLabel.setVisible(false);

        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        Label ratingsLabel = new Label("Valoraciones");
        ratingsLabel.getStyleClass().add("section-header");
        ratingsStatusLabel.getStyleClass().add("status-label");

        VBox content = new VBox(16,
                titleText, metaText, descText,
                new Separator(),
                ingLabel, ingredientsList,
                new Separator(),
                stepsLabel, stepsList,
                new Separator(),
                photosLabel, photosScroll, photosStatusLabel,
                new Separator(),
                ratingsLabel, ratingsBox, ratingsStatusLabel,
                statusLabel
        );
        content.setPadding(new Insets(16, 24, 24, 24));
        scroll.setContent(content);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        getChildren().addAll(actionBar, scroll);
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public void load(RecipeDtos.RecipeDto recipe) {
        currentRecipe = recipe;
        titleText.setText(recipe.title());
        metaText.setText(buildMeta(recipe));
        descText.setText(recipe.description() != null ? recipe.description() : "");
        ingredientsList.getChildren().clear();
        stepsList.getChildren().clear();
        photosList.getChildren().clear();
        photosStatusLabel.setText("");
        ratingsBox.getChildren().clear();
        ratingsStatusLabel.setText("");
        statusLabel.setText("Cargando...");
        statusLabel.setVisible(true);
        actionBar.setVisible(true);
        actionBar.setManaged(true);
        updateFavButton(recipe.id());

        Thread.ofVirtual().start(() -> {
            try {
                var ingredients = context.getRecipeRepository().loadIngredients(recipe.id());
                var steps = context.getRecipeRepository().loadSteps(recipe.id());
                Platform.runLater(() -> renderContent(ingredients, steps));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se pudieron cargar los detalles.");
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    /** La receta que se está viendo, o null si ninguna. */
    RecipeDtos.RecipeDto shownRecipe() {
        return currentRecipe;
    }

    public void showEmpty() {
        currentRecipe = null;
        titleText.setText("Selecciona una receta");
        metaText.setText("");
        descText.setText("");
        ingredientsList.getChildren().clear();
        stepsList.getChildren().clear();
        photosList.getChildren().clear();
        photosStatusLabel.setText("");
        ratingsBox.getChildren().clear();
        ratingsStatusLabel.setText("");
        currentPhotos = new ArrayList<>();
        statusLabel.setVisible(false);
        actionBar.setVisible(false);
        actionBar.setManaged(false);
    }

    // ── Render ────────────────────────────────────────────────────────────────

    private void renderContent(List<RecipeDtos.RecipeIngredientDto> ingredients,
                               List<RecipeDtos.RecipeStepDto> steps) {
        this.currentIngredients = ingredients != null ? ingredients : new ArrayList<>();
        this.currentSteps = steps != null ? steps : new ArrayList<>();
        statusLabel.setVisible(false);
        ingredientsList.getChildren().clear();
        for (var ing : ingredients) {
            String qty = ing.quantity() != null ? ing.quantity().toString() : "";
            String unit = ing.unit() != null ? " " + ing.unit() : "";
            Label l = new Label("• " + ing.name() + (qty.isBlank() ? "" : " — " + qty + unit));
            l.getStyleClass().add("ingredient-item");
            ingredientsList.getChildren().add(l);
        }
        if (ingredients.isEmpty())
            ingredientsList.getChildren().add(noDataLabel("Sin ingredientes."));

        stepsList.getChildren().clear();
        int num = 1;
        for (var step : steps) {
            VBox stepBox = new VBox(4);
            stepBox.getStyleClass().add("step-box");
            Label numLabel = new Label("Paso " + num++);
            numLabel.getStyleClass().add("step-number");
            Label desc = new Label(step.instruction());
            desc.setWrapText(true);
            desc.getStyleClass().add("step-desc");
            if (step.timerMinutes() != null) {
                Label dur = new Label(step.timerMinutes() + " min");
                dur.getStyleClass().add("recipe-meta");
                stepBox.getChildren().addAll(numLabel, desc, dur);
            } else {
                stepBox.getChildren().addAll(numLabel, desc);
            }
            stepsList.getChildren().add(stepBox);
        }
        if (steps.isEmpty())
            stepsList.getChildren().add(noDataLabel("Sin pasos."));

        loadAndRenderPhotos();
        loadAndRenderRatings();
    }

    private void loadAndRenderPhotos() {
        if (currentRecipe == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        photosStatusLabel.setText("Cargando fotos...");
        photosList.getChildren().clear();

        Thread.ofVirtual().start(() -> {
            try {
                String familyId = familyId(recipe);
                var photos = context.getRecipeRepository().loadPhotos(familyId, recipe.id());
                Platform.runLater(() -> {
                    if (currentRecipe == null || !recipe.id().equals(currentRecipe.id())) return;
                    currentPhotos = photos != null ? photos : new ArrayList<>();
                    renderPhotos();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> photosStatusLabel.setText("No se pudieron cargar las fotos."));
            }
        });
    }

    private void renderPhotos() {
        photosList.getChildren().clear();

        if (currentPhotos.isEmpty()) {
            photosStatusLabel.setText("Sin fotos.");
            return;
        }

        photosStatusLabel.setText(currentPhotos.size() + " foto" + (currentPhotos.size() == 1 ? "" : "s"));
        for (var photo : currentPhotos) {
            photosList.getChildren().add(buildPhotoNode(photo));
        }
    }

    private Node buildPhotoNode(RecipeDtos.RecipePhotoResponse photo) {
        ImageView imageView = new ImageView();
        imageView.setFitWidth(110);
        imageView.setFitHeight(80);
        imageView.setPreserveRatio(false);
        // Carga autenticada en segundo plano: /uploads/** requiere JWT (SEC-3)
        Thread.ofVirtual().start(() -> {
            try {
                byte[] bytes = context.getApiClient().fetchImage(photo.url());
                Image image = new Image(new java.io.ByteArrayInputStream(bytes), 110, 80, false, true);
                Platform.runLater(() -> imageView.setImage(image));
            } catch (Exception ignored) {
                // Se mantiene el hueco vacio; el usuario puede recargar la vista
            }
        });

        MenuItem deleteItem = new MenuItem("Eliminar foto");
        deleteItem.setOnAction(e -> deletePhoto(photo));
        ContextMenu menu = new ContextMenu(deleteItem);
        DialogStyler.apply(menu);
        imageView.setOnContextMenuRequested(e -> menu.show(imageView, e.getScreenX(), e.getScreenY()));

        VBox box = new VBox(4, imageView);
        if (photo.caption() != null && !photo.caption().isBlank()) {
            Label caption = new Label(photo.caption());
            caption.getStyleClass().add("recipe-meta");
            caption.setMaxWidth(110);
            caption.setWrapText(true);
            box.getChildren().add(caption);
        }
        return box;
    }

    private void chooseAndUploadPhoto() {
        if (currentRecipe == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Añadir foto");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Imágenes", "*.jpg", "*.jpeg", "*.png")
        );
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        String contentType = contentType(file);
        addPhotoBtn.setDisable(true);
        photosStatusLabel.setText("Subiendo foto...");

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().uploadPhoto(familyId(recipe), recipe.id(), file, contentType, null);
                Platform.runLater(() -> {
                    addPhotoBtn.setDisable(false);
                    loadAndRenderPhotos();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    addPhotoBtn.setDisable(false);
                    photosStatusLabel.setText("No se ha podido subir la foto. " + UserText.error(ex));
                });
            }
        });
    }

    private void deletePhoto(RecipeDtos.RecipePhotoResponse photo) {
        if (currentRecipe == null) return;

        RecipeDtos.RecipeDto recipe = currentRecipe;
        photosStatusLabel.setText("Eliminando foto...");

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().deletePhoto(familyId(recipe), recipe.id(), photo.id());
                Platform.runLater(this::loadAndRenderPhotos);
            } catch (Exception ex) {
                Platform.runLater(() -> photosStatusLabel.setText("No se ha podido eliminar la foto. " + UserText.error(ex)));
            }
        });
    }

    // ── Valoraciones (estrellas 1-5, punto 9 del roadmap) ────────────────────

    private void loadAndRenderRatings() {
        if (currentRecipe == null) return;
        RecipeDtos.RecipeDto recipe = currentRecipe;
        ratingsStatusLabel.setText("Cargando valoraciones...");
        ratingsBox.getChildren().clear();

        Thread.ofVirtual().start(() -> {
            try {
                var ratings = context.getRecipeRepository().loadRatings(recipe.id());
                Platform.runLater(() -> {
                    if (currentRecipe == null || !recipe.id().equals(currentRecipe.id())) return;
                    renderRatings(ratings);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> ratingsStatusLabel.setText("No se pudieron cargar las valoraciones."));
            }
        });
    }

    private void renderRatings(List<RecipeDtos.RecipeRatingResponse> ratings) {
        ratingsBox.getChildren().clear();
        ratingsStatusLabel.setText("");
        String myUserId = context.getSession().getUserId();

        RecipeDtos.RecipeRatingResponse myRating = null;
        List<RecipeDtos.RecipeRatingResponse> others = new ArrayList<>();
        double sum = 0;
        for (var rating : ratings) {
            sum += rating.stars();
            if (rating.userId() != null && rating.userId().equals(myUserId)) {
                myRating = rating;
            } else {
                others.add(rating);
            }
        }
        if (!ratings.isEmpty()) {
            double avg = sum / ratings.size();
            Label avgLabel = new Label(String.format("%s  %.1f de 5  (%d valoraci%s)",
                    starsText((int) Math.round(avg)), avg, ratings.size(), ratings.size() == 1 ? "ón" : "ones"));
            avgLabel.getStyleClass().add("recipe-meta");
            ratingsBox.getChildren().add(avgLabel);
        }

        ratingsBox.getChildren().add(buildMyRatingEditor(myRating));

        for (var rating : others) {
            VBox box = new VBox(2);
            box.getStyleClass().add("step-box");
            Label header = new Label(starsText(rating.stars()) + "  —  "
                    + (rating.userDisplayName() != null ? rating.userDisplayName() : "Miembro"));
            header.getStyleClass().add("step-number");
            box.getChildren().add(header);
            if (rating.comment() != null && !rating.comment().isBlank()) {
                Label comment = new Label(rating.comment());
                comment.setWrapText(true);
                comment.getStyleClass().add("step-desc");
                box.getChildren().add(comment);
            }
            ratingsBox.getChildren().add(box);
        }
    }

    /** Editor de la valoracion propia: 5 estrellas clicables + comentario opcional. */
    private Node buildMyRatingEditor(RecipeDtos.RecipeRatingResponse myRating) {
        VBox editor = new VBox(6);
        editor.getStyleClass().add("step-box");

        Label title = new Label(myRating == null ? "Tu valoración" : "Tu valoración (toca una estrella para cambiarla)");
        title.getStyleClass().add("step-number");

        int[] selected = {myRating != null ? myRating.stars() : 0};
        HBox starsRow = new HBox(4);
        List<Label> starLabels = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            final int value = i;
            Label star = new Label(value <= selected[0] ? "★" : "☆");
            star.setStyle("-fx-font-size: 22px; -fx-cursor: hand;");
            star.setOnMouseClicked(e -> {
                selected[0] = value;
                for (int j = 0; j < starLabels.size(); j++) {
                    starLabels.get(j).setText(j < value ? "★" : "☆");
                }
            });
            starLabels.add(star);
            starsRow.getChildren().add(star);
        }

        TextField commentField = new TextField(myRating != null && myRating.comment() != null ? myRating.comment() : "");
        commentField.setPromptText("Comentario (opcional)");

        Button saveBtn = new Button(myRating == null ? "Valorar" : "Actualizar");
        saveBtn.getStyleClass().add("action-button-secondary");
        RecipeDtos.RecipeRatingResponse existing = myRating;
        saveBtn.setOnAction(e -> {
            if (selected[0] < 1) {
                ratingsStatusLabel.setText("Selecciona entre 1 y 5 estrellas.");
                return;
            }
            String comment = commentField.getText().trim();
            String commentOrNull = comment.isBlank() ? null : comment;
            saveBtn.setDisable(true);
            RecipeDtos.RecipeDto recipe = currentRecipe;
            Thread.ofVirtual().start(() -> {
                try {
                    if (existing == null) {
                        context.getRecipeRepository().createRating(recipe.id(), selected[0], commentOrNull);
                    } else {
                        context.getRecipeRepository().updateRating(recipe.id(), existing.id(), selected[0], commentOrNull);
                    }
                    Platform.runLater(this::loadAndRenderRatings);
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        saveBtn.setDisable(false);
                        ratingsStatusLabel.setText("No se pudo guardar la valoración.");
                    });
                }
            });
        });

        HBox actions = new HBox(8, saveBtn);
        if (myRating != null) {
            Button removeBtn = new Button("Eliminar");
            removeBtn.getStyleClass().addAll("action-button-secondary", "delete-button");
            removeBtn.setOnAction(e -> {
                removeBtn.setDisable(true);
                RecipeDtos.RecipeDto recipe = currentRecipe;
                Thread.ofVirtual().start(() -> {
                    try {
                        context.getRecipeRepository().deleteRating(recipe.id(), existing.id());
                        Platform.runLater(this::loadAndRenderRatings);
                    } catch (Exception ex) {
                        Platform.runLater(() -> {
                            removeBtn.setDisable(false);
                            ratingsStatusLabel.setText("No se pudo eliminar la valoración.");
                        });
                    }
                });
            });
            actions.getChildren().add(removeBtn);
        }

        editor.getChildren().addAll(title, starsRow, commentField, actions);
        return editor;
    }

    private String starsText(int stars) {
        return "★".repeat(Math.max(0, Math.min(5, stars))) + "☆".repeat(Math.max(0, 5 - Math.min(5, stars)));
    }

    // ── Busqueda web simple (punto 8 del roadmap, sin backend ni IA) ──────────

    private void openWebSearch() {
        if (currentRecipe == null) return;
        String query = java.net.URLEncoder.encode("receta " + currentRecipe.title(), StandardCharsets.UTF_8);
        String url = "https://www.google.com/search?q=" + query;
        Thread.ofVirtual().start(() -> {
            try {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se pudo abrir el navegador.");
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    // ── Cooking mode ──────────────────────────────────────────────────────────

    private void openCookingMode() {
        if (currentRecipe == null) return;
        CookingView.open(getScene().getWindow(), currentRecipe, currentSteps);
    }

    // ── Favorite ──────────────────────────────────────────────────────────────

    private void updateFavButton(String recipeId) {
        boolean isFav = context.getFavoriteRepository().findByRecipeId(recipeId).isPresent();
        favBtn.setText(isFav ? "♥  Favorito" : "♡  Favorito");
        favBtn.setStyle(isFav ? "-fx-text-fill: recetas-error;" : "");
    }

    private void toggleFavorite() {
        if (currentRecipe == null) return;
        String recipeId = currentRecipe.id();
        favBtn.setDisable(true);
        Thread.ofVirtual().start(() -> {
            try {
                var existing = context.getFavoriteRepository().findByRecipeId(recipeId);
                if (existing.isPresent()) {
                    context.getFavoriteRepository().remove(existing.get().id());
                } else {
                    context.getFavoriteRepository().add(recipeId);
                }
                Platform.runLater(() -> {
                    updateFavButton(recipeId);
                    favBtn.setDisable(false);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se ha podido cambiar el favorito. " + UserText.error(ex));
                    statusLabel.setVisible(true);
                    favBtn.setDisable(false);
                });
            }
        });
    }

    // ── Edit ──────────────────────────────────────────────────────────────────

    private void openEditForm() {
        if (currentRecipe == null) return;
        statusLabel.setText("Cargando datos para editar...");
        statusLabel.setVisible(true);

        Thread.ofVirtual().start(() -> {
            try {
                var ingredients = context.getRecipeRepository().loadIngredients(currentRecipe.id());
                var steps = context.getRecipeRepository().loadSteps(currentRecipe.id());
                Platform.runLater(() -> {
                    statusLabel.setVisible(false);
                    var dialog = RecipeFormDialog.forEdit(
                            getScene().getWindow(), context,
                            currentRecipe, ingredients, steps,
                            updated -> {
                                load(updated);
                                onRecipeChanged.run();
                            }
                    );
                    dialog.show();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se pudieron cargar los datos.");
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    private void confirmDelete() {
        if (currentRecipe == null) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Eliminar receta");
        confirm.setHeaderText("¿Eliminar \"" + currentRecipe.title() + "\"?");
        confirm.setContentText("Esta acción no se puede deshacer.");
        confirm.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(confirm);

        confirm.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK) doDelete();
        });
    }

    private void doDelete() {
        String recipeId = currentRecipe.id();
        statusLabel.setText("Eliminando...");
        statusLabel.setVisible(true);

        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().delete(recipeId);
                Platform.runLater(() -> {
                    showEmpty();
                    onRecipeChanged.run();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se ha podido eliminar la receta. " + UserText.error(ex));
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void copyToClipboard() {
        if (currentRecipe == null) return;
        var sb = new StringBuilder();

        sb.append("🍳  ").append(currentRecipe.title()).append("\n");

        // Meta
        var meta = new ArrayList<String>();
        if (currentRecipe.servings() != null) meta.add(currentRecipe.servings() + " porciones");
        int totalMin = (currentRecipe.prepMinutes() != null ? currentRecipe.prepMinutes() : 0)
                     + (currentRecipe.cookMinutes() != null ? currentRecipe.cookMinutes() : 0);
        if (totalMin > 0) meta.add(totalMin + " min");
        if (currentRecipe.difficulty() != null) meta.add(UserText.difficulty(currentRecipe.difficulty()));
        if (!meta.isEmpty()) sb.append(String.join("  ·  ", meta)).append("\n");

        if (currentRecipe.description() != null && !currentRecipe.description().isBlank()) {
            sb.append("\n").append(currentRecipe.description()).append("\n");
        }

        // Ingredients
        if (!currentIngredients.isEmpty()) {
            sb.append("\n🥗  Ingredientes\n");
            for (var ing : currentIngredients) {
                sb.append("• ").append(ing.name());
                if (ing.quantity() != null) {
                    sb.append("  —  ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
                    if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
                }
                sb.append("\n");
            }
        }

        // Steps
        if (!currentSteps.isEmpty()) {
            sb.append("\n👨‍🍳  Preparación\n");
            int num = 1;
            for (var step : currentSteps) {
                sb.append(num++).append(". ").append(step.instruction());
                if (step.timerMinutes() != null) sb.append("  [").append(step.timerMinutes()).append(" min]");
                sb.append("\n");
            }
        }

        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString().trim());
        Clipboard.getSystemClipboard().setContent(content);
        statusLabel.setText("Receta copiada al portapapeles ✓");
        statusLabel.setVisible(true);
    }

    private void openCopyToFamilyDialog() {
        if (currentRecipe == null) return;
        copyFamilyBtn.setDisable(true);
        statusLabel.setText("Cargando familias...");
        statusLabel.setVisible(true);
        String sourceFamilyId = familyId(currentRecipe);

        Thread.ofVirtual().start(() -> {
            try {
                FamilyDtos.FamilyResponse[] families = context.getFamilyRepository().loadMyFamilies();
                List<FamilyTarget> targets = java.util.Arrays.stream(families)
                        .filter(family -> family.id() != null && !family.id().equals(sourceFamilyId))
                        .filter(family -> isWritableRole(family.role()))
                        .map(family -> new FamilyTarget(family.id(), family.name(), family.role()))
                        .toList();
                Platform.runLater(() -> showCopyToFamilyDialog(targets));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    copyFamilyBtn.setDisable(false);
                    statusLabel.setText("No se pudieron cargar las familias.");
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    private void showCopyToFamilyDialog(List<FamilyTarget> targets) {
        copyFamilyBtn.setDisable(false);
        if (targets.isEmpty()) {
            statusLabel.setText("No hay otra familia donde puedas crear recetas.");
            statusLabel.setVisible(true);
            return;
        }

        ComboBox<FamilyTarget> targetBox = new ComboBox<>();
        targetBox.getItems().setAll(targets);
        targetBox.getSelectionModel().selectFirst();
        targetBox.setMaxWidth(Double.MAX_VALUE);

        VBox content = new VBox(10,
                new Label("Familia destino"),
                targetBox,
                new Label("Se copiarán la receta y sus fotos (título, descripción, tiempos, ingredientes y pasos). Las valoraciones no se copian."));
        content.setPrefWidth(420);

        Dialog<FamilyTarget> dialog = new Dialog<>();
        dialog.setTitle("Copiar receta a otra familia");
        dialog.setHeaderText(currentRecipe.title());
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        DialogStyler.apply(dialog);
        dialog.setResultConverter(button -> button == ButtonType.OK
                ? targetBox.getSelectionModel().getSelectedItem()
                : null);
        dialog.showAndWait().ifPresent(this::copyRecipeToFamily);
    }

    private void copyRecipeToFamily(FamilyTarget target) {
        if (currentRecipe == null || target == null) return;
        RecipeDtos.RecipeDto recipe = currentRecipe;
        copyFamilyBtn.setDisable(true);
        statusLabel.setText("Copiando receta...");
        statusLabel.setVisible(true);
        Thread.ofVirtual().start(() -> {
            try {
                context.getRecipeRepository().copyToFamily(recipe, target.id());
                Platform.runLater(() -> {
                    copyFamilyBtn.setDisable(false);
                    statusLabel.setText("Receta y fotos copiadas a " + target.name() + ".");
                    statusLabel.setVisible(true);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    copyFamilyBtn.setDisable(false);
                    statusLabel.setText("No se pudo copiar la receta.");
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    private boolean isWritableRole(String role) {
        if (role == null) return false;
        String normalized = role.trim().toUpperCase(java.util.Locale.ROOT);
        return "OWNER".equals(normalized) || "ADMIN".equals(normalized);
    }

    private void exportToFile() {
        if (currentRecipe == null) return;

        var sb = new StringBuilder();
        sb.append("🍳  ").append(currentRecipe.title()).append("\n");

        var meta = new java.util.ArrayList<String>();
        if (currentRecipe.servings() != null) meta.add(currentRecipe.servings() + " porciones");
        int totalMin = (currentRecipe.prepMinutes() != null ? currentRecipe.prepMinutes() : 0)
                     + (currentRecipe.cookMinutes() != null ? currentRecipe.cookMinutes() : 0);
        if (totalMin > 0) meta.add(totalMin + " min");
        if (currentRecipe.difficulty() != null) meta.add(UserText.difficulty(currentRecipe.difficulty()));
        if (!meta.isEmpty()) sb.append(String.join("  ·  ", meta)).append("\n");

        if (currentRecipe.description() != null && !currentRecipe.description().isBlank()) {
            sb.append("\n").append(currentRecipe.description()).append("\n");
        }

        if (!currentIngredients.isEmpty()) {
            sb.append("\n🥗  Ingredientes\n");
            for (var ing : currentIngredients) {
                sb.append("• ").append(ing.name());
                if (ing.quantity() != null) {
                    sb.append("  —  ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
                    if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
                }
                sb.append("\n");
            }
        }

        if (!currentSteps.isEmpty()) {
            sb.append("\n👨‍🍳  Preparación\n");
            int num = 1;
            for (var step : currentSteps) {
                sb.append(num++).append(". ").append(step.instruction());
                if (step.timerMinutes() != null) sb.append("  [").append(step.timerMinutes()).append(" min]");
                sb.append("\n");
            }
        }

        String text = sb.toString().trim();
        String safeTitle = currentRecipe.title().replaceAll("[\\\\/:*?\"<>|]", "_").trim();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar receta");
        chooser.setInitialFileName(safeTitle + ".txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texto plano", "*.txt"));
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) return;

        try {
            Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
            statusLabel.setText("Receta exportada: " + file.getName() + " ✓");
            statusLabel.setVisible(true);
        } catch (Exception ex) {
            statusLabel.setText("No se ha podido exportar. " + UserText.error(ex));
            statusLabel.setVisible(true);
        }
    }

    private void exportToPdf() {
        if (currentRecipe == null) return;

        String safeTitle = currentRecipe.title().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar receta como PDF");
        chooser.setInitialFileName(safeTitle + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        File file = chooser.showSaveDialog(getScene().getWindow());
        if (file == null) return;

        statusLabel.setText("Exportando PDF...");
        statusLabel.setVisible(true);

        Thread.ofVirtual().start(() -> {
            try (PDDocument document = new PDDocument()) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);

                PDType1Font titleFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
                PDType1Font textFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                float y = 760;

                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    y = writeLine(content, currentRecipe.title(), titleFont, 18, 50, y);
                    y -= 10;

                    String meta = buildMeta(currentRecipe);
                    if (!meta.isBlank()) {
                        y = writeLine(content, meta, textFont, 12, 50, y);
                        y -= 18;
                    }

                    y = writeLine(content, "🥗 Ingredientes", titleFont, 14, 50, y);
                    for (var ing : currentIngredients) {
                        y = writeLine(content, "• " + ingredientText(ing), textFont, 12, 62, y);
                    }

                    y -= 12;
                    y = writeLine(content, "👨‍🍳 Pasos", titleFont, 14, 50, y);
                    int stepNumber = 1;
                    for (var step : currentSteps) {
                        String text = stepNumber++ + ". " + step.instruction();
                        if (step.timerMinutes() != null) text += " [" + step.timerMinutes() + " min]";
                        y = writeLine(content, text, textFont, 12, 62, y);
                    }
                }

                document.save(file);
                Platform.runLater(() -> {
                    statusLabel.setText("PDF exportado: " + file.getName() + " ✓");
                    statusLabel.setVisible(true);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    statusLabel.setText("No se ha podido exportar el PDF. " + UserText.error(ex));
                    statusLabel.setVisible(true);
                });
            }
        });
    }

    private float writeLine(PDPageContentStream content, String text, PDType1Font font, int size, float x, float y) throws java.io.IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(pdfSafeText(text));
        content.endText();
        return y - size - 6;
    }

    private String ingredientText(RecipeDtos.RecipeIngredientDto ing) {
        var sb = new StringBuilder(ing.name());
        if (ing.quantity() != null) {
            sb.append(" - ").append(java.math.BigDecimal.valueOf(ing.quantity()).stripTrailingZeros().toPlainString());
            if (ing.unit() != null && !ing.unit().isBlank()) sb.append(" ").append(ing.unit());
        }
        return sb.toString();
    }

    private String pdfSafeText(String text) {
        if (text == null) return "";
        return text.replace("🥗", "")
                .replace("👨‍🍳", "")
                .replace("•", "-")
                .replace("—", "-")
                .trim();
    }

    private Label noDataLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("no-data-label");
        return l;
    }

    private String familyId(RecipeDtos.RecipeDto recipe) {
        return recipe.familyId() != null ? recipe.familyId() : context.getSession().getFamilyId();
    }

    private String contentType(File file) {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private String buildMeta(RecipeDtos.RecipeDto r) {
        StringBuilder sb = new StringBuilder();
        if (r.servings() != null) sb.append(r.servings()).append(" personas  ");
        if (r.prepMinutes() != null) sb.append("Prep: ").append(r.prepMinutes()).append(" min  ");
        if (r.cookMinutes() != null) sb.append("Cocción: ").append(r.cookMinutes()).append(" min  ");
        if (r.difficulty() != null) sb.append(UserText.difficulty(r.difficulty()));
        String creator = creatorLabel(r);
        if (creator != null) sb.append("  ·  Por ").append(creator);
        return sb.toString().trim();
    }

    private String creatorLabel(RecipeDtos.RecipeDto r) {
        return r.createdByDisplayName() != null && !r.createdByDisplayName().isBlank()
                ? r.createdByDisplayName()
                : null;
    }

    private record FamilyTarget(String id, String name, String role) {
        @Override
        public String toString() {
            return name != null && !name.isBlank() ? name : "Familia";
        }
    }
}
