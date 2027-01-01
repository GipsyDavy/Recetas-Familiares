package org.gipsybuho.recetasfamiliares.api;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReconnectDelayTest {

    private final AtomicLong clock = new AtomicLong(-5_000);
    private final ReconnectDelay delay = new ReconnectDelay(clock::get);

    @Test
    void siSeRechazaNadaMasConectarCadaIntentoEsperaMas() {
        List<Long> waits = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            delay.connected();
            waits.add(next());
        }
        assertEquals(List.of(2L, 4L, 8L, 16L, 30L, 30L, 30L), waits);
    }

    @Test
    void unaConexionQueHaAguantadoVuelveEnseguida() {
        for (int i = 0; i < 4; i++) {
            delay.connected();
            next();
        }
        delay.connected();
        pass(30);
        assertEquals(2, next());
    }

    @Test
    void unaConexionQueCaeEnseguidaSigueContando() {
        for (int i = 0; i < 3; i++) {
            delay.connected();
            next();
        }
        delay.connected();
        pass(29);
        assertEquals(16, next());
    }

    @Test
    void loQueDuroUnaConexionNoValeParaLaSiguiente() {
        delay.connected();
        pass(60);
        assertEquals(2, next());
        pass(60);
        assertEquals(4, next());
        pass(60);
        assertEquals(8, next());
    }

    private void pass(long seconds) {
        clock.addAndGet(Duration.ofSeconds(seconds).toNanos());
    }

    private long next() {
        return delay.nextMillis() / 1000;
    }
}
