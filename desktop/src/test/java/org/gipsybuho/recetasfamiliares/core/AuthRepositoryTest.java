package org.gipsybuho.recetasfamiliares.core;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.AuthDtos;
import org.gipsybuho.recetasfamiliares.data.repository.AuthRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthRepositoryTest {

    private Preferences prefs;
    private AppSession session;
    private FakeApiClient api;
    private AuthRepository repository;

    @BeforeEach
    void setUp() throws BackingStoreException {
        prefs = Preferences.userRoot().node("recetas-familiares-auth-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        api = new FakeApiClient(session);
        repository = new AuthRepository(api, session);
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    @Test
    void registerGuardaSesionYPrefiereFamiliaAnidada() {
        api.authResponse = new AuthDtos.AuthResponse(
                "access-token",
                "refresh-token",
                new AuthDtos.AuthUserInfo("u1", "emma@example.test", "Emma"),
                new AuthDtos.AuthFamilyInfo("fam-nested", "Familia"),
                "fam-legacy"
        );

        repository.register(session.startEntry(), "emma@example.test", "Emma", "secret-pass", "Familia");

        assertEquals("api/v1/auth/register", api.lastAuthPath);
        AuthDtos.RegisterRequest request = assertInstanceOf(AuthDtos.RegisterRequest.class, api.lastAuthBody);
        assertEquals("emma@example.test", request.email());
        assertEquals("Emma", request.displayName());
        assertEquals("secret-pass", request.password());
        assertEquals("Familia", request.familyName());
        assertEquals("access-token", session.getAccessToken());
        assertEquals("refresh-token", session.getRefreshToken());
        assertEquals("fam-nested", session.getFamilyId());
        assertEquals("Emma", session.getDisplayName());
        assertEquals("emma@example.test", session.getEmail());
    }

    @Test
    void loginUsaFamilyIdLegacySiNoHayFamiliaAnidada() {
        api.authResponse = new AuthDtos.AuthResponse(
                "access-token",
                "refresh-token",
                new AuthDtos.AuthUserInfo("u1", "emma@example.test", "Emma"),
                null,
                "fam-legacy"
        );

        repository.login(session.startEntry(), "emma@example.test", "secret-pass");

        assertEquals("api/v1/auth/login", api.lastAuthPath);
        AuthDtos.LoginRequest request = assertInstanceOf(AuthDtos.LoginRequest.class, api.lastAuthBody);
        assertEquals("emma@example.test", request.email());
        assertEquals("secret-pass", request.password());
        assertEquals("fam-legacy", session.getFamilyId());
        assertEquals("Emma", session.getDisplayName());
    }

    @Test
    void logoutLimpiaSesionAunqueApiFalle() {
        session.setTokens("access-token", "refresh-token");
        session.setFamilyId("fam-1");
        session.setUserInfo("Emma", "emma@example.test");
        api.throwOnPost = true;

        repository.logout(session.scope());

        assertEquals("api/v1/auth/logout", api.lastPostPath);
        assertFalse(session.isLoggedIn());
        assertNull(session.getAccessToken());
        assertNull(session.getRefreshToken());
        assertNull(session.getFamilyId());
        assertNull(session.getDisplayName());
        assertNull(session.getEmail());
    }

    /** Dos pulsaciones en «Cerrar sesión», o un borrado que contesta tarde: ya puede haber entrado otra persona. */
    @Test
    void salirTardeNoCierraLaSesionDeQuienHaEntradoDespues() {
        session.setTokens("token-ana", "refresh-ana");
        AppSession.Scope ana = session.scope();
        repository.logout(ana);
        session.setTokens("token-berta", "refresh-berta");

        repository.logout(ana);
        repository.deleteAccount(ana, "clave-de-ana");

        assertEquals("token-berta", session.getAccessToken());
        assertEquals(java.util.List.of(ana, ana, ana), api.askedAs);
    }

    /** La respuesta de un intento llega cuando ya se ha empezado otro, quizá con otro servidor elegido. */
    @Test
    void laRespuestaDeUnIntentoSustituidoNoAbreLaSesion() {
        api.authResponse = new AuthDtos.AuthResponse("token-berta", "refresh-berta",
                new AuthDtos.AuthUserInfo("berta", "berta@example.test", "Berta"), null, "fam-berta");
        AppSession.Entry replaced = session.startEntry();
        AppSession.Entry current = session.startEntry();

        assertThrows(ApiException.class, () -> repository.login(replaced, "berta@example.test", "secret-pass"));
        assertThrows(ApiException.class, () -> repository.register(replaced, "berta@example.test", "Berta", "secret-pass", "Familia"));
        assertFalse(session.isLoggedIn());
        assertNull(session.getUserId());

        AppSession.Scope who = repository.login(current, "berta@example.test", "secret-pass");
        assertTrue(session.isCurrent(who));
        assertThrows(ApiException.class, () -> repository.login(current, "berta@example.test", "secret-pass"));
        assertTrue(session.isCurrent(who));

        AppSession.Entry beforeLeaving = session.startEntry();
        assertFalse(session.isCurrent(who));
        session.clear();
        assertThrows(ApiException.class, () -> repository.login(beforeLeaving, "berta@example.test", "secret-pass"));
        assertFalse(session.isLoggedIn());
    }

    @Test
    void entrarNoHeredaNadaDeQuienEstabaAntes() {
        session.setTokens("token-ana", "refresh-ana");
        session.setFamilyId("fam-ana");
        session.setFamilyRole(FamilyRole.OWNER);
        session.setAvatarUrl("http://localhost/ana.jpg");
        AppSession.Scope ana = session.scope();
        api.authResponse = new AuthDtos.AuthResponse("token-berta", "refresh-berta",
                new AuthDtos.AuthUserInfo("berta", "berta@example.test", "Berta"), null, null);

        repository.login(session.startEntry(), "berta@example.test", "secret-pass");

        assertFalse(session.isCurrent(ana));
        assertNull(session.getFamilyId());
        assertNull(session.getFamilyRole());
        assertNull(session.getAvatarUrl());
        assertEquals("berta", session.getUserId());
    }

    @Test
    void salirLimpiaSesionAunqueNoSeEntiendaLaRespuesta() {
        session.setTokens("access-token", "refresh-token");
        api.answersNonsense = true;

        assertDoesNotThrow(() -> repository.logout(session.scope()));

        assertFalse(session.isLoggedIn());
    }

    private static final class FakeApiClient extends ApiClient {
        private String lastAuthPath;
        private Object lastAuthBody;
        private AuthDtos.AuthResponse authResponse;
        private String lastPostPath;
        private boolean throwOnPost;
        private boolean answersNonsense;
        private final java.util.List<AppSession.Scope> askedAs = new java.util.ArrayList<>();

        FakeApiClient(AppSession session) {
            super(session);
        }

        @Override
        public ApiClient as(AppSession.Scope scope) {
            askedAs.add(scope);
            return this;
        }

        @Override
        public void deleteWithBody(String path, Object body) {
        }

        @Override
        public <T> T postAuth(String path, Object body, Class<T> responseType) throws ApiException {
            this.lastAuthPath = path;
            this.lastAuthBody = body;
            return responseType.cast(authResponse);
        }

        @Override
        public <T> T post(String path, Object body, Class<T> responseType) throws ApiException {
            this.lastPostPath = path;
            if (answersNonsense) {
                throw new com.google.gson.JsonSyntaxException("respuesta simulada que no es JSON");
            }
            if (throwOnPost) {
                throw new ApiException(500, "fallo simulado");
            }
            return null;
        }
    }
}
