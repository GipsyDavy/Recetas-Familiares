package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SyncRepositoryPagingTest {

    private Preferences prefs;
    private MockWebServer server;
    private ApiClient client;
    private SyncRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-sync-repo-test-" + UUID.randomUUID());
        AppSession session = new AppSession(prefs);
        session.setTokens("token", "refresh");
        session.setFamilyId("fam-1");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new SyncRepository(client, session, null, null, null, null, null, null);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (client != null) client.shutdown();
        if (server != null) server.shutdown();
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    /**
     * La descarga puede durar más que el margen del servidor: con la hora de la última página
     * quedaría atrás lo que se confirmó mientras tanto.
     */
    @Test
    void elCursorDeUnaDescargaConVariasPaginasEsLaHoraDeLaPrimera() throws Exception {
        server.enqueue(page("2026-07-05T10:00:00Z", "2026-07-04T10:00:00Z"));
        server.enqueue(page("2026-07-05T10:05:00Z", null));

        assertEquals("2026-07-05T10:00:00Z", repository.download("fam-1").cursor());
        assertEquals(2, server.getRequestCount());
    }

    @Test
    void unaDescargaIncompletaNoTieneCursor() throws Exception {
        for (int i = 0; i < 2; i++) server.enqueue(page("2026-07-05T10:00:00Z", "2026-07-04T10:00:00Z"));

        assertNull(repository.download("fam-1").cursor());
    }

    /** Con más de 50 páginas se guarda el avance: si no, cada descarga repetiría siempre las mismas. */
    @Test
    void alLlegarAlTopeDePaginasLaSiguienteDescargaSigueDesdeElAvance() throws Exception {
        for (int i = 0; i < 50; i++) {
            server.enqueue(page("2026-07-05T10:00:00Z", "2026-07-04T10:%02d:00.5Z".formatted(i)));
        }

        assertEquals("2026-07-04T10:49:00.5Z", repository.download("fam-1").cursor());
    }

    /** El avance no pasa de la hora de la primera página: dejaría atrás lo confirmado mientras tanto. */
    @Test
    void elAvanceAlLlegarAlTopeNoPasaDeLaHoraDeLaPrimeraPagina() throws Exception {
        for (int i = 0; i < 50; i++) {
            server.enqueue(page("2026-07-05T10:00:00Z", "2026-07-05T10:%02d:00.5Z".formatted(i)));
        }

        assertEquals("2026-07-05T10:00:00Z", repository.download("fam-1").cursor());
    }

    private static MockResponse page(String serverTime, String nextSince) {
        String next = nextSince == null ? "null" : "\"" + nextSince + "\"";
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(
                "{\"serverTime\":\"%s\",\"hasMore\":%s,\"nextSince\":%s}".formatted(serverTime, nextSince != null, next));
    }
}
