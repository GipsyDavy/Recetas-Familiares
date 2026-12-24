package org.gipsybuho.recetasfamiliares.ui.state;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class UnsentTest {

    private final Unsent unsent = new Unsent();

    @Test
    void volverAEnviarLoMismoLlevaElMismoId() {
        assertEquals(unsent.idFor("c1", "Hola", null), unsent.idFor("c1", "Hola", null));
        assertEquals(unsent.idFor("c1", "", new File("pan.jpg")), unsent.idFor("c1", "", new File("pan.jpg")));
    }

    @Test
    void otroTextoOtraFotoUOtroChatEsOtroMensaje() {
        Set<String> ids = new HashSet<>(List.of(
                unsent.idFor("c1", "Hola", null), unsent.idFor("c1", "Adiós", null), unsent.idFor("c2", "Hola", null),
                unsent.idFor("c1", "Hola", new File("pan.jpg")), unsent.idFor("c1", "Hola", new File("tarta.jpg"))));
        assertEquals(5, ids.size());
    }

    @Test
    void siElChatSigueAdelanteLoMismoYaEsOtroMensaje() {
        String failed = unsent.idFor("c1", "Hola", null);
        String elsewhere = unsent.idFor("c2", "Hola", null);

        unsent.movedOn("c1");

        assertNotEquals(failed, unsent.idFor("c1", "Hola", null));
        assertEquals(elsewhere, unsent.idFor("c2", "Hola", null));
    }
}
