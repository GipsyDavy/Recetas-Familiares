package org.gipsybuho.recetasfamiliares.ui.state;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;

import org.junit.jupiter.api.Test;

class UnseenTest {
    private final Unseen unseen = new Unseen();

    @Test
    void sinNadaPendienteNoHayAviso() {
        assertEquals("", unseen.mark(Section.FAMILY));
        assertEquals("", unseen.mark("chat"));
        assertEquals("Familia", unseen.spoken(Section.FAMILY));
    }

    @Test
    void familiaSumaLosMensajesDeLosDosChats() {
        unseen.setMessages("chat", 2);
        unseen.setMessages("conversations", 3);

        assertEquals("5", unseen.mark(Section.FAMILY));
        assertEquals("2", unseen.mark("chat"));
        assertEquals("3", unseen.mark("conversations"));
        assertEquals("Familia, 5 mensajes sin leer", unseen.spoken(Section.FAMILY));

        unseen.setMessages("chat", 0);
        unseen.setMessages("conversations", 1);
        assertEquals("Familia, 1 mensaje sin leer", unseen.spoken(Section.FAMILY));
    }

    @Test
    void cadaPestanaDiceLoSuyo() {
        unseen.setMessages("conversations", 12);
        unseen.setActivity(Set.of("NOTE"));

        assertEquals("Privados, 12 mensajes sin leer", unseen.spoken("conversations", "Privados"));
        assertEquals("Notas, hay novedades", unseen.spoken("notes", "Notas"));
        assertEquals("Chat", unseen.spoken("chat", "Chat"));
    }

    @Test
    void aPartirDeDiezSeResume() {
        unseen.setMessages("chat", 9);
        assertEquals("9", unseen.mark("chat"));
        unseen.setMessages("chat", 10);
        assertEquals("9+", unseen.mark("chat"));
    }

    @Test
    void lasNovedadesSonUnPuntoYLosMensajesVanPorDelante() {
        unseen.setActivity(Set.of("RECIPE", "NOTE", "STOCK"));

        assertEquals("●", unseen.mark(Section.RECIPES));
        assertEquals("●", unseen.mark(Section.PANTRY));
        assertEquals("●", unseen.mark("notes"));
        assertEquals("●", unseen.mark(Section.FAMILY));
        assertEquals("Familia, hay novedades", unseen.spoken(Section.FAMILY));
        assertEquals("", unseen.mark(Section.PLAN));
        assertEquals("", unseen.mark("chat"));

        unseen.setMessages("chat", 1);
        assertEquals("1", unseen.mark(Section.FAMILY));
        unseen.setActivity(Set.of());
        assertEquals("", unseen.mark(Section.RECIPES));
    }

    @Test
    void loQueHabiaAlEntrarYLoQueLlegaDespuesSeSuman() {
        unseen.setActivity(Set.of("RECIPE"));
        unseen.setActivityAtEntry(Set.of("NOTE"));
        assertEquals("●", unseen.mark("recipes"));
        assertEquals("●", unseen.mark("notes"));

        unseen.setActivity(Set.of("STOCK"));
        assertEquals("", unseen.mark("recipes"));
        assertEquals("●", unseen.mark("notes"));
    }

    @Test
    void loAbiertoSoloVuelveAContarSiLlegaAlgoNuevo() {
        unseen.opened("notes");
        unseen.setActivityAtEntry(Set.of("NOTE", "STOCK"));
        assertEquals("", unseen.mark("notes"));
        assertEquals("●", unseen.mark("stock"));

        unseen.setActivity(Set.of("NOTE"));
        assertEquals("●", unseen.mark("notes"));
    }
}
