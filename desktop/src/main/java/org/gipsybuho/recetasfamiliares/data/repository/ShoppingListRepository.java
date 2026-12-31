package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Listas de la compra. Las pantallas cargan bajo demanda; la caché en memoria (alimentada
 * por sync/pull y por las propias escrituras) solo sirve de historial para las sugerencias.
 * Las escrituras corren en segundo plano y sync/pull en el hilo de JavaFX: todo acceso a la
 * caché pasa por métodos synchronized. Ninguna vista la observa directamente.
 */
public class ShoppingListRepository {

    // Mismos límites que el servidor (ShoppingListItemRequest / ShoppingListRequest).
    private static final int MAX_NAME = 180;
    private static final int MAX_UNIT = 40;
    private static final int MAX_NOTE = 255;
    // La cantidad es numeric(10,3) en el servidor: se compara tras redondear a tres decimales.
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999.999");
    private static final int ITEMS_PAGE_SIZE = 100;
    private static final int MAX_READS = 3;

    private final ApiClient api;
    private final AppSession session;
    private final IdMap<ShoppingListDto> listCache = new IdMap<>();
    private final IdMap<ShoppingListItemDto> itemCache = new IdMap<>();
    /** Listas cuyos productos ya están en la caché, para no volver a pedirlos. */
    private final Set<String> loadedItemLists = new HashSet<>();
    /** Sube con cada clearCache: lo que llega de una petición anterior no entra en la caché. */
    private long generation;

    public ShoppingListRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    public List<ShoppingListDto> loadAll() throws ApiException {
        long started = generation();
        List<ShoppingListDto> lists = readAll(api, basePath()).lists();
        rememberLists(lists, started);
        return lists;
    }

    /**
     * Para decidir que una lista no existe no basta con {@link #loadAll}: el servidor las ordena por fecha de cambio, y si
     * otra persona toca una mientras se leen las páginas, unas se repiten y otra queda sin ver. Se vuelve a leer, y si no se
     * consigue entera, falla.
     */
    public List<ShoppingListDto> loadAllForSure(Scope scope) throws ApiException {
        for (int attempt = 0; attempt < MAX_READS; attempt++) {
            Reading read = readAll(api.as(scope.account()), pathOf(scope));
            if (read.complete()) {
                rememberLists(read.lists(), scope.generation());
                return read.lists();
            }
        }
        throw new ApiException(409, "Las listas han cambiado mientras se leían");
    }

    /** Las listas leídas, y si están todas: ninguna repetida y tantas como dice el servidor en cada página. */
    private record Reading(List<ShoppingListDto> lists, boolean complete) {
    }

    /** Todas las páginas, de la misma familia aunque se cambie entretanto. */
    private static Reading readAll(ApiClient api, String base) throws ApiException {
        List<ShoppingListDto> lists = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<Long> totals = new HashSet<>();
        int totalPages = 1;
        for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
            String path = base + "?page=" + pageIndex + "&size=50";
            SyncDtos.ShoppingDtos.ShoppingPageResponse page =
                    api.get(path, SyncDtos.ShoppingDtos.ShoppingPageResponse.class);
            if (page.items() != null) {
                for (ShoppingListDto list : page.items()) {
                    if (ids.add(list.id()) && !list.deleted()) lists.add(list);
                }
            }
            totals.add(page.totalItems());
            totalPages = page.totalPages();
        }
        return new Reading(List.copyOf(lists), totals.equals(Set.of((long) ids.size())));
    }

    /** Todas las páginas: marcar la lista como cargada con solo la primera dejaría el historial a medias. */
    public List<ShoppingListItemDto> loadItems(String listId) throws ApiException {
        long started = generation();
        List<ShoppingListItemDto> items = new ArrayList<>();
        int totalPages = 1;
        for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
            // El backend limita size a 100 (@Max); 200 provocaba un 400 silencioso.
            String path = basePath() + "/" + listId + "/items?page=" + pageIndex + "&size=" + ITEMS_PAGE_SIZE;
            SyncDtos.ShoppingDtos.ShoppingItemPageResponse page =
                    api.get(path, SyncDtos.ShoppingDtos.ShoppingItemPageResponse.class);
            if (page.items() != null) page.items().stream().filter(i -> !i.deleted()).forEach(items::add);
            totalPages = page.totalPages();
        }
        rememberItems(listId, items, started);
        return List.copyOf(items);
    }

    public synchronized long generation() {
        return generation;
    }

    /**
     * Historial para las sugerencias. El cursor de sync se guarda entre arranques, así que el
     * pull no lo reconstruye: se piden los productos de las listas más recientes (el servidor
     * las ordena por fecha de cambio) que aún no estén en la caché.
     */
    public List<ShoppingListItemDto> loadHistory(int maxLists) throws ApiException {
        for (ShoppingListDto list : loadAll().stream().limit(maxLists).toList()) {
            if (!isLoaded(list.id())) loadItems(list.id());
        }
        return historyItems();
    }

    public ShoppingListItemDto checkItem(ShoppingListItemDto item, boolean checked) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListItemRequest(
                item.position(), item.name(), item.quantity(), item.unit(), checked, item.note());
        long started = generation();
        ShoppingListItemDto updated = api.put(itemPath(item), req, ShoppingListItemDto.class);
        rememberItem(updated, started);
        return updated;
    }

    /** Cuenta, familia y generación de caché del momento en que se pide una escritura. */
    public record Scope(AppSession.Scope account, long generation) {
        public String familyId() {
            return account.familyId();
        }
    }

    /** Se toma en el hilo de JavaFX al pulsar, antes de lanzar el trabajo en segundo plano. */
    public synchronized Scope scope() {
        return new Scope(session.scope(), generation);
    }

    /**
     * El alta va a la familia en la que se pidió, no a la que tenga la sesión al ejecutarse. Si
     * entretanto se cambió de familia o se cerró sesión, no se envía y devuelve null. Y va con la cuenta
     * que la pidió: si sale justo después de comprobarlo, falla con 401 en vez de salir con la de quien entre.
     */
    public ShoppingListDto createList(Scope scope, String name) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.CreateShoppingListRequest(validName(name), null, null, null, false);
        if (scope.generation() != generation()) return null;
        return remember(api.as(scope.account()).post(pathOf(scope), req, ShoppingListDto.class), scope.generation());
    }

    /** El servidor suma los ingredientes de las recetas del menú entre esas dos fechas. Mismas reglas que createList. */
    public ShoppingListDto generateFromMenu(Scope scope, LocalDate from, LocalDate to, String name) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.GenerateShoppingListRequest(validName(name), from.toString(), to.toString(), null);
        if (scope.generation() != generation()) return null;
        String path = pathOf(scope) + "/generate-from-menu";
        return remember(api.as(scope.account()).post(path, req, ShoppingListDto.class), scope.generation());
    }

    private static String pathOf(Scope scope) {
        return "api/v1/families/" + scope.familyId() + "/shopping-lists";
    }

    public ShoppingListDto renameList(ShoppingListDto list, String name) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListRequest(
                validName(name), list.plannedFrom(), list.plannedTo(), list.note(), list.completed());
        long started = generation();
        return remember(api.put(basePath() + "/" + list.id(), req, ShoppingListDto.class), started);
    }

    private synchronized ShoppingListDto remember(ShoppingListDto list, long started) {
        if (list != null) rememberLists(List.of(list), started);
        return list;
    }

    /**
     * Solo entra lo de la familia activa y de esta sesión de caché: una carga que acaba tras
     * cambiar de familia o cerrar sesión (clearCache) no se mezcla.
     */
    private synchronized void rememberLists(List<ShoppingListDto> lists, long started) {
        if (started != generation) return;
        String familyId = session.getFamilyId();
        listCache.mergeById(lists.stream().filter(l -> l.familyId() != null && l.familyId().equals(familyId)).toList(),
                ShoppingListDto::id, ShoppingListDto::deleted);
    }

    private synchronized void rememberItems(String listId, List<ShoppingListItemDto> items, long started) {
        if (started != generation) return;
        itemCache.mergeById(items, ShoppingListItemDto::id, ShoppingListItemDto::deleted);
        loadedItemLists.add(listId);
    }

    private synchronized boolean isLoaded(String listId) {
        return loadedItemLists.contains(listId);
    }

    /** El servidor borra también los productos de la lista. */
    public void deleteList(String listId) throws ApiException {
        long started = generation();
        api.delete(basePath() + "/" + listId);
        forgetList(listId, started);
    }

    public ShoppingListItemDto addItem(String listId, int position, String name, Double quantity,
                                       String unit, String note) throws ApiException {
        String validName = validName(name);
        validateFields(quantity, unit, note);
        var req = new SyncDtos.ShoppingDtos.CreateShoppingListItemRequest(
                position, validName, quantity, blankToNull(unit), false, blankToNull(note));
        long started = generation();
        ShoppingListItemDto created = api.post(basePath() + "/" + listId + "/items", req, ShoppingListItemDto.class);
        rememberItem(created, started);
        return created;
    }

    public ShoppingListItemDto updateItem(ShoppingListItemDto item, String name, Double quantity,
                                          String unit, String note) throws ApiException {
        String validName = validName(name);
        validateFields(quantity, unit, note);
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListItemRequest(
                item.position(), validName, quantity, blankToNull(unit), item.checked(), blankToNull(note));
        long started = generation();
        ShoppingListItemDto updated = api.put(itemPath(item), req, ShoppingListItemDto.class);
        rememberItem(updated, started);
        return updated;
    }

    public void deleteItem(ShoppingListItemDto item) throws ApiException {
        long started = generation();
        api.delete(itemPath(item));
        rememberItem(tombstone(item), started);
    }

    /** Productos vivos de listas vivas que esta sesión conoce: base de las sugerencias. */
    public synchronized List<ShoppingListItemDto> historyItems() {
        Set<String> liveLists = listCache.getItems().stream().map(ShoppingListDto::id).collect(Collectors.toSet());
        return itemCache.getItems().stream().filter(i -> liveLists.contains(i.shoppingListId())).toList();
    }

    public synchronized void updateFromSync(List<ShoppingListDto> lists, List<ShoppingListItemDto> items) {
        listCache.mergeById(lists, ShoppingListDto::id, ShoppingListDto::deleted);
        itemCache.mergeById(items, ShoppingListItemDto::id, ShoppingListItemDto::deleted);
    }

    public synchronized void clearCache() {
        listCache.clear();
        itemCache.clear();
        loadedItemLists.clear();
        generation++;
    }

    private synchronized void rememberItem(ShoppingListItemDto item, long started) {
        if (item != null && started == generation) itemCache.mergeById(List.of(item), ShoppingListItemDto::id, ShoppingListItemDto::deleted);
    }

    private synchronized void forgetList(String listId, long started) {
        if (started != generation) return;
        listCache.mergeById(
                listCache.getItems().stream().filter(l -> l.id().equals(listId)).map(ShoppingListRepository::tombstone).toList(),
                ShoppingListDto::id, ShoppingListDto::deleted);
    }

    private String basePath() {
        return "api/v1/families/" + session.getFamilyId() + "/shopping-lists";
    }

    private String itemPath(ShoppingListItemDto item) {
        return basePath() + "/" + item.shoppingListId() + "/items/" + item.id();
    }

    /**
     * Regla de un producto, la misma que aplican addItem y updateItem; la pantalla la usa para
     * validar antes de cerrar el diálogo. Devuelve el nombre recortado.
     */
    public static String validateItemFields(String name, Double quantity, String unit, String note) {
        String valid = validName(name);
        validateFields(quantity, unit, note);
        return valid;
    }

    private static String validName(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME) {
            throw new IllegalArgumentException("El nombre debe tener entre 1 y " + MAX_NAME + " caracteres");
        }
        return trimmed;
    }

    private static void validateFields(Double quantity, String unit, String note) {
        if (quantity != null && (quantity.isNaN() || quantity.isInfinite() || quantity < 0)) {
            throw new IllegalArgumentException("La cantidad no puede ser negativa");
        }
        if (quantity != null && BigDecimal.valueOf(quantity).setScale(3, RoundingMode.HALF_UP).compareTo(MAX_QUANTITY) > 0) {
            throw new IllegalArgumentException("La cantidad debe ser menor que 10.000.000");
        }
        if (unit != null && unit.strip().length() > MAX_UNIT) {
            throw new IllegalArgumentException("La unidad admite como mucho " + MAX_UNIT + " caracteres");
        }
        if (note != null && note.strip().length() > MAX_NOTE) {
            throw new IllegalArgumentException("Las observaciones admiten como mucho " + MAX_NOTE + " caracteres");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ShoppingListDto tombstone(ShoppingListDto l) {
        return new ShoppingListDto(l.id(), l.familyId(), l.name(), l.plannedFrom(), l.plannedTo(), l.note(),
                l.completed(), l.createdAt(), l.updatedAt(), l.syncVersion(), true);
    }

    private static ShoppingListItemDto tombstone(ShoppingListItemDto i) {
        return new ShoppingListItemDto(i.id(), i.shoppingListId(), i.position(), i.name(), i.quantity(), i.unit(),
                i.checked(), i.note(), i.createdAt(), i.updatedAt(), i.syncVersion(), true);
    }

    /**
     * Mapa por id, sin JavaFX: SimpleCache exige el hilo FX y aquí escriben también los hilos de
     * trabajo. Solo se usa dentro de los métodos synchronized del repositorio.
     */
    private static final class IdMap<T> {
        private final Map<String, T> byId = new LinkedHashMap<>();

        void mergeById(List<T> changes, Function<T, String> idOf, Predicate<T> isDeleted) {
            if (changes == null) return;
            for (T change : changes) {
                String id = idOf.apply(change);
                if (id == null) continue;
                if (isDeleted.test(change)) byId.remove(id);
                else byId.put(id, change);
            }
        }

        List<T> getItems() {
            return List.copyOf(byId.values());
        }

        void clear() {
            byId.clear();
        }
    }}
