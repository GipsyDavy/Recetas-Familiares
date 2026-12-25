package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Quién es la persona se guarda en la sesión, pero solo en la que lo preguntó. */
class UserRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private UserRepository repository;
    private Runnable whileAsking = () -> {};

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-user-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token-ana", "refresh-ana");
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                whileAsking.run();
                return new MockResponse().setHeader("Content-Type", "application/json").setBody("""
                        {"id":"ana","email":"ana@example.test","displayName":"Ana","avatarUrl":"http://localhost/ana.jpg"}
                        """);
            }
        });
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new UserRepository(client, session);
    }

    @AfterEach
    void tearDown() throws Exception {
        client.shutdown();
        server.shutdown();
        prefs.removeNode();
        prefs.flush();
    }

    @Test
    void loQueSeSabeDeLaPersonaSeGuarda() throws Exception {
        repository.fetchMe(session.scope());

        assertProfile("ana", "Ana", "ana@example.test", "http://localhost/ana.jpg");
    }

    @Test
    void siMientrasTantoHaEntradoOtraPersonaNoSeCambiaLaSuya() throws Exception {
        AppSession.Scope ana = session.scope();
        whileAsking = () -> {
            session.clear();
            session.setTokens("token-berta", "refresh-berta");
            session.setUserId("berta");
            session.setUserInfo("Berta", "berta@example.test");
            session.setAvatarUrl("http://localhost/berta.jpg");
        };

        repository.fetchMe(ana);
        assertProfile("berta", "Berta", "berta@example.test", "http://localhost/berta.jpg");
    }

    /** Pedido por Ana, pero el hilo empieza cuando ya está Berta. */
    @Test
    void loPedidoAntesDeSalirNoCambiaALaPersonaSiguiente() {
        AppSession.Scope ana = session.scope();
        session.clear();
        session.setTokens("token-berta", "refresh-berta");

        assertThrows(ApiException.class, () -> repository.updateDisplayName(ana, "Ana María"));
        assertThrows(ApiException.class, () -> repository.uploadAvatar(ana, new java.io.File("pom.xml")));
        assertThrows(ApiException.class, () -> repository.fetchMe(ana));

        assertEquals(0, server.getRequestCount());
    }

    private void assertProfile(String id, String name, String email, String avatar) {
        for (AppSession seen : new AppSession[]{session, new AppSession(prefs)}) {
            assertEquals(id, seen.getUserId());
            assertEquals(name, seen.getDisplayName());
            assertEquals(email, seen.getEmail());
            assertEquals(avatar, seen.getAvatarUrl());
        }
    }
}
