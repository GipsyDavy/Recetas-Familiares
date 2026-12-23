package org.gipsybuho.recetasfamiliares.ui.state;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitchenTimerTest {

    private final KitchenTimer timer = new KitchenTimer(1);

    private int ticksUntilDone() {
        for (int i = 1; i < 1_000; i++) if (timer.tick()) return i;
        return -1;
    }

    @Test
    void countsOnlyWhileRunning() {
        assertFalse(timer.tick());
        assertEquals(60, timer.left());

        timer.toggle();
        timer.tick();
        timer.toggle();
        timer.tick();
        assertEquals(59, timer.left());
    }

    @Test
    void warnsOnceWhenTheTimeIsUp() {
        timer.toggle();
        assertEquals(60, ticksUntilDone());
        assertTrue(timer.done());
        assertFalse(timer.running());
        assertFalse(timer.tick());
        assertEquals(0, timer.left());
    }

    @Test
    void anExtraMinuteDoesNotStopIt() {
        timer.toggle();
        timer.tick();
        timer.addMinute();
        assertTrue(timer.running());
        assertEquals(119, timer.left());
        assertEquals(120, timer.total());
        assertEquals(119, ticksUntilDone());
    }

    @Test
    void startsAgainFromTheBeginningOnceDone() {
        timer.toggle();
        ticksUntilDone();
        timer.toggle();
        assertTrue(timer.running());
        assertEquals(60, timer.left());
    }

    @Test
    void anExtraMinuteOnceDoneLeavesJustThatMinute() {
        timer.toggle();
        ticksUntilDone();
        timer.addMinute();
        assertFalse(timer.done());
        assertEquals(60, timer.left());
        assertEquals("Seguir", timer.action());
    }

    @Test
    void theButtonSaysWhatItWillDo() {
        assertEquals("Empezar", timer.action());
        timer.toggle();
        assertEquals("Pausa", timer.action());
        timer.tick();
        timer.toggle();
        assertEquals("Seguir", timer.action());
        timer.toggle();
        ticksUntilDone();
        assertEquals("Otra vez", timer.action());
    }

    @Test
    void readsAsMinutesAndSeconds() {
        assertEquals("00:09", KitchenTimer.clock(9));
        assertEquals("12:41", KitchenTimer.clock(761));
        assertEquals("120:00", KitchenTimer.clock(7_200));
    }
}
