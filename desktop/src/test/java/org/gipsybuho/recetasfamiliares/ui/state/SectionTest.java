package org.gipsybuho.recetasfamiliares.ui.state;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SectionTest {

    @Test
    void cadaPantallaEstaEnUnSoloApartado() {
        List<String> views = Arrays.stream(Section.values()).flatMap(section -> section.views().stream()).toList();

        assertEquals(List.of("recipes", "menu", "shopping", "stock", "chat", "conversations", "notes", "members",
                "settings"), views);
        views.forEach(view -> assertEquals(true, Section.of(view).views().contains(view)));
    }

    @Test
    void elMenuTieneLosCincoApartadosDeLaMaqueta() {
        assertEquals(List.of("Recetas", "Planificar", "Despensa", "Familia", "Perfil"),
                Arrays.stream(Section.values()).map(Section::title).toList());
    }
}
