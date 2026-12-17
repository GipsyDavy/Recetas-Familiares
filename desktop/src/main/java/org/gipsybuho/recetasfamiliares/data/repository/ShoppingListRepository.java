package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListDto;
import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.ShoppingDtos.ShoppingListItemDto;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.data.cache.SimpleCache;

import java.util.List;
import java.util.Set;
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

    private final ApiClient api;
    private final AppSession session;
    private final SimpleCache<ShoppingListDto> listCache = new SimpleCache<>();
    private final SimpleCache<ShoppingListItemDto> itemCache = new SimpleCache<>();

    public ShoppingListRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    public List<ShoppingListDto> loadAll() throws ApiException {
        String path = basePath() + "?page=0&size=50";
        SyncDtos.ShoppingDtos.ShoppingPageResponse page =
                api.get(path, SyncDtos.ShoppingDtos.ShoppingPageResponse.class);
        if (page.items() == null) return List.of();
        return page.items().stream().filter(l -> !l.deleted()).toList();
    }

    public List<ShoppingListItemDto> loadItems(String listId) throws ApiException {
        // El backend limita size a 100 (@Max); 200 provocaba un 400 silencioso.
        String path = basePath() + "/" + listId + "/items?page=0&size=100";
        SyncDtos.ShoppingDtos.ShoppingItemPageResponse page =
                api.get(path, SyncDtos.ShoppingDtos.ShoppingItemPageResponse.class);
        if (page.items() == null) return List.of();
        return page.items().stream().filter(i -> !i.deleted()).toList();
    }

    public ShoppingListItemDto checkItem(ShoppingListItemDto item, boolean checked) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListItemRequest(
                item.position(), item.name(), item.quantity(), item.unit(), checked, item.note());
        return api.put(itemPath(item), req, ShoppingListItemDto.class);
    }

    public ShoppingListDto createList(String name) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.CreateShoppingListRequest(validName(name), null, null, null, false);
        return remember(api.post(basePath(), req, ShoppingListDto.class));
    }

    public ShoppingListDto renameList(ShoppingListDto list, String name) throws ApiException {
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListRequest(
                validName(name), list.plannedFrom(), list.plannedTo(), list.note(), list.completed());
        return remember(api.put(basePath() + "/" + list.id(), req, ShoppingListDto.class));
    }

    private synchronized ShoppingListDto remember(ShoppingListDto list) {
        if (list != null) listCache.mergeById(List.of(list), ShoppingListDto::id, ShoppingListDto::deleted);
        return list;
    }

    /** El servidor borra también los productos de la lista. */
    public void deleteList(String listId) throws ApiException {
        api.delete(basePath() + "/" + listId);
        forgetList(listId);
    }

    public ShoppingListItemDto addItem(String listId, int position, String name, Double quantity,
                                       String unit, String note) throws ApiException {
        String validName = validName(name);
        validateFields(quantity, unit, note);
        var req = new SyncDtos.ShoppingDtos.CreateShoppingListItemRequest(
                position, validName, quantity, blankToNull(unit), false, blankToNull(note));
        ShoppingListItemDto created = api.post(basePath() + "/" + listId + "/items", req, ShoppingListItemDto.class);
        rememberItem(created);
        return created;
    }

    public ShoppingListItemDto updateItem(ShoppingListItemDto item, String name, Double quantity,
                                          String unit, String note) throws ApiException {
        String validName = validName(name);
        validateFields(quantity, unit, note);
        var req = new SyncDtos.ShoppingDtos.UpdateShoppingListItemRequest(
                item.position(), validName, quantity, blankToNull(unit), item.checked(), blankToNull(note));
        ShoppingListItemDto updated = api.put(itemPath(item), req, ShoppingListItemDto.class);
        rememberItem(updated);
        return updated;
    }

    public void deleteItem(ShoppingListItemDto item) throws ApiException {
        api.delete(itemPath(item));
        rememberItem(tombstone(item));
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
    }

    private synchronized void rememberItem(ShoppingListItemDto item) {
        if (item != null) itemCache.mergeById(List.of(item), ShoppingListItemDto::id, ShoppingListItemDto::deleted);
    }

    private synchronized void forgetList(String listId) {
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
}
