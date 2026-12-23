package org.gipsybuho.recetasfamiliares.data.repository;

import com.google.gson.Gson;
import org.gipsybuho.recetasfamiliares.api.dto.FamilyDtos.FamilyActivityPing;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatRepositoryActivityTest {

    /** La señal en vivo llega a toda la familia, también a quien hizo el cambio. */
    @Test
    void unCambioPropioNoEnciendeElAvisoYElDeOtraPersonaSi() throws Exception {
        Preferences prefs = Preferences.userRoot().node("recetas-familiares-activity-test-" + UUID.randomUUID());
        try {
            AppSession session = new AppSession(prefs);
            session.setUserId("yo");
            ChatRepository repository = new ChatRepository(null, session);
            List<Set<String>> notices = new ArrayList<>();
            repository.setActivityListener(notices::add);

            repository.handleActivityPing(ping("{'section':'RECIPE','actorUserId':'yo'}"));
            assertEquals(List.of(), notices);

            repository.handleActivityPing(ping("{'section':'STOCK','actorUserId':'otra'}"));
            repository.handleActivityPing(ping("{'section':'NOTE'}")); // un servidor anterior no dice quién fue
            assertEquals(Set.of("STOCK", "NOTE"), repository.sectionsWithUnseenActivity());
        } finally {
            prefs.removeNode();
            prefs.flush();
        }
    }

    private FamilyActivityPing ping(String json) {
        return new Gson().fromJson(json, FamilyActivityPing.class);
    }
}
