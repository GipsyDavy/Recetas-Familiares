package org.gipsybuho.recetasfamiliares.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class SyncControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Test
    void pullsFamilyRecipeChangesWithDeletedContent() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-owner"), "Familia Sync");
        MvcResult created = createRecipe(user, "Potaje familiar").andReturn();
        String recipeId = read(created, "id");

        replaceIngredient(user, recipeId, "Garbanzos");
        replaceStep(user, recipeId, "Cocer a fuego lento");

        mockMvc.perform(delete("/api/v1/families/{familyId}/recipes/{recipeId}", user.familyId(), recipeId)
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serverTime", notNullValue()))
                .andExpect(jsonPath("$.recipes.length()").value(1))
                .andExpect(jsonPath("$.recipes[0].id").value(recipeId))
                .andExpect(jsonPath("$.recipes[0].deleted").value(true))
                .andExpect(jsonPath("$.ingredients.length()").value(1))
                .andExpect(jsonPath("$.ingredients[0].name").value("Garbanzos"))
                .andExpect(jsonPath("$.ingredients[0].deleted").value(true))
                .andExpect(jsonPath("$.steps.length()").value(1))
                .andExpect(jsonPath("$.steps[0].instruction").value("Cocer a fuego lento"))
                .andExpect(jsonPath("$.steps[0].deleted").value(true));
    }

    @Test
    void blocksSyncPullForAnotherFamily() throws Exception {
        RegisteredUser first = register(uniqueEmail("sync-one"), "Familia Sync Uno");
        RegisteredUser second = register(uniqueEmail("sync-two"), "Familia Sync Dos");

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", second.familyId())
                        .header("Authorization", "Bearer " + first.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("request_error"));
    }

    @Test
    void pushesOfflineRecipeContentAndReturnsServerState() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-push"), "Familia Push");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "title": "Pure familiar",
                                      "description": "Creado offline",
                                      "servings": 3,
                                      "prepMinutes": 5,
                                      "cookMinutes": 20,
                                      "difficulty": "EASY",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "position": 1,
                                      "name": "Patata",
                                      "quantity": 500,
                                      "unit": "g",
                                      "deleted": false
                                    }
                                  ],
                                  "steps": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "position": 1,
                                      "instruction": "Chafar la patata",
                                      "timerMinutes": 2,
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(recipeId, ingredientId, recipeId, stepId, recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serverTime", notNullValue()))
                .andExpect(jsonPath("$.recipes[0].id").value(recipeId))
                .andExpect(jsonPath("$.recipes[0].title").value("Pure familiar"))
                .andExpect(jsonPath("$.recipes[0].syncVersion").value(1))
                .andExpect(jsonPath("$.ingredients[0].id").value(ingredientId))
                .andExpect(jsonPath("$.ingredients[0].recipeId").value(recipeId))
                .andExpect(jsonPath("$.steps[0].id").value(stepId))
                .andExpect(jsonPath("$.steps[0].recipeId").value(recipeId));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].id").value(recipeId))
                .andExpect(jsonPath("$.ingredients[0].id").value(ingredientId))
                .andExpect(jsonPath("$.steps[0].id").value(stepId));
    }

    @Test
    void pushesRecipeDeleteAndReturnsContentTombstones() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-push-delete"), "Familia Push Delete");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();

        pushRecipeGraph(user, recipeId, ingredientId, stepId);

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """.formatted(recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].id").value(recipeId))
                .andExpect(jsonPath("$.recipes[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].deleted").value(true))
                .andExpect(jsonPath("$.ingredients[0].id").value(ingredientId))
                .andExpect(jsonPath("$.ingredients[0].deleted").value(true))
                .andExpect(jsonPath("$.steps[0].id").value(stepId))
                .andExpect(jsonPath("$.steps[0].deleted").value(true));
    }

    @Test
    void pushesAndPullsStockItems() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-stock"), "Familia Sync Stock");
        String stockItemId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "stockItems": [
                                    {
                                      "id": "%s",
                                      "name": "Aceite",
                                      "quantity": 1,
                                      "unit": "l",
                                      "lowStockThreshold": 0.250,
                                      "expiresAt": "2026-12-31",
                                      "note": "Virgen extra",
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(stockItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems.length()").value(1))
                .andExpect(jsonPath("$.stockItems[0].id").value(stockItemId))
                .andExpect(jsonPath("$.stockItems[0].name").value("Aceite"))
                .andExpect(jsonPath("$.stockItems[0].deleted").value(false));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "stockItems": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ]
                                }
                                """.formatted(stockItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems[0].id").value(stockItemId))
                .andExpect(jsonPath("$.stockItems[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems.length()").value(1))
                .andExpect(jsonPath("$.stockItems[0].id").value(stockItemId))
                .andExpect(jsonPath("$.stockItems[0].deleted").value(true));
    }

    @Test
    void pushesAndPullsMenuItems() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-menu"), "Familia Sync Menu");
        String recipeId = UUID.randomUUID().toString();
        String menuItemId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();

        pushRecipeGraph(user, recipeId, ingredientId, stepId);

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "menuItems": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "plannedDate": "2026-06-01",
                                      "mealType": "LUNCH",
                                      "note": "Comida del lunes",
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(menuItemId, recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItems.length()").value(1))
                .andExpect(jsonPath("$.menuItems[0].id").value(menuItemId))
                .andExpect(jsonPath("$.menuItems[0].recipeId").value(recipeId))
                .andExpect(jsonPath("$.menuItems[0].recipeTitle").value("Caldo offline"))
                .andExpect(jsonPath("$.menuItems[0].mealType").value("LUNCH"))
                .andExpect(jsonPath("$.menuItems[0].deleted").value(false));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "menuItems": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ]
                                }
                                """.formatted(menuItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItems[0].id").value(menuItemId))
                .andExpect(jsonPath("$.menuItems[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItems.length()").value(1))
                .andExpect(jsonPath("$.menuItems[0].id").value(menuItemId))
                .andExpect(jsonPath("$.menuItems[0].deleted").value(true));
    }

    @Test
    void pushesAndPullsShoppingListsAndItems() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping"), "Familia Sync Compra");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    {
                                      "id": "%s",
                                      "name": "Compra offline",
                                      "plannedFrom": "2026-06-01",
                                      "plannedTo": "2026-06-07",
                                      "note": "Semana planificada",
                                      "completed": false,
                                      "deleted": false
                                    }
                                  ],
                                  "shoppingListItems": [
                                    {
                                      "id": "%s",
                                      "shoppingListId": "%s",
                                      "position": 1,
                                      "name": "Pan",
                                      "quantity": 2,
                                      "unit": "ud",
                                      "checked": false,
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(shoppingListId, itemId, shoppingListId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists.length()").value(1))
                .andExpect(jsonPath("$.shoppingLists[0].id").value(shoppingListId))
                .andExpect(jsonPath("$.shoppingLists[0].name").value("Compra offline"))
                .andExpect(jsonPath("$.shoppingListItems.length()").value(1))
                .andExpect(jsonPath("$.shoppingListItems[0].id").value(itemId))
                .andExpect(jsonPath("$.shoppingListItems[0].shoppingListId").value(shoppingListId));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ],
                                  "shoppingListItems": []
                                }
                                """.formatted(shoppingListId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists[0].id").value(shoppingListId))
                .andExpect(jsonPath("$.shoppingLists[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists.length()").value(1))
                .andExpect(jsonPath("$.shoppingLists[0].id").value(shoppingListId))
                .andExpect(jsonPath("$.shoppingLists[0].deleted").value(true))
                .andExpect(jsonPath("$.shoppingListItems.length()").value(1))
                .andExpect(jsonPath("$.shoppingListItems[0].id").value(itemId))
                .andExpect(jsonPath("$.shoppingListItems[0].deleted").value(true));
    }

    /**
     * El ACK de la lista se construye tras procesar sus productos: debe llevar la versión final del
     * lote, o el cliente arrastra una versión base vieja y su siguiente push da 409.
     */
    @Test
    void pushedShoppingListAckCarriesVersionAfterItsItems() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping-ack"), "Familia ACK Compra");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();

        MvcResult pushed = mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    { "id": "%s", "name": "Semana", "completed": false, "deleted": false }
                                  ],
                                  "shoppingListItems": [
                                    { "id": "%s", "shoppingListId": "%s", "position": 1, "name": "Pan",
                                      "checked": false, "deleted": false }
                                  ]
                                }
                                """.formatted(shoppingListId, itemId, shoppingListId)))
                .andExpect(status().isOk())
                .andReturn();
        long acked = objectMapper.readTree(pushed.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("shoppingLists").path(0).path("syncVersion").asLong();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    { "id": "%s", "baseSyncVersion": %d, "name": "Fiesta", "completed": false,
                                      "deleted": false }
                                  ],
                                  "shoppingListItems": []
                                }
                                """.formatted(shoppingListId, acked)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists[0].name").value("Fiesta"));
    }

    /**
     * Subir solo productos no cambia la versión de su lista: el cliente no recibe el ACK de una lista
     * que no envió, y un renombrado hecho entretanto sobre la versión anterior no debe dar 409.
     */
    @Test
    void pushingOnlyItemsKeepsTheirListVersion() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping-items-only"), "Familia Solo Productos");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();

        MvcResult pushed = mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    { "id": "%s", "name": "Semana", "completed": false, "deleted": false }
                                  ],
                                  "shoppingListItems": []
                                }
                                """.formatted(shoppingListId)))
                .andExpect(status().isOk())
                .andReturn();
        long acked = objectMapper.readTree(pushed.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("shoppingLists").path(0).path("syncVersion").asLong();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [],
                                  "shoppingListItems": [
                                    { "id": "%s", "shoppingListId": "%s", "position": 1, "name": "Pan",
                                      "checked": false, "deleted": false }
                                  ]
                                }
                                """.formatted(itemId, shoppingListId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists.length()").value(0));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "shoppingLists": [
                                    { "id": "%s", "baseSyncVersion": %d, "name": "Fiesta", "completed": false,
                                      "deleted": false }
                                  ],
                                  "shoppingListItems": []
                                }
                                """.formatted(shoppingListId, acked)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists[0].name").value("Fiesta"));
    }

    /**
     * Un alta cuyo ACK se perdió se reenvía sin versión base. Si otro dispositivo borró la lista
     * entretanto, el reenvío no la resucita ni a ella ni a sus productos: responde con el borrado.
     */
    @Test
    void resendingCreateWithoutBaseDoesNotRestoreADeletedShoppingList() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping-resend"), "Familia Reenvio");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();
        String create = """
                {
                  "recipes": [], "ingredients": [], "steps": [],
                  "shoppingLists": [ { "id": "%s", "name": "Semana", "completed": false, "deleted": false } ],
                  "shoppingListItems": [
                    { "id": "%s", "shoppingListId": "%s", "position": 1, "name": "Pan", "checked": false, "deleted": false }
                  ]
                }
                """.formatted(shoppingListId, itemId, shoppingListId);

        MvcResult pushed = pushSync(user, create).andExpect(status().isOk()).andReturn();
        long acked = objectMapper.readTree(pushed.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("shoppingLists").path(0).path("syncVersion").asLong();
        pushSync(user, """
                {
                  "recipes": [], "ingredients": [], "steps": [],
                  "shoppingLists": [ { "id": "%s", "baseSyncVersion": %d, "deleted": true } ],
                  "shoppingListItems": []
                }
                """.formatted(shoppingListId, acked)).andExpect(status().isOk());

        pushSync(user, create)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shoppingLists[0].deleted").value(true))
                .andExpect(jsonPath("$.shoppingListItems[0].deleted").value(true));
    }

    /** Los clientes sin red usan la versión 0 para «creado aquí y sin subir»: el servidor nunca la entrega. */
    @Test
    void whatRestCreatesIsPulledWithARealVersion() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-rest-version"), "Familia Version");
        createAllThroughRest(user);

        JsonNode pulled = pullSince(user, "1970-01-01T00:00:00Z");

        for (String section : SECTIONS_WITH_PENDING_ROWS) {
            org.junit.jupiter.api.Assertions.assertFalse(pulled.path(section).isEmpty(), section);
            for (JsonNode row : pulled.path(section)) {
                org.junit.jupiter.api.Assertions.assertTrue(row.path("syncVersion").asLong() >= 1, section + ": " + row);
            }
        }
    }

    /** No cambia la fecha: la aplicación nueva resuelve sus copias en 0 con una descarga completa. */
    @Test
    void theMigrationGivesARealVersionToOldRowsWithoutTouchingTheirDates() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-v22"), "Familia V22");
        createAllThroughRest(user);
        jdbcTemplate.update("UPDATE stock_items SET sync_version = 0 WHERE family_id = ?", user.familyId());
        jdbcTemplate.update("UPDATE recipes SET sync_version = 0 WHERE family_id = ?", user.familyId());
        jdbcTemplate.update("UPDATE recipe_steps SET sync_version = 0 WHERE recipe_id IN (SELECT id FROM recipes WHERE family_id = ?)",
                user.familyId());
        JsonNode before = pullSince(user, "1970-01-01T00:00:00Z");

        jdbcTemplate.execute((java.sql.Connection connection) -> {
            org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
                    new org.springframework.core.io.ClassPathResource("db/migration/V22__sync_version_starts_at_one.sql"));
            return null;
        });

        JsonNode after = pullSince(user, "1970-01-01T00:00:00Z");
        for (String section : java.util.List.of("stockItems", "recipes", "steps")) {
            org.junit.jupiter.api.Assertions.assertEquals(0L, before.path(section).path(0).path("syncVersion").asLong(), section);
            org.junit.jupiter.api.Assertions.assertEquals(1L, after.path(section).path(0).path("syncVersion").asLong(), section);
            org.junit.jupiter.api.Assertions.assertEquals(
                    before.path(section).path(0).path("updatedAt"), after.path(section).path(0).path("updatedAt"), section);
        }
    }

    /** Como en la compra: sin versión base no se sabe si es una copia antigua, y lo borrado no vuelve. */
    @Test
    void resendingWithoutBaseDoesNotRestoreDeletedStockOrNotes() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-stock-resend"), "Familia Reenvio Despensa");
        String stockId = UUID.randomUUID().toString();
        String noteId = UUID.randomUUID().toString();
        String create = """
                {
                  "recipes": [], "ingredients": [], "steps": [],
                  "stockItems": [ { "id": "%s", "name": "Leche", "quantity": 1, "deleted": false } ],
                  "familyNotes": [ { "id": "%s", "title": "Nota", "body": "Texto", "pinned": false, "deleted": false } ]
                }
                """.formatted(stockId, noteId);
        pushSync(user, create).andExpect(status().isOk());
        pushSync(user, """
                {
                  "recipes": [], "ingredients": [], "steps": [],
                  "stockItems": [ { "id": "%s", "baseSyncVersion": 1, "deleted": true } ],
                  "familyNotes": [ { "id": "%s", "baseSyncVersion": 1, "deleted": true } ]
                }
                """.formatted(stockId, noteId)).andExpect(status().isOk());

        pushSync(user, create)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems[0].deleted").value(true))
                .andExpect(jsonPath("$.familyNotes[0].deleted").value(true));
    }

    @Test
    void resendingWithoutBaseDoesNotRestoreADeletedRecipeItsContentOrItsFavorite() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-recipe-resend"), "Familia Reenvio Receta");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();
        String favoriteId = UUID.randomUUID().toString();
        String create = """
                {
                  "recipes": [ { "id": "%s", "title": "Tarta", "deleted": false } ],
                  "ingredients": [ { "id": "%s", "recipeId": "%s", "position": 1, "name": "Harina", "deleted": false } ],
                  "steps": [ { "id": "%s", "recipeId": "%s", "position": 1, "instruction": "Mezclar", "deleted": false } ],
                  "favoriteRecipes": [ { "id": "%s", "recipeId": "%s", "deleted": false } ]
                }
                """.formatted(recipeId, ingredientId, recipeId, stepId, recipeId, favoriteId, recipeId);
        pushSync(user, create).andExpect(status().isOk());
        pushSync(user, """
                {
                  "recipes": [ { "id": "%s", "deleted": true } ], "ingredients": [], "steps": [],
                  "favoriteRecipes": [ { "id": "%s", "deleted": true } ]
                }
                """.formatted(recipeId, favoriteId)).andExpect(status().isOk());

        pushSync(user, create)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].deleted").value(true))
                .andExpect(jsonPath("$.ingredients[0].deleted").value(true))
                .andExpect(jsonPath("$.steps[0].deleted").value(true))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(true));
    }

    /** El contenido sube la versión de su receta: una respuesta anterior a él haría chocar el siguiente cambio propio. */
    @Test
    void theAckOfARecipeWithContentIsAValidBaseForTheNextChange() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-recipe-ack"), "Familia Respuesta Receta");
        String recipeId = UUID.randomUUID().toString();
        JsonNode ack = readTree(pushSync(user, """
                {
                  "recipes": [ { "id": "%s", "title": "Tarta", "deleted": false } ],
                  "ingredients": [ { "id": "%s", "recipeId": "%s", "position": 1, "name": "Harina", "deleted": false } ],
                  "steps": [ { "id": "%s", "recipeId": "%s", "position": 1, "instruction": "Mezclar", "deleted": false } ],
                  "recipePhotos": [ { "id": "%s", "recipeId": "%s", "position": 1, "url": "https://example.test/foto.jpg",
                                      "contentType": "image/jpeg", "deleted": false } ]
                }
                """.formatted(recipeId, UUID.randomUUID(), recipeId, UUID.randomUUID(), recipeId, UUID.randomUUID(), recipeId))
                .andExpect(status().isOk()).andReturn());

        long base = ack.at("/recipes/0/syncVersion").asLong();
        org.junit.jupiter.api.Assertions.assertEquals(
                pullSince(user, "1970-01-01T00:00:00Z").at("/recipes/0/syncVersion").asLong(), base);
        pushSync(user, pushOf("recipes", "{ \"id\": \"%s\", \"baseSyncVersion\": %d, \"deleted\": true }".formatted(recipeId, base)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].deleted").value(true));
    }

    /**
     * Solo hay un favorito por familia y receta, también borrado. Sin red, el móvil no siempre conoce el
     * que ya existe y crea otro: si fallara, se quedaría sin subir nada más.
     */
    @Test
    void aFavoriteMarkedAgainOfflineRestoresTheExistingOneAndDoesNotBlockTheBatch() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-again"), "Familia Favorito Repetido");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        String stockId = UUID.randomUUID().toString();
        pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", first, recipeId, null))).andExpect(status().isOk());
        pushSync(user, pushOf("favoriteRecipes", "{ \"id\": \"" + first + "\", \"deleted\": true }")).andExpect(status().isOk());

        pushSync(user, """
                { "recipes": [], "ingredients": [], "steps": [], "favoriteRecipes": [ %s ], "stockItems": [ %s ] }
                """.formatted(rowOf("favoriteRecipes", second, recipeId, null), rowOf("stockItems", stockId, null, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems[0].id").value(stockId))
                .andExpect(jsonPath("$.favoriteRecipes.length()").value(2))
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(first))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(false))
                .andExpect(jsonPath("$.favoriteRecipes[0].syncVersion").value(3))
                .andExpect(jsonPath("$.favoriteRecipes[1].id").value(second))
                .andExpect(jsonPath("$.favoriteRecipes[1].deleted").value(true));
        assertOnlyFavorite(user, first, false, 3L);
    }

    @Test
    void aFavoriteAnotherPhoneAlreadyMarkedIsLeftAsItIs() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-twice"), "Familia Favorito Doble");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", first, recipeId, null))).andExpect(status().isOk());

        pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", second, recipeId, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(first))
                .andExpect(jsonPath("$.favoriteRecipes[1].id").value(second))
                .andExpect(jsonPath("$.favoriteRecipes[1].deleted").value(true));
        assertOnlyFavorite(user, first, false, 1L);
    }

    /** La app publicada manda primero las altas: quitar y volver a marcar sin red llega en ese orden. */
    @Test
    void unmarkingAndMarkingAgainInTheSamePushLeavesItMarked() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-both"), "Familia Favorito Ida y Vuelta");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String first = UUID.randomUUID().toString();
        pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", first, recipeId, null))).andExpect(status().isOk());

        pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", UUID.randomUUID().toString(), recipeId, null)
                        + ", { \"id\": \"" + first + "\", \"baseSyncVersion\": 1, \"deleted\": true }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteRecipes.length()").value(2))
                .andExpect(jsonPath("$.favoriteRecipes[?(@.id == '" + first + "')].deleted").value(false));
        assertOnlyFavorite(user, first, false, 3L);
    }

    /** Otro borró la receta mientras aquí se marcaba sin red: el favorito se descarta, el resto sube. */
    @Test
    void aFavoriteOfADeletedRecipeIsDiscardedWithoutBlockingTheBatch() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-gone"), "Familia Favorito Sin Receta");
        String recipeId = UUID.randomUUID().toString();
        String favoriteId = UUID.randomUUID().toString();
        String stockId = UUID.randomUUID().toString();
        pushSync(user, pushOf("recipes", rowOf("recipes", recipeId, null, null))).andExpect(status().isOk());
        pushSync(user, pushOf("recipes", "{ \"id\": \"" + recipeId + "\", \"deleted\": true }")).andExpect(status().isOk());

        pushSync(user, """
                { "recipes": [], "ingredients": [], "steps": [], "favoriteRecipes": [ %s ], "stockItems": [ %s ] }
                """.formatted(rowOf("favoriteRecipes", favoriteId, recipeId, null), rowOf("stockItems", stockId, null, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems[0].id").value(stockId))
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(favoriteId))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(true));
    }

    /** La receta se creó, se marcó y se borró sin red: su favorito sube solo. El de otra familia recibe la misma respuesta. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aFavoriteOfARecipeTheFamilyNeverHadIsDiscardedWithoutBlockingTheBatch(boolean ofAnotherFamily) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-orphan"), "Familia Favorito Huérfano");
        String recipeId = ofAnotherFamily
                ? read(createRecipe(register(uniqueEmail("sync-favorite-other"), "Familia Ajena"), "Secreta").andReturn(), "id")
                : UUID.randomUUID().toString();
        String favoriteId = UUID.randomUUID().toString();
        String stockId = UUID.randomUUID().toString();

        pushSync(user, """
                { "recipes": [], "ingredients": [], "steps": [], "favoriteRecipes": [ %s ], "stockItems": [ %s ] }
                """.formatted(rowOf("favoriteRecipes", favoriteId, recipeId, null), rowOf("stockItems", stockId, null, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockItems[0].id").value(stockId))
                .andExpect(jsonPath("$.favoriteRecipes.length()").value(1))
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(favoriteId))
                .andExpect(jsonPath("$.favoriteRecipes[0].familyId").value(user.familyId()))
                .andExpect(jsonPath("$.favoriteRecipes[0].recipeTitle").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(true));
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM favorite_recipes WHERE id = ?", Integer.class, favoriteId));
    }

    /**
     * Cambiar el contenido de una receta no cambia su versión: el móvil sigue con la que recibió al guardarla
     * y su siguiente edición sin red no choca con sus propios cambios. Las descargas la traen igualmente.
     */
    @ParameterizedTest
    @ValueSource(strings = {"ingredients", "steps", "photos"})
    void changingTheContentOfARecipeKeepsItsVersionValidForTheNextOfflineEdit(String content) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-content-version"), "Familia Contenido");
        JsonNode recipe = readTree(createRecipe(user, "Tarta").andReturn());
        String recipeId = recipe.get("id").asText();
        Instant beforeContent = Instant.now();

        switch (content) {
            case "ingredients" -> replaceIngredient(user, recipeId, "Harina");
            case "steps" -> replaceStep(user, recipeId, "Mezclar");
            default -> postJson(user, "recipes/" + recipeId + "/photos",
                    "{ \"position\": 1, \"url\": \"https://example.test/foto.jpg\", \"contentType\": \"image/jpeg\" }");
        }

        org.junit.jupiter.api.Assertions.assertEquals(recipeId,
                pullSince(user, beforeContent.toString()).at("/recipes/0/id").asText());
        pushSync(user, pushOf("recipes", rowOf("recipes", recipeId, null, recipe.get("syncVersion").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].syncVersion").value(recipe.get("syncVersion").asLong() + 1));
    }

    /** Cada ingrediente conserva su versión: editar sin red una receta no pisa el contenido que otro cambió. */
    @Test
    void anOfflineEditStillConflictsWithIngredientsSomeoneElseReplaced() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-content-conflict"), "Familia Contenido Ajeno");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        replaceIngredient(user, recipeId, "Harina");
        JsonNode before = pullSince(user, "1970-01-01T00:00:00Z");
        String ingredientId = before.at("/ingredients/0/id").asText();
        replaceIngredient(user, recipeId, "Harina integral");

        pushSync(user, """
                { "recipes": [ %s ], "ingredients": [ %s ], "steps": [] }
                """.formatted(
                        rowOf("recipes", recipeId, null, before.at("/recipes/0/syncVersion").asLong()),
                        rowOf("ingredients", ingredientId, recipeId, before.at("/ingredients/0/syncVersion").asLong())))
                .andExpect(status().isConflict());

        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("Harina integral"), jdbcTemplate.queryForList(
                "SELECT name FROM recipe_ingredients WHERE recipe_id = ? AND deleted = false", String.class, recipeId));
    }

    /** Dos personas marcan a la vez una receta que nadie había marcado: aún no hay favorito que bloquear. */
    @ParameterizedTest
    @CsvSource({"push,rest", "rest,push", "rest,rest"})
    void markingTheSameRecipeAtTheSameTimeLeavesOneFavorite(String first, String second) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite-race"), "Familia Favorito Simultáneo");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        CountDownLatch written = new CountDownLatch(1);
        CompletableFuture<Boolean> holder = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> {
                    try {
                        markFavorite(user, recipeId, first);
                        entityManager.flush();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                    written.countDown();
                    return someoneWaitsForThisTransaction();
                }));
        org.junit.jupiter.api.Assertions.assertTrue(written.await(10, TimeUnit.SECONDS));

        markFavorite(user, recipeId, second);

        org.junit.jupiter.api.Assertions.assertTrue(holder.get(20, TimeUnit.SECONDS), "la segunda no llegó a esperar");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(false), jdbcTemplate.queryForList(
                "SELECT deleted FROM favorite_recipes WHERE family_id = ?", Boolean.class, user.familyId()));
    }

    private void markFavorite(RegisteredUser user, String recipeId, String route) throws Exception {
        if (route.equals("rest")) {
            postJson(user, "favorite-recipes", "{ \"recipeId\": \"%s\" }".formatted(recipeId));
        } else {
            pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", UUID.randomUUID().toString(), recipeId, null)))
                    .andExpect(status().isOk());
        }
    }

    private void assertOnlyFavorite(RegisteredUser user, String id, boolean deleted, long syncVersion) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT id, deleted, sync_version FROM favorite_recipes WHERE family_id = ?", user.familyId());
        org.junit.jupiter.api.Assertions.assertEquals(id, row.get("id"));
        org.junit.jupiter.api.Assertions.assertEquals(deleted, row.get("deleted"));
        org.junit.jupiter.api.Assertions.assertEquals(syncVersion, ((Number) row.get("sync_version")).longValue());
    }

    /** Quien conserva el identificador de algo de otra familia no puede escribirlo ni llevárselo a la suya. */
    @Test
    void pushingAnIdOfAnotherFamilyDoesNotTouchItsRow() throws Exception {
        RegisteredUser owner = register(uniqueEmail("sync-owner"), "Familia Propietaria");
        RegisteredUser intruder = register(uniqueEmail("sync-intruder"), "Familia Ajena");
        String[] ownParents = parentsOf(owner);
        String[] intruderParents = parentsOf(intruder);
        Map<String, String> tables = Map.of(
                "recipes", "recipes", "ingredients", "recipe_ingredients", "steps", "recipe_steps",
                "stockItems", "stock_items", "menuItems", "menu_items", "shoppingLists", "shopping_lists",
                "shoppingListItems", "shopping_list_items", "favoriteRecipes", "favorite_recipes",
                "familyNotes", "family_notes", "recipePhotos", "recipe_photos");
        for (Map.Entry<String, String> entry : tables.entrySet()) {
            String section = entry.getKey();
            int parent = section.equals("shoppingListItems") ? 1 : 0;
            String id = UUID.randomUUID().toString();
            pushSync(owner, pushOf(section, rowOf(section, id, ownParents[parent], null))).andExpect(status().isOk());
            // La fila entera, con su familia o su receta: si cambiara de dueño, se vería aquí.
            String select = "SELECT * FROM " + entry.getValue() + " WHERE id = ?";
            Map<String, Object> before = jdbcTemplate.queryForMap(select, id);

            int status = pushSync(intruder, pushOf(section, rowOf(section, id, intruderParents[parent], null)))
                    .andReturn().getResponse().getStatus();

            org.junit.jupiter.api.Assertions.assertTrue(status >= 400, section + ": " + status);
            org.junit.jupiter.api.Assertions.assertEquals(before, jdbcTemplate.queryForMap(select, id), section);
        }
    }

    /** Una receta y una lista de la compra de esa familia. */
    private String[] parentsOf(RegisteredUser user) throws Exception {
        String listId = UUID.randomUUID().toString();
        pushSync(user, pushOf("shoppingLists", rowOf("shoppingLists", listId, null, null))).andExpect(status().isOk());
        return new String[] { read(createRecipe(user, "Tarta").andReturn(), "id"), listId };
    }

    private JsonNode readTree(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static final java.util.List<String> SECTIONS_WITH_PENDING_ROWS = java.util.List.of(
            "recipes", "ingredients", "steps", "stockItems", "favoriteRecipes", "familyNotes");

    private void createAllThroughRest(RegisteredUser user) throws Exception {
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        createRecipe(user, "Receta sin contenido");
        replaceIngredient(user, recipeId, "Harina");
        replaceStep(user, recipeId, "Mezclar");
        postJson(user, "stock-items", "{ \"name\": \"Leche\", \"quantity\": 1 }");
        postJson(user, "notes", "{ \"title\": \"Nota\", \"body\": \"Texto\", \"pinned\": false }");
        postJson(user, "favorite-recipes", "{ \"recipeId\": \"%s\" }".formatted(recipeId));
    }

    private void postJson(RegisteredUser user, String path, String body) throws Exception {
        mockMvc.perform(post("/api/v1/families/{familyId}/" + path, user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void syncedItemChangeWaitsForAConcurrentRenameInsteadOfOverwritingIt() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping-race-rename"), "Familia Carrera Nombre");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();
        pushSync(user, shoppingCreate(shoppingListId, itemId)).andExpect(status().isOk());

        whileUncommitted(
                () -> pushSync(user, shoppingItemEdit(shoppingListId, itemId, 1)).andExpect(status().isOk()),
                "UPDATE shopping_lists SET name = 'Renombrada', sync_version = sync_version + 1 WHERE id = ?",
                shoppingListId
        );

        Map<String, Object> list = jdbcTemplate.queryForMap(
                "SELECT name, sync_version FROM shopping_lists WHERE id = ?", shoppingListId);
        org.junit.jupiter.api.Assertions.assertEquals("Renombrada", list.get("name"));
        org.junit.jupiter.api.Assertions.assertEquals(2L, ((Number) list.get("sync_version")).longValue());
        assertItemSaved(itemId);
    }

    @Test
    void syncedItemChangeAfterAConcurrentDeleteConflictsInsteadOfRestoringIt() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-shopping-race-delete"), "Familia Carrera Borrado");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();
        pushSync(user, shoppingCreate(shoppingListId, itemId)).andExpect(status().isOk());

        whileUncommitted(
                () -> pushSync(user, shoppingItemEdit(shoppingListId, itemId, 1)).andExpect(status().isConflict()),
                "UPDATE shopping_list_items SET deleted = TRUE, sync_version = sync_version + 1 WHERE shopping_list_id = ?",
                shoppingListId,
                "UPDATE shopping_lists SET deleted = TRUE, sync_version = sync_version + 1 WHERE id = ?",
                shoppingListId
        );

        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT deleted FROM shopping_lists WHERE id = ?", Boolean.class, shoppingListId));
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT deleted FROM shopping_list_items WHERE id = ?", Boolean.class, itemId));
    }

    @Test
    void restItemChangeWaitsForAConcurrentRenameInsteadOfOverwritingIt() throws Exception {
        RegisteredUser user = register(uniqueEmail("rest-shopping-race-rename"), "Familia Carrera REST");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();
        pushSync(user, shoppingCreate(shoppingListId, itemId)).andExpect(status().isOk());

        whileUncommitted(
                () -> mockMvc.perform(put("/api/v1/families/{familyId}/shopping-lists/{shoppingListId}/items/{itemId}",
                                user.familyId(), shoppingListId, itemId)
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "position": 1, "name": "Pan integral", "checked": true }
                                """))
                        .andExpect(status().isOk()),
                "UPDATE shopping_lists SET name = 'Renombrada', sync_version = sync_version + 1 WHERE id = ?",
                shoppingListId
        );

        Map<String, Object> list = jdbcTemplate.queryForMap(
                "SELECT name, sync_version FROM shopping_lists WHERE id = ?", shoppingListId);
        org.junit.jupiter.api.Assertions.assertEquals("Renombrada", list.get("name"));
        org.junit.jupiter.api.Assertions.assertEquals(2L, ((Number) list.get("sync_version")).longValue());
        assertItemSaved(itemId);
    }

    /**
     * El updatedAt se asigna antes de confirmar: una descarga hecha entre medias no ve la fila, y su
     * cursor no puede quedar por delante de ella o ningún dispositivo la recibiría nunca.
     */
    @Test
    void aChangeCommittedAfterAPullStillArrivesInTheNextOne() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-late-commit"), "Familia Confirmación Tardía");
        String shoppingListId = UUID.randomUUID().toString();
        String itemId = UUID.randomUUID().toString();
        pushSync(user, shoppingCreate(shoppingListId, itemId)).andExpect(status().isOk());

        // La descarga va en otro hilo: en este se uniría a la transacción sin confirmar y vería la fila.
        String cursor = new TransactionTemplate(transactionManager).execute(status -> {
            jdbcTemplate.update(
                    "UPDATE shopping_list_items SET name = 'Pan integral', sync_version = sync_version + 1, updated_at = ? WHERE id = ?",
                    Timestamp.from(Instant.now()), itemId);
            return CompletableFuture.supplyAsync(() -> {
                JsonNode seen = pullSince(user, "1970-01-01T00:00:00Z");
                org.junit.jupiter.api.Assertions.assertEquals("Pan", seen.at("/shoppingListItems/0/name").asText());
                return seen.get("serverTime").asText();
            }).join();
        });

        org.junit.jupiter.api.Assertions.assertEquals(
                "Pan integral", pullSince(user, cursor).at("/shoppingListItems/0/name").asText());
    }

    private JsonNode pullSince(RegisteredUser user, String since) {
        try {
            return objectMapper.readTree(mockMvc.perform(
                            get("/api/v1/families/{familyId}/sync/pull", user.familyId())
                                    .param("since", since)
                                    .header("Authorization", "Bearer " + user.accessToken()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Un reenvío que leyera la fila antes de confirmarse el borrado la daría por viva y la devolvería. */
    @ParameterizedTest
    @CsvSource({"stock_items,stockItems", "family_notes,familyNotes", "favorite_recipes,favoriteRecipes", "recipes,recipes"})
    void resendWaitsForAConcurrentDeleteInsteadOfRestoringTheRow(String table, String section) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-race-resend"), "Familia Carrera Reenvio");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String id = UUID.randomUUID().toString();
        String create = pushOf(section, rowOf(section, id, recipeId, null));
        pushSync(user, create).andExpect(status().isOk());

        whileUncommitted(() -> pushSync(user, create)
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$." + section + "[0].deleted").value(true)),
                "UPDATE " + table + " SET deleted = true, sync_version = sync_version + 1 WHERE id = ?", id);

        assertDeletedWithVersion(table, id, 2L);
    }

    @ParameterizedTest
    @CsvSource({"stock_items,stockItems", "family_notes,familyNotes", "favorite_recipes,favoriteRecipes", "recipes,recipes"})
    void syncedEditWaitsForAConcurrentEditAndSeesTheConflict(String table, String section) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-race-edit"), "Familia Carrera Edicion");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String id = UUID.randomUUID().toString();
        pushSync(user, pushOf(section, rowOf(section, id, recipeId, null))).andExpect(status().isOk());

        whileUncommitted(() -> pushSync(user, pushOf(section, rowOf(section, id, recipeId, 1L))).andExpect(status().isConflict()),
                "UPDATE " + table + " SET sync_version = sync_version + 1 WHERE id = ?", id);
    }

    /** Ingredientes y pasos se escriben siempre con su receta bloqueada: sin ella se leerían a medio cambiar. */
    @ParameterizedTest
    @CsvSource({"recipe_ingredients,ingredients", "recipe_steps,steps"})
    void syncedRecipeContentWaitsForItsRecipe(String table, String section) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-race-content"), "Familia Carrera Contenido");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String id = UUID.randomUUID().toString();
        pushSync(user, pushOf(section, rowOf(section, id, recipeId, null))).andExpect(status().isOk());

        whileUncommitted(() -> pushSync(user, pushOf(section, rowOf(section, id, recipeId, 1L))).andExpect(status().isConflict()),
                "UPDATE recipes SET sync_version = sync_version + 1 WHERE id = ?", recipeId,
                "UPDATE " + table + " SET sync_version = sync_version + 1 WHERE id = ?", id);
    }

    @ParameterizedTest
    @ValueSource(strings = {"stock_items", "family_notes", "favorite_recipes", "recipes", "ingredients", "steps", "photos"})
    void restWriteWaitsForAConcurrentDeleteInsteadOfRestoringTheRow(String what) throws Exception {
        RegisteredUser user = register(uniqueEmail("rest-race-delete"), "Familia Carrera Rest");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String id = UUID.randomUUID().toString();
        String table = java.util.List.of("ingredients", "steps", "photos").contains(what) ? "recipes" : what;
        switch (table) {
            case "stock_items" -> pushSync(user, pushOf("stockItems", rowOf("stockItems", id, recipeId, null)));
            case "family_notes" -> pushSync(user, pushOf("familyNotes", rowOf("familyNotes", id, recipeId, null)));
            case "favorite_recipes" -> pushSync(user, pushOf("favoriteRecipes", rowOf("favoriteRecipes", id, recipeId, null)));
            default -> pushSync(user, pushOf("recipes", rowOf("recipes", id, recipeId, null)));
        }
        var request = switch (what) {
            case "stock_items" -> put("/api/v1/families/{familyId}/stock-items/{id}", user.familyId(), id)
                    .content("{ \"name\": \"Leche\", \"quantity\": 9 }");
            case "family_notes" -> put("/api/v1/families/{familyId}/notes/{id}", user.familyId(), id)
                    .content("{ \"title\": \"Nota\", \"body\": \"Otra\", \"pinned\": false }");
            case "favorite_recipes" -> delete("/api/v1/families/{familyId}/favorite-recipes/{id}", user.familyId(), id);
            case "recipes" -> put("/api/v1/families/{familyId}/recipes/{id}", user.familyId(), id)
                    .content("{ \"title\": \"Otra\" }");
            case "ingredients" -> put("/api/v1/families/{familyId}/recipes/{id}/ingredients", user.familyId(), id)
                    .content("{ \"items\": [ { \"name\": \"Harina\" } ] }");
            case "steps" -> put("/api/v1/families/{familyId}/recipes/{id}/steps", user.familyId(), id)
                    .content("{ \"items\": [ { \"instruction\": \"Mezclar\" } ] }");
            default -> post("/api/v1/families/{familyId}/recipes/{id}/photos", user.familyId(), id)
                    .content("{ \"position\": 1, \"url\": \"https://example.test/foto.jpg\", \"contentType\": \"image/jpeg\" }");
        };

        whileUncommitted(() -> mockMvc.perform(request
                                .header("Authorization", "Bearer " + user.accessToken())
                                .contentType(MediaType.APPLICATION_JSON))
                        .andExpect(status().isNotFound()),
                "UPDATE " + table + " SET deleted = true, sync_version = sync_version + 1 WHERE id = ?", id);

        assertDeletedWithVersion(table, id, 2L);
    }

    /** Dos subidas con las mismas filas en distinto orden se bloquearían entre sí si cada una siguiera el suyo. */
    @Test
    void pushLocksItsRowsInIdOrderWhateverOrderTheyComeIn() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-lock-order"), "Familia Orden");
        java.util.List<String> ids = Stream.generate(() -> UUID.randomUUID().toString()).limit(2).sorted().toList();
        String first = rowOf("stockItems", ids.get(0), null, null);
        String second = rowOf("stockItems", ids.get(1), null, null);
        pushSync(user, pushOf("stockItems", first + ", " + second)).andExpect(status().isOk());

        CountDownLatch locked = new CountDownLatch(1);
        CompletableFuture<Boolean> holder = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> {
                    jdbcTemplate.queryForList("SELECT id FROM stock_items WHERE id = ? FOR UPDATE", ids.get(0));
                    locked.countDown();
                    boolean waiting = someoneWaitsForThisTransaction();
                    // Falla si la subida que espera por la primera fila ya tuviera la segunda.
                    jdbcTemplate.queryForList("SELECT id FROM stock_items WHERE id = ? FOR UPDATE NOWAIT", ids.get(1));
                    return waiting;
                }));
        org.junit.jupiter.api.Assertions.assertTrue(locked.await(10, TimeUnit.SECONDS));
        pushSync(user, pushOf("stockItems", second + ", " + first)).andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(holder.get(20, TimeUnit.SECONDS), "la subida no llegó a esperar el bloqueo");
    }

    /**
     * El móvil reenvía un alta cuya respuesta no llegó mientras la primera sigue guardándose: la fila aún
     * no se ve, así que no hay fila que bloquear. El reenvío tiene que esperar igualmente.
     */
    @ParameterizedTest
    @ValueSource(strings = {"recipes", "stockItems", "favoriteRecipes", "familyNotes", "shoppingLists"})
    void aResendWaitsForTheFirstPushStillCreatingTheRow(String section) throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-race-create"), "Familia Alta Doble");
        String recipeId = read(createRecipe(user, "Tarta").andReturn(), "id");
        String create = pushOf(section, rowOf(section, UUID.randomUUID().toString(), recipeId, null));

        CountDownLatch written = new CountDownLatch(1);
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> {
                    pushInThisTransaction(user, create);
                    written.countDown();
                    return someoneWaitsForThisTransaction();
                }));
        org.junit.jupiter.api.Assertions.assertTrue(written.await(10, TimeUnit.SECONDS));

        pushSync(user, create)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$." + section + "[0].deleted").value(false));
        org.junit.jupiter.api.Assertions.assertTrue(first.get(20, TimeUnit.SECONDS), "el reenvío no llegó a esperar");
    }

    @Test
    void twoPushesWithTheSameListsInOppositeOrderDoNotDeadlock() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-lists-order"), "Familia Listas Cruzadas");
        String one = rowOf("shoppingLists", UUID.randomUUID().toString(), null, null);
        String two = rowOf("shoppingLists", UUID.randomUUID().toString(), null, null);
        pushSync(user, pushOf("shoppingLists", one + ", " + two)).andExpect(status().isOk());

        CountDownLatch written = new CountDownLatch(1);
        CompletableFuture<Boolean> holder = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> {
                    pushInThisTransaction(user, pushOf("shoppingLists", one));
                    written.countDown();
                    boolean waiting = someoneWaitsForThisTransaction();
                    pushInThisTransaction(user, pushOf("shoppingLists", two));
                    return waiting;
                }));
        org.junit.jupiter.api.Assertions.assertTrue(written.await(10, TimeUnit.SECONDS));

        pushSync(user, pushOf("shoppingLists", two + ", " + one)).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(holder.get(20, TimeUnit.SECONDS), "la segunda subida no llegó a esperar");
    }

    /** Se une a la transacción abierta en este hilo, así que nada queda confirmado hasta que ella termine. */
    private void pushInThisTransaction(RegisteredUser user, String body) {
        try {
            pushSync(user, body).andExpect(status().isOk());
            entityManager.flush();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Guardar una nota, un favorito o un menú de una receta la retiene por su clave ajena. Si bloquear la
     * receta chocara con eso, dos operaciones cruzadas se esperarían entre sí y una acabaría en error.
     */
    @Test
    void writingARecipeDoesNotWaitForRowsThatOnlyReferenceIt() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-key-share"), "Familia Clave Ajena");
        String id = UUID.randomUUID().toString();
        pushSync(user, pushOf("recipes", rowOf("recipes", id, null, null))).andExpect(status().isOk());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            // Lo mismo que hace PostgreSQL al insertar una fila que apunta a la receta
            jdbcTemplate.queryForList("SELECT id FROM recipes WHERE id = ? FOR KEY SHARE", id);
            CompletableFuture<Void> writes = CompletableFuture.runAsync(() -> {
                try {
                    pushSync(user, pushOf("recipes", rowOf("recipes", id, null, 1L))).andExpect(status().isOk());
                    mockMvc.perform(put("/api/v1/families/{familyId}/recipes/{id}", user.familyId(), id)
                                    .header("Authorization", "Bearer " + user.accessToken())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{ \"title\": \"Otra\" }"))
                            .andExpect(status().isOk());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> writes.get(20, TimeUnit.SECONDS));
        });
    }

    private void assertDeletedWithVersion(String table, String id, long syncVersion) {
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT deleted, sync_version FROM " + table + " WHERE id = ?", id);
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, row.get("deleted"));
        org.junit.jupiter.api.Assertions.assertEquals(syncVersion, ((Number) row.get("sync_version")).longValue());
    }

    private static String pushOf(String section, String rows) {
        StringBuilder body = new StringBuilder("{ \"" + section + "\": [ " + rows + " ]");
        for (String required : java.util.List.of("recipes", "ingredients", "steps")) {
            if (!required.equals(section)) {
                body.append(", \"").append(required).append("\": []");
            }
        }
        return body.append(" }").toString();
    }

    private static String rowOf(String section, String id, String recipeId, Long baseSyncVersion) {
        String fields = switch (section) {
            case "stockItems" -> "\"name\": \"Leche\", \"quantity\": 1";
            case "familyNotes" -> "\"title\": \"Nota\", \"body\": \"Texto\", \"pinned\": false";
            case "favoriteRecipes" -> "\"recipeId\": \"" + recipeId + "\"";
            case "ingredients" -> "\"recipeId\": \"" + recipeId + "\", \"position\": 1, \"name\": \"Harina\"";
            case "steps" -> "\"recipeId\": \"" + recipeId + "\", \"position\": 1, \"instruction\": \"Mezclar\"";
            case "shoppingLists" -> "\"name\": \"Semana\", \"completed\": false";
            case "shoppingListItems" -> "\"shoppingListId\": \"" + recipeId + "\", \"position\": 1, \"name\": \"Pan\", \"checked\": false";
            case "menuItems" -> "\"recipeId\": \"" + recipeId + "\", \"plannedDate\": \"2026-12-24\", \"mealType\": \"DINNER\"";
            case "recipePhotos" -> "\"recipeId\": \"" + recipeId
                    + "\", \"position\": 1, \"url\": \"https://example.test/foto.jpg\", \"contentType\": \"image/jpeg\"";
            default -> "\"title\": \"Tarta\"";
        };
        return "{ \"id\": \"" + id + "\", \"baseSyncVersion\": " + baseSyncVersion + ", " + fields + ", \"deleted\": false }";
    }

    /** El cambio que esperó también se guardó: conservar el nombre de la lista no basta. */
    private void assertItemSaved(String itemId) {
        Map<String, Object> item = jdbcTemplate.queryForMap(
                "SELECT name, checked, sync_version FROM shopping_list_items WHERE id = ?", itemId);
        org.junit.jupiter.api.Assertions.assertEquals("Pan integral", item.get("name"));
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, item.get("checked"));
        org.junit.jupiter.api.Assertions.assertEquals(2L, ((Number) item.get("sync_version")).longValue());
    }

    private interface Request {
        void run() throws Exception;
    }

    /**
     * Otra transacción escribe las filas y solo confirma cuando la petición ya está esperando su
     * bloqueo: sin él, la petición guardaría lo leído encima de lo confirmado. Si nadie llega a
     * esperar, la prueba falla en vez de pasar por casualidad.
     */
    private void whileUncommitted(Request request, String... sqlAndIds) throws Exception {
        CountDownLatch written = new CountDownLatch(1);
        CompletableFuture<Boolean> writer = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> {
                    for (int i = 0; i < sqlAndIds.length; i += 2) {
                        jdbcTemplate.update(sqlAndIds[i], sqlAndIds[i + 1]);
                    }
                    written.countDown();
                    return someoneWaitsForThisTransaction();
                }));
        org.junit.jupiter.api.Assertions.assertTrue(written.await(10, TimeUnit.SECONDS));
        request.run();
        org.junit.jupiter.api.Assertions.assertTrue(
                writer.get(20, TimeUnit.SECONDS), "la petición no llegó a esperar el bloqueo");
    }

    private boolean someoneWaitsForThisTransaction() {
        Instant deadline = Instant.now().plusSeconds(10);
        while (Instant.now().isBefore(deadline)) {
            if (Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))",
                    Boolean.class))) {
                return true;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private static String shoppingCreate(String shoppingListId, String itemId) {
        return """
                {
                  "recipes": [], "ingredients": [], "steps": [],
                  "shoppingLists": [ { "id": "%s", "name": "Semana", "completed": false, "deleted": false } ],
                  "shoppingListItems": [
                    { "id": "%s", "shoppingListId": "%s", "position": 1, "name": "Pan", "checked": false, "deleted": false }
                  ]
                }
                """.formatted(shoppingListId, itemId, shoppingListId);
    }

    private static String shoppingItemEdit(String shoppingListId, String itemId, long baseSyncVersion) {
        return """
                {
                  "recipes": [], "ingredients": [], "steps": [], "shoppingLists": [],
                  "shoppingListItems": [
                    { "id": "%s", "shoppingListId": "%s", "baseSyncVersion": %d, "position": 1,
                      "name": "Pan integral", "checked": true, "deleted": false }
                  ]
                }
                """.formatted(itemId, shoppingListId, baseSyncVersion);
    }

    /** Dos personas añaden a la vez algo en la misma posición: el orden tiene que ser el mismo para todas, siempre. */
    @Test
    void contentInTheSamePositionHasAFixedOrder() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-order"), "Familia Sync Orden");
        String recipeId = UUID.randomUUID().toString();
        String listId = UUID.randomUUID().toString();
        List<String> ids = Stream.generate(() -> UUID.randomUUID().toString()).limit(6).sorted().toList();
        String rows = ids.reversed().stream()
                .map(id -> "{'id':'%s','recipeId':'%s','shoppingListId':'%s','position':3,'name':'Sal','instruction':'Salar','checked':false,'deleted':false}"
                        .formatted(id, recipeId, listId))
                .collect(Collectors.joining(","));
        pushSync(user, """
                {'recipes':[{'id':'%s','title':'Sopa','deleted':false}],'ingredients':[%s],'steps':[%s],
                 'shoppingLists':[{'id':'%s','name':'Compra','deleted':false}],'shoppingListItems':[%s]}
                """.formatted(recipeId, rows, rows, listId, rows).replace('\'', '"')).andExpect(status().isOk());

        for (String path : List.of("recipes/" + recipeId + "/ingredients", "recipes/" + recipeId + "/steps")) {
            assertIds(user, path, "", ids);
        }
        String photos = "recipes/" + recipeId + "/photos";
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/api/v1/families/" + user.familyId() + "/" + photos)
                            .header("Authorization", "Bearer " + user.accessToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"position\":3,\"url\":\"https://fotos.example.test/" + i + ".jpg\",\"contentType\":\"image/jpeg\",\"sizeBytes\":1}"))
                    .andExpect(status().is2xxSuccessful());
        }
        List<String> photoIds = idsAt(user, photos, "");
        assertEquals(6, photoIds.size());
        assertEquals(photoIds.stream().sorted().toList(), photoIds);
        assertEquals(photoIds, idsAt(user, photos + "?includeDeleted=true", ""));
        // Página a página, un empate sin resolver repite unos y se salta otros
        assertIds(user, "shopping-lists/" + listId + "/items?size=3&page=0", "/items", ids.subList(0, 3));
        assertIds(user, "shopping-lists/" + listId + "/items?size=3&page=1", "/items", ids.subList(3, 6));
    }

    private void assertIds(RegisteredUser user, String path, String rows, List<String> ids) throws Exception {
        assertEquals(ids, idsAt(user, path, rows));
    }

    private List<String> idsAt(RegisteredUser user, String path, String rows) throws Exception {
        String body = mockMvc.perform(get("/api/v1/families/" + user.familyId() + "/" + path)
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).at(rows).findValuesAsText("id");
    }

    private org.springframework.test.web.servlet.ResultActions pushSync(RegisteredUser user, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                .header("Authorization", "Bearer " + user.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void pushesAndPullsFavoriteRecipes() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-favorite"), "Familia Sync Favoritos");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();
        String favoriteId = UUID.randomUUID().toString();

        pushRecipeGraph(user, recipeId, ingredientId, stepId);

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "favoriteRecipes": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(favoriteId, recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteRecipes.length()").value(1))
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(favoriteId))
                .andExpect(jsonPath("$.favoriteRecipes[0].recipeId").value(recipeId))
                .andExpect(jsonPath("$.favoriteRecipes[0].recipeTitle").value("Caldo offline"))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(false));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "favoriteRecipes": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ]
                                }
                                """.formatted(favoriteId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(favoriteId))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteRecipes.length()").value(1))
                .andExpect(jsonPath("$.favoriteRecipes[0].id").value(favoriteId))
                .andExpect(jsonPath("$.favoriteRecipes[0].deleted").value(true));
    }

    @Test
    void pushesAndPullsFamilyNotes() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-note"), "Familia Sync Notas");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();
        String noteId = UUID.randomUUID().toString();

        pushRecipeGraph(user, recipeId, ingredientId, stepId);

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "familyNotes": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "title": "Nota offline",
                                      "body": "Recuerdo creado sin conexion",
                                      "pinned": true,
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(noteId, recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familyNotes.length()").value(1))
                .andExpect(jsonPath("$.familyNotes[0].id").value(noteId))
                .andExpect(jsonPath("$.familyNotes[0].recipeId").value(recipeId))
                .andExpect(jsonPath("$.familyNotes[0].recipeTitle").value("Caldo offline"))
                .andExpect(jsonPath("$.familyNotes[0].title").value("Nota offline"))
                .andExpect(jsonPath("$.familyNotes[0].pinned").value(true))
                .andExpect(jsonPath("$.familyNotes[0].deleted").value(false));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "familyNotes": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ]
                                }
                                """.formatted(noteId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familyNotes[0].id").value(noteId))
                .andExpect(jsonPath("$.familyNotes[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familyNotes.length()").value(1))
                .andExpect(jsonPath("$.familyNotes[0].id").value(noteId))
                .andExpect(jsonPath("$.familyNotes[0].deleted").value(true));
    }

    @Test
    void pushesAndPullsRecipePhotos() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-photo"), "Familia Sync Fotos");
        String recipeId = UUID.randomUUID().toString();
        String ingredientId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();
        String photoId = UUID.randomUUID().toString();

        pushRecipeGraph(user, recipeId, ingredientId, stepId);

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "recipePhotos": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "position": 1,
                                      "url": "https://cdn.example.com/offline.jpg",
                                      "thumbnailUrl": "https://cdn.example.com/offline-thumb.jpg",
                                      "caption": "Foto offline",
                                      "contentType": "image/jpeg",
                                      "sizeBytes": 1234,
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(photoId, recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipePhotos.length()").value(1))
                .andExpect(jsonPath("$.recipePhotos[0].id").value(photoId))
                .andExpect(jsonPath("$.recipePhotos[0].recipeId").value(recipeId))
                .andExpect(jsonPath("$.recipePhotos[0].url").value("https://cdn.example.com/offline.jpg"))
                .andExpect(jsonPath("$.recipePhotos[0].contentType").value("image/jpeg"))
                .andExpect(jsonPath("$.recipePhotos[0].deleted").value(false));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": [],
                                  "recipePhotos": [
                                    {
                                      "id": "%s",
                                      "deleted": true
                                    }
                                  ]
                                }
                                """.formatted(photoId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipePhotos[0].id").value(photoId))
                .andExpect(jsonPath("$.recipePhotos[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipePhotos.length()").value(1))
                .andExpect(jsonPath("$.recipePhotos[0].id").value(photoId))
                .andExpect(jsonPath("$.recipePhotos[0].deleted").value(true));
    }

    @Test
    void rejectsPushWhenBaseSyncVersionIsStale() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-conflict"), "Familia Sync Conflict");
        String recipeId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "title": "Version inicial",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """.formatted(recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].syncVersion").value(1));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "baseSyncVersion": 0,
                                      "title": "Cambio obsoleto",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """.formatted(recipeId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("conflict"));

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "baseSyncVersion": 1,
                                      "title": "Cambio aceptado",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """.formatted(recipeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].title").value("Cambio aceptado"))
                .andExpect(jsonPath("$.recipes[0].syncVersion").value(2));
    }

    @Test
    void blocksSyncPushForAnotherFamily() throws Exception {
        RegisteredUser first = register(uniqueEmail("sync-push-one"), "Familia Push Uno");
        RegisteredUser second = register(uniqueEmail("sync-push-two"), "Familia Push Dos");

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", second.familyId())
                        .header("Authorization", "Bearer " + first.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("request_error"));
    }

    @Test
    void validatesSyncPushPayload() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-push-validation"), "Familia Push Validacion");

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "77777777-7777-4777-8777-777777777777",
                                      "title": "",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("request_error"));
    }

    @Test
    void rejectsNonUuidV4SyncIds() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-push-uuid-validation"), "Familia Push Uuid");

        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "not-a-uuid",
                                      "title": "Offline",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [],
                                  "steps": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
    }

    @Test
    void pullWithLimitPaginatesWithoutLosingRows() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-paged"), "Familia Paged");
        java.util.Set<String> expectedIds = new java.util.HashSet<>();
        for (int i = 1; i <= 3; i++) {
            MvcResult created = createRecipe(user, "Receta paginada " + i).andReturn();
            expectedIds.add(read(created, "id"));
        }

        java.util.Set<String> seenIds = new java.util.HashSet<>();
        String since = "1970-01-01T00:00:00Z";
        boolean hasMore = true;
        int pages = 0;
        while (hasMore) {
            if (++pages > 5) {
                throw new AssertionError("Pagination did not terminate");
            }
            MvcResult page = mockMvc.perform(
                            get("/api/v1/families/{familyId}/sync/pull?since={since}&limit=1", user.familyId(), since)
                                    .header("Authorization", "Bearer " + user.accessToken()))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode body = objectMapper.readTree(page.getResponse().getContentAsString(StandardCharsets.UTF_8));
            body.get("recipes").forEach(recipe -> seenIds.add(recipe.get("id").asText()));
            hasMore = body.get("hasMore").asBoolean();
            if (hasMore) {
                org.junit.jupiter.api.Assertions.assertFalse(body.get("nextSince").isNull());
                since = body.get("nextSince").asText();
            }
        }
        org.junit.jupiter.api.Assertions.assertEquals(expectedIds, seenIds);
        org.junit.jupiter.api.Assertions.assertTrue(pages >= 2, "limit=1 with 3 recipes should need several pages");
    }

    @Test
    void pullWithLimitKeepsWholeUpdatedAtGroupWhenAllRowsShareTimestamp() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-paged-same-time"), "Familia Paged Same Time");
        java.util.Set<String> expectedIds = new java.util.HashSet<>();
        for (int i = 1; i <= 3; i++) {
            MvcResult created = createRecipe(user, "Receta mismo timestamp " + i).andReturn();
            expectedIds.add(read(created, "id"));
        }
        Instant boundary = Instant.parse("2026-07-05T10:15:30Z");
        expectedIds.forEach(id -> jdbcTemplate.update(
                "UPDATE recipes SET updated_at = ? WHERE id = ?",
                Timestamp.from(boundary),
                id
        ));

        MvcResult page = mockMvc.perform(get(
                                "/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z&limit=1",
                                user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes.length()").value(3))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andReturn();

        JsonNode body = objectMapper.readTree(page.getResponse().getContentAsString(StandardCharsets.UTF_8));
        java.util.Set<String> seenIds = new java.util.HashSet<>();
        body.get("recipes").forEach(recipe -> seenIds.add(recipe.get("id").asText()));
        org.junit.jupiter.api.Assertions.assertEquals(expectedIds, seenIds);
    }

    @Test
    void pullWithoutLimitKeepsFullResponseContract() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-nolimit"), "Familia NoLimit");
        createRecipe(user, "Receta completa");

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes.length()").value(1))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.nextSince").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void pullWithoutLimitUsesServerDefaultPageSize() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-default-limit"), "Familia Default Limit");
        // De una vez en la base: crearlas por la API son cientos de peticiones que esta prueba no necesita.
        int inserted = jdbcTemplate.update("""
                INSERT INTO recipes (id, family_id, title, created_at, updated_at, sync_version, deleted)
                SELECT gen_random_uuid()::text, ?, 'Receta ' || i, now(),
                       TIMESTAMP '2026-07-11 10:00:00' + i * INTERVAL '1 second', 1, false
                FROM generate_series(0, ?) AS i
                """, user.familyId(), SyncService.DEFAULT_PULL_LIMIT);
        org.junit.jupiter.api.Assertions.assertEquals(SyncService.DEFAULT_PULL_LIMIT + 1, inserted);

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes.length()").value(org.hamcrest.Matchers.lessThan(SyncService.DEFAULT_PULL_LIMIT + 1)))
                .andExpect(jsonPath("$.recipes.length()").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextSince", notNullValue()));
    }

    @Test
    void rejectsNonPositivePullLimit() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-badlimit"), "Familia BadLimit");

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull?since=1970-01-01T00:00:00Z&limit=0", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pullExposesRecipeCoverThumbnail() throws Exception {
        RegisteredUser user = register(uniqueEmail("sync-cover"), "Familia Sync Portada");
        MvcResult created = createRecipe(user, "Receta sincronizada").andReturn();
        String recipeId = read(created, "id");

        mockMvc.perform(post("/api/v1/families/{familyId}/recipes/{recipeId}/photos",
                        user.familyId(), recipeId)
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"position": 1, "url": "https://cdn.test/sync.jpg",
                                 "thumbnailUrl": "https://cdn.test/sync-thumb.jpg"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/families/{familyId}/sync/pull", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipes[0].coverThumbnailUrl").value("https://cdn.test/sync-thumb.jpg"));
    }

    private RegisteredUser register(String email, String familyName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "Sync User",
                                  "password": "very-secure-password",
                                  "familyName": "%s"
                                }
                                """.formatted(email, familyName)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return new RegisteredUser(
                response.get("accessToken").asText(),
                response.get("family").get("id").asText()
        );
    }

    private org.springframework.test.web.servlet.ResultActions createRecipe(RegisteredUser user, String title)
            throws Exception {
        return mockMvc.perform(post("/api/v1/families/{familyId}/recipes", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "description": "Receta para sincronizar",
                                  "servings": 4,
                                  "prepMinutes": 10,
                                  "cookMinutes": 40,
                                  "difficulty": "EASY"
                                }
                                """.formatted(title)))
                .andExpect(status().isCreated());
    }

    private void replaceIngredient(RegisteredUser user, String recipeId, String name) throws Exception {
        mockMvc.perform(put("/api/v1/families/{familyId}/recipes/{recipeId}/ingredients", user.familyId(), recipeId)
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {
                                      "name": "%s",
                                      "quantity": 250,
                                      "unit": "g"
                                    }
                                  ]
                                }
                                """.formatted(name)))
                .andExpect(status().isOk());
    }

    private void replaceStep(RegisteredUser user, String recipeId, String instruction) throws Exception {
        mockMvc.perform(put("/api/v1/families/{familyId}/recipes/{recipeId}/steps", user.familyId(), recipeId)
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {
                                      "instruction": "%s",
                                      "timerMinutes": 40
                                    }
                                  ]
                                }
                                """.formatted(instruction)))
                .andExpect(status().isOk());
    }

    private void pushRecipeGraph(RegisteredUser user, String recipeId, String ingredientId, String stepId)
            throws Exception {
        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipes": [
                                    {
                                      "id": "%s",
                                      "title": "Caldo offline",
                                      "deleted": false
                                    }
                                  ],
                                  "ingredients": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "position": 1,
                                      "name": "Agua",
                                      "quantity": 1,
                                      "unit": "l",
                                      "deleted": false
                                    }
                                  ],
                                  "steps": [
                                    {
                                      "id": "%s",
                                      "recipeId": "%s",
                                      "position": 1,
                                      "instruction": "Hervir",
                                      "timerMinutes": 15,
                                      "deleted": false
                                    }
                                  ]
                                }
                                """.formatted(recipeId, ingredientId, recipeId, stepId, recipeId)))
                .andExpect(status().isOk());
    }

    private String read(MvcResult result, String field) throws Exception {
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return response.get(field).asText();
    }

    private record RegisteredUser(String accessToken, String familyId) {
    }
    private static String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@example.com";
    }

}
