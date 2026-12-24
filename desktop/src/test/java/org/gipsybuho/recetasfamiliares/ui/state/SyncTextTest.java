package org.gipsybuho.recetasfamiliares.ui.state;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class SyncTextTest {

    @Test
    void diceHaceCuanto() {
        assertEquals("Sin sincronizar", SyncText.since(null));
        assertEquals("Sincronizado ahora", SyncText.since(Duration.ofSeconds(59)));
        assertEquals("Sincronizado hace 1 min", SyncText.since(Duration.ofSeconds(60)));
        assertEquals("Sincronizado hace 59 min", SyncText.since(Duration.ofMinutes(59)));
        assertEquals("Sincronizado hace 1 h", SyncText.since(Duration.ofMinutes(60)));
        assertEquals("Sincronizado hace 23 h", SyncText.since(Duration.ofHours(23)));
        assertEquals("Sincronizado hace 1 día", SyncText.since(Duration.ofHours(24)));
        assertEquals("Sincronizado hace 3 días", SyncText.since(Duration.ofDays(3)));
    }

    /** El reloj del equipo puede cambiar mientras la aplicación está abierta. */
    @Test
    void unaHoraFuturaNoSaleEnNegativo() {
        assertEquals("Sincronizado ahora", SyncText.since(Duration.ofMinutes(-5)));
    }
}
