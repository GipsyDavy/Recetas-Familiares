package org.gipsybuho.recetasfamiliares.core;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.RecipeDtos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiClientHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-api-client-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        if (client != null) {
            client.shutdown();
        }
        if (server != null) {
            server.shutdown();
        }
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    @Test
    void getTras401RefrescaTokenReintentaYGuardaSesion() throws Exception {
        session.setTokens("expired-token", "refresh-1");
        server.enqueue(new MockResponse().setResponseCode(401).setBody("expired"));
        server.enqueue(jsonResponse("""
                {
                  "accessToken": "fresh-token",
                  "refreshToken": "refresh-2",
                  "user": {"id": "u1", "email": "emma@example.test", "displayName": "Emma"},
                  "family": {"id": "fam-1", "name": "Familia"},
                  "familyId": "fam-1"
                }
                """));
        server.enqueue(jsonResponse("""
                {"items": [], "page": 0, "size": 30, "totalItems": 0, "totalPages": 1}
                """));

        RecipeDtos.RecipePageResponse response = client.get("api/v1/recipes", RecipeDtos.RecipePageResponse.class);

        assertEquals(0, response.items().size());
        assertEquals("fresh-token", session.getAccessToken());
        assertEquals("refresh-2", session.getRefreshToken());

        RecordedRequest first = server.takeRequest();
        RecordedRequest refresh = server.takeRequest();
        RecordedRequest retry = server.takeRequest();
        assertEquals("/api/v1/recipes", first.getPath());
        assertEquals("Bearer expired-token", first.getHeader("Authorization"));
        assertEquals("/api/v1/auth/refresh", refresh.getPath());
        assertNull(refresh.getHeader("Authorization"));
        assertEquals("Bearer fresh-token", retry.getHeader("Authorization"));
    }

    @Test
    void getTras401ConRefreshFallidoLimpiaSesion() throws Exception {
        session.setTokens("expired-token", "bad-refresh");
        session.setFamilyId("fam-1");
        server.enqueue(new MockResponse().setResponseCode(401).setBody("expired"));
        server.enqueue(new MockResponse().setResponseCode(401).setBody("bad refresh"));

        ApiException error = assertThrows(
                ApiException.class,
                () -> client.get("api/v1/recipes", RecipeDtos.RecipePageResponse.class)
        );

        assertEquals(401, error.getHttpStatus());
        assertFalse(session.isLoggedIn());
        assertNull(session.getAccessToken());
        assertNull(session.getRefreshToken());
        assertNull(session.getFamilyId());
        assertEquals("/api/v1/recipes", server.takeRequest().getPath());
        assertEquals("/api/v1/auth/refresh", server.takeRequest().getPath());
    }

    /** Renovar tarda: si entretanto se ha salido y ha entrado otra persona, ni se le cambia la sesión ni se le cierra. */
    @Test
    void renovarLaSesionDeAntesNoTocaLaDeAhora() {
        for (MockResponse answer : new MockResponse[]{new MockResponse().setResponseCode(401),
                jsonResponse("{\"accessToken\": \"nuevo-ana\", \"refreshToken\": \"nuevo-ana\"}")}) {
            session.clear();
            session.setTokens("token-ana", "refresh-ana");
            server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
                @Override
                public MockResponse dispatch(RecordedRequest request) {
                    if (!"/api/v1/auth/refresh".equals(request.getPath())) {
                        return new MockResponse().setResponseCode(401);
                    }
                    session.clear();
                    session.setTokens("token-berta", "refresh-berta");
                    return answer;
                }
            });

            assertThrows(ApiException.class, () -> client.get("api/v1/recipes", RecipeDtos.RecipePageResponse.class));

            assertEquals("token-berta", session.getAccessToken());
            assertEquals("refresh-berta", session.getRefreshToken());
        }
    }

    /**
     * Ana sale justo antes de cada paso de su petición, y entra Berta, en el mismo servidor o en otro. Lo de Ana no puede
     * llegar al servidor nuevo, ni salir con la cuenta de Berta, ni cerrarle la sesión.
     */
    @Test
    void siSaleAMediasNadaVaConOtraCuentaNiAOtroServidor() throws Throwable {
        MockWebServer other = new MockWebServer();
        other.start();
        InterruptedSession ana = new InterruptedSession(prefs);
        java.util.concurrent.atomic.AtomicReference<MockWebServer> chosen = new java.util.concurrent.atomic.AtomicReference<>(server);
        java.util.List<String> atHome = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.List<String> atOther = new java.util.concurrent.CopyOnWriteArrayList<>();
        server.setDispatcher(ana.answering(atHome));
        other.setDispatcher(ana.answering(atOther));
        ApiClient api = new ApiClient(ana, () -> {
            ana.step();
            return chosen.get().url("/").toString();
        });
        String image = server.url("/uploads/chat/de-ana.jpg").toString();
        var recipes = new org.gipsybuho.recetasfamiliares.data.repository.RecipeRepository(api, ana);
        java.io.File photo = new java.io.File("pom.xml");
        java.util.Map<String, org.junit.jupiter.api.function.ThrowingConsumer<AppSession.Scope>> requests = java.util.Map.of(
                "foto de receta: ver", who -> recipes.loadPhotos("de-ana", "r1"),
                "foto de receta: subir", who -> recipes.uploadPhoto("de-ana", "r1", photo, "image/png", null),
                "foto de receta: borrar", who -> recipes.deletePhoto("de-ana", "r1", "p1"),
                "general", who -> api.put("api/v1/recipes/de-ana", "hola de ana"),
                "con su cuenta", who -> api.as(who).put("api/v1/recipes/de-ana", "hola de ana"),
                "imagen", who -> api.fetchImage(image),
                "imagen con su cuenta", who -> api.as(who).fetchImage(image));
        int interruptions = 0;
        try {
            for (var request : requests.entrySet()) {
                for (boolean moves : new boolean[]{false, true}) {
                    // Sin cuenta fijada, la petición es de quien esté al empezar: su primer paso es preguntarlo
                    for (int step = request.getKey().endsWith("con su cuenta") ? 0 : 1; ; step++) {
                        chosen.set(server);
                        ana.clear();
                        ana.setTokens("token-ana", "refresh-ana");
                        atHome.clear();
                        atOther.clear();
                        AppSession.Scope who = ana.scope();
                        ana.interruptAt(step, () -> {
                            ana.clear();
                            if (moves) {
                                chosen.set(other);
                            }
                            ana.setTokens("token-berta", "refresh-berta");
                        });

                        try {
                            request.getValue().accept(who);
                        } catch (ApiException | com.google.gson.JsonParseException expected) {
                            // La petición de quien ya no está puede fallar; lo que importa es qué ha llegado y a dónde
                        }

                        String where = request.getKey() + (moves ? ", con otro servidor" : "") + ", paso " + step;
                        if (!ana.interrupted()) {
                            // Las fotos de recetas van por un cliente que no renueva
                            assertEquals(where.startsWith("foto") ? "token-ana" : "token-ana-2", ana.getAccessToken(), where);
                            break;
                        }
                        interruptions++;
                        assertEquals("token-berta", ana.getAccessToken(), where);
                        assertEquals("refresh-berta", ana.getRefreshToken(), where);
                        assertFalse(atHome.toString().contains("berta"), where + ": " + atHome);
                        assertFalse(atOther.toString().contains("berta"), where + ": " + atOther);
                        assertFalse(atOther.toString().contains("ana"), where + ": " + atOther);
                    }
                }
            }
        } finally {
            api.shutdown();
            other.shutdown();
        }
        org.junit.jupiter.api.Assertions.assertTrue(interruptions > 40, "interrupciones: " + interruptions);
    }

    @Test
    void sinSesionNoSeEnviaNada() {
        session.setTokens("token-ana", "refresh-ana");
        session.clear();

        assertEquals(401, assertThrows(ApiException.class, () -> client.put("api/v1/recipes/r1", "hola")).getHttpStatus());
        assertEquals(401, assertThrows(ApiException.class, () -> new org.gipsybuho.recetasfamiliares.data.repository
                .RecipeRepository(client, session).loadPhotos("f1", "r1")).getHttpStatus());
        assertEquals(401, assertThrows(ApiException.class,
                () -> client.fetchImage(server.url("/uploads/recipe.jpg").toString())).getHttpStatus());
        assertEquals(0, server.getRequestCount());
    }

    /** Lo que no lleva cuenta no la usa aunque el servidor la pida, ni cierra la que haya abierta. */
    @Test
    void unaPeticionPublicaRechazadaNoUsaNiCierraLaSesion() throws Exception {
        session.setTokens("token-ana", "refresh-ana");
        for (org.junit.jupiter.api.function.Executable request : java.util.List.<org.junit.jupiter.api.function.Executable>of(
                () -> client.getPublic("api/v1/app-version", String.class),
                () -> client.postAuth("api/v1/auth/password-reset/request", "hola", String.class))) {
            int before = server.getRequestCount();
            for (int i = 0; i < 4; i++) {
                server.enqueue(new MockResponse().setResponseCode(401));
            }

            assertThrows(ApiException.class, request);

            assertEquals(1, server.getRequestCount() - before);
            assertNull(server.takeRequest().getHeader("Authorization"));
            assertEquals("token-ana", session.getAccessToken());
            server.setDispatcher(new okhttp3.mockwebserver.QueueDispatcher());
        }
    }

    @Test
    void fetchImageSoloEnviaAuthorizationAlOrigenDelApi() throws Exception {
        session.setTokens("access-token", "refresh-token");
        server.enqueue(new MockResponse().setResponseCode(200).setBody("api-image"));
        MockWebServer external = new MockWebServer();
        external.start();
        try {
            external.enqueue(new MockResponse().setResponseCode(200).setBody("external-image"));

            byte[] apiBytes = client.fetchImage(server.url("/uploads/recipe.jpg").toString());
            byte[] externalBytes = client.fetchImage(external.url("/uploads/recipe.jpg").toString());

            assertArrayEquals("api-image".getBytes(StandardCharsets.UTF_8), apiBytes);
            assertArrayEquals("external-image".getBytes(StandardCharsets.UTF_8), externalBytes);
            assertEquals("Bearer access-token", server.takeRequest().getHeader("Authorization"));
            assertNull(external.takeRequest().getHeader("Authorization"));
        } finally {
            external.shutdown();
        }
    }

    @Test
    void fetchImageReescribeUploadsDeChatAlOrigenDelApi() throws Exception {
        session.setTokens("access-token", "refresh-token");
        server.enqueue(new MockResponse().setResponseCode(200).setBody("chat-image"));

        byte[] bytes = client.fetchImage("http://localhost:8080/uploads/chat/fam-1/message-1.jpg?ignored=1#fragment");

        assertArrayEquals("chat-image".getBytes(StandardCharsets.UTF_8), bytes);
        RecordedRequest request = server.takeRequest();
        assertEquals("/uploads/chat/fam-1/message-1.jpg", request.getPath());
        assertEquals("Bearer access-token", request.getHeader("Authorization"));
    }

    @Test
    void fetchImageNoReescribeUrlExternaAunqueUseUploadsNoChat() throws Exception {
        session.setTokens("access-token", "refresh-token");
        MockWebServer external = new MockWebServer();
        external.start();
        try {
            external.enqueue(new MockResponse().setResponseCode(200).setBody("external-image"));

            byte[] bytes = client.fetchImage(external.url("/uploads/recipe.jpg").toString());

            assertArrayEquals("external-image".getBytes(StandardCharsets.UTF_8), bytes);
            assertNull(external.takeRequest().getHeader("Authorization"));
            assertEquals(0, server.getRequestCount());
        } finally {
            external.shutdown();
        }
    }

    /** Avisa de cada paso de una petición, para poder cambiar la sesión justo ahí. */
    private static final class InterruptedSession extends AppSession {
        private int left;
        private Runnable change;

        InterruptedSession(Preferences prefs) {
            super(prefs);
        }

        void interruptAt(int step, Runnable change) {
            this.left = step;
            this.change = change;
        }

        boolean interrupted() {
            boolean done = change == null;
            change = null;
            return done;
        }

        void step() {
            if (change != null && left-- == 0) {
                Runnable now = change;
                change = null;
                now.run();
            }
        }

        /** Caduca el primer token de Ana, así que cada petición pasa también por la renovación. */
        okhttp3.mockwebserver.Dispatcher answering(java.util.List<String> seen) {
            return new okhttp3.mockwebserver.Dispatcher() {
                @Override
                public MockResponse dispatch(RecordedRequest request) {
                    String sent = request.getHeader("Authorization");
                    seen.add(request.getPath() + " " + sent + " " + request.getBody().readUtf8());
                    step();
                    if ("/api/v1/auth/refresh".equals(request.getPath())) {
                        return jsonResponse("{\"accessToken\": \"token-ana-2\", \"refreshToken\": \"refresh-ana-2\"}");
                    }
                    return "Bearer token-ana".equals(sent) || sent == null
                            ? new MockResponse().setResponseCode(401) : new MockResponse().setResponseCode(200).setBody("bien");
                }
            };
        }

        @Override
        public Scope scope() {
            step();
            return super.scope();
        }

        @Override
        public String getAccessToken() {
            step();
            return super.getAccessToken();
        }

        @Override
        public boolean isCurrent(Scope scope) {
            step();
            return super.isCurrent(scope);
        }

        @Override
        public String accessTokenOf(Scope scope) {
            step();
            return super.accessTokenOf(scope);
        }

        @Override
        public String refreshTokenOf(Scope scope) {
            step();
            return super.refreshTokenOf(scope);
        }
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(body);
    }
}
