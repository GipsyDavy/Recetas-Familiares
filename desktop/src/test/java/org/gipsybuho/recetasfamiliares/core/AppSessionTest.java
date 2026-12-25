package org.gipsybuho.recetasfamiliares.core;

import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSessionTest {

    private Preferences prefs;

    @BeforeEach
    void setUp() throws BackingStoreException {
        prefs = Preferences.userRoot().node("recetas-familiares-test-" + UUID.randomUUID());
        prefs.clear();
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    @Test
    void persisteSesionYClearEliminaTodosLosCampos() {
        AppSession session = new AppSession(prefs);
        session.setTokens("access-token", "refresh-token");
        session.setFamilyId("fam-1");
        session.setLastSyncTime("2026-07-05T10:00:00Z");
        session.setUserInfo("Emma", "emma@example.test");
        session.setFamilyRole(FamilyRole.OWNER);
        session.setAvatarUrl("http://localhost/avatar.jpg");

        AppSession reloaded = new AppSession(prefs);

        assertTrue(reloaded.isLoggedIn());
        assertTrue(reloaded.isAdmin());
        assertEquals("access-token", reloaded.getAccessToken());
        assertEquals("refresh-token", reloaded.getRefreshToken());
        assertEquals("fam-1", reloaded.getFamilyId());
        assertEquals("2026-07-05T10:00:00Z", reloaded.getLastSyncTime());
        assertEquals("Emma", reloaded.getDisplayName());
        assertEquals("emma@example.test", reloaded.getEmail());
        assertEquals("http://localhost/avatar.jpg", reloaded.getAvatarUrl());

        reloaded.clear();
        AppSession cleared = new AppSession(prefs);

        assertFalse(cleared.isLoggedIn());
        assertFalse(cleared.isAdmin());
        assertNull(cleared.getAccessToken());
        assertNull(cleared.getRefreshToken());
        assertNull(cleared.getFamilyId());
        assertNull(cleared.getLastSyncTime());
        assertNull(cleared.getDisplayName());
        assertNull(cleared.getEmail());
        assertNull(cleared.getFamilyRole());
        assertNull(cleared.getAvatarUrl());
    }

    @Test
    void rolDesconocidoCaeAMemberSinPrivilegiosAdmin() {
        prefs.put("familyRole", "SUPER_OWNER");

        AppSession session = new AppSession(prefs);

        assertEquals(FamilyRole.MEMBER, session.getFamilyRole());
        assertFalse(session.isAdmin());
    }

    /** Lo que se empieza sin nadie dentro no es de nadie: si no, valdría para quien entre después. */
    @Test
    void loEmpezadoSinSesionNoValeParaQuienEntraDespues() {
        AppSession session = new AppSession(prefs);
        AppSession.Scope beforeAnyone = session.scope();
        assertFalse(session.isCurrent(beforeAnyone));
        session.setTokens("token-ana", "refresh-ana");
        AppSession.Scope ana = session.scope();
        session.clear();
        AppSession.Scope between = session.scope();
        session.setTokens("token-berta", "refresh-berta");

        for (AppSession.Scope old : new AppSession.Scope[]{beforeAnyone, ana, between}) {
            assertFalse(session.isCurrent(old));
            assertNull(session.accessTokenOf(old));
            assertNull(session.refreshTokenOf(old));
            session.clear(old);
        }
        assertEquals("token-berta", session.getAccessToken());
    }

    @Test
    void renovarOVolverAAbrirLaAplicacionNoEsEntrarDeNuevo() {
        AppSession session = new AppSession(prefs);
        session.setTokens("token-ana", "refresh-ana");
        AppSession.Scope ana = session.scope();

        assertTrue(session.renewTokens(ana, "token-ana-2", "refresh-ana-2"));
        assertEquals("token-ana-2", session.accessTokenOf(ana));

        AppSession reloaded = new AppSession(prefs);
        assertEquals("token-ana-2", reloaded.accessTokenOf(reloaded.scope()));
    }

    @Test
    void cambiarDeFamiliaSoloValeParaQuienLoPidio() {
        AppSession session = new AppSession(prefs);
        session.setTokens("token-ana", "refresh-ana");
        session.setFamilyId("garcia");
        AppSession.Scope ana = session.scope();

        session.clear();
        assertFalse(session.switchFamily(ana, "lopez", FamilyRole.OWNER));
        assertNull(session.getFamilyId());

        session.setTokens("token-berta", "refresh-berta");
        session.setFamilyId("ruiz");
        assertFalse(session.switchFamily(ana, "lopez", FamilyRole.OWNER));
        assertEquals("ruiz", session.getFamilyId());

        assertTrue(session.switchFamily(session.scope(), "lopez", FamilyRole.OWNER));
        assertEquals("lopez", session.getFamilyId());
        assertEquals(FamilyRole.OWNER, session.getFamilyRole());
    }

    @Test
    void lastSyncTimeQuedaAisladoPorFamiliaActiva() {
        AppSession session = new AppSession(prefs);

        session.setFamilyId("fam-1");
        session.setLastSyncTime("2026-07-05T10:00:00Z");
        session.setFamilyId("fam-2");

        assertNull(session.getLastSyncTime());

        session.setLastSyncTime("2026-07-06T10:00:00Z");
        session.setFamilyId("fam-1");

        assertEquals("2026-07-05T10:00:00Z", session.getLastSyncTime());

        AppSession reloaded = new AppSession(prefs);
        assertEquals("fam-1", reloaded.getFamilyId());
        assertEquals("2026-07-05T10:00:00Z", reloaded.getLastSyncTime());
    }

    // --- SEC-2: cifrado de tokens en disco ---

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void losTokensNoQuedanEnClaroEnLasPreferencias() {
        new AppSession(prefs).setTokens("access-token", "refresh-token");

        String storedAccess = prefs.get("accessToken", null);
        String storedRefresh = prefs.get("refreshToken", null);

        assertTrue(storedAccess.startsWith("dpapi:"));
        assertTrue(storedRefresh.startsWith("dpapi:"));
        assertFalse(storedAccess.contains("access-token"));
        assertFalse(storedRefresh.contains("refresh-token"));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void elTokenLegadoEnTextoPlanoSeMigraACifradoAlCargarLaSesion() {
        prefs.put("accessToken", "token-legado-en-claro");

        AppSession session = new AppSession(prefs);

        assertEquals("token-legado-en-claro", session.getAccessToken());
        assertTrue(prefs.get("accessToken", null).startsWith("dpapi:"));
        assertFalse(prefs.get("accessToken", null).contains("token-legado-en-claro"));
    }

    @Test
    void elTokenCifradoIrrecuperableSeDescartaYObligaAVolverAEntrar() {
        prefs.put("accessToken", "dpapi:blob-de-otra-maquina-no-descifrable!!!");

        AppSession session = new AppSession(prefs);

        assertFalse(session.isLoggedIn());
        assertNull(session.getAccessToken());
        assertNull(prefs.get("accessToken", null));
    }

    /** Al caducar se vacía también la familia: el segundo intento tiene que decir lo mismo que el primero. */
    @Test
    void sinSesionLoQueFaltaEsEntrarYNoLaFamilia() {
        AppSession session = new AppSession(prefs);
        session.setTokens("access", "refresh");
        assertThrows(IllegalStateException.class, () -> session.scope().requireFamily());

        session.clear();
        ApiException error = assertThrows(ApiException.class, () -> session.scope().requireFamily());
        assertEquals(401, error.getHttpStatus());
    }
}
