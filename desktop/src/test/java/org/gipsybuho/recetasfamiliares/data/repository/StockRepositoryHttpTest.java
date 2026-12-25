package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos.StockItemDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StockRepositoryHttpTest {

    /** Con más de cien productos el servidor los reparte en páginas. */
    @Test
    void loadsEveryPage() throws Exception {
        Preferences prefs = Preferences.userRoot().node("recetas-familiares-stock-test-" + UUID.randomUUID());
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(json("{\"items\":[{\"id\":\"s1\",\"name\":\"Harina\"}],\"totalPages\":2}"));
            server.enqueue(json("{\"items\":[{\"id\":\"s2\",\"name\":\"Leche\"}],\"totalPages\":2}"));
            server.start();
            AppSession session = new AppSession(prefs);
            session.setTokens("token", "refresh");
            StockRepository repository = new StockRepository(new ApiClient(session, server.url("/").toString()), session);

            assertEquals(List.of("s1", "s2"), repository.load().stream().map(StockItemDto::id).toList());
            assertEquals(2, server.getRequestCount());
        } finally {
            prefs.removeNode();
            prefs.flush();
        }
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
