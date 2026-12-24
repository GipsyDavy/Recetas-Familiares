package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.dto.ChatDtos.ChatMessage;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos.PrivateMessage;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/**
 * Mensajes de un chat a la vista, del más antiguo al más reciente. Lo que se pidió al servidor
 * antes de vaciarlo, o de abrir otra conversación, no entra. Solo se usa en el hilo de JavaFX.
 *
 * <p>Qué se ve lo decide el servidor: enseña todo lo posterior a una fecha, así que un mensaje desconocido
 * solo entra si no es anterior al historial cargado. Los demás se guardan aparte: pueden ser de antes de vaciar
 * el chat, de una página sin cargar o, con el chat recién empezado, haber llegado tarde (una foto lleva la fecha
 * de cuando empezó a subirse). Si no quedan páginas por cargar, se vuelve a pedir el historial.
 */
public final class ChatLog<M> {

    private final Function<M, String> id;
    private final Function<M, String> createdAt;
    private final ToLongFunction<M> version;
    private final Comparator<M> order;
    private final List<M> messages = new ArrayList<>();
    private final Map<String, M> held = new HashMap<>();
    private final Set<String> heldWhenAsked = new HashSet<>();
    private final Set<String> knownBefore = new HashSet<>();
    private Instant visibleFrom;
    private boolean complete;
    private Object history = new Object();
    private Object load;
    private boolean loaded = false;
    private boolean emptied = false;
    private boolean behind = false;

    private ChatLog(Function<M, String> id, Function<M, String> createdAt, ToLongFunction<M> version) {
        this.id = id;
        this.createdAt = createdAt;
        this.version = version;
        this.order = Comparator.<M, Instant>comparing(this::instant, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(id);
    }

    public static ChatLog<ChatMessage> family() {
        return new ChatLog<>(ChatMessage::id, ChatMessage::createdAt, ChatMessage::syncVersion);
    }

    public static ChatLog<PrivateMessage> privateChat() {
        return new ChatLog<>(PrivateMessage::id, PrivateMessage::createdAt, PrivateMessage::syncVersion);
    }

    public List<M> messages() {
        return Collections.unmodifiableList(messages);
    }

    /** Vacía la vista: se borra el chat o se abre otra conversación. */
    public void clear() {
        messages.clear();
        held.clear();
        visibleFrom = null;
        history = new Object();
        load = null;
        loaded = false;
        emptied = false;
        behind = false;
        knownBefore.clear();
    }

    /**
     * Vacía la vista porque se ha borrado el chat: lo que el servidor enseñe desde ahora es posterior, y por tanto
     * nuevo, salvo lo que ya hubiera llegado antes de saber que se había borrado.
     */
    public void emptied() {
        Set<String> known = new HashSet<>(knownBefore);
        known.addAll(held.keySet());
        messages.forEach(message -> known.add(id.apply(message)));
        clear();
        emptied = true;
        knownBefore.addAll(known);
    }

    /** Cambia al vaciar: hay que tomarlo al empezar un envío y devolverlo en {@link #sent}. */
    public Object history() {
        return history;
    }

    public boolean isLoading() {
        return load != null;
    }

    /** Si el servidor ya ha contestado alguna vez: hasta entonces no se sabe si el chat está vacío. */
    public boolean isLoaded() {
        return loaded;
    }

    /** Ha vuelto la conexión: puede faltar lo que haya llegado sin ella. */
    public void reconnected() {
        behind = true;
    }

    /** Para pedir lo reciente. Da lo que hay que devolver a {@link #finishLoading} o {@link #failLoading}, o null si ya se está cargando. */
    public Object startLoading() {
        Object asked = startLoadingOlder();
        if (asked != null) {
            behind = false;
        }
        return asked;
    }

    /** Lo mismo para una página anterior, que no trae lo que se haya perdido en un corte. */
    public Object startLoadingOlder() {
        if (load != null) {
            return null;
        }
        heldWhenAsked.clear();
        heldWhenAsked.addAll(held.keySet());
        load = new Object();
        return load;
    }

    /** Añade una página del historial, que dice si queda algo anterior. false si la respuesta ya no vale. */
    public boolean finishLoading(Object asked, List<M> page, boolean hasMore) {
        if (!failLoading(asked)) {
            return false;
        }
        loaded = true;
        complete = !hasMore;
        page.forEach(this::show);
        if (complete) {
            held.keySet().removeAll(heldWhenAsked); // el servidor ya los tenía y no los enseña
        }
        for (M message : List.copyOf(held.values())) {
            if (isVisible(message)) {
                place(message);
            }
        }
        return true;
    }

    /**
     * Si una página reciente llega hasta algo que ya se ve, y no queda nada por situar: entonces las anteriores siguen
     * por donde iban. Si no, puede haber un hueco y se siguen pidiendo desde esa página. Hay que mirarlo antes de
     * {@link #finishLoading}.
     */
    public boolean joins(String oldestInPage) {
        return loaded && held.isEmpty() && messages.stream().anyMatch(message -> id.apply(message).equals(oldestInPage));
    }

    /** Los mensajes nuevos que trae el historial. Ninguno al abrir el chat: hay que mirarlo antes de {@link #finishLoading}. */
    public List<M> newOnes(List<M> page) {
        return loaded || emptied ? page.stream().filter(this::isNew).toList() : List.of();
    }

    /** La respuesta que falte por llegar ya no vale: se ha cerrado el chat. */
    public void stopLoading() {
        load = null;
    }

    /** La carga no ha salido. false si ya no importa. */
    public boolean failLoading(Object asked) {
        if (asked != load) {
            return false;
        }
        load = null;
        return true;
    }

    /** Hay que pedir el historial: ha vuelto la conexión o ha llegado algo que solo el servidor sabe si se ve. */
    public boolean needsHistory() {
        return load == null && (behind || (complete || visibleFrom == null) && !held.isEmpty());
    }

    /** Si es la primera vez que se sabe de él: ni una edición ni un borrado. Hay que mirarlo antes de {@link #receive}. */
    public boolean isNew(M message) {
        return version.applyAsLong(message) == 0 && !knows(id.apply(message)) && !knownBefore.contains(id.apply(message));
    }

    /** Está a la vista o pendiente de saber si se ve. Deja de estarlo cuando el servidor no lo enseña. */
    public boolean knows(String messageId) {
        return latest(messageId) != null;
    }

    /** Su última versión, o null si no se conoce. */
    public M latest(String messageId) {
        M waiting = held.get(messageId);
        return waiting != null ? waiting
                : messages.stream().filter(message -> id.apply(message).equals(messageId)).findFirst().orElse(null);
    }

    /** La respuesta a un envío propio. Si se vació entretanto, decide el servidor. */
    public boolean sent(Object history, M message) {
        if (history != this.history) {
            return receive(message);
        }
        place(message); // sin mover visibleFrom: puede haber algo anterior que no ha llegado
        return true;
    }

    /** Un mensaje nuevo o cambiado, sin volver a una versión anterior. Devuelve si cambia lo que se ve. */
    public boolean receive(M message) {
        if (message == null || id.apply(message) == null) {
            return false;
        }
        if (indexOf(message) >= 0 || isVisible(message)) {
            return put(message);
        }
        held.merge(id.apply(message), message, this::newest);
        return false;
    }

    /** Está en el historial, así que también se ve todo lo posterior. */
    private void show(M message) {
        Instant created = instant(message);
        if (created != null && (visibleFrom == null || created.isBefore(visibleFrom))) {
            visibleFrom = created;
        }
        place(message);
    }

    private void place(M message) {
        M waiting = held.remove(id.apply(message));
        put(waiting == null ? message : newest(message, waiting));
    }

    private boolean put(M message) {
        int index = indexOf(message);
        if (index < 0) {
            messages.add(message);
        } else if (newest(messages.get(index), message) == message) {
            messages.set(index, message);
        } else {
            return false;
        }
        messages.sort(order);
        return true;
    }

    private int indexOf(M message) {
        for (int i = 0; i < messages.size(); i++) {
            if (id.apply(message).equals(id.apply(messages.get(i)))) {
                return i;
            }
        }
        return -1;
    }

    private M newest(M current, M other) {
        return version.applyAsLong(other) >= version.applyAsLong(current) ? other : current;
    }

    private boolean isVisible(M message) {
        Instant created = instant(message);
        return created != null && visibleFrom != null && !created.isBefore(visibleFrom);
    }

    private Instant instant(M message) {
        String value = createdAt.apply(message);
        try {
            return value == null ? null : Instant.parse(value);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
