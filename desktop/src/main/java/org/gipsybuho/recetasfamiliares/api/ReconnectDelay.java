package org.gipsybuho.recetasfamiliares.api;

import java.util.function.LongSupplier;

/**
 * Espera antes de volver a conectar el chat: 2 s y el doble cada vez, hasta 30. El servidor puede admitir la conexión y
 * rechazar después las suscripciones, así que la cuenta solo vuelve a empezar si la conexión ha aguantado.
 */
final class ReconnectDelay {

    private static final long BASE_MS = 2_000L;
    private static final long MAX_MS = 30_000L;
    private static final int SHIFT_LIMIT = 4;

    private final LongSupplier nanoClock;
    private int attempt;
    private Long connectedAt;

    ReconnectDelay(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    synchronized void connected() {
        connectedAt = nanoClock.getAsLong();
    }

    synchronized long nextMillis() {
        if (connectedAt != null && nanoClock.getAsLong() - connectedAt >= MAX_MS * 1_000_000) {
            attempt = 0;
        }
        connectedAt = null;
        return Math.min(BASE_MS << Math.min(attempt++, SHIFT_LIMIT), MAX_MS);
    }
}
