package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.NoteDtos.FamilyNoteDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoteRepositoryHttpTest {

    /** Con más de cien notas el servidor las reparte en páginas. */
    @Test
    void loadsEveryPage() throws Exception {
        Preferences prefs = Preferences.userRoot().node("recetas-familiares-notes-test-" + UUID.randomUUID());
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(json("{\"items\":[{\"id\":\"s1\",\"title\":\"Caldo\"}],\"totalPages\":2}"));
            server.enqueue(json("{\"items\":[{\"id\":\"s2\",\"title\":\"Horno\"}],\"totalPages\":2}"));
            server.start();
            AppSession session = new AppSession(prefs);
            session.setTokens("token", "refresh");
            NoteRepository repository = new NoteRepository(new ApiClient(session, server.url("/").toString()), session);

            assertEquals(List.of("s1", "s2"), repository.loadAll().stream().map(FamilyNoteDto::id).toList());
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
