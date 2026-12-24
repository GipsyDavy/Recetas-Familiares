package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo que se escribe va a la familia y con la cuenta de cuando se escribió, aunque se cambie antes de que salga. */
class ChatRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private ChatRepository repository;
    private AppSession.Scope garcia;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-chat-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token-ana", "refresh-ana");
        session.setFamilyId("garcia");
        garcia = session.scope();
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new ChatRepository(client, session);
    }

    @AfterEach
    void tearDown() throws Exception {
        client.shutdown();
        server.shutdown();
        prefs.removeNode();
        prefs.flush();
    }

    @Test
    void loEscritoParaUnaFamiliaNoSaleHaciaOtra(@TempDir Path folder) throws Exception {
        File photo = Files.write(folder.resolve("foto.png"), new byte[]{1, 2, 3}).toFile();
        session.setFamilyId("lopez");
        for (int i = 0; i < 6; i++) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{}"));
        }
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.send(garcia, "Hola", "id-1");
        repository.sendImage(garcia, "", photo, "id-2");
        repository.edit(garcia, "m1", "Hola, familia");
        repository.delete(garcia, "m1");
        repository.loadHistory(garcia, null, 30);
        repository.export(garcia);
        repository.clear(garcia);

        for (String end : List.of("/messages", "/messages/images", "/messages/m1", "/messages/m1", "/messages?limit=30", "/export", "/clear")) {
            RecordedRequest request = server.takeRequest();
            assertEquals("/api/v1/families/garcia/chat" + end, request.getPath());
            if (end.equals("/messages")) assertTrue(request.getBody().readUtf8().contains("\"id\":\"id-1\""));
            if (end.equals("/messages/images")) assertTrue(request.getBody().readUtf8().contains("id-2"));
        }
    }

    @Test
    void loEscritoConUnaCuentaNoSaleConOtra(@TempDir Path folder) throws Exception {
        File photo = Files.write(folder.resolve("foto.png"), new byte[]{1, 2, 3}).toFile();
        session.clear();
        session.setTokens("token-berta", "refresh-berta");
        session.setFamilyId("garcia"); // la misma familia: el servidor lo aceptaría

        for (Executable late : List.<Executable>of(() -> repository.send(garcia, "Hola", "id-1"), () -> repository.sendImage(garcia, "", photo, "id-2"),
                () -> repository.clear(garcia), () -> repository.export(garcia))) {
            assertThrows(ApiException.class, late);
        }

        assertEquals(0, server.getRequestCount());
    }

    /** Una foto tarda: el token puede caducar y la cuenta cambiar mientras sube. */
    @Test
    void siLaCuentaCambiaMientrasSubeNoSeRepiteConLaNueva() throws Exception {
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                session.clear();
                session.setTokens("token-berta", "refresh-berta");
                return new MockResponse().setResponseCode(401);
            }
        });

        ApiException error = assertThrows(ApiException.class, () -> repository.send(garcia, "Hola", "id-1"));

        assertEquals(401, error.getHttpStatus());
        assertEquals(1, server.getRequestCount());
        assertEquals("Bearer token-ana", server.takeRequest().getHeader("Authorization"));
        assertEquals("token-berta", session.getAccessToken());
    }

    @Test
    void sinFamiliaNoSePideNada() {
        session.setFamilyId(null);

        assertThrows(IllegalStateException.class, () -> repository.send(session.scope(), "Hola", "id-1"));
        assertEquals(0, server.getRequestCount());
    }
}
