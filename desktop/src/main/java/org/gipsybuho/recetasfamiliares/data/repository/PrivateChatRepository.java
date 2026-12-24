package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;

/**
 * Chat privado 1:1 fase Desktop: envio/historial por REST, tiempo real via
 * el ChatSocket compartido de {@link ChatRepository} (una sola conexion WS por
 * sesion). Backend valida ownership de conversacion y de familia en cada
 * operacion.
 */
public class PrivateChatRepository {

    public static final int MAX_BODY_LENGTH = 2_000;
    public static final int PAGE_SIZE = 30;

    private final ApiClient api;

    public PrivateChatRepository(ApiClient api) {
        this.api = api;
    }

    public PrivateChatDtos.PrivateConversation[] listConversations(AppSession.Scope scope) throws ApiException {
        return api.as(scope).get("api/v1/families/" + scope.requireFamily() + "/conversations",
                PrivateChatDtos.PrivateConversation[].class);
    }

    public PrivateChatDtos.PrivateConversation createOrGetConversation(AppSession.Scope scope, String otherUserId) throws ApiException {
        return api.as(scope).post("api/v1/families/" + scope.requireFamily() + "/conversations/with/" + otherUserId,
                "{}", PrivateChatDtos.PrivateConversation.class);
    }

    public PrivateChatDtos.PrivateMessageHistory loadHistory(AppSession.Scope scope, String conversationId, String before, int limit)
            throws ApiException {
        StringBuilder path = new StringBuilder("api/v1/families/")
                .append(scope.requireFamily())
                .append("/conversations/").append(conversationId)
                .append("/messages?limit=").append(limit);
        if (before != null && !before.isBlank()) {
            path.append("&before=").append(before.trim());
        }
        return api.as(scope).get(path.toString(), PrivateChatDtos.PrivateMessageHistory.class);
    }

    public PrivateChatDtos.PrivateMessage send(AppSession.Scope scope, String conversationId, String body) throws ApiException {
        String text = body == null ? "" : body.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("El mensaje no puede estar vacío");
        }
        if (text.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("El mensaje es demasiado largo");
        }
        var request = new PrivateChatDtos.SendPrivateMessageRequest(
                java.util.UUID.randomUUID().toString(), text);
        return api.as(scope).post("api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId + "/messages",
                request, PrivateChatDtos.PrivateMessage.class);
    }

    public PrivateChatDtos.PrivateMessage sendImage(AppSession.Scope scope, String conversationId, String body, java.io.File image)
            throws ApiException {
        String text = body == null ? "" : body.trim();
        if (text.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("El mensaje es demasiado largo");
        }
        if (image == null || !image.isFile()) {
            throw new IllegalArgumentException("Selecciona una imagen válida");
        }
        java.util.Map<String, String> fields = new java.util.LinkedHashMap<>();
        fields.put("id", java.util.UUID.randomUUID().toString());
        if (!text.isEmpty()) {
            fields.put("body", text);
        }
        return api.as(scope).postMultipart(
                "api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId + "/messages/images",
                fields, java.util.List.of(image), "files", PrivateChatDtos.PrivateMessage.class);
    }

    public PrivateChatDtos.PrivateMessage edit(AppSession.Scope scope, String conversationId, String messageId, String body)
            throws ApiException {
        String text = body == null ? "" : body.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("El mensaje no puede estar vacío");
        }
        if (text.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("El mensaje es demasiado largo");
        }
        var request = new PrivateChatDtos.EditPrivateMessageRequest(text);
        return api.as(scope).put("api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId
                + "/messages/" + messageId, request, PrivateChatDtos.PrivateMessage.class);
    }

    public PrivateChatDtos.PrivateMessage delete(AppSession.Scope scope, String conversationId, String messageId) throws ApiException {
        return api.as(scope).delete("api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId
                + "/messages/" + messageId, PrivateChatDtos.PrivateMessage.class);
    }

    public void clear(AppSession.Scope scope, String conversationId) throws ApiException {
        api.as(scope).post("api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId + "/clear",
                "{}", Void.class);
    }

    public PrivateChatDtos.PrivateMessageExport export(AppSession.Scope scope, String conversationId) throws ApiException {
        return api.as(scope).get("api/v1/families/" + scope.requireFamily() + "/conversations/" + conversationId + "/export",
                PrivateChatDtos.PrivateMessageExport.class);
    }
}
