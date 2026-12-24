package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Cerrar sesión: el servidor deja de aceptar el token de renovación, y aquí no queda nada aunque no conteste. */
class AuthRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private AuthRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-auth-repo-test-" + UUID.randomUUID());
        session = new AppSession(prefs);
        session.setTokens("acceso", "renovacion");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new AuthRepository(client, session);
    }

    @AfterEach
    void tearDown() throws Exception {
        client.shutdown();
        server.shutdown();
        prefs.removeNode();
        prefs.flush();
    }

    @Test
    void alSalirSeRevocaElTokenDeRenovacion() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.logout();

        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("/api/v1/auth/logout", request.getPath());
        assertEquals("{\"refreshToken\":\"renovacion\"}", request.getBody().readUtf8());
        assertNull(request.getHeader("Authorization"), "El de acceso puede haber caducado, y no hace falta");
        assertNull(session.getAccessToken());
        assertNull(session.getRefreshToken());
    }

    @Test
    void siElServidorNoContestaSeSaleIgual() {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

        assertTimeoutPreemptively(Duration.ofSeconds(3), repository::logout);

        assertNull(session.getAccessToken());
        assertNull(session.getRefreshToken());
    }

    @Test
    void sinSesionNoSePideNada() throws Exception {
        session.clear();

        repository.logout();

        assertNull(server.takeRequest(700, TimeUnit.MILLISECONDS));
    }
}
