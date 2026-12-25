package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.core.FamilyRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private FamilyRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-family-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token", "refresh");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new FamilyRepository(client, session);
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

    @Test
    void createFamilyEnviaNombreYDevuelveFamiliaCreada() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"id":"f9","name":"Nueva","role":"OWNER","avatarUrl":null}
                        """));

        FamilyDtos.FamilyResponse created = repository.createFamily(session.scope(), "Nueva");

        assertEquals("f9", created.id());
        assertEquals("OWNER", created.role());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/api/v1/families", request.getPath());
        assertTrue(request.getBody().readUtf8().contains("\"name\":\"Nueva\""));
    }

    @Test
    void createFamilySinPermisoPropagaApiException403() {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("denied"));

        ApiException error = assertThrows(ApiException.class, () -> repository.createFamily(session.scope(), "Nueva"));

        assertEquals(403, error.getHttpStatus());
    }

    /** Ana es propietaria en su familia y miembro en la otra; Berta es miembro. */
    private void answerFamilies(Runnable meanwhile) {
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                meanwhile.run();
                return new MockResponse().setHeader("Content-Type", "application/json").setBody("""
                        [{"id":"lopez","name":"López","role":"MEMBER"},{"id":"garcia","name":"García","role":"OWNER"}]
                        """);
            }
        });
    }

    @Test
    void elRolEsElDeLaFamiliaAbierta() {
        answerFamilies(() -> {});
        for (String[] open : new String[][]{{"garcia", "garcia", "OWNER"}, {"lopez", "lopez", "MEMBER"}, {null, "lopez", "MEMBER"}}) {
            session.setFamilyRole(null);
            session.setFamilyId(open[0]);

            repository.detectAndSaveRole(session.scope());

            assertEquals(open[1], session.getFamilyId());
            assertEquals(FamilyRole.valueOf(open[2]), session.getFamilyRole());
        }
    }

    /** Expulsada de la familia abierta: el rol que tenga en otra no le deja administrar esta. */
    @Test
    void siYaNoEstaEnLaFamiliaNoSeUsaElRolDeOtra() {
        server.enqueue(new MockResponse().setBody("[{\"id\":\"garcia\",\"name\":\"García\",\"role\":\"OWNER\"}]"));
        session.setFamilyId("lopez");
        session.setFamilyRole(FamilyRole.ADMIN);

        repository.detectAndSaveRole(session.scope());

        assertEquals("lopez", session.getFamilyId());
        assertEquals(FamilyRole.MEMBER, session.getFamilyRole());
    }

    @Test
    void elRolQueLlegaTardeNoCambiaElDeAhora() {
        session.setFamilyId("garcia");
        session.setFamilyRole(FamilyRole.OWNER);
        AppSession.Scope inGarcia = session.scope();
        answerFamilies(() -> {
            session.setFamilyId("lopez");
            session.setFamilyRole(FamilyRole.MEMBER);
        });

        repository.detectAndSaveRole(inGarcia);
        assertEquals(FamilyRole.MEMBER, session.getFamilyRole());
        assertEquals("lopez", session.getFamilyId());

        session.setFamilyId("garcia");
        AppSession.Scope ana = session.scope();
        answerFamilies(() -> {
            session.clear();
            session.setTokens("token-berta", "refresh-berta");
            session.setFamilyId("garcia");
        });
        repository.detectAndSaveRole(ana);
        assertNull(session.getFamilyRole());
        assertEquals("garcia", session.getFamilyId());
    }

    /** Ana ha salido antes de que el hilo empiece: ni se pregunta con la cuenta de Berta ni se le pone un rol. */
    @Test
    void elRolNoSePreguntaConLaCuentaDeOtraPersona() {
        AppSession.Scope ana = session.scope();
        session.clear();
        session.setTokens("token-berta", "refresh-berta");

        repository.detectAndSaveRole(ana);

        assertNull(session.getFamilyRole());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void sinConexionElRolQueFaltaEsElQueMenosPermite() {
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(500));

        repository.detectAndSaveRole(session.scope());
        assertEquals(FamilyRole.MEMBER, session.getFamilyRole());

        session.setFamilyRole(FamilyRole.OWNER);
        repository.detectAndSaveRole(session.scope());
        assertEquals(FamilyRole.OWNER, session.getFamilyRole());
    }

    /** Se decidió mirando a una familia y con una cuenta: con el diálogo abierto pueden cambiar las dos. */
    @Test
    void losCambiosDeMiembrosVanALaFamiliaYLaCuentaDeCuandoSePidieron() throws Exception {
        session.setFamilyId("garcia");
        AppSession.Scope inGarcia = session.scope();
        session.setFamilyId("lopez");
        java.util.List<org.junit.jupiter.api.function.Executable> changes = java.util.List.of(
                () -> repository.updateMemberRole(inGarcia, "luis", "ADMIN"),
                () -> repository.updateMember(inGarcia, "luis", "Luis", "luis@example.test", "NONE", null),
                () -> repository.inviteMember(inGarcia, "eva@example.test", "Eva", "una-clave-larga", "MEMBER"),
                () -> repository.removeMember(inGarcia, "luis"),
                () -> repository.markSectionSeen(inGarcia, "RECIPE"),
                () -> repository.uploadAvatar(inGarcia, new java.io.File("pom.xml")));
        for (var change : changes) {
            server.enqueue(new MockResponse().setResponseCode(204));
            assertDoesNotThrow(change);
            assertTrue(server.takeRequest().getPath().startsWith("/api/v1/families/garcia/"));
        }

        session.clear();
        session.setTokens("token-berta", "refresh-berta");
        int sent = server.getRequestCount();
        for (var change : changes) {
            assertThrows(ApiException.class, change);
        }
        assertThrows(ApiException.class, () -> repository.createFamily(inGarcia, "Nueva"));
        assertEquals(sent, server.getRequestCount());
    }

    @Test
    void loadPresenceDevuelveSnapshotDeUsuariosOnline() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"onlineUserIds":["user-a","user-b"]}
                        """));

        FamilyDtos.PresenceResponse presence = repository.loadPresence("fam-1");

        assertEquals(java.util.List.of("user-a", "user-b"), presence.onlineUserIds());
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/families/fam-1/presence", request.getPath());
    }
}
