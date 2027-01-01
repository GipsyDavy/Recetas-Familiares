package org.gipsybuho.recetasfamiliares.ui.state;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

/**
 * Lo cambiado en los mensajes de un chat que no consta como guardado. De cada mensaje se guarda un cambio cada vez:
 * con dos en camino no se sabría cuál queda. Solo se usa en el hilo de JavaFX.
 */
public final class PendingEdits {

    private record Edit(String chatId, String text, String where, long version) {}

    private final Map<String, Edit> edits = new LinkedHashMap<>();
    private final Set<String> saving = new HashSet<>();
    private final ToLongFunction<String> versionOf;

    /** @param versionOf la versión que se ve de un mensaje, o 0 si no está a la vista */
    public PendingEdits(ToLongFunction<String> versionOf) {
        this.versionOf = versionOf;
    }

    public String textOr(String messageId, String current) {
        forgetOutdated();
        Edit edit = edits.get(messageId);
        return edit == null ? current : edit.text();
    }

    /** @param where dónde se escribía, para enseñarlo si se cierra el chat */
    public void keep(String chatId, String messageId, String text, String where) {
        edits.put(messageId, new Edit(chatId, text, where, versionOf.applyAsLong(messageId)));
    }

    public void forget(String messageId) {
        edits.remove(messageId);
    }

    /**
     * Se pide vaciar el chat: lo que devuelve hay que llamarlo si sale bien. Solo olvida lo que había al pedirlo:
     * la respuesta puede tardar, y lo escrito entretanto es de mensajes que siguen ahí.
     */
    public Runnable emptying(String chatId) {
        Set<String> before = new HashSet<>(edits.keySet());
        before.removeIf(messageId -> !edits.get(messageId).chatId().equals(chatId));
        return () -> edits.keySet().removeAll(before);
    }

    public boolean isSaving(String messageId) {
        return saving.contains(messageId);
    }

    public void saving(String messageId) {
        saving.add(messageId);
    }

    public void saved(String messageId) {
        saving.remove(messageId);
        edits.remove(messageId);
    }

    public void failed(String messageId) {
        saving.remove(messageId);
    }

    /** Cada texto con su sitio delante. */
    public List<String> texts() {
        forgetOutdated();
        return edits.values().stream().map(edit -> edit.where() + "\n" + edit.text()).toList();
    }

    public void clear() {
        edits.clear();
    }

    /** Si el mensaje ha cambiado después, aquí o en otro dispositivo, lo que no se guardó ya no viene a cuento. */
    private void forgetOutdated() {
        edits.entrySet().removeIf(entry -> !saving.contains(entry.getKey())
                && versionOf.applyAsLong(entry.getKey()) > entry.getValue().version());
    }
}
