package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.data.cache.SimpleCache;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class FavoriteRepository {

    private final ApiClient api;
    private final AppSession session;
    private final SimpleCache<SyncDtos.FavoriteDtos.FavoriteRecipeDto> cache = new SimpleCache<>();

    public FavoriteRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    public SimpleCache<SyncDtos.FavoriteDtos.FavoriteRecipeDto> getCache() { return cache; }

    /**
     * Los favoritos de la familia. Hay que pedirlos al arrancar: el cursor de sincronización se guarda entre
     * arranques y el pull solo trae lo que haya cambiado después.
     */
    public List<SyncDtos.FavoriteDtos.FavoriteRecipeDto> loadAll(String familyId) throws ApiException {
        List<SyncDtos.FavoriteDtos.FavoriteRecipeDto> all = new ArrayList<>();
        int totalPages = 1;
        for (int index = 0; index < totalPages; index++) {
            // El backend limita size a 100 (@Max); 200 provocaba un 400 silencioso.
            String path = "api/v1/families/" + familyId + "/favorite-recipes?page=" + index + "&size=100";
            SyncDtos.FavoriteDtos.FavoritePageResponse page =
                    api.get(path, SyncDtos.FavoriteDtos.FavoritePageResponse.class);
            if (page.items() != null) page.items().stream().filter(f -> !f.deleted()).forEach(all::add);
            totalPages = page.totalPages();
        }
        return all;
    }

    // La caché está enlazada a la pantalla: quien llama la cambia en el hilo de JavaFX.

    public Optional<SyncDtos.FavoriteDtos.FavoriteRecipeDto> findByRecipeId(String recipeId) {
        return cache.getItems().stream().filter(f -> recipeId.equals(f.recipeId())).findFirst();
    }

    public SyncDtos.FavoriteDtos.FavoriteRecipeDto add(String recipeId) throws ApiException {
        String familyId = session.getFamilyId();
        var req = new SyncDtos.FavoriteDtos.AddFavoriteRequest(recipeId);
        return api.post("api/v1/families/" + familyId + "/favorite-recipes", req,
                SyncDtos.FavoriteDtos.FavoriteRecipeDto.class);
    }

    public void remove(String favoriteId) throws ApiException {
        String familyId = session.getFamilyId();
        api.delete("api/v1/families/" + familyId + "/favorite-recipes/" + favoriteId);
    }

    public void updateFromSync(List<SyncDtos.FavoriteDtos.FavoriteRecipeDto> items) {
        cache.mergeById(items, SyncDtos.FavoriteDtos.FavoriteRecipeDto::id,
                SyncDtos.FavoriteDtos.FavoriteRecipeDto::deleted);
    }

    public void clearCache() {
        cache.clear();
    }
}
