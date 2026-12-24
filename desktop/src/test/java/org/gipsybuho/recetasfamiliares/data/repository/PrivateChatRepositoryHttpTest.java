package org.gipsybuho.recetasfamiliares.data.repository;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.PrivateChatDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.UUID;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

class PrivateChatRepositoryHttpTest {

    private Preferences prefs;
    private AppSession session;
    private MockWebServer server;
    private ApiClient client;
    private PrivateChatRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        prefs = Preferences.userRoot().node("recetas-familiares-dm-repo-test-" + UUID.randomUUID());
        prefs.clear();
        session = new AppSession(prefs);
        session.setTokens("token", "refresh");
        session.setFamilyId("fam-1");
        server = new MockWebServer();
        server.start();
        client = new ApiClient(session, server.url("/").toString());
        repository = new PrivateChatRepository(client);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (client != null) client.shutdown();
        if (server != null) server.shutdown();
        if (prefs != null && prefs.nodeExists("")) {
            prefs.removeNode();
            prefs.flush();
        }
    }

    @Test
    void listConversationsDevuelveLaBandejaOrdenadaPorActividad() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        [{"conversationId":"c1","otherUserId":"u2","otherUserDisplayName":"Ana",
                          "otherUserAvatarUrl":null,"lastMessagePreview":"Hola","lastMessageAt":"2026-07-22T10:00:00Z"}]
                        """));

        var conversations = repository.listConversations(session.scope());

        assertEquals(1, conversations.length);
        assertEquals("c1", conversations[0].conversationId());
        assertEquals("Ana", conversations[0].otherUserDisplayName());
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations", request.getPath());
    }

    @Test
    void createOrGetConversationLlamaAlEndpointWithYDevuelveLaConversacion() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"conversationId":"c1","otherUserId":"u2","otherUserDisplayName":"Ana",
                         "otherUserAvatarUrl":null,"lastMessagePreview":null,"lastMessageAt":null}
                        """));

        PrivateChatDtos.PrivateConversation created = repository.createOrGetConversation(session.scope(), "u2");

        assertEquals("c1", created.conversationId());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/with/u2", request.getPath());
    }

    @Test
    void listConversationsSinFamiliaLanzaIllegalState() {
        session.setFamilyId(null);

        assertThrows(IllegalStateException.class, () -> repository.listConversations(session.scope()));
    }

    @Test
    void createOrGetConversationPropagaApiException404SiNoEsMiembro() {
        server.enqueue(new MockResponse().setResponseCode(404).setBody("not found"));

        ApiException error = assertThrows(ApiException.class,
                () -> repository.createOrGetConversation(session.scope(), "stranger"));

        assertEquals(404, error.getHttpStatus());
    }

    @Test
    void loadHistoryPideElCursorYElLimite() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"items":[],"hasMore":false,"nextBefore":null}
                        """));

        repository.loadHistory(session.scope(), "c1", "msg-9", 30);

        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/messages?limit=30&before=msg-9",
                request.getPath());
    }

    @Test
    void sendEnviaIdYBodyYDevuelveElMensajeCreado() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"id":"m1","conversationId":"c1","authorUserId":"u1","authorDisplayName":"Yo",
                         "body":"Hola","attachments":[],"createdAt":"2026-07-22T10:00:00Z",
                         "updatedAt":"2026-07-22T10:00:00Z","syncVersion":1,"deleted":false}
                        """));

        PrivateChatDtos.PrivateMessage sent = repository.send(session.scope(), "c1", "Hola", "id-1");

        assertEquals("m1", sent.id());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/messages", request.getPath());
        String body = request.getBody().readUtf8();
        assertTrue(body.contains("\"body\":\"Hola\""));
        assertTrue(body.contains("\"id\":\"id-1\""));
    }

    @Test
    void sendVacioLanzaIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> repository.send(session.scope(), "c1", "   ", "id-1"));
    }

    @Test
    void editLlamaPutConElCuerpoNuevo() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"id":"m1","conversationId":"c1","authorUserId":"u1","authorDisplayName":"Yo",
                         "body":"Editado","attachments":[],"createdAt":"2026-07-22T10:00:00Z",
                         "updatedAt":"2026-07-22T10:05:00Z","syncVersion":2,"deleted":false}
                        """));

        repository.edit(session.scope(), "c1", "m1", "Editado");

        RecordedRequest request = server.takeRequest();
        assertEquals("PUT", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/messages/m1", request.getPath());
    }

    @Test
    void deleteLlamaDelete() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"id":"m1","conversationId":"c1","authorUserId":"u1","authorDisplayName":"Yo",
                         "body":null,"attachments":[],"createdAt":"2026-07-22T10:00:00Z",
                         "updatedAt":"2026-07-22T10:06:00Z","syncVersion":3,"deleted":true}
                        """));

        PrivateChatDtos.PrivateMessage deleted = repository.delete(session.scope(), "c1", "m1");

        assertTrue(deleted.deleted());
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/messages/m1", request.getPath());
    }

    @Test
    void clearLlamaAlEndpointDeClear() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.clear(session.scope(), "c1");

        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/clear", request.getPath());
    }

    @Test
    void exportDevuelveElHistorialCompleto() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"conversationId":"c1","exportedAt":"2026-07-22T10:10:00Z","totalMessages":0,"messages":[]}
                        """));

        var export = repository.export(session.scope(), "c1");

        assertEquals("c1", export.conversationId());
        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/families/fam-1/conversations/c1/export", request.getPath());
    }

    @Test
    void sendImageEnviaMultipartConCaptionYArchivoYDevuelveElMensajeCreado() throws Exception {
        File tempFile = File.createTempFile("chat-privado-img", ".jpg");
        tempFile.deleteOnExit();
        try {
            Files.write(tempFile.toPath(), new byte[]{1, 2, 3, 4});

            server.enqueue(new MockResponse()
                    .setResponseCode(201)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""
                            {"id":"m2","conversationId":"c1","authorUserId":"u1","authorDisplayName":"Yo",
                             "body":"Mira esto","attachments":[],"createdAt":"2026-07-22T10:00:00Z",
                             "updatedAt":"2026-07-22T10:00:00Z","syncVersion":1,"deleted":false}
                            """));

            PrivateChatDtos.PrivateMessage sent = repository.sendImage(session.scope(), "c1", "Mira esto", tempFile, "id-2");

            assertEquals("m2", sent.id());
            RecordedRequest request = server.takeRequest();
            assertEquals("POST", request.getMethod());
            assertEquals("/api/v1/families/fam-1/conversations/c1/messages/images", request.getPath());
            assertTrue(request.getHeader("Content-Type").startsWith("multipart/form-data"));
            String body = request.getBody().readUtf8();
            assertTrue(body.contains("Mira esto"));
            assertTrue(body.contains("id-2"));
            assertTrue(body.contains(tempFile.getName()));
        } finally {
            Files.deleteIfExists(tempFile.toPath());
        }
    }

    @Test
    void sendImageConArchivoInexistenteLanzaIllegalArgumentSinLlamarAlServidor() {
        File missing = new File("no-existe-" + UUID.randomUUID() + ".jpg");

        assertThrows(IllegalArgumentException.class, () -> repository.sendImage(session.scope(), "c1", "caption", missing, "id-2"));

        assertEquals(0, server.getRequestCount());
    }

    /** Lo escrito para una familia no puede acabar pidiéndose a otra. */
    @Test
    void cadaOperacionUsaLaFamiliaDeCuandoSeEmpezo() throws Exception {
        AppSession.Scope started = session.scope();
        session.setFamilyId("fam-2");
        for (int i = 0; i < 5; i++) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{}"));
        }
        server.enqueue(new MockResponse().setResponseCode(204));

        repository.createOrGetConversation(started, "u2");
        repository.send(started, "c1", "Hola", "id-1");
        repository.edit(started, "c1", "m1", "Hola otra vez");
        repository.delete(started, "c1", "m1");
        repository.export(started, "c1");
        repository.clear(started, "c1");

        for (int i = 0; i < 6; i++) {
            assertTrue(server.takeRequest().getPath().startsWith("/api/v1/families/fam-1/conversations/"));
        }
        session.clear();
        session.setTokens("otra", "otra");
        assertThrows(ApiException.class, () -> repository.send(started, "c1", "Hola", "id-1"));
        assertEquals(6, server.getRequestCount());
    }
}
