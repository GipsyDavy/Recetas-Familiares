package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.ChatDtos.ChatMessage;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos.PrivateMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatLogTest {

    private static final String T0 = "2026-12-23T10:00:00Z";
    private static final String T1 = "2026-12-23T10:01:00Z";
    private static final String T2 = "2026-12-23T10:02:00Z";
    private static final String T3 = "2026-12-23T10:03:00Z";

    private final ChatLog<ChatMessage> log = ChatLog.family();

    @Test
    void losMensajesVanDelMasAntiguoAlMasReciente() {
        load(message("c", T2, "tres", 1), message("b", T1, "dos", 1), message("a", T1, "uno", 1));

        assertEquals(List.of("uno", "dos", "tres"), bodies());
        assertFalse(log.receive(null));
        assertFalse(log.receive(message(null, T3, "sin id", 1)));
        assertTrue(log.receive(message("d", T3, "cuatro", 1)));
        assertEquals(List.of("uno", "dos", "tres", "cuatro"), bodies());
    }

    @Test
    void unMensajeNoVuelveAUnaVersionAnterior() {
        load(message("a", T0, "Editado", 2));

        assertFalse(log.receive(message("a", T0, "Original", 1)));
        assertEquals(List.of("Editado"), bodies());
        assertTrue(log.receive(message("a", T0, "La misma versión", 2)));
        assertTrue(log.receive(message("a", T0, "Otra vez", 3)));
        assertEquals(List.of("Otra vez"), bodies());
    }

    @Test
    void enElPrivadoTampoco() {
        ChatLog<PrivateMessage> privateLog = ChatLog.privateChat();
        privateLog.finishLoading(privateLog.startLoading(), List.of(privateMessage("b", T1, 2), privateMessage("a", T0, 1)), false);

        assertFalse(privateLog.receive(privateMessage("b", T1, 1)));
        assertEquals(List.of("a", "b"), privateLog.messages().stream().map(PrivateMessage::id).toList());
        assertEquals(2, privateLog.messages().get(1).syncVersion());
    }

    @Test
    void loPedidoAntesDeVaciarNoVale() {
        load(message("a", T0, "Hola", 1));
        assertFalse(log.isLoading());
        Object old = log.startLoading();
        assertTrue(log.isLoading());

        log.clear();
        assertTrue(log.messages().isEmpty());
        assertFalse(log.isLoading());
        Object recent = log.startLoading();
        assertNotNull(recent, "Se puede cargar sin esperar a lo anterior");

        assertFalse(log.finishLoading(old, List.of(message("a", T0, "Hola", 1)), false));
        assertFalse(log.failLoading(old));
        assertTrue(log.messages().isEmpty());
        assertNull(log.startLoading(), "La respuesta antigua no da por acabada la nueva");
        assertTrue(log.finishLoading(recent, List.of(), false));
        assertNotNull(log.startLoading());
    }

    @Test
    void unaCargaFallidaDejaVolverAIntentarlo() {
        assertTrue(log.failLoading(log.startLoading()));

        assertFalse(log.isLoading());
        assertFalse(log.isLoaded(), "Aún no se sabe si está vacío");
        load();
        assertTrue(log.isLoaded());
        log.clear();
        assertFalse(log.isLoaded());
    }

    @Test
    void unaEdicionDeAlgoYaVaciadoNoReaparece() {
        load(message("a", T0, "Hola", 1));
        log.clear();
        load(message("b", T2, "Después", 1));

        assertFalse(log.receive(message("a", T0, "Hola editado", 2)));

        assertTrue(log.needsHistory(), "Podría ser una foto que ha tardado en llegar");
        load(message("b", T2, "Después", 1));
        assertFalse(log.needsHistory(), "Ya ha contestado que no se ve");
        assertEquals(List.of("Después"), bodies());
    }

    @Test
    void loAnteriorQueLlegaTardeSeVe() {
        load();
        log.receive(message("b", T2, "Texto", 0));
        load(message("b", T2, "Texto", 0));

        assertFalse(log.receive(message("a", T1, "Foto que ha tardado", 0)));
        assertTrue(log.needsHistory());
        load(message("b", T2, "Texto", 0), message("a", T1, "Foto que ha tardado", 0));

        assertEquals(List.of("Foto que ha tardado", "Texto"), bodies());
        assertFalse(log.needsHistory());
    }

    @Test
    void loAnteriorAUnEnvioPropioTambien() {
        load();
        assertTrue(log.sent(log.history(), message("b", T2, "Mío", 0)));

        assertFalse(log.receive(message("a", T1, "De otra persona", 0)));
        assertTrue(log.needsHistory());
        load(message("b", T2, "Mío", 0), message("a", T1, "De otra persona", 0));

        assertEquals(List.of("De otra persona", "Mío"), bodies());
    }

    @Test
    void unEnvioDuranteLaCargaNoTapaLoQueLlego() {
        Object asked = log.startLoading();
        log.receive(message("a", T1, "De otra persona", 0));
        log.sent(log.history(), message("b", T2, "Mío", 0));

        assertTrue(log.finishLoading(asked, List.of(), false));

        assertTrue(log.needsHistory(), "Se pidió antes de que llegara el mensaje");
    }

    @Test
    void siLaCargaFallaLoRecibidoSigueEsperando() {
        Object asked = log.startLoading();
        log.receive(message("a", T1, "Hola", 0));
        log.sent(log.history(), message("b", T2, "Mío", 0));

        assertTrue(log.failLoading(asked));

        assertTrue(log.needsHistory());
        load(message("b", T2, "Mío", 0), message("a", T1, "Hola", 0));
        assertEquals(List.of("Hola", "Mío"), bodies());
    }

    @Test
    void conPaginasSinCargarNoHacePreguntar() {
        loadPage(message("c", T2, "tres", 1));

        assertFalse(log.receive(message("a", T0, "uno editado", 2)));
        assertFalse(log.needsHistory(), "Se verá al cargar los anteriores, si es que se ve");
        load(message("b", T1, "dos", 1));

        assertFalse(log.needsHistory());
        assertEquals(List.of("dos", "tres"), bodies());
        assertFalse(log.receive(message("a", T0, "otra vez", 3)));
        assertTrue(log.needsHistory(), "Ya no quedan páginas en las que pueda estar");
        loadPage(message("c", T2, "tres", 1));
        assertFalse(log.needsHistory(), "Vuelve a haber páginas que cargar");
    }

    @Test
    void siElChatYaNoCabeEnUnaPaginaSeDejaDePreguntar() {
        load(message("c", T2, "tres", 1));
        log.receive(message("a", T0, "uno editado", 2));

        loadPage(message("d", T3, "cuatro", 1), message("c", T2, "tres", 1));
        assertFalse(log.needsHistory());

        load(message("a", T0, "uno", 1));
        assertEquals(List.of("uno editado", "tres", "cuatro"), bodies());
    }

    @Test
    void siAunNoSeSabeQueSeVeDecideElServidor() {
        load(message("a", T0, "Hola", 1));
        log.clear();
        load();

        assertFalse(log.receive(message("a", T0, "Hola editado", 2)));
        assertTrue(log.needsHistory());
        load();
        assertFalse(log.needsHistory(), "Ya ha contestado que no se ve");
        assertTrue(log.messages().isEmpty());

        assertFalse(log.receive(message("b", T2, "Nuevo", 1)));
        assertTrue(log.needsHistory());
        load(message("b", T2, "Nuevo", 1));
        assertFalse(log.needsHistory());
        assertEquals(List.of("Nuevo"), bodies());
    }

    @Test
    void siLlegaAlgoDuranteUnaCargaVaciaHayQueVolverAPreguntar() {
        Object asked = log.startLoading();
        log.receive(message("a", T0, "Hola", 1));
        assertFalse(log.needsHistory(), "Ya se está preguntando");

        assertTrue(log.finishLoading(asked, List.of(), false));
        assertTrue(log.needsHistory(), "Se pidió antes de que llegara el mensaje");
        load(message("a", T0, "Hola", 1));

        assertFalse(log.needsHistory());
        assertEquals(List.of("Hola"), bodies());
    }

    @Test
    void loQueLlegaMientrasSeCargaNoSePierde() {
        Object asked = log.startLoading();
        log.receive(message("c", T2, "Nuevo", 1));
        log.receive(message("b", T1, "Editado", 2));

        assertTrue(log.finishLoading(asked, List.of(message("b", T1, "Original", 1)), false));

        assertEquals(List.of("Editado", "Nuevo"), bodies());
    }

    @Test
    void unaEdicionDeUnMensajeSinCargarSeVeAlCargarlo() {
        loadPage(message("c", T2, "tres", 1));
        assertFalse(log.receive(message("a", T0, "uno editado", 2)));
        assertEquals(List.of("tres"), bodies());

        load(message("b", T1, "dos", 1), message("a", T0, "uno", 1));

        assertEquals(List.of("uno editado", "dos", "tres"), bodies());
    }

    @Test
    void entraLoQueNoEsAnteriorALoMasAntiguoCargado() {
        load(message("d", T3, "cuatro", 1), message("b", T1, "dos", 1));

        assertTrue(log.receive(message("c", T2, "tres", 1)));
        assertTrue(log.receive(message("b2", T1, "a la vez que dos", 1)));
        assertFalse(log.receive(message("a", T0, "uno", 1)));
        assertEquals(List.of("dos", "a la vez que dos", "tres", "cuatro"), bodies());
    }

    @Test
    void enviarAlgoNoTapaLoAnterior() {
        load(message("a", T0, "uno", 1));
        log.sent(log.history(), message("c", T2, "tres", 1));

        assertTrue(log.receive(message("b", T1, "dos", 1)));
        assertEquals(List.of("uno", "dos", "tres"), bodies());
    }

    @Test
    void loAnteriorQueLlegaMientrasSeCargaNoEntra() {
        Object asked = log.startLoading();
        log.receive(message("a", T0, "Ya vaciado", 2));

        assertTrue(log.finishLoading(asked, List.of(message("c", T2, "tres", 1)), false));

        assertEquals(List.of("tres"), bodies());
    }

    @Test
    void loPreguntadoAntesDeVaciarNoCuenta() {
        log.receive(message("a", T0, "Hola", 1));
        log.startLoading();
        log.clear();
        Object asked = log.startLoading();
        log.receive(message("a", T0, "Hola", 1));

        assertTrue(log.finishLoading(asked, List.of(), false));

        assertTrue(log.needsHistory(), "Esta carga se pidió antes de que llegara");
    }

    @Test
    void loRecibidoAntesDeVaciarSeOlvida() {
        load(message("c", T2, "tres", 1));
        log.receive(message("a", T0, "uno editado", 2));
        log.clear();

        load(message("a", T0, "uno", 1));

        assertEquals(List.of("uno"), bodies());
    }

    @Test
    void loQueSeEnviaSeVeSinVolverAPreguntar() {
        load();

        assertTrue(log.sent(log.history(), message("a", T1, "Mío", 0)));
        assertFalse(log.needsHistory());
        assertTrue(log.receive(message("a", T1, "Mío", 0)), "El eco del propio envío");
        assertFalse(log.needsHistory());
        assertEquals(List.of("Mío"), bodies());
    }

    @Test
    void loQueLlegoAntesQueLaRespuestaDelEnvioNoSeDuplica() {
        load();
        log.receive(message("a", T1, "Mío", 0));

        assertTrue(log.sent(log.history(), message("a", T1, "Mío", 0)));

        assertFalse(log.needsHistory());
        assertEquals(List.of("Mío"), bodies());
    }

    @Test
    void loEnviadoAntesDeVaciarLoDecideElServidor() {
        load(message("a", T0, "Hola", 1));
        Object before = log.history();
        log.clear();
        load();

        assertFalse(log.sent(before, message("b", T1, "Mío", 1)));

        assertTrue(log.needsHistory());
        assertTrue(log.messages().isEmpty());
    }

    @Test
    void lasFechasConDecimalesSeComparanComoFechas() {
        load(message("a", "2026-12-23T10:00:00Z", "uno", 1));

        assertTrue(log.receive(message("b", "2026-12-23T10:00:00.500Z", "dos", 1)));
        assertEquals(List.of("uno", "dos"), bodies());
        assertFalse(log.receive(message("c", null, "sin fecha", 1)));
    }

    @Test
    void soloEsNuevoLaPrimeraVezYSinCambios() {
        load(message("a", T1, "A la vista", 0));

        assertFalse(log.isNew(message("a", T1, "A la vista", 0)));
        assertFalse(log.isNew(message("z", T0, "Editado", 1)), "Una edición, aunque no se conozca el mensaje");
        assertTrue(log.isNew(message("b", T0, "Nuevo", 0)));
        log.receive(message("b", T0, "Nuevo", 0));
        assertFalse(log.isNew(message("b", T0, "Nuevo", 0)), "Está esperando a que conteste el servidor");
    }

    @Test
    void seConoceLoQueSeVeYLoQueEsperaHastaQueElServidorNoLoEnsena() {
        load(message("a", T1, "A la vista", 0));
        log.receive(message("z", T0, "De antes de vaciar", 0));

        assertTrue(log.knows("a"));
        assertTrue(log.knows("z"));
        assertFalse(log.knows("otro"));

        load(message("a", T1, "A la vista", 0));

        assertTrue(log.knows("a"));
        assertFalse(log.knows("z"));
    }

    /** Lo que se deja para contar más tarde puede haberse editado o eliminado entretanto. */
    @Test
    void deCadaMensajeSeSabeSuUltimaVersion() {
        load(message("a", T1, "A la vista", 0));
        log.receive(message("a", T1, "Editado", 2));
        log.receive(message("z", T0, "En espera", 0));
        log.receive(message("z", T0, "En espera, editado", 1));
        log.receive(message("z", T0, "En espera", 0));

        assertEquals("Editado", log.latest("a").body());
        assertEquals("En espera, editado", log.latest("z").body());
        assertNull(log.latest("otro"));
    }

    /** Para contar como sin leer lo que el historial trae antes que el aviso en tiempo real. */
    @Test
    void loNuevoDelHistorialEsLoQueNoEstabaNiEsperandoNiSeHaEditado() {
        List<ChatMessage> page = List.of(message("a", T1, "A la vista", 0), message("z", T0, "En espera", 0), message("b", T2, "Nuevo", 0),
                message("c", T2, "Editado", 1));
        assertEquals(List.of(), log.newOnes(page), "La primera vez no hay con qué comparar");

        load(message("a", T1, "A la vista", 0));
        log.receive(message("z", T0, "En espera", 0));

        assertEquals(List.of("b"), log.newOnes(page).stream().map(ChatMessage::id).toList());
    }

    /** Vaciado el chat, el servidor solo enseña lo posterior: aunque sea la primera carga, todo eso es nuevo. */
    @Test
    void trasVaciarElChatLoQueTraeElHistorialEsNuevo() {
        List<ChatMessage> page = List.of(message("b", T2, "Nuevo", 0), message("c", T2, "Editado", 1));
        load(message("a", T1, "Antes de vaciar", 0));

        log.emptied();

        assertEquals(List.of(), bodies());
        assertFalse(log.isLoaded());
        assertEquals(List.of("b"), log.newOnes(page).stream().map(ChatMessage::id).toList());

        log.clear();
        assertEquals(List.of(), log.newOnes(page), "Al abrir otra conversación no hay con qué comparar");
    }

    @Test
    void loQueYaHabiaLlegadoAlVaciarNoEsNuevoOtraVez() {
        load(message("a", T1, "Antes de vaciar", 0));
        log.receive(message("b", T2, "Visto mientras se vaciaba", 0));

        log.emptied();
        log.emptied(); // y si se vacía dos veces seguidas

        assertEquals(List.of(), log.newOnes(List.of(message("b", T2, "Visto mientras se vaciaba", 0))));
    }

    @Test
    void alCerrarLaRespuestaPendienteYaNoVale() {
        Object asked = log.startLoading();

        log.stopLoading();

        assertFalse(log.finishLoading(asked, List.of(message("a", T0, "Tarde", 0)), false));
        assertEquals(List.of(), bodies());
        assertFalse(log.isLoading());
    }

    @Test
    void alVolverLaConexionHayQuePedirElHistorialUnaVez() {
        load(message("a", T0, "Hola", 0));
        assertFalse(log.needsHistory());

        log.reconnected();
        assertTrue(log.needsHistory());
        Object asked = log.startLoading();
        assertFalse(log.needsHistory(), "Ya se está pidiendo");
        log.finishLoading(asked, List.of(message("b", T1, "Durante el corte", 0), message("a", T0, "Hola", 0)), false);

        assertFalse(log.needsHistory());
        assertEquals(List.of("Hola", "Durante el corte"), bodies());
    }

    /** Lo que responda la carga a medias puede ser de antes del corte. */
    @Test
    void siLaConexionVuelveDuranteUnaCargaSePideOtraVezAlAcabar() {
        Object asked = log.startLoading();
        log.reconnected();
        assertFalse(log.needsHistory(), "Primero acaba la que hay");

        log.finishLoading(asked, List.of(), false);

        assertTrue(log.needsHistory());
    }

    @Test
    void cargarLosAnterioresNoTraeLoQueSePerdioEnElCorte() {
        loadPage(message("b", T1, "Hola", 0));
        log.reconnected();

        Object older = log.startLoadingOlder();
        assertNull(log.startLoading(), "Una carga cada vez");
        log.finishLoading(older, List.of(message("a", T0, "Anterior", 0)), false);

        assertTrue(log.needsHistory());
    }

    @Test
    void abrirOtraConversacionOlvidaElCorte() {
        log.reconnected();

        log.clear();

        assertFalse(log.needsHistory());
    }

    @Test
    void loRecienteEnlazaSiLoMasAntiguoDeLaPaginaYaSeVeia() {
        log.sent(log.history(), message("b", T1, "Segundo", 0));
        assertFalse(log.joins("b"), "Sin cargar no se sabe qué hay antes");
        loadPage(message("c", T2, "Tercero", 0), message("b", T1, "Segundo", 0));

        assertTrue(log.joins("b"));
        assertFalse(log.joins("x"), "Entre medias puede haber más mensajes");
        assertFalse(log.joins(null), "La página lo trae todo");
        log.receive(message("a", T0, "Una foto que empezó antes", 0));
        assertFalse(log.joins("b"), "Hay que buscarlo en las anteriores");
    }

    /** Una página con otras anteriores sin cargar. */
    private void loadPage(ChatMessage... page) {
        assertTrue(log.finishLoading(log.startLoading(), List.of(page), true));
    }

    private void load(ChatMessage... page) {
        assertTrue(log.finishLoading(log.startLoading(), List.of(page), false));
    }

    private List<String> bodies() {
        return log.messages().stream().map(ChatMessage::body).toList();
    }

    private static ChatMessage message(String id, String createdAt, String body, long version) {
        return new ChatMessage(id, "f-1", "u-1", "Ana", body, List.of(), createdAt, createdAt, version, false);
    }

    private static PrivateMessage privateMessage(String id, String createdAt, long version) {
        return new PrivateMessage(id, "c-1", "u-1", "Ana", "Hola", List.of(), createdAt, createdAt, version, false);
    }
}
