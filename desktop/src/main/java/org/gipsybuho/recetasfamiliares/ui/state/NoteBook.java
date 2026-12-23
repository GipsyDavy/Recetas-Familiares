package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.SyncDtos.NoteDtos.FamilyNoteDto;

import java.util.List;

/** Qué notas se ven y si lo escrito en la hoja está sin guardar. */
public final class NoteBook {

    private NoteBook() {}

    public static List<FamilyNoteDto> matching(List<FamilyNoteDto> notes, String query) {
        String wanted = normalized(query);
        return notes.stream().filter(note -> !note.deleted() && (normalized(note.title()).contains(wanted)
                || normalized(note.body()).contains(wanted) || normalized(note.recipeTitle()).contains(wanted))).toList();
    }

    /** {@code note} a null es una hoja nueva: fijarla sin escribir nada no cuenta. */
    public static boolean changed(FamilyNoteDto note, String title, String body, boolean pinned) {
        if (note == null) return !title.isBlank() || !body.isBlank();
        return !title.equals(orEmpty(note.title())) || !body.equals(orEmpty(note.body())) || pinned != note.pinned();
    }

    private static String normalized(String text) {
        return ShoppingSuggestions.normalize(orEmpty(text));
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
