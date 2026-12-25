package org.gipsybuho.recetasfamiliares.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServerConfigTest {

    private Preferences prefs;
    private ServerConfig config;
    private String previousOverride;

    @BeforeEach
    void setUp() throws BackingStoreException {
        previousOverride = System.getProperty(ServerConfig.SYSTEM_PROPERTY);
        System.clearProperty(ServerConfig.SYSTEM_PROPERTY);
        prefs = Preferences.userRoot().node("recetas-familiares-server-config-test-" + UUID.randomUUID());
        prefs.clear();
        config = new ServerConfig(prefs);
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        if (previousOverride != null) {
            System.setProperty(ServerConfig.SYSTEM_PROPERTY, previousOverride);
        } else {
            System.clearProperty(ServerConfig.SYSTEM_PROPERTY);
        }
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    /** Las preferencias no admiten más de 8192 caracteres y su aviso, en inglés, repite la dirección. */
    @Test
    void unaDireccionDemasiadoLargaSeExplicaSinRepetirla() {
        String host = "a.".repeat(Preferences.MAX_VALUE_LENGTH / 2) + "example.test";

        var ex = assertThrows(IllegalArgumentException.class, () -> config.saveBaseUrl("https://" + host));

        assertEquals("La dirección del servidor es demasiado larga.", ex.getMessage());
        assertEquals(ServerConfig.DEFAULT_API_BASE_URL, config.savedBaseUrl());
    }

    @Test
    void defaultApuntaAProduccion() {
        assertEquals(ServerConfig.DEFAULT_API_BASE_URL, config.baseUrl());
    }

    @Test
    void guardaUrlNormalizada() {
        config.saveBaseUrl("https://EXAMPLE.test:8443");

        assertEquals("https://example.test:8443/", config.baseUrl());
    }

    @Test
    void systemPropertyTienePrecedenciaSobrePreferences() {
        config.saveBaseUrl("https://saved.example.test/");
        System.setProperty(ServerConfig.SYSTEM_PROPERTY, "http://localhost:8080/");

        assertEquals("http://localhost:8080/", config.baseUrl());
    }

    @Test
    void permiteHttpSoloEnHostsDeDesarrollo() {
        assertEquals("http://10.0.2.2:8080/",
                ServerConfig.normalizeAndValidate("http://10.0.2.2:8080"));
        assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate("http://example.test/"));
    }

    /** Se enseñan tal cual al escribir la dirección. */
    @Test
    void explicaQueHayQueCorregirEnLaDireccion() {
        assertRejected("", "Escribe la dirección del servidor.");
        assertRejected("https://mi casa.test/", "La dirección del servidor no puede llevar espacios.");
        assertRejected("https://[", "La dirección del servidor no es válida.");
        assertRejected("ftp://example.test/", "La dirección del servidor debe empezar por https://");
        assertRejected("https://user:pass@example.test/", "La dirección del servidor no puede llevar usuario ni contraseña.");
        assertRejected("https:///", "Falta el nombre del servidor en la dirección.");
        assertRejected("http://example.test/", "La dirección del servidor debe empezar por https://");
        assertRejected("https://example.test/?a=1", "Escribe solo la dirección principal del servidor, sin nada detrás del nombre.");
        assertRejected("https://example.test/api", "Escribe solo la dirección principal del servidor, sin nada detrás del nombre.");
    }

    private static void assertRejected(String url, String message) {
        assertEquals(message, assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate(url)).getMessage(), url);
    }

    @Test
    void rechazaEsquemasYCredencialesPeligrosas() {
        assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate("https://user:pass@example.test/"));
        assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate(" https://example.test/"));
        assertThrows(IllegalArgumentException.class,
                () -> ServerConfig.normalizeAndValidate("https://example.test/api"));
    }
}
