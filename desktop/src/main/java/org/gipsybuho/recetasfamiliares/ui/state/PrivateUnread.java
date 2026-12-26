package org.gipsybuho.recetasfamiliares.ui.state;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Mensajes privados sin leer en la familia abierta. El aviso del servidor no dice de qué familia es la conversación:
 * se sabe por la lista de conversaciones de esta. Mientras se pregunta no cuenta; si no se ha podido saber, sí.
 */
public final class PrivateUnread {

    private final Set<String> ours = new HashSet<>();
    private final Set<String> foreign = new HashSet<>();
    private final Set<String> unresolved = new HashSet<>();
    private Map<String, Integer> unread = Map.of();

    /** Sin leer por conversación, de todas las familias. Devuelve las que no se sabe de qué familia son. */
    public Set<String> update(Map<String, Integer> unreadByConversation) {
        unread = Map.copyOf(unreadByConversation);
        Set<String> unknown = new HashSet<>(unread.keySet());
        unknown.removeAll(ours);
        unknown.removeAll(foreign);
        return unknown;
    }

    /** Las que tienen algo sin leer, sean o no de esta familia. */
    public Set<String> conversations() {
        return unread.keySet();
    }

    /** Llega la lista de esta familia, pedida cuando ya se conocían {@code asked}: las que no trae son de otra. */
    public void listed(Set<String> asked, Collection<String> conversations) {
        ours.addAll(conversations);
        foreign.addAll(asked);
        foreign.removeAll(ours);
        unresolved.removeAll(ours);
        unresolved.removeAll(foreign);
    }

    /** No se ha podido saber de quién son: mejor avisar de más. */
    public void unresolved(Set<String> asked) {
        unresolved.addAll(asked);
        unresolved.removeAll(ours);
        unresolved.removeAll(foreign);
    }

    public int of(String conversationId) {
        return unread.getOrDefault(conversationId, 0);
    }

    public int total() {
        return unread.entrySet().stream()
                .filter(entry -> ours.contains(entry.getKey()) || unresolved.contains(entry.getKey()))
                .mapToInt(Map.Entry::getValue).sum();
    }
}
