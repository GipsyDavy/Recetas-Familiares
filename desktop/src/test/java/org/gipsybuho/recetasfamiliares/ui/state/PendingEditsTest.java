package org.gipsybuho.recetasfamiliares.ui.state;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingEditsTest {

    private final Map<String, Long> versions = new HashMap<>(Map.of("m-1", 3L));
    private final PendingEdits edits = new PendingEdits(id -> versions.getOrDefault(id, 0L));

    @Test
    void whatFailedIsThereWhenEditingAgain() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        edits.saving("m-1");
        assertTrue(edits.isSaving("m-1"));
        edits.failed("m-1");

        assertFalse(edits.isSaving("m-1"));
        assertEquals("Sal gorda", edits.textOr("m-1", "Sal"));
        assertEquals("Pan", edits.textOr("m-2", "Pan"));
        assertEquals(List.of("Chat\nSal gorda"), edits.texts());
    }

    @Test
    void whatIsSavedOrDiscardedIsNoLongerPending() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        edits.saving("m-1");
        edits.saved("m-1");
        edits.keep("c-1", "m-2", "Pan duro", "Chat");
        edits.forget("m-2");

        assertFalse(edits.isSaving("m-1"));
        assertEquals(List.of(), edits.texts());
    }

    @Test
    void aMessageChangedLaterElsewhereForgetsWhatFailed() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        versions.put("m-1", 4L);

        assertEquals("Sal marina", edits.textOr("m-1", "Sal marina"));
    }

    @Test
    void whatTheMessageLeftBehindIsNotShownEither() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        versions.put("m-1", 4L);

        assertEquals(List.of(), edits.texts());
    }

    @Test
    void whileItIsBeingSavedItStaysEvenIfTheMessageChanges() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        edits.saving("m-1");
        versions.put("m-1", 4L);

        assertEquals(List.of("Chat\nSal gorda"), edits.texts());
    }

    @Test
    void aChatNoLongerInViewKeepsWhatWasNotSaved() {
        edits.keep("c-1", "m-1", "Sal gorda", "Chat");
        versions.clear();

        assertEquals(List.of("Chat\nSal gorda"), edits.texts());
    }

    @Test
    void emptyingAChatForgetsOnlyItsOwn() {
        edits.keep("c-1", "m-1", "Sal gorda", "Ana");
        edits.keep("c-2", "m-2", "Pan duro", "Luis");
        edits.emptying("c-1");
        edits.emptied("c-1");

        assertEquals(List.of("Luis\nPan duro"), edits.texts());
    }

    @Test
    void aChatIsBeingEmptiedUntilItIsKnownHowItWent() {
        edits.keep("c-1", "m-1", "Sal gorda", "Ana");

        assertTrue(edits.emptying("c-1"));
        assertFalse(edits.emptying("c-1"), "ya se está vaciando");
        assertTrue(edits.isEmptying("c-1"));
        assertFalse(edits.isEmptying("c-2"));

        edits.notEmptied("c-1");
        assertFalse(edits.isEmptying("c-1"));
        assertEquals(List.of("Ana\nSal gorda"), edits.texts(), "no se pudo vaciar");

        edits.emptying("c-1");
        edits.emptied("c-1");
        assertFalse(edits.isEmptying("c-1"));
        assertEquals(List.of(), edits.texts());
    }
}
