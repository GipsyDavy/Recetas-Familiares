package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.NoteDtos.FamilyNoteDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteBookTest {

    private final FamilyNoteDto broth = note("n1", "El caldo de Navidad", "Toda la noche al mínimo", "Sopa de galets", false);
    private final FamilyNoteDto oven = note("n2", "Horno", null, null, false);

    @Test
    void searchLooksAtTitleBodyAndRecipeWithoutMindingAccents() {
        List<FamilyNoteDto> notes = List.of(broth, oven);

        assertEquals(List.of(broth), NoteBook.matching(notes, " MINIMO"));
        assertEquals(List.of(broth), NoteBook.matching(notes, "galets"));
        assertEquals(List.of(oven), NoteBook.matching(notes, "horno"));
        assertEquals(notes, NoteBook.matching(notes, "  "));
    }

    @Test
    void deletedNotesAreNotShown() {
        assertEquals(List.of(), NoteBook.matching(List.of(note("n3", "Vieja", "", null, true)), ""));
    }

    @Test
    void anOpenNoteIsChangedOnlyIfSomethingDiffers() {
        assertFalse(NoteBook.changed(broth, "El caldo de Navidad", "Toda la noche al mínimo", false));
        assertFalse(NoteBook.changed(oven, "Horno", "", false));
        assertTrue(NoteBook.changed(oven, "Horno", "Calienta por detrás", false));
        assertTrue(NoteBook.changed(oven, "El horno", "", false));
        assertTrue(NoteBook.changed(oven, "Horno", "", true));
    }

    /** Una hoja nueva en blanco no se echa de menos. */
    @Test
    void aNewNoteIsChangedOnceSomethingIsWritten() {
        assertFalse(NoteBook.changed(null, " ", "", true));
        assertTrue(NoteBook.changed(null, "", "Sal", false));
        assertTrue(NoteBook.changed(null, "Sal", "", false));
    }

    private static FamilyNoteDto note(String id, String title, String body, String recipe, boolean deleted) {
        return new FamilyNoteDto(id, "f", null, recipe, title, body, false, null, null, 0, deleted);
    }
}
