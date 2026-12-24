package org.gipsybuho.recetasfamiliares.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las versiones anteriores guardaban Bosque al arrancar: a esas personas se les ofrece la Pizarra, una vez. */
class ThemeOfferTest {

    private final Preferences prefs = Preferences.userRoot().node("recetas-prueba-" + UUID.randomUUID());

    @AfterEach
    void limpiar() throws BackingStoreException {
        prefs.removeNode();
    }

    @Test
    void aQuienTieneBosqueSeLeOfreceUnaSolaVez() {
        prefs.put("selected_theme", "BOSQUE");
        assertTrue(ThemeManager.takePizarraOffer(prefs));
        assertFalse(ThemeManager.takePizarraOffer(prefs));
    }

    @Test
    void aQuienNoTieneNadaGuardadoNoSeLeOfrece() {
        assertFalse(ThemeManager.takePizarraOffer(prefs)); // ya ve la Pizarra
    }

    @Test
    void elegirBosqueDespuesNoHaceQueSeOfrezca() {
        assertFalse(ThemeManager.takePizarraOffer(prefs));
        prefs.put("selected_theme", "BOSQUE");
        assertFalse(ThemeManager.takePizarraOffer(prefs));
    }

    @Test
    void aQuienEligioOtroTemaNoSeLeOfrece() {
        prefs.put("selected_theme", "LAVANDA");
        assertFalse(ThemeManager.takePizarraOffer(prefs));
    }
}
