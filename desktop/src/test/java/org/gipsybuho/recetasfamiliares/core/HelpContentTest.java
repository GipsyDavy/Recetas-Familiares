package org.gipsybuho.recetasfamiliares.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class HelpContentTest {

    /**
     * Las claves que maneja MainWindow.navigateTo, mas "profile", que es la
     * ficha de Perfil con ayuda propia. Si se anade una pantalla y se olvida
     * su ayuda, este test lo dice.
     */
    private static final List<String> PANTALLAS = List.of(
            "recipes", "stock", "menu", "shopping", "notes",
            "chat", "conversations", "members", "settings", "profile");

    /** Ningún cliente genera la lista desde el menú ni pasa lo comprado a la despensa. */
    @Test
    void laAyudaDeLaListaCuentaLoQueExiste() {
        List<String> textos = new java.util.ArrayList<>();
        PANTALLAS.forEach(p -> textos.addAll(HelpContent.topic(p).tips()));
        HelpContent.sections().forEach(s -> textos.addAll(s.blocks()));

        for (String texto : textos) {
            String t = texto.toLowerCase();
            assertFalse(t.contains("menú") && t.contains("genera"), "promete generar la lista desde el menú: " + texto);
            assertFalse(t.contains("despensa") && t.contains("lista de la compra") && t.contains("pasar"),
                    "promete pasar lo comprado a la despensa: " + texto);
            assertFalse(t.contains("se puede pasar a la despensa") || t.contains("pasar a la despensa sin"),
                    "promete pasar lo comprado a la despensa: " + texto);
        }
        String tema = String.join(" ", HelpContent.topic("shopping").tips());
        String seccion = HelpContent.sections().stream().filter(s -> s.title().equals("Lista de la compra"))
                .findFirst().orElseThrow().blocks().toString();
        assertTrue(tema.contains("Habituales") && seccion.contains("Habituales"), "debe explicar las sugerencias");
        assertTrue(tema.contains("conexión") && seccion.contains("conexión"), "debe avisar de que necesita conexión");
    }

    @Test
    void todaPantallaTieneSuAyudaContextual() {
        for (String pantalla : PANTALLAS) {
            assertNotNull(HelpContent.topic(pantalla), "falta la ayuda de " + pantalla);
        }
    }

    /** El menú de cinco apartados sustituyó a «Inicio», a «Ajustes» y al botón de sincronizar. */
    @Test
    void laAyudaNoMandaAPantallasQueYaNoExisten() {
        List<String> textos = new java.util.ArrayList<>(HelpContent.topicOrGeneral("").tips());
        PANTALLAS.forEach(p -> textos.addAll(HelpContent.topic(p).tips()));
        HelpContent.sections().forEach(s -> textos.addAll(s.blocks()));

        for (String texto : textos) {
            assertFalse(texto.contains("Inicio") || texto.contains("Ajustes") || texto.contains("«Sincronizar"),
                    "nombra algo que ya no está: " + texto);
        }
    }

    @Test
    void ningunTemaSeQuedaSinConsejos() {
        for (String pantalla : PANTALLAS) {
            HelpContent.Topic topic = HelpContent.topic(pantalla);
            assertFalse(topic.title().isBlank(), "tema sin titulo: " + pantalla);
            assertTrue(topic.tips().size() >= 3, "el tema " + pantalla + " necesita 3 consejos o mas");
            topic.tips().forEach(tip ->
                    assertFalse(tip.isBlank(), "consejo vacio en " + pantalla));
        }
    }

    /** Ante una clave desconocida se responde algo util, no null. */
    @Test
    void unaPantallaSinTemaCaeEnLaAyudaGeneral() {
        HelpContent.Topic fallback = HelpContent.topicOrGeneral("pantalla-que-no-existe");

        assertNotNull(fallback);
        assertFalse(fallback.tips().isEmpty());
    }

    @Test
    void elCentroDeAyudaTieneLasTreceSecciones() {
        assertTrue(HelpContent.sections().size() == 13,
                "se esperaban 13 secciones y hay " + HelpContent.sections().size());
    }

    @Test
    void ningunaSeccionSeQuedaVacia() {
        for (HelpContent.Section section : HelpContent.sections()) {
            assertFalse(section.title().isBlank(), "seccion sin titulo");
            assertTrue(section.blocks().size() >= 3,
                    "la seccion " + section.title() + " necesita 3 parrafos o mas");
            section.blocks().forEach(block ->
                    assertFalse(block.isBlank(), "parrafo vacio en " + section.title()));
        }
    }

    /** Los titulos se usan como indice: repetirlos confundiria. */
    @Test
    void losTitulosDeSeccionNoSeRepiten() {
        long distintos = HelpContent.sections().stream()
                .map(HelpContent.Section::title)
                .distinct()
                .count();

        assertTrue(distintos == HelpContent.sections().size(), "hay titulos de seccion repetidos");
    }
}
