package org.gipsybuho.recetasfamiliares.activity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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

    private RegisteredUser addMember(RegisteredUser owner, String email) throws Exception {
        RegisteredUser member = register(email, "Familia Activity Member");
        mockMvc.perform(post("/api/v1/families/{familyId}/members", owner.familyId())
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"role\": \"MEMBER\"}".formatted(email)))
                .andExpect(status().isCreated());
        return member;
    }

    private void push(RegisteredUser user, String section, String row) throws Exception {
        String base = "{'recipes':[],'ingredients':[],'steps':[]}";
        String body = base.contains("'" + section + "':[]")
                ? base.replace("'" + section + "':[]", "'" + section + "':[" + row + "]")
                : base.replace("{'recipes'", "{'" + section + "':[" + row + "],'recipes'");
        mockMvc.perform(post("/api/v1/families/{familyId}/sync/push", user.familyId())
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace('\'', '"')))
                .andExpect(status().isOk());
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
