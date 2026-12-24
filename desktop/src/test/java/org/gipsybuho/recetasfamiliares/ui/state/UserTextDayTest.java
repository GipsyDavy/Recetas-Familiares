package org.gipsybuho.recetasfamiliares.ui.state;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UserTextDayTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 24, 0, 30, 0, 0, ZoneId.of("Europe/Madrid"));

    @Test
    void cuentaLosDiasEnLaHoraDeAqui() {
        assertEquals("hoy", UserText.day("2026-12-23T23:10:00Z", NOW)); // aquí ya eran las 00:10 del 24
        assertEquals("ayer", UserText.day("2026-12-23T10:00:00Z", NOW));
    }

    @Test
    void masAtrasDiceLaFecha() {
        assertEquals("3 de diciembre", UserText.day("2026-12-03T10:00:00.123456Z", NOW));
        assertEquals("30 de noviembre de 2025", UserText.day("2025-11-30T10:00:00Z", NOW));
    }

    @Test
    void unaFechaQueNoSeEntiendeNoSeEnsena() {
        assertNull(UserText.day(null, NOW));
        assertNull(UserText.day("", NOW));
        assertNull(UserText.day("pronto", NOW));
    }
}
