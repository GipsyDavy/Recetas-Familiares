package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.FavoriteDtos.FavoriteRecipeDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FavoriteRepositoryHttpTest {

    /** Con más de cien favoritos el servidor los reparte en páginas, y los borrados no son favoritos. */
    @Test
    void loadsEveryPageAndLeavesTheCacheToTheScreen() throws Exception {
        Preferences prefs = Preferences.userRoot().node("recetas-familiares-favorites-test-" + UUID.randomUUID());
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(json("{\"items\":[{\"id\":\"f1\",\"recipeId\":\"r1\"},{\"id\":\"f2\",\"recipeId\":\"r2\",\"deleted\":true}],\"totalPages\":2}"));
            server.enqueue(json("{\"items\":[{\"id\":\"f3\",\"recipeId\":\"r3\"}],\"totalPages\":2}"));
            server.start();
            AppSession session = new AppSession(prefs);
            session.setTokens("token", "refresh");
            FavoriteRepository repository = new FavoriteRepository(new ApiClient(session, server.url("/").toString()), session);

            List<FavoriteRecipeDto> favorites = repository.loadAll("familia");

            assertEquals(List.of("r1", "r3"), favorites.stream().map(FavoriteRecipeDto::recipeId).toList());
            assertEquals("/api/v1/families/familia/favorite-recipes?page=0&size=100", server.takeRequest().getPath());
            assertEquals("/api/v1/families/familia/favorite-recipes?page=1&size=100", server.takeRequest().getPath());
            assertEquals(List.of(), List.copyOf(repository.getCache().getItems()));
        } finally {
            prefs.removeNode();
            prefs.flush();
        }
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
