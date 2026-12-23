package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.StockDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.gipsybuho.recetasfamiliares.data.cache.SimpleCache;

import java.util.ArrayList;
import java.util.List;

public class StockRepository {

    private final ApiClient api;
    private final AppSession session;
    private final SimpleCache<StockDtos.StockItemDto> cache = new SimpleCache<>();

    public StockRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    public SimpleCache<StockDtos.StockItemDto> getCache() { return cache; }

    public List<StockDtos.StockItemDto> load() throws ApiException {
        String familyId = session.getFamilyId();
        List<StockDtos.StockItemDto> all = new ArrayList<>();
        StockDtos.StockPageResponse page;
        int number = 0;
        do {
            page = api.get("api/v1/families/" + familyId + "/stock-items?page=" + number + "&size=100",
                    StockDtos.StockPageResponse.class);
            if (page.items() != null) all.addAll(page.items());
            number++;
        } while (number < page.totalPages());
        return all;
    }

    public StockDtos.StockItemDto create(StockDtos.CreateStockItemRequest req) throws ApiException {
        String familyId = session.getFamilyId();
        return api.post("api/v1/families/" + familyId + "/stock-items", req, StockDtos.StockItemDto.class);
    }

    public StockDtos.StockItemDto update(String itemId, StockDtos.UpdateStockItemRequest req) throws ApiException {
        String familyId = session.getFamilyId();
        return api.put("api/v1/families/" + familyId + "/stock-items/" + itemId, req, StockDtos.StockItemDto.class);
    }

    public void delete(String itemId) throws ApiException {
        String familyId = session.getFamilyId();
        api.delete("api/v1/families/" + familyId + "/stock-items/" + itemId);
    }

    public void updateFromSync(List<StockDtos.StockItemDto> items) {
        cache.mergeById(items, StockDtos.StockItemDto::id, StockDtos.StockItemDto::deleted);
    }

    public void clearCache() {
        cache.clear();
    }
}
