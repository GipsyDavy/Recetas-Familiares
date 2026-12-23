package org.gipsybuho.recetasfamiliares.data.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

class SimpleCacheTest {

    /** Con una vista nueva en cada llamada, el recolector se la llevaba y las pantallas dejaban de enterarse. */
    @Test
    void everyScreenListensToTheSameView() {
        SimpleCache<String> cache = new SimpleCache<>();

        assertSame(cache.getItems(), cache.getItems());
    }
}
