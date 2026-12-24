package org.gipsybuho.recetasfamiliares.activity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class FamilyActivityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FamilyActivityService familyActivityService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private FamilySectionActivityRepository activityRepository;

    @Autowired
    private UserSectionLastSeenRepository lastSeenRepository;

    @MockitoSpyBean
    private FamilyActivityRealtimePublisher realtimePublisher;

    @Test
    void allSectionsFalseWhenNoActivityYet() throws Exception {
        RegisteredUser user = register(uniqueEmail("activity-empty"), "Familia Activity Empty");

        mockMvc.perform(get("/api/v1/families/{familyId}/activity", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipe").value(false))
                .andExpect(jsonPath("$.note").value(false))
                .andExpect(jsonPath("$.stock").value(false));
    }

    @Test
    void creatingRecipeMarksItUnseenForOtherMemberButNotForAuthor() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-owner"), "Familia Activity");
        String guestEmail = uniqueEmail("activity-guest");
        RegisteredUser guest = register(guestEmail, "Familia Activity Guest");
        mockMvc.perform(post("/api/v1/families/{familyId}/members", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "MEMBER"}
                                """.formatted(guestEmail)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/families/{familyId}/recipes", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Tarta", "servings": 4, "prepMinutes": 10, "cookMinutes": 20, "difficulty": "EASY"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/families/{familyId}/activity", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipe").value(false));

        mockMvc.perform(get("/api/v1/families/{familyId}/activity", owner.familyId())
                        .header("Authorization", "Bearer " + guest.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipe").value(true));
    }

    /** Android sube así todo lo que se crea o se cambia: los demás tienen que enterarse igual que con el alta directa. */
    @Test
    void pushingChangesLightsOnlyTheirSectionForTheOthers() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-push-owner"), "Familia Activity Push");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-push-guest"));
        String recipe = UUID.randomUUID().toString();
        String ingredient = UUID.randomUUID().toString();
        String step = UUID.randomUUID().toString();
        String stock = UUID.randomUUID().toString();
        String note = UUID.randomUUID().toString();

        push(owner, "recipes", "{'id':'%s','title':'Tarta','deleted':false}".formatted(recipe));
        assertUnseenAndMarkSeen(owner, guest, "recipe");
        push(owner, "ingredients", "{'id':'%s','recipeId':'%s','position':1,'name':'Harina','deleted':false}".formatted(ingredient, recipe));
        assertUnseenAndMarkSeen(owner, guest, "recipe");
        push(owner, "steps", "{'id':'%s','recipeId':'%s','position':1,'instruction':'Mezclar','deleted':false}".formatted(step, recipe));
        assertUnseenAndMarkSeen(owner, guest, "recipe");
        push(owner, "stockItems", "{'id':'%s','name':'Leche','deleted':false}".formatted(stock));
        assertUnseenAndMarkSeen(owner, guest, "stock");
        push(owner, "familyNotes", "{'id':'%s','title':'Nota','body':'Cuerpo','pinned':false,'deleted':false}".formatted(note));
        assertUnseenAndMarkSeen(owner, guest, "note");
        push(owner, "ingredients", "{'id':'%s','recipeId':'%s','position':1,'baseSyncVersion':%d,'deleted':true}"
                .formatted(ingredient, recipe, versionOf("recipe_ingredients", ingredient)));
        assertUnseenAndMarkSeen(owner, guest, "recipe");
        push(owner, "recipes", "{'id':'%s','baseSyncVersion':%d,'deleted':true}".formatted(recipe, versionOf("recipes", recipe)));
        assertUnseenAndMarkSeen(owner, guest, "recipe");
    }

    @Test
    void deletingAStepStockOrNoteLightsItsSectionOnlyOnce() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-delete-owner"), "Familia Activity Delete");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-delete-guest"));
        String recipe = UUID.randomUUID().toString();
        String step = UUID.randomUUID().toString();
        String stock = UUID.randomUUID().toString();
        String note = UUID.randomUUID().toString();
        push(owner, "recipes", "{'id':'%s','title':'Tarta','deleted':false}".formatted(recipe));
        push(owner, "steps", "{'id':'%s','recipeId':'%s','position':1,'instruction':'Mezclar','deleted':false}".formatted(step, recipe));
        push(owner, "stockItems", "{'id':'%s','name':'Leche','deleted':false}".formatted(stock));
        push(owner, "familyNotes", "{'id':'%s','title':'Nota','body':'Cuerpo','pinned':false,'deleted':false}".formatted(note));
        for (FamilySection section : FamilySection.values()) {
            familyActivityService.markSeen(owner.familyId(), section, guest.userId());
        }

        String deleteStep = "{'id':'%s','recipeId':'%s','position':1,'deleted':true}".formatted(step, recipe);
        String deleteStock = "{'id':'%s','deleted':true}".formatted(stock);
        String deleteNote = "{'id':'%s','deleted':true}".formatted(note);
        push(owner, "steps", deleteStep);
        assertUnseenAndMarkSeen(owner, guest, "recipe");
        push(owner, "stockItems", deleteStock);
        assertUnseenAndMarkSeen(owner, guest, "stock");
        push(owner, "familyNotes", deleteNote);
        assertUnseenAndMarkSeen(owner, guest, "note");

        push(owner, "steps", deleteStep);
        push(owner, "stockItems", deleteStock);
        push(owner, "familyNotes", deleteNote);
        assertUnseen(owner, guest, null);
    }

    /** La señal lleva a quien hizo el cambio, para que su propia aplicación no lo anuncie como novedad. Si falla, lo subido vale. */
    @Test
    void theLiveNoticeSaysWhoMadeTheChangeAndItsFailureDoesNotSpoilThePush() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-live-owner"), "Familia Activity Live");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-live-guest"));
        doThrow(new IllegalStateException("sin canal")).when(realtimePublisher).publish(any(), any(), any());
        String recipe = UUID.randomUUID().toString();

        push(owner, "recipes", "{'id':'%s','title':'Tarta','deleted':false}".formatted(recipe));

        verify(realtimePublisher).publish(owner.familyId(), FamilySection.RECIPE, owner.userId());
        assertEquals(1, versionOf("recipes", recipe));
        assertUnseen(owner, guest, "recipe");
    }

    @Test
    void pushingNothingNewDoesNotLightAnySection() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-same-owner"), "Familia Activity Same");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-same-guest"));
        String recipe = UUID.randomUUID().toString();
        String create = "{'id':'%s','title':'Tarta','deleted':false}".formatted(recipe);
        push(owner, "recipes", create);
        push(owner, "recipes", "{'id':'%s','baseSyncVersion':%d,'deleted':true}".formatted(recipe, versionOf("recipes", recipe)));
        assertUnseenAndMarkSeen(owner, guest, "recipe");

        push(owner, "recipes", create); // reenvío de un alta que ya se borró
        push(owner, "recipes", "{'id':'%s','deleted':true}".formatted(UUID.randomUUID())); // el servidor no la conoce
        push(owner, "shoppingLists", "{'id':'%s','name':'Compra','deleted':false}".formatted(UUID.randomUUID()));

        assertUnseen(owner, guest, null);
    }

    @Test
    void pushingWithNewsPendingKeepsThemForBoth() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-news-owner"), "Familia Activity News");
        RegisteredUser admin = addMember(owner, uniqueEmail("activity-news-admin"), "ADMIN");
        push(owner, "recipes", "{'id':'%s','title':'Tarta','deleted':false}".formatted(UUID.randomUUID()));

        push(new RegisteredUser(admin.accessToken(), owner.familyId(), admin.userId()),
                "recipes", "{'id':'%s','title':'Flan','deleted':false}".formatted(UUID.randomUUID()));

        assertRecipeUnseen(owner, owner, admin);
    }

    @Test
    void aRejectedPushDoesNotLightAnySection() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-reject-owner"), "Familia Activity Reject");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-reject-guest"));
        String note = UUID.randomUUID().toString();
        push(owner, "familyNotes", "{'id':'%s','title':'Nota','body':'Cuerpo','pinned':false,'deleted':false}".formatted(note));
        assertUnseenAndMarkSeen(owner, guest, "note");

        sendPush(owner, """
                {'recipes':[{'id':'%s','title':'Tarta','deleted':false}],'ingredients':[],'steps':[],
                 'familyNotes':[{'id':'%s','title':'Otra','body':'Cuerpo','pinned':false,'baseSyncVersion':99,'deleted':false}]}
                """.formatted(UUID.randomUUID(), note)).andExpect(status().isConflict());

        assertUnseen(owner, guest, null);
    }

    /** Borrar otra vez lo ya borrado mueve la fecha de su receta, y su alta reenviada la devuelve: nada de eso es nuevo. */
    @Test
    void resendingADeletedRecipeWithItsContentDoesNotLightAnySection() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-resend-owner"), "Familia Activity Resend");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-resend-guest"));
        String recipe = UUID.randomUUID().toString();
        String ingredient = UUID.randomUUID().toString();
        String createRecipe = "{'id':'%s','title':'Tarta','deleted':false}".formatted(recipe);
        push(owner, "recipes", createRecipe);
        push(owner, "ingredients", "{'id':'%s','recipeId':'%s','position':1,'name':'Harina','deleted':false}".formatted(ingredient, recipe));
        push(owner, "recipes", "{'id':'%s','baseSyncVersion':%d,'deleted':true}".formatted(recipe, versionOf("recipes", recipe)));
        assertUnseenAndMarkSeen(owner, guest, "recipe");

        push(owner, "{'recipes':[%s],'ingredients':[{'id':'%s','recipeId':'%s','position':1,'deleted':true}],'steps':[]}"
                .formatted(createRecipe, ingredient, recipe));

        assertUnseen(owner, guest, null);
    }

    /** Mientras se guarda, quien mira la sección aún no puede ver el cambio: mirarla no puede darlo por visto. */
    @Test
    void lookingWhileSomeoneSavesKeepsTheNews() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-look-owner"), "Familia Activity Look");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-look-guest"));

        for (int round = 0; round < 2; round++) { // la primera actividad de la familia y las siguientes
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                familyActivityService.recordActivity(owner.familyId(), FamilySection.RECIPE, owner.userId());
                CompletableFuture.runAsync(() ->
                        familyActivityService.markSeen(owner.familyId(), FamilySection.RECIPE, guest.userId()))
                        .orTimeout(10, TimeUnit.SECONDS).join(); // si algún día esperase a esta transacción, falla en vez de colgarse
            });
            assertUnseenAndMarkSeen(owner, guest, "recipe");
            assertUnseen(owner, guest, null);
        }
    }

    /** Dos dispositivos de la misma persona: el que llega tarde con una hora anterior no reaviva lo ya visto. */
    @Test
    void aLateVisitDoesNotUndoANewerOne() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-late-owner"), "Familia Activity Late");
        RegisteredUser guest = addMember(owner, uniqueEmail("activity-late-guest"));
        familyActivityService.recordActivity(owner.familyId(), FamilySection.RECIPE, owner.userId());
        familyActivityService.markSeen(owner.familyId(), FamilySection.RECIPE, guest.userId());

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                lastSeenRepository.markSeen(guest.userId(), owner.familyId(), FamilySection.RECIPE.name(), Instant.EPOCH));

        assertFalse(familyActivityService.unseenSections(owner.familyId(), guest.userId()).get(FamilySection.RECIPE));
    }

    /** Lo mismo con una visita normal, que se guarda con otra consulta. */
    @Test
    void aVisitDoesNotGoBackFromWhatWasAlreadySeen() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-back-owner"), "Familia Activity Back");
        familyActivityService.recordActivity(owner.familyId(), FamilySection.RECIPE, owner.userId());
        Instant later = Instant.parse("2100-01-01T00:00:00Z");
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                lastSeenRepository.markSeen(owner.userId(), owner.familyId(), FamilySection.RECIPE.name(), later));

        familyActivityService.markSeen(owner.familyId(), FamilySection.RECIPE, owner.userId());

        assertEquals(later, lastSeenRepository.findByUserIdAndFamilyIdAndSection(
                owner.userId(), owner.familyId(), FamilySection.RECIPE).orElseThrow().getLastSeenAt());
    }

    /** La subida de una persona y el cambio directo de otra esperan por la misma fila: los dos se guardan y los dos avisan. */
    @Test
    void aPushAndADirectChangeAtTheSameTimeAreBothKept() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-mixed-owner"), "Familia Activity Mixed");
        RegisteredUser admin = addMember(owner, uniqueEmail("activity-mixed-admin"), "ADMIN");
        RegisteredUser adminHere = new RegisteredUser(admin.accessToken(), owner.familyId(), admin.userId());
        String pushed = UUID.randomUUID().toString();
        String direct = UUID.randomUUID().toString();
        push(owner, "recipes", "{'id':'%s','title':'Flan','deleted':false}".formatted(direct));
        familyActivityService.markSeen(owner.familyId(), FamilySection.RECIPE, admin.userId());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> changes = new TransactionTemplate(transactionManager).execute(status -> {
                activityRepository.findLockedByFamilyIdAndSection(owner.familyId(), FamilySection.RECIPE);
                List<Future<?>> started = List.of(
                        executor.submit(() -> {
                            push(owner, "recipes", "{'id':'%s','title':'Tarta','deleted':false}".formatted(pushed));
                            return null;
                        }),
                        executor.submit(() -> {
                            mockMvc.perform(put("/api/v1/families/{familyId}/recipes/{id}", owner.familyId(), direct)
                                            .header("Authorization", "Bearer " + adminHere.accessToken())
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content("{\"title\": \"Flan de huevo\", \"difficulty\": \"EASY\"}"))
                                    .andExpect(status().isOk());
                            return null;
                        }));
                assertTrue(waitForThisTransaction(2), "Alguno de los dos no llegó a esperar");
                return started;
            });
            for (Future<?> change : changes) {
                change.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals("Tarta", titleOf(pushed));
        assertEquals("Flan de huevo", titleOf(direct));
        assertRecipeUnseen(owner, owner, admin);
    }

    /** Una subida y un cambio directo a la vez: ninguno de los dos puede quedarse sin saber lo del otro. */
    @Test
    void simultaneousChangesLeaveBothMembersWithNews() throws Exception {
        RegisteredUser first = register(uniqueEmail("activity-both-owner"), "Familia Activity Both");
        RegisteredUser second = addMember(first, uniqueEmail("activity-both-member"));

        recordAtTheSameTime(first, second); // la primera actividad de la familia
        assertRecipeUnseen(first, first, second);

        for (RegisteredUser reader : List.of(first, second)) {
            familyActivityService.markSeen(first.familyId(), FamilySection.RECIPE, reader.userId());
        }
        recordAtTheSameTime(first, second); // con las filas ya creadas
        assertRecipeUnseen(first, first, second);
    }

    private boolean waitForThisTransaction(int requests) {
        Instant deadline = Instant.now().plusSeconds(15);
        while (Instant.now().isBefore(deadline)) {
            // El segundo espera al primero, no a esta transacción: hay que seguir la cadena
            Integer waiting = jdbcTemplate.queryForObject("""
                    WITH RECURSIVE queue(pid) AS (
                        SELECT pg_backend_pid()
                        UNION
                        SELECT l.pid FROM pg_locks l JOIN queue q ON q.pid = ANY(pg_blocking_pids(l.pid)) WHERE NOT l.granted
                    ) SELECT count(*) - 1 FROM queue
                    """, Integer.class);
            if (waiting != null && waiting >= requests) {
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

    /** La segunda empieza cuando la primera ya tiene la fila y todavía no ha anotado nada. */
    private void recordAtTheSameTime(RegisteredUser first, RegisteredUser second) throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> other = new TransactionTemplate(transactionManager).execute(status -> {
                activityRepository.createIfMissing(first.familyId(), FamilySection.RECIPE.name(), Instant.EPOCH);
                activityRepository.findLockedByFamilyIdAndSection(first.familyId(), FamilySection.RECIPE);
                Future<?> started = executor.submit(() ->
                        familyActivityService.recordActivity(first.familyId(), FamilySection.RECIPE, second.userId()));
                assertThrows(TimeoutException.class, () -> started.get(500, TimeUnit.MILLISECONDS));
                familyActivityService.recordActivity(first.familyId(), FamilySection.RECIPE, first.userId());
                return started;
            });
            other.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    private void assertRecipeUnseen(RegisteredUser owner, RegisteredUser... readers) {
        for (RegisteredUser reader : readers) {
            assertTrue(familyActivityService.unseenSections(owner.familyId(), reader.userId()).get(FamilySection.RECIPE));
        }
    }

    private RegisteredUser addMember(RegisteredUser owner, String email) throws Exception {
        return addMember(owner, email, "MEMBER");
    }

    private RegisteredUser addMember(RegisteredUser owner, String email, String role) throws Exception {
        RegisteredUser member = register(email, "Familia Activity Member");
        mockMvc.perform(post("/api/v1/families/{familyId}/members", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"role\": \"%s\"}".formatted(email, role)))
                .andExpect(status().isCreated());
        return member;
    }

    private void push(RegisteredUser user, String section, String row) throws Exception {
        String base = "{'recipes':[],'ingredients':[],'steps':[]}";
        String body = base.contains("'" + section + "':[]")
                ? base.replace("'" + section + "':[]", "'" + section + "':[" + row + "]")
                : base.replace("{'recipes'", "{'" + section + "':[" + row + "],'recipes'");
        push(user, body);
    }

    private void push(RegisteredUser user, String body) throws Exception {
        sendPush(user, body).andExpect(status().isOk());
    }

    private ResultActions sendPush(RegisteredUser user, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace('\'', '"')));
    }

    private void assertUnseenAndMarkSeen(RegisteredUser owner, RegisteredUser guest, String section) throws Exception {
        assertUnseen(owner, guest, section);
        mockMvc.perform(post("/api/v1/families/{familyId}/activity/{section}/seen", owner.familyId(), section.toUpperCase())
                        .header("Authorization", "Bearer " + guest.accessToken()))
                .andExpect(status().isNoContent());
    }

    /** Solo {@code section}, y solo para quien no lo subió. */
    private void assertUnseen(RegisteredUser owner, RegisteredUser guest, String section) throws Exception {
        for (RegisteredUser reader : List.of(owner, guest)) {
            var result = mockMvc.perform(get("/api/v1/families/{familyId}/activity", owner.familyId())
                    .header("Authorization", "Bearer " + reader.accessToken())).andExpect(status().isOk());
            for (String each : List.of("recipe", "note", "stock")) {
                result.andExpect(jsonPath("$." + each).value(reader == guest && each.equals(section)));
            }
        }
    }

    private String titleOf(String recipe) {
        return jdbcTemplate.queryForObject("SELECT title FROM recipes WHERE id = ?", String.class, recipe);
    }

    private long versionOf(String table, String id) {
        return jdbcTemplate.queryForObject("SELECT sync_version FROM " + table + " WHERE id = ?", Long.class, id);
    }

    @Test
    void markingSeenClearsTheFlag() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-seen-owner"), "Familia Activity Seen");
        String guestEmail = uniqueEmail("activity-seen-guest");
        RegisteredUser guest = register(guestEmail, "Familia Activity Seen Guest");
        mockMvc.perform(post("/api/v1/families/{familyId}/members", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "MEMBER"}
                                """.formatted(guestEmail)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/families/{familyId}/notes", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Nota", "body": "cuerpo", "pinned": false}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/families/{familyId}/activity/NOTE/seen", owner.familyId())
                        .header("Authorization", "Bearer " + guest.accessToken()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/families/{familyId}/activity", owner.familyId())
                        .header("Authorization", "Bearer " + guest.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value(false));
    }

    @Test
    void activityRequiresFamilyMembership() throws Exception {
        RegisteredUser owner = register(uniqueEmail("activity-forbidden-owner"), "Familia Forbidden");
        RegisteredUser outsider = register(uniqueEmail("activity-forbidden-outsider"), "Familia Ajena");

        mockMvc.perform(get("/api/v1/families/{familyId}/activity", owner.familyId())
                        .header("Authorization", "Bearer " + outsider.accessToken()))
                .andExpect(status().isNotFound());
    }

    private record RegisteredUser(String accessToken, String familyId, String userId) {}

    private RegisteredUser register(String email, String familyName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "Test User",
                                  "password": "very-secure-password",
                                  "familyName": "%s"
                                }
                                """.formatted(email, familyName)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return new RegisteredUser(
                response.get("accessToken").asText(),
                response.get("family").get("id").asText(),
                response.get("user").get("id").asText()
        );
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@example.com";
    }
}
