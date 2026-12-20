package org.gipsybuho.recetasfamiliares.chat;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.gipsybuho.recetasfamiliares.families.FamilyService.MemberRemoved;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;
import org.springframework.web.socket.handler.WebSocketSessionDecorator;

/** Un registro por nodo. El monitor del registro nunca protege E/S ni consultas de pertenencia. */
@Component
public class ChatSessions implements WebSocketHandlerDecoratorFactory, ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ChatSessions.class);
    private final Map<String, Connection> sessions = new HashMap<>();

    @Override
    public synchronized Message<?> preSend(Message<?> message, MessageChannel channel) {
        var headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers == null || headers.getCommand() != StompCommand.CONNECT) {
            return message;
        }
        // Despues del interceptor JWT y antes de que el broker admita suscripciones.
        Connection connection = sessions.get(headers.getSessionId());
        if (connection == null || connection.userId != null || !(headers.getUser() instanceof StompPrincipal user)) {
            throw new MessagingException("Invalid STOMP connection");
        }
        connection.userId = user.userId();
        return message;
    }

    @TransactionalEventListener
    public void onMemberRemoved(MemberRemoved event) {
        List<Connection> targets;
        synchronized (this) {
            targets = sessions.values().stream()
                    .filter(c -> event.userId().equals(c.userId) && !c.closed).toList();
            // Cortar tambien los envios pendientes antes de intentar el primer cierre fisico.
            targets.forEach(c -> c.closed = true);
        }
        for (Connection connection : targets) {
            try {
                connection.close(CloseStatus.POLICY_VIOLATION);
            } catch (Exception failure) {
                log.warn("WebSocket transport close failed");
            }
            // El contenedor puede notificar el cierre mas tarde o no hacerlo si falla.
            try {
                disconnect(connection, CloseStatus.POLICY_VIOLATION);
            } catch (Exception failure) {
                log.warn("STOMP disconnect failed");
            }
        }
    }

    private synchronized Connection find(WebSocketSession session) {
        Connection connection = sessions.get(session.getId());
        return connection != null && connection.getDelegate() == session ? connection : null;
    }

    private void disconnect(Connection connection, CloseStatus status) throws Exception {
        connection.closed = true;
        // Una sola desconexion Spring, despues de la ultima trama en curso (incluida presencia).
        synchronized (connection) {
            synchronized (this) {
                if (!sessions.remove(connection.getId(), connection)) {
                    return;
                }
            }
            connection.handler.afterConnectionClosed(connection, status);
        }
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                Connection connection = new Connection(session, handler);
                synchronized (ChatSessions.this) {
                    sessions.put(session.getId(), connection);
                }
                try {
                    super.afterConnectionEstablished(connection);
                } catch (Exception failure) {
                    disconnect(connection, CloseStatus.SERVER_ERROR);
                    throw failure;
                }
            }

            @Override
            public void handleMessage(WebSocketSession session, WebSocketMessage<?> message) throws Exception {
                Connection connection = find(session);
                if (connection != null) {
                    synchronized (connection) {
                        if (!connection.closed) {
                            super.handleMessage(connection, message);
                        }
                    }
                }
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                Connection connection = find(session);
                if (connection != null) {
                    disconnect(connection, status);
                }
            }
        };
    }

    private static final class Connection extends WebSocketSessionDecorator {
        private final WebSocketHandler handler;
        private String userId;
        private volatile boolean closed;

        Connection(WebSocketSession session, WebSocketHandler handler) {
            super(session);
            this.handler = handler;
        }

        @Override
        public void sendMessage(WebSocketMessage<?> message) throws IOException {
            if (!closed) {
                super.sendMessage(message);
            }
        }
    }
}
