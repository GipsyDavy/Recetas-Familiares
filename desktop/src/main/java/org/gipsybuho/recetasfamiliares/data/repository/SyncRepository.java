package org.gipsybuho.recetasfamiliares.data.repository;

import javafx.application.Platform;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class SyncRepository {

    private static final int PULL_PAGE_SIZE = 200;
    private static final int MAX_PULL_PAGES = 50;

    private final ApiClient api;
    private final AppSession session;
    private final RecipeRepository recipeRepo;
    private final StockRepository stockRepo;
    private final MenuRepository menuRepository;
    private final ShoppingListRepository shoppingListRepository;
    private final FavoriteRepository favoriteRepository;
    private final NoteRepository noteRepository;

    public SyncRepository(ApiClient api, AppSession session,
                          RecipeRepository recipeRepo, StockRepository stockRepo,
                          MenuRepository menuRepository,
                          ShoppingListRepository shoppingListRepository,
                          FavoriteRepository favoriteRepository,
                          NoteRepository noteRepository) {
        this.api = api;
        this.session = session;
        this.recipeRepo = recipeRepo;
        this.stockRepo = stockRepo;
        this.menuRepository = menuRepository;
        this.shoppingListRepository = shoppingListRepository;
        this.favoriteRepository = favoriteRepository;
        this.noteRepository = noteRepository;
    }

    /** Pull incremental changes from server and update in-memory caches. */
    public void pull() throws ApiException {
        String familyId = session.getFamilyId();
        if (familyId == null || familyId.isBlank()) {
            return;
        }
        SyncAccumulator accumulator = download(familyId);

        // Las caches son ObservableList enlazadas a la UI: mutarlas solo en el FX thread.
        // pull() se invoca desde hilos de fondo (MainWindow.triggerSync).
        Runnable applyCaches = () -> {
            if (!Objects.equals(familyId, session.getFamilyId())) {
                return;
            }
            recipeRepo.updateFromSync(accumulator.recipes, accumulator.ingredients, accumulator.steps);
            recipeRepo.updatePhotosFromSync(accumulator.recipePhotos);
            stockRepo.updateFromSync(accumulator.stockItems);
            menuRepository.updateFromSync(accumulator.menuItems);
            shoppingListRepository.updateFromSync(accumulator.shoppingLists, accumulator.shoppingListItems);
            favoriteRepository.updateFromSync(accumulator.favoriteRecipes);
            noteRepository.updateFromSync(accumulator.familyNotes);
            if (accumulator.cursor() != null) {
                session.setLastSyncTime(accumulator.cursor());
            }
        };
        if (Platform.isFxApplicationThread()) {
            applyCaches.run();
        } else {
            Platform.runLater(applyCaches);
        }
    }

    /** Descarga todas las páginas desde el cursor guardado, sin tocar las cachés ni la sesión. */
    SyncAccumulator download(String familyId) throws ApiException {
        String cursor = session.getLastSyncTime();
        SyncAccumulator accumulator = new SyncAccumulator();
        String serverTime = null;

        for (int page = 0; page < MAX_PULL_PAGES; page++) {
            SyncDtos.SyncPullResponse response = api.get(
                    buildPullPath(familyId, cursor),
                    SyncDtos.SyncPullResponse.class);
            accumulator.add(response);
            // La de la primera página: la descarga puede durar más que el margen que el servidor resta a
            // serverTime, y una posterior dejaría atrás lo confirmado después de leer las primeras.
            if (serverTime == null) {
                serverTime = response.serverTime();
            }
            if (!response.hasMore()) {
                accumulator.cursor = serverTime;
                break;
            }
            if (response.nextSince() == null || response.nextSince().isBlank()
                    || response.nextSince().equals(cursor)) {
                break;
            }
            cursor = response.nextSince();
            // En el tope de páginas se guarda el avance: la próxima descarga sigue desde aquí en vez de repetirlas.
            if (page == MAX_PULL_PAGES - 1) {
                accumulator.cursor = Instant.parse(cursor).isBefore(Instant.parse(serverTime)) ? cursor : serverTime;
            }
        }

        return accumulator;
    }

    /** Push local changes. Currently sends empty collections — offline queue not yet implemented. */
    public void push() throws ApiException {
        String familyId = session.getFamilyId();
        var request = new SyncDtos.SyncPushRequest(List.of(), List.of(), List.of());
        api.post("api/v1/families/" + familyId + "/sync/push", request, SyncDtos.SyncPullResponse.class);
    }

    private String buildPullPath(String familyId, String since) {
        StringBuilder path = new StringBuilder("api/v1/families/")
                .append(familyId)
                .append("/sync/pull?limit=")
                .append(PULL_PAGE_SIZE);
        if (since != null && !since.isBlank()) {
            path.append("&since=").append(URLEncoder.encode(since, StandardCharsets.UTF_8));
        }
        return path.toString();
    }

    static final class SyncAccumulator {
        private String cursor;
        private final List<org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeDto> recipes = new ArrayList<>();
        private final List<org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeIngredientDto> ingredients = new ArrayList<>();
        private final List<org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos.RecipeStepDto> steps = new ArrayList<>();
        private final List<org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto> stockItems = new ArrayList<>();
        private final List<SyncDtos.MenuDtos.MenuItemDto> menuItems = new ArrayList<>();
        private final List<SyncDtos.ShoppingDtos.ShoppingListDto> shoppingLists = new ArrayList<>();
        private final List<SyncDtos.ShoppingDtos.ShoppingListItemDto> shoppingListItems = new ArrayList<>();
        private final List<SyncDtos.FavoriteDtos.FavoriteRecipeDto> favoriteRecipes = new ArrayList<>();
        private final List<SyncDtos.NoteDtos.FamilyNoteDto> familyNotes = new ArrayList<>();
        private final List<SyncDtos.PhotoDtos.RecipePhotoDto> recipePhotos = new ArrayList<>();

        /** Cursor de la próxima descarga, o null si esta quedó incompleta. */
        String cursor() {
            return cursor;
        }

        private void add(SyncDtos.SyncPullResponse response) {
            addAll(recipes, response.recipes());
            addAll(ingredients, response.ingredients());
            addAll(steps, response.steps());
            addAll(stockItems, response.stockItems());
            addAll(menuItems, response.menuItems());
            addAll(shoppingLists, response.shoppingLists());
            addAll(shoppingListItems, response.shoppingListItems());
            addAll(favoriteRecipes, response.favoriteRecipes());
            addAll(familyNotes, response.familyNotes());
            addAll(recipePhotos, response.recipePhotos());
        }

        private static <T> void addAll(List<T> target, List<T> source) {
            if (source != null) {
                target.addAll(source);
            }
        }
    }
}
