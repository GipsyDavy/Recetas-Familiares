package org.gipsybuho.recetasfamiliares.ui.state;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Los mensajes que se han intentado enviar y no constan como enviados. Al repetir uno lleva el
 * mismo id: si había llegado y solo se perdió la respuesta, el servidor no lo guarda otra vez.
 */
public final class Unsent {

    private record Message(String chat, String text, File image) {}

    private final Map<Message, String> ids = new HashMap<>();

    public String idFor(String chat, String text, File image) {
        return ids.computeIfAbsent(new Message(chat, text, image), message -> UUID.randomUUID().toString());
    }

    /** El chat ha seguido adelante: repetir aquellas palabras ya es otro mensaje. */
    public void movedOn(String chat) {
        ids.keySet().removeIf(message -> message.chat().equals(chat));
    }
}
