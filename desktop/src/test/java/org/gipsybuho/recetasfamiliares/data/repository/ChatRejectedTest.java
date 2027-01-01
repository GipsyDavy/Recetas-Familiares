package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ChatSocket;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El servidor corta con 1008 al expulsar a alguien, y rechaza sus suscripciones si vuelve a conectar. */
class ChatRejectedTest {

    private static final String NUL = String.valueOf((char) 0);

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private ChatRepository repository;
    private ChatSocket socket;
    private final AtomicInteger rejections = new AtomicInteger();
    private final CountDownLatch closed = new CountDownLatch(1);

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-rejected-test-" + UUID.randomUUID());
        session = new AppSession(prefs);
        session.setTokens("token", "refresh");
        session.setFamilyId("fam-1");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new ChatRepository(client, session);
        repository.setRejectedListener(rejections::incrementAndGet);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (socket != null) socket.disconnect();
        client.shutdown();
        server.shutdown();
        prefs.removeNode();
        prefs.flush();
    }

    @Test
    void avisaCuandoElServidorCortaPorUnaExpulsion() throws Exception {
        connect(ws -> ws.close(1008, null));
        assertEquals(1, rejections.get());
    }

    @Test
    void avisaUnaSolaVezCuandoRechazaLasSuscripciones() throws Exception {
        connect(ws -> {
            ws.send("ERROR\nmessage:Family subscription denied\n\n" + NUL);
            ws.close(1002, null);
        });
        assertEquals(1, rejections.get());
    }

    /** Una conexión puede traer varios rechazos, y el corte detrás: con uno basta para volver a mirar las familias. */
    @Test
    void variosRechazosDeLaMismaConexionAvisanUnaVez() throws Exception {
        String rejection = "ERROR\nmessage:Family subscription denied\n\n" + NUL;
        connect(ws -> {
            ws.send(rejection + rejection);
            ws.send(rejection);
            ws.close(1008, null);
        });
        assertEquals(1, rejections.get());
    }

    /** Si las familias no se pudieron leer la primera vez, el rechazo siguiente da otra ocasión. */
    @Test
    void laConexionSiguienteVuelveAAvisar() throws Exception {
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override
            public void onMessage(WebSocket ws, String text) {
                if (text.startsWith("CONNECT")) ws.close(1008, null);
            }
        }));
        connect(ws -> ws.close(1008, null));
        assertEquals(2, rejections.get());
    }

    /** El intento ya había empezado, y espera al mismo cerrojo que quien cierra. */
    @Test
    void siSeCierraJustoCuandoTocabaVolverNoSeConecta() throws Exception {
        connect(ws -> ws.close(1001, null));
        int before = server.getRequestCount();
        synchronized (socket) {
            Thread.sleep(2_500); // el primer intento sale a los 2 segundos
            socket.disconnect();
        }
        Thread.sleep(500);
        assertEquals(before, server.getRequestCount());
    }

    @Test
    void unCorteNormalNoAvisa() throws Exception {
        connect(ws -> ws.close(1001, null));
        assertEquals(0, rejections.get());
    }

    /** Con otra familia ya abierta, el rechazo de la conexión anterior no va con ella. */
    @Test
    void noAvisaSiYaSeMiraOtraFamilia() throws Exception {
        connect(ws -> {
            session.setFamilyId("fam-2");
            ws.close(1008, null);
        });
        assertEquals(0, rejections.get());
    }

    /** Al salir de la familia o de la sesión, lo que el servidor conteste tarde ya no va con quien mira la pantalla. */
    @Test
    void noAvisaSiYaSeHaCerradoAqui() throws Exception {
        CountDownLatch subscribed = new CountDownLatch(1);
        CountDownLatch disconnections = new CountDownLatch(3); // cerrar aquí y los dos rechazos: con el segundo, el primero ya está atendido
        String rejection = "ERROR\nmessage:Family subscription denied\n\n" + NUL;
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override
            public void onMessage(WebSocket ws, String text) {
                if (text.startsWith("CONNECT")) {
                    ws.send("CONNECTED\nversion:1.2\n\n" + NUL);
                } else {
                    subscribed.countDown();
                }
            }

            @Override
            public void onClosing(WebSocket ws, int code, String reason) {
                ws.send(rejection);
                ws.send(rejection);
                ws.close(1000, null);
            }
        }));
        socket = repository.openRealtime(message -> {}, connected -> {
            if (!connected) disconnections.countDown();
        });
        assertTrue(subscribed.await(5, TimeUnit.SECONDS), "No ha llegado a suscribirse");

        socket.disconnect();

        assertTrue(disconnections.await(5, TimeUnit.SECONDS), "Los rechazos no han llegado");
        assertEquals(0, rejections.get());
    }

    /** Conecta, contesta a la primera suscripción con {@code answer} y espera al aviso de desconexión y al cierre. */
    private void connect(Consumer<WebSocket> answer) throws Exception {
        CountDownLatch serverClosed = new CountDownLatch(1);
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            private boolean answered;

            @Override
            public void onMessage(WebSocket ws, String text) {
                if (text.startsWith("CONNECT")) {
                    ws.send("CONNECTED\nversion:1.2\n\n" + NUL);
                } else if (!answered) {
                    answered = true;
                    answer.accept(ws);
                }
            }

            @Override
            public void onClosing(WebSocket ws, int code, String reason) {
                ws.close(1000, null);
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                serverClosed.countDown();
            }

            @Override
            public void onFailure(WebSocket ws, Throwable t, Response response) {
                serverClosed.countDown();
            }
        }));
        socket = repository.openRealtime(message -> {}, connected -> {
            if (!connected) closed.countDown();
        });
        assertTrue(closed.await(5, TimeUnit.SECONDS), "El cliente no ha visto el corte");
        assertTrue(serverClosed.await(5, TimeUnit.SECONDS), "El servidor no ha visto el cierre");
    }
}
