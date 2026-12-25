package org.gipsybuho.recetasfamiliares.ui.state;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrivateUnreadTest {

    private final PrivateUnread unread = new PrivateUnread();

    @Test
    void loDeOtraFamiliaNoCuenta() {
        Set<String> unknown = unread.update(Map.of("aqui", 2, "alli", 3));
        assertEquals(Set.of("aqui", "alli"), unknown);

        unread.listed(unknown, List.of("aqui", "callada"));

        assertEquals(2, unread.total());
        assertEquals(2, unread.of("aqui"));
    }

    @Test
    void cadaConversacionSePreguntaUnaVez() {
        unread.listed(unread.update(Map.of("aqui", 1, "alli", 1)), List.of("aqui", "callada"));

        assertEquals(Set.of(), unread.update(Map.of("aqui", 2, "alli", 2, "callada", 4)));
        assertEquals(6, unread.total());
        assertEquals(Set.of("nueva"), unread.update(Map.of("aqui", 2, "nueva", 1)));
    }

    @Test
    void mientrasSePreguntaNoCuentaYSiNoSeSabeSi() {
        Set<String> asked = unread.update(Map.of("nueva", 1));
        assertEquals(0, unread.total());

        unread.unresolved(asked);
        assertEquals(1, unread.total());
        assertEquals(asked, unread.update(Map.of("nueva", 2))); // se vuelve a preguntar, y mientras sigue contando
        assertEquals(2, unread.total());
    }

    @Test
    void unFalloTardioNoDevuelveLoQueYaSeSabe() {
        Set<String> asked = unread.update(Map.of("aqui", 1, "alli", 2));
        unread.listed(asked, List.of("aqui"));

        unread.unresolved(asked);

        assertEquals(1, unread.total());
    }

    @Test
    void loQueLlegaMientrasSePreguntaNoSeDaPorAjeno() {
        Set<String> asked = unread.update(Map.of("aqui", 1));
        Set<String> askedLater = unread.update(Map.of("aqui", 1, "recien-creada", 1));

        unread.listed(asked, List.of("aqui"));
        assertEquals(1, unread.total()); // de la otra aún no se sabe nada

        unread.listed(askedLater, List.of("aqui", "recien-creada"));
        assertEquals(2, unread.total());
    }

    @Test
    void siFalloLaPreguntaLaListaSiguienteLoAclara() {
        unread.unresolved(unread.update(Map.of("aqui", 1, "alli", 2)));
        assertEquals(3, unread.total());

        unread.listed(unread.conversations(), List.of("aqui"));

        assertEquals(1, unread.total());
    }

    @Test
    void loLeidoDejaDeContar() {
        unread.listed(unread.update(Map.of("aqui", 3)), List.of("aqui"));
        unread.update(Map.of());

        assertEquals(0, unread.total());
        assertEquals(0, unread.of("aqui"));
    }
}
