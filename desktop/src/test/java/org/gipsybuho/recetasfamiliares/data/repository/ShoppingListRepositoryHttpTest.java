package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShoppingListRepositoryHttpTest {

    private static final String BASE = "/api/v1/families/fam-1/shopping-lists";

    private Preferences prefs;
    private MockWebServer server;
    private ApiClient client;
    private ShoppingListRepository repository;
    private AppSession session;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-shopping-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token", "refresh");
        session.setFamilyId("fam-1");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new ShoppingListRepository(client, session);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (client != null) client.shutdown();
        if (server != null) server.shutdown();
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    @Test
    void createListHaceUnPostConElNombre() throws Exception {
        server.enqueue(json(201, listJson("l1", "Compra del 17 de diciembre")));

        ShoppingListDto created = repository.createList(repository.scope(), "  Compra del 17 de diciembre ");

        assertEquals("l1", created.id());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals(BASE, request.getPath());
        assertTrue(request.getBody().readUtf8().contains("\"name\":\"Compra del 17 de diciembre\""));

        server.enqueue(json(201, itemJson("i1", "l1", "Pan")));
        repository.addItem("l1", 1, "Pan", null, null, null);
        assertEquals(List.of("i1"), repository.historyItems().stream().map(ShoppingListItemDto::id).toList());
    }

    @Test
    void unaListaNuevaSeCreaEnLaFamiliaDondeSePidioAunqueLaSesionYaHayaCambiado() throws Exception {
        ShoppingListRepository.Scope scope = repository.scope();
        session.setFamilyId("fam-2");
        server.enqueue(json(201, listJson("l1", "Compra")));

        repository.createList(scope, "Compra");

        assertEquals(BASE, server.takeRequest().getPath());
    }

    @Test
    void unaListaNuevaPedidaAntesDeCambiarDeFamiliaNoLlegaALaRed() throws Exception {
        ShoppingListRepository.Scope scope = repository.scope();
        session.setFamilyId("fam-2");
        repository.clearCache();

        assertNull(repository.createList(scope, "Compra"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void laListaDelMenuSePideConLasFechasDeLaSemana() throws Exception {
        server.enqueue(json(201, listJson("l1", "Menú del 21 al 27 de diciembre")));

        ShoppingListDto created = repository.generateFromMenu(repository.scope(),
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), "Menú del 21 al 27 de diciembre");

        assertEquals("l1", created.id());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals(BASE + "/generate-from-menu", request.getPath());
        String body = request.getBody().readUtf8();
        assertTrue(body.contains("\"startDate\":\"2026-12-21\""), body);
        assertTrue(body.contains("\"endDate\":\"2026-12-27\""), body);
        assertTrue(body.contains("\"name\":\"Menú del 21 al 27 de diciembre\""), body);
    }

    @Test
    void laListaDelMenuPedidaAntesDeCambiarDeFamiliaNoLlegaALaRed() throws Exception {
        ShoppingListRepository.Scope scope = repository.scope();
        session.setFamilyId("fam-2");
        repository.clearCache();

        assertNull(repository.generateFromMenu(scope, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), "Menú"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void laListaDelMenuSeCreaEnLaFamiliaDondeSePidio() throws Exception {
        ShoppingListRepository.Scope scope = repository.scope();
        session.setFamilyId("fam-2");
        server.enqueue(json(201, listJson("l1", "Menú")));

        assertEquals("l1", repository.generateFromMenu(scope, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), "Menú").id());
        assertEquals(BASE + "/generate-from-menu", server.takeRequest().getPath());
    }

    /** Entra otra persona de la misma familia justo después de comprobar que nada ha cambiado: el servidor la aceptaría. */
    @Test
    void siEntraOtraPersonaAlSalirLaPeticionNoSeHaceEnSuNombre() throws Exception {
        for (boolean fromMenu : new boolean[]{false, true}) {
            session.setTokens("token-ana", "refresh-ana");
            session.setFamilyId("fam-1");
            ShoppingListRepository swapping = new ShoppingListRepository(client, session) {
                @Override
                public synchronized long generation() {
                    long before = super.generation();
                    session.clear();
                    session.setTokens("token-luis", "refresh-luis");
                    session.setFamilyId("fam-1");
                    return before;
                }
            };
            ShoppingListRepository.Scope ana = swapping.scope();

            ApiException error = assertThrows(ApiException.class, () -> {
                if (fromMenu) swapping.generateFromMenu(ana, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), "Menú");
                else swapping.createList(ana, "Compra");
            });

            assertEquals(401, error.getHttpStatus());
            assertEquals(0, server.getRequestCount());
        }
    }

    /** Otra persona toca la última entre una página y otra: pasa a la primera, ya leída, y otra sale dos veces. El total no cambia. */
    @Test
    void siLasListasSeMuevenMientrasSeLeenSeVuelveALeer() throws Exception {
        server.enqueue(json(200, pageOf(3, 2, listJson("l1", "Una"), listJson("l50", "Otra"))));
        server.enqueue(json(200, pageOf(3, 2, listJson("l50", "Otra"))));
        server.enqueue(json(200, pageOf(3, 2, listJson("l51", "La de la semana"), listJson("l1", "Una"))));
        server.enqueue(json(200, pageOf(3, 2, listJson("l50", "Otra"))));

        assertEquals(List.of("l51", "l1", "l50"),
                repository.loadAllForSure(repository.scope()).stream().map(ShoppingListDto::id).toList());
        assertEquals(4, server.getRequestCount());
    }

    /** Se borra una ya leída y la siguiente sube a la página que ya se leyó: ninguna sale repetida, pero el total cambia. */
    @Test
    void siCambiaElTotalMientrasSeLeenTambienSeVuelveALeer() throws Exception {
        server.enqueue(json(200, pageOf(3, 2, listJson("l1", "Una"), listJson("l2", "Otra"))));
        server.enqueue(json(200, pageOf(2, 1)));
        server.enqueue(json(200, pageOf(2, 1, listJson("l2", "Otra"), listJson("l3", "La de la semana"))));

        assertEquals(List.of("l2", "l3"),
                repository.loadAllForSure(repository.scope()).stream().map(ShoppingListDto::id).toList());
    }

    @Test
    void siNoSeConsiguenLeerEnterasNoSeDanPorBuenas() {
        for (int i = 0; i < 3; i++) server.enqueue(json(200, pageOf(2, 1, listJson("l1", "Una"))));

        assertThrows(ApiException.class, () -> repository.loadAllForSure(repository.scope()));

        assertEquals(3, server.getRequestCount());
    }

    /** Se leen de la familia y con la cuenta de quien las pidió. */
    @Test
    void lasListasParaDecidirSonDeLaFamiliaYDeLaCuentaQueLasPidio() throws Exception {
        ShoppingListRepository.Scope scope = repository.scope();
        session.setFamilyId("fam-2");
        server.enqueue(json(200, pageOf(1, 1, listJson("l1", "Una"))));
        repository.loadAllForSure(scope);
        assertEquals(BASE + "?page=0&size=50", server.takeRequest().getPath());

        session.clear();
        session.setTokens("token-luis", "refresh-luis");
        assertThrows(ApiException.class, () -> repository.loadAllForSure(scope));
        assertEquals(1, server.getRequestCount());
    }

    @Test
    void renameListHaceUnPutConservandoLaNota() throws Exception {
        server.enqueue(json(200, listJson("l1", "Fiesta")));

        repository.renameList(list("l1", "Compra", "para el sábado"), "Fiesta");

        RecordedRequest request = server.takeRequest();
        String body = request.getBody().readUtf8();
        assertEquals("PUT", request.getMethod());
        assertEquals(BASE + "/l1", request.getPath());
        assertTrue(body.contains("\"name\":\"Fiesta\""));
        assertTrue(body.contains("\"note\":\"para el sábado\""));
    }

    @Test
    void deleteListHaceUnDeleteYLaQuitaDelHistorial() throws Exception {
        repository.updateFromSync(List.of(list("l1", "Compra", null)), List.of(item("i1", "l1", "Pan", false)));
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.deleteList("l1");

        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals(BASE + "/l1", request.getPath());
        assertTrue(repository.historyItems().isEmpty());
    }

    @Test
    void addItemHaceUnPostConCantidadUnidadYNotaYLoGuardaEnElHistorial() throws Exception {
        repository.updateFromSync(List.of(list("l1", "Compra", null)), List.of());
        server.enqueue(json(201, itemJson("i9", "l1", "Leche")));

        repository.addItem("l1", 3, " Leche ", 1.5, "l", "desnatada");

        RecordedRequest request = server.takeRequest();
        String body = request.getBody().readUtf8();
        assertEquals("POST", request.getMethod());
        assertEquals(BASE + "/l1/items", request.getPath());
        assertTrue(body.contains("\"position\":3"));
        assertTrue(body.contains("\"name\":\"Leche\""));
        assertTrue(body.contains("\"quantity\":1.5"));
        assertTrue(body.contains("\"unit\":\"l\""));
        assertTrue(body.contains("\"note\":\"desnatada\""));
        assertEquals(List.of("i9"), repository.historyItems().stream().map(ShoppingListItemDto::id).toList());
    }

    @Test
    void updateItemHaceUnPutConservandoPosicionYMarca() throws Exception {
        server.enqueue(json(200, itemJson("i1", "l1", "Pan integral")));

        repository.updateItem(item("i1", "l1", "Pan", true), "Pan integral", null, null, "de molde");

        RecordedRequest request = server.takeRequest();
        String body = request.getBody().readUtf8();
        assertEquals("PUT", request.getMethod());
        assertEquals(BASE + "/l1/items/i1", request.getPath());
        assertTrue(body.contains("\"name\":\"Pan integral\""));
        assertTrue(body.contains("\"checked\":true"));
        assertTrue(body.contains("\"note\":\"de molde\""));
    }

    /** El PUT confirmado entra en la caché: no depende de una recarga posterior que puede fallar. */
    @Test
    void checkItemGuardaEnLaCacheLoQueConfirmaElServidor() throws Exception {
        repository.updateFromSync(List.of(list("l1", "Compra", null)), List.of(item("i1", "l1", "Pan", false)));
        server.enqueue(json(200, itemJson("i1", "l1", "Pan de molde")));

        repository.checkItem(item("i1", "l1", "Pan", false), true);

        assertEquals("PUT", server.takeRequest().getMethod());
        assertEquals(List.of("Pan de molde"), repository.historyItems().stream().map(ShoppingListItemDto::name).toList());
    }

    @Test
    void deleteItemHaceUnDeleteYLoQuitaDelHistorial() throws Exception {
        ShoppingListItemDto pan = item("i1", "l1", "Pan", false);
        repository.updateFromSync(List.of(list("l1", "Compra", null)), List.of(pan));
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.deleteItem(pan);

        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals(BASE + "/l1/items/i1", request.getPath());
        assertTrue(repository.historyItems().isEmpty());
    }

    @Test
    void datosInvalidosNoLleganALaRed() {
        assertThrows(IllegalArgumentException.class, () -> repository.createList(repository.scope(), "   "));
        assertThrows(IllegalArgumentException.class, () -> repository.createList(repository.scope(), "x".repeat(181)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.addItem("l1", 1, "Pan", -1.0, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> repository.addItem("l1", 1, "Pan", null, "u".repeat(41), null));
        assertThrows(IllegalArgumentException.class,
                () -> repository.addItem("l1", 1, "Pan", null, null, "n".repeat(256)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.updateItem(item("i1", "l1", "Pan", false), "", null, null, null));
        // La columna del servidor es numeric(10,3): 10 000 000 ya no cabe
        assertThrows(IllegalArgumentException.class,
                () -> repository.addItem("l1", 1, "Arroz", 10_000_000.0, null, null));
        assertEquals(0, server.getRequestCount());
    }

    /** El diálogo de edición valida con la misma regla antes de cerrarse, para no perder lo escrito. */
    @Test
    void laReglaDeCamposEsLaMismaQueUsaElRepositorio() {
        assertEquals("Pan", ShoppingListRepository.validateItemFields("  Pan ", 1.5, "kg", null));
        IllegalArgumentException tooBig = assertThrows(IllegalArgumentException.class,
                () -> ShoppingListRepository.validateItemFields("Arroz", 10_000_000.0, null, null));
        assertEquals("La cantidad debe ser menor que 10.000.000", tooBig.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> ShoppingListRepository.validateItemFields(" ", null, null, null));
    }

    /** Una respuesta que llega tras cambiar de familia (clearCache) no entra en la caché de la nueva. */
    @Test
    void unaRespuestaQueLlegaTrasLimpiarLaCacheNoEntraEnElHistorial() throws Exception {
        long before = repository.generation();
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                repository.clearCache();
                return request.getPath().contains("/items")
                        ? json(200, page(itemJson("i1", "l1", "Pan")))
                        : json(200, page(listJson("l1", "Semana")));
            }
        });

        repository.loadAll();
        repository.loadItems("l1");

        assertTrue(repository.historyItems().isEmpty());
        assertTrue(repository.generation() > before);
    }

    @Test
    void loadItemsRecorreTodasLasPaginas() throws Exception {
        server.enqueue(json(200, "{\"items\":[" + itemJson("i1", "l1", "Pan")
                + "],\"page\":0,\"size\":100,\"totalItems\":2,\"totalPages\":2}"));
        server.enqueue(json(200, "{\"items\":[" + itemJson("i2", "l1", "Leche")
                + "],\"page\":1,\"size\":100,\"totalItems\":2,\"totalPages\":2}"));

        List<ShoppingListItemDto> items = repository.loadItems("l1");

        assertEquals(List.of("i1", "i2"), items.stream().map(ShoppingListItemDto::id).toList());
        server.takeRequest();
        assertTrue(server.takeRequest().getPath().contains("page=1"));
    }

    @Test
    void laCantidadSeValidaTrasRedondearATresDecimales() {
        assertEquals("Arroz", ShoppingListRepository.validateItemFields("Arroz", 9_999_999.999, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> ShoppingListRepository.validateItemFields("Arroz", 9_999_999.9996, null, null));
    }

    /** El cursor de sync se guarda entre arranques: el historial no puede depender solo del pull. */
    @Test
    void loadHistoryTraeLosProductosDeLasListasRecientesSinRepetirLasYaCargadas() throws Exception {
        server.enqueue(json(200, page(listJson("l1", "Semana") + "," + listJson("l2", "Fiesta"))));
        server.enqueue(json(200, page(itemJson("i1", "l1", "Pan"))));
        server.enqueue(json(200, page(itemJson("i2", "l2", "Hielo"))));

        List<ShoppingListItemDto> history = repository.loadHistory(5);

        assertEquals(List.of("i1", "i2"), history.stream().map(ShoppingListItemDto::id).sorted().toList());
        assertEquals(3, server.getRequestCount());
        // Segunda vez: vuelve a pedir las listas, pero no los productos ya cargados
        server.enqueue(json(200, page(listJson("l1", "Semana") + "," + listJson("l2", "Fiesta"))));
        repository.loadHistory(5);
        assertEquals(4, server.getRequestCount());
    }

    /** La lista de una semana puede ser antigua: si no se mira en todas, se haría otra igual. */
    @Test
    void seCarganLasListasDeTodasLasPaginas() throws Exception {
        server.enqueue(json(200, page(listJson("l1", "Semana")).replaceFirst("\"totalPages\":\\d+", "\"totalPages\":2")));
        server.enqueue(json(200, page(listJson("l2", "Fiesta")).replaceFirst("\"totalPages\":\\d+", "\"totalPages\":2")));

        assertEquals(List.of("l1", "l2"), repository.loadAll().stream().map(ShoppingListDto::id).toList());

        assertEquals(BASE + "?page=0&size=50", server.takeRequest().getPath());
        assertEquals(BASE + "?page=1&size=50", server.takeRequest().getPath());
    }

    @Test
    void cambiarDeFamiliaAMediasNoMezclaLasListas() throws Exception {
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(okhttp3.mockwebserver.RecordedRequest request) {
                session.setFamilyId("fam-2");
                return json(200, page(listJson("l1", "Semana")).replaceFirst("\"totalPages\":\\d+", "\"totalPages\":2"));
            }
        });

        repository.loadAll();

        assertEquals(2, server.getRequestCount());
        assertEquals(BASE + "?page=0&size=50", server.takeRequest().getPath());
        assertEquals(BASE + "?page=1&size=50", server.takeRequest().getPath());
    }

    @Test
    void elHistorialIgnoraListasDeOtraFamilia() throws Exception {
        server.enqueue(json(200, page(listJson("l1", "Semana").replace("\"fam-1\"", "\"fam-2\""))));
        server.enqueue(json(200, page(itemJson("i1", "l1", "Pan"))));

        repository.loadAll();
        repository.loadItems("l1");

        assertTrue(repository.historyItems().isEmpty());
    }

    private static String pageOf(int totalItems, int totalPages, String... lists) {
        return "{\"items\":[" + String.join(",", lists) + "],\"page\":0,\"size\":50,\"totalItems\":" + totalItems
                + ",\"totalPages\":" + totalPages + "}";
    }

    private static String page(String itemsJson) {
        return "{\"items\":[" + itemsJson + "],\"page\":0,\"size\":50,\"totalItems\":1,\"totalPages\":1}";
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body);
    }

    private static String listJson(String id, String name) {
        return """
                {"id":"%s","familyId":"fam-1","name":"%s","plannedFrom":null,"plannedTo":null,"note":null,
                 "completed":false,"createdAt":"2026-12-17T10:00:00Z","updatedAt":"2026-12-17T10:00:00Z",
                 "syncVersion":1,"deleted":false}
                """.formatted(id, name);
    }

    private static String itemJson(String id, String listId, String name) {
        return """
                {"id":"%s","shoppingListId":"%s","position":3,"name":"%s","quantity":null,"unit":null,
                 "checked":false,"note":null,"createdAt":"2026-12-17T10:00:00Z",
                 "updatedAt":"2026-12-17T10:00:00Z","syncVersion":1,"deleted":false}
                """.formatted(id, listId, name);
    }

    static ShoppingListDto list(String id, String name, String note) {
        return new ShoppingListDto(id, "fam-1", name, null, null, note, false,
                "2026-12-17T10:00:00Z", "2026-12-17T10:00:00Z", 1L, false);
    }

    static ShoppingListItemDto item(String id, String listId, String name, boolean checked) {
        return new ShoppingListItemDto(id, listId, 1, name, null, null, checked, null,
                "2026-12-17T10:00:00Z", "2026-12-17T10:00:00Z", 1L, false);
    }
}
