package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo que se escribe va a la familia y con la cuenta de cuando se escribió, aunque se cambie antes de que salga. */
class ChatRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private ChatRepository repository;
    private AppSession.Scope garcia;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-chat-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token-ana", "refresh-ana");
        session.setFamilyId("garcia");
        garcia = session.scope();
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new ChatRepository(client, session);
    }

    @AfterEach
    void tearDown() throws Exception {
        client.shutdown();
        server.shutdown();
        prefs.removeNode();
        prefs.flush();
    }

    /** El token se manda al abrirse la conexión, que tarda: si ya está otra persona, no se conecta con el suyo. */
    @Test
    void elTiempoRealNoSeAbreConLaCuentaDeOtraPersona() throws Exception {
        for (boolean leaves : new boolean[]{false, true}) {
            session.clear();
            session.setTokens("token-ana", "refresh-ana");
            session.setFamilyId("garcia");
            var received = new java.util.concurrent.LinkedBlockingQueue<String>();
            var closed = new java.util.concurrent.CountDownLatch(1);
            server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
                @Override
                public MockResponse dispatch(RecordedRequest request) {
                    if (leaves) {
                        session.clear();
                        session.setTokens("token-berta", "refresh-berta");
                    }
                    return new MockResponse().withWebSocketUpgrade(new okhttp3.WebSocketListener() {
                        @Override
                        public void onMessage(okhttp3.WebSocket socket, String text) {
                            received.add(text);
                        }

                        @Override
                        public void onClosing(okhttp3.WebSocket socket, int code, String reason) {
                            socket.close(1000, null);
                            closed.countDown();
                        }
                    });
                }
            });

            var socket = repository.openRealtime(message -> {}, connected -> {});
            try {
                if (leaves) {
                    assertTrue(closed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    assertTrue(received.isEmpty(), received::toString);
                } else {
                    assertTrue(received.poll(5, java.util.concurrent.TimeUnit.SECONDS).contains("Authorization:Bearer token-ana\n"));
                }
            } finally {
                socket.disconnect();
            }
        }
    }

    /** La conexión de la familia anterior puede traer algo más antes de cerrarse. */
    @Test
    void loQueLlegaDeLaFamiliaAnteriorNoCuentaEnLaDeAhora() throws Exception {
        session.setUserId("ana");
        var opened = new java.util.concurrent.LinkedBlockingQueue<okhttp3.WebSocket>();
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                return new MockResponse().withWebSocketUpgrade(new okhttp3.WebSocketListener() {
                    @Override
                    public void onOpen(okhttp3.WebSocket socket, okhttp3.Response response) {
                        opened.add(socket);
                    }

                    @Override
                    public void onClosing(okhttp3.WebSocket socket, int code, String reason) {
                        socket.close(1000, null);
                    }
                });
            }
        });
        var arrived = new java.util.concurrent.LinkedBlockingQueue<String>();
        var activity = new java.util.concurrent.LinkedBlockingQueue<java.util.Set<String>>();
        repository.setActivityListener(activity::add);

        var socket = repository.openRealtime(message -> arrived.add(message.id()), connected -> {});
        try {
            var fromServer = opened.poll(5, java.util.concurrent.TimeUnit.SECONDS);
            fromServer.send(frame("/topic/families/garcia/activity", "{\"section\":\"RECIPE\",\"actorUserId\":\"luis\"}"));
            assertEquals(java.util.Set.of("RECIPE"), activity.poll(5, java.util.concurrent.TimeUnit.SECONDS));
            fromServer.send(frame("/topic/families/garcia/presence", "{\"onlineUserIds\":[\"berta\"]}"));
            fromServer.send(frame("/topic/families/garcia/chat", message("primero")));
            assertEquals("primero", arrived.poll(5, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(java.util.Set.of("berta"), repository.lastOnlineUserIds());

            session.setFamilyId("lopez");
            repository.resetPrivateChatState();
            fromServer.send(frame("/topic/families/garcia/activity", "{\"section\":\"NOTE\",\"actorUserId\":\"luis\"}"));
            fromServer.send(frame("/topic/users/ana/inbox", "{\"conversationId\":\"c-1\",\"senderUserId\":\"luis\"}"));
            fromServer.send(frame("/topic/families/garcia/presence", "{\"onlineUserIds\":[\"luis\"]}"));
            fromServer.send(frame("/topic/families/garcia/chat", message("ultimo")));
            assertEquals("ultimo", arrived.poll(5, java.util.concurrent.TimeUnit.SECONDS)); // los anteriores ya se han leído

            assertEquals(java.util.Set.of(), repository.sectionsWithUnseenActivity());
            assertEquals(java.util.Map.of(), repository.unreadByConversation());
            assertEquals(java.util.Set.of(), repository.lastOnlineUserIds());
            assertTrue(activity.isEmpty(), activity::toString);
        } finally {
            socket.disconnect();
        }
    }

    private static String message(String id) {
        return "{\"id\":\"" + id + "\",\"familyId\":\"garcia\",\"authorUserId\":\"luis\",\"authorDisplayName\":\"Luis\","
                + "\"body\":\"Hola\",\"createdAt\":\"2026-12-25T10:00:00Z\"}";
    }

    private static String frame(String destination, String body) {
        return "MESSAGE\ndestination:" + destination + "\n\n" + body + "\0";
    }

    @Test
    void loEscritoParaUnaFamiliaNoSaleHaciaOtra(@TempDir Path folder) throws Exception {
        File photo = Files.write(folder.resolve("foto.png"), new byte[]{1, 2, 3}).toFile();
        session.setFamilyId("lopez");
        for (int i = 0; i < 6; i++) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{}"));
        }
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.send(garcia, "Hola");
        repository.sendImage(garcia, "", photo);
        repository.edit(garcia, "m1", "Hola, familia");
        repository.delete(garcia, "m1");
        repository.loadHistory(garcia, null, 30);
        repository.export(garcia);
        repository.clear(garcia);

        for (String end : List.of("/messages", "/messages/images", "/messages/m1", "/messages/m1", "/messages?limit=30", "/export", "/clear")) {
            assertEquals("/api/v1/families/garcia/chat" + end, server.takeRequest().getPath());
        }
    }

    @Test
    void loEscritoConUnaCuentaNoSaleConOtra(@TempDir Path folder) throws Exception {
        File photo = Files.write(folder.resolve("foto.png"), new byte[]{1, 2, 3}).toFile();
        session.clear();
        session.setTokens("token-berta", "refresh-berta");
        session.setFamilyId("garcia"); // la misma familia: el servidor lo aceptaría

        for (Executable late : List.<Executable>of(() -> repository.send(garcia, "Hola"), () -> repository.sendImage(garcia, "", photo),
                () -> repository.clear(garcia), () -> repository.export(garcia))) {
            assertThrows(ApiException.class, late);
        }

        assertEquals(0, server.getRequestCount());
    }

    /** Una foto tarda: el token puede caducar y la cuenta cambiar mientras sube. */
    @Test
    void siLaCuentaCambiaMientrasSubeNoSeRepiteConLaNueva() throws Exception {
        server.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                session.clear();
                session.setTokens("token-berta", "refresh-berta");
                return new MockResponse().setResponseCode(401);
            }
        });

        ApiException error = assertThrows(ApiException.class, () -> repository.send(garcia, "Hola"));

        assertEquals(401, error.getHttpStatus());
        assertEquals(1, server.getRequestCount());
        assertEquals("Bearer token-ana", server.takeRequest().getHeader("Authorization"));
        assertEquals("token-berta", session.getAccessToken());
    }

    @Test
    void sinFamiliaNoSePideNada() {
        session.setFamilyId(null);

        assertThrows(IllegalStateException.class, () -> repository.send(session.scope(), "Hola"));
        assertEquals(0, server.getRequestCount());
    }
}
