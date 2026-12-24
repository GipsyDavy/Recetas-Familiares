package org.gipsybuho.recetasfamiliares.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.gipsybuho.recetasfamiliares.auth.AccountActionTokenService;
import org.gipsybuho.recetasfamiliares.auth.AccountEmailService;
import org.gipsybuho.recetasfamiliares.auth.AuthException;
import org.gipsybuho.recetasfamiliares.auth.AuthService;
import org.gipsybuho.recetasfamiliares.auth.DeleteAccountRequest;
import org.gipsybuho.recetasfamiliares.auth.RefreshTokenService;
import org.gipsybuho.recetasfamiliares.dm.PrivateConversationEntity;
import org.gipsybuho.recetasfamiliares.dm.PrivateConversationRepository;
import org.gipsybuho.recetasfamiliares.families.FamilyMemberEntity;
import org.gipsybuho.recetasfamiliares.families.FamilyMemberRepository;
import org.gipsybuho.recetasfamiliares.families.FamilyRepository;
import org.gipsybuho.recetasfamiliares.families.FamilyService;
import org.gipsybuho.recetasfamiliares.favorites.FavoriteRecipeRepository;
import org.gipsybuho.recetasfamiliares.menus.MenuItemRepository;
import org.gipsybuho.recetasfamiliares.notes.FamilyNoteRepository;
import org.gipsybuho.recetasfamiliares.photos.FileStorageService;
import org.gipsybuho.recetasfamiliares.presence.PresenceDisconnectListener;
import org.gipsybuho.recetasfamiliares.presence.PresencePublisher;
import org.gipsybuho.recetasfamiliares.presence.PresenceRegistry;
import org.gipsybuho.recetasfamiliares.recipes.RecipeRepository;
import org.gipsybuho.recetasfamiliares.recipes.StarterRecipeSeeder;
import org.gipsybuho.recetasfamiliares.security.JwtService;
import org.gipsybuho.recetasfamiliares.shopping.ShoppingListRepository;
import org.gipsybuho.recetasfamiliares.stock.StockItemRepository;
import org.gipsybuho.recetasfamiliares.users.UserEntity;
import org.gipsybuho.recetasfamiliares.users.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

// Endpoint y broker reales, sin red ni base de datos.
@SpringJUnitWebConfig(MemberExpulsionTest.Config.class)
@MockitoBean(types = {FamilyRepository.class, UserRepository.class, RefreshTokenService.class,
        AccountActionTokenService.class, AccountEmailService.class, RecipeRepository.class,
        StockItemRepository.class, MenuItemRepository.class, ShoppingListRepository.class,
        FamilyNoteRepository.class, FavoriteRecipeRepository.class, PasswordEncoder.class,
        FileStorageService.class, StarterRecipeSeeder.class})
class MemberExpulsionTest {

    @TestConfiguration
    @EnableTransactionManagement
    @Import({WebSocketConfig.class, ChatSessions.class, ChatStompAuthChannelInterceptor.class, FamilyService.class, AuthService.class,
            PresenceDisconnectListener.class, PresenceRegistry.class})
    static class Config {
        @Bean
        AbstractPlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override protected Object doGetTransaction() { return new Object(); }
                @Override protected boolean isExistingTransaction(Object tx) {
                    return TransactionSynchronizationManager.isActualTransactionActive();
                }
                @Override protected void doBegin(Object tx, TransactionDefinition definition) {}
                @Override protected void doCommit(DefaultTransactionStatus status) {}
                @Override protected void doRollback(DefaultTransactionStatus status) {}
            };
        }
    }

    @MockitoBean JwtService jwt;
    @MockitoBean FamilyMemberRepository members;
    @MockitoBean PrivateConversationRepository conversations;
    @MockitoBean PresencePublisher publisher;
    @Autowired FamilyService families;
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired PresenceRegistry presence;
    @Autowired SimpleUrlHandlerMapping mapping;
    @Autowired SimpleBrokerMessageHandler broker;
    @Autowired AbstractPlatformTransactionManager transactions;
    private WebSocketHandler handler;
    private final List<WebSocketSession> opened = new ArrayList<>();

    @BeforeEach
    void setUp() {
        handler = ((WebSocketHttpRequestHandler) mapping.getUrlMap().get("/ws")).getWebSocketHandler();
        when(jwt.validateAndGetUserId("a")).thenReturn("member");
        when(jwt.validateAndGetUserId("b")).thenReturn("other");
        when(members.existsByFamily_IdAndUser_IdAndRoleInAndDeletedFalse(eq("f"), eq("owner"), any()))
                .thenReturn(true);
        when(members.findMemberWithUserByFamilyIdAndUserId("f", "member"))
                .thenReturn(Optional.of(mock(FamilyMemberEntity.class)));
        when(members.existsByFamily_IdAndUser_IdAndDeletedFalse(eq("f"), any())).thenReturn(true);
    }

    @AfterEach
    void disconnect() throws Exception {
        for (var session : opened) {
            handler.afterConnectionClosed(session, CloseStatus.NORMAL);
        }
    }

    @Test
    void closesOnlyTargetAfterCommitAndPublishesOfflineOnce() throws Exception {
        var phone = connect("phone", "a");
        var desktop = connect("desktop", "a");
        var other = connect("other", "b");
        subscribe(phone, "f");
        subscribe(desktop, "f");
        subscribe(other, "f");
        clearInvocations(publisher);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            remove();
            assertOpen(phone);
            assertOpen(desktop);
        });
        verify(phone, timeout(5000)).close(any());
        verify(desktop, timeout(5000)).close(any());
        assertOpen(other);
        handler.afterConnectionClosed(phone, CloseStatus.NORMAL);
        assertThat(presence.onlineUserIds("f")).containsExactly("other");
        verify(publisher).publish("f");
        assertThat(subscribers("f")).containsOnlyKeys("other");
    }

    @Test
    void deletingTheAccountClosesItsChatsAndOnlyThem() throws Exception {
        when(users.findByIdAndDeletedFalse("member")).thenReturn(Optional.of(new UserEntity("a@example.test", "Ana", "hash")));
        when(passwords.matches("secreta", "hash")).thenReturn(true);
        when(passwords.encode(any())).thenReturn("otra");
        var phone = connect("phone", "a");
        var other = connect("other", "b");
        subscribe(phone, "f");
        subscribe(other, "f");

        assertThatThrownBy(() -> auth.deleteAccount("member", new DeleteAccountRequest("mala"))).isInstanceOf(AuthException.class);
        assertOpen(phone);

        auth.deleteAccount("member", new DeleteAccountRequest("secreta"));

        verify(phone, timeout(5000)).close(CloseStatus.POLICY_VIOLATION);
        assertOpen(other);
        assertThat(presence.onlineUserIds("f")).containsExactly("other");
        assertThat(subscribers("f")).containsOnlyKeys("other");
    }

    @Test
    void disconnectsAllTopicsAndForgetsPreviouslyClosedSessions() throws Exception {
        var old = connect("old", "a");
        handler.afterConnectionClosed(old, CloseStatus.NORMAL);
        var active = connect("active", "a");
        var conversation = mock(PrivateConversationEntity.class);
        when(conversation.hasParticipant("member")).thenReturn(true);
        when(conversation.getFamilyId()).thenReturn("f");
        when(conversations.findByIdAndDeletedFalse("dm")).thenReturn(Optional.of(conversation));
        var topics = List.of("/topic/families/f/chat", "/topic/families/f/activity", "/topic/conversations/dm");
        for (String topic : topics) {
            subscribeTo(active, topic);
            assertThat(subscribersOf(topic)).containsOnlyKeys("active");
        }
        remove();
        assertOpen(old);
        verify(active, timeout(5000)).close(CloseStatus.POLICY_VIOLATION);
        for (String topic : topics) {
            assertThat(subscribersOf(topic)).isEmpty();
        }
    }

    @Test
    void rollbackKeepsSessionAndPresence() throws Exception {
        var phone = connect("phone", "a");
        subscribe(phone, "f");
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            remove();
            status.setRollbackOnly();
        });
        assertOpen(phone);
        assertThat(presence.onlineUserIds("f")).containsExactly("member");
    }

    @Test
    void failedTransportCloseStillDisconnectsBrokerAndOtherDevices() throws Exception {
        var broken = connect("broken", "a");
        var desktop = connect("desktop", "a");
        subscribe(broken, "f");
        doThrow(new IOException()).when(broken).close(any());
        remove();
        verify(broken, timeout(5000)).close(any());
        verify(desktop, timeout(5000)).close(any());
        subscribe(broken, "f");
        assertThat(subscribers("f")).isEmpty();
        assertThat(presence.onlineUserIds("f")).isEmpty();
    }

    @Test
    void closeCallbackDoesNotWaitForFrameAndCleanupRunsOnceAfterIt() throws Exception {
        var phone = connect("callback", "a");
        var reading = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        when(members.existsByFamily_IdAndUser_IdAndDeletedFalse("f", "member")).thenAnswer(call -> {
            reading.countDown();
            assertThat(resume.await(10, TimeUnit.SECONDS)).isTrue();
            return true;
        });
        try (var executor = Executors.newFixedThreadPool(2)) {
            var frame = executor.submit(() -> { subscribe(phone, "f"); return null; });
            try {
                assertThat(reading.await(5, TimeUnit.SECONDS)).isTrue();
                executor.submit(() -> {
                    handler.afterConnectionClosed(phone, CloseStatus.NORMAL);
                    handler.afterConnectionClosed(phone, CloseStatus.NORMAL);
                    return null;
                }).get(3, TimeUnit.SECONDS);
            } finally {
                resume.countDown();
            }
            frame.get(5, TimeUnit.SECONDS);
        }
        assertThat(subscribers("f")).isEmpty();
        assertThat(presence.onlineUserIds("f")).isEmpty();
        verify(publisher, times(2)).publish("f");
    }

    @Test
    void slowTransportDoesNotHoldCommitOrOtherDevices() throws Exception {
        var phone = connect("slow", "a");
        var desktop = connect("fast", "a");
        subscribe(phone, "f");
        subscribe(desktop, "f");
        var started = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        doAnswer(call -> {
            started.countDown();
            resume.await(10, TimeUnit.SECONDS);
            return null;
        }).when(phone).close(any());
        try (var executor = Executors.newSingleThreadExecutor()) {
            var commit = executor.submit(this::remove);
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                commit.get(3, TimeUnit.SECONDS);
                assertThat(subscribers("f")).isEmpty();
                assertThat(presence.onlineUserIds("f")).isEmpty();
                verify(desktop, timeout(3000)).close(CloseStatus.POLICY_VIOLATION);
            } finally {
                resume.countDown();
            }
        }
    }

    @Test
    void reentrantCloseDuringErrorIsDeferredUntilFrameReturns() throws Exception {
        var delegate = mock(WebSocketHandler.class);
        var socket = mock(WebSocketSession.class);
        when(socket.isOpen()).thenReturn(true);
        when(socket.getId()).thenReturn("reentrant");
        var decorated = new ChatSessions().decorate(delegate);
        decorated.afterConnectionEstablished(socket);
        doAnswer(call -> {
            decorated.afterConnectionClosed(socket, CloseStatus.PROTOCOL_ERROR);
            return null;
        }).when(socket).close(any());
        doAnswer(call -> {
            WebSocketSession connection = call.getArgument(0);
            connection.close(CloseStatus.PROTOCOL_ERROR);
            verify(delegate, never()).afterConnectionClosed(any(), any());
            return null;
        }).when(delegate).handleMessage(any(), any());
        decorated.handleMessage(socket, new TextMessage("error"));
        decorated.afterConnectionClosed(socket, CloseStatus.NORMAL);
        verify(delegate).afterConnectionClosed(any(), eq(CloseStatus.PROTOCOL_ERROR));
    }

    @Test
    void alreadyClosedSessionIsNotRegistered() throws Exception {
        var delegate = mock(WebSocketHandler.class);
        var socket = mock(WebSocketSession.class);
        var decorated = new ChatSessions().decorate(delegate);
        decorated.afterConnectionEstablished(socket);
        verify(delegate, never()).afterConnectionEstablished(any());
    }

    @Test
    void staleMembershipReadCannotRecreatePresenceOrSubscription() throws Exception {
        var phone = connect("phone", "a");
        var reading = new CountDownLatch(1);
        var closing = new CountDownLatch(1);
        var overlapped = new AtomicBoolean();
        when(members.existsByFamily_IdAndUser_IdAndDeletedFalse("f", "member")).thenAnswer(call -> {
            reading.countDown();
            overlapped.set(closing.await(5, TimeUnit.SECONDS));
            return true;
        });
        doAnswer(call -> { closing.countDown(); return null; }).when(phone).close(any());
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = executor.submit(() -> { subscribe(phone, "f"); return null; });
            assertThat(reading.await(5, TimeUnit.SECONDS)).isTrue();
            remove();
            pending.get(6, TimeUnit.SECONDS);
        }
        assertThat(overlapped).isTrue();
        verify(phone, timeout(5000)).close(CloseStatus.POLICY_VIOLATION);
        assertThat(subscribers("f")).isEmpty();
        assertThat(presence.onlineUserIds("f")).isEmpty();
    }

    @Test
    void connectFinishingAfterRemovalMustAuthorizeAgainstCurrentMembership() throws Exception {
        when(jwt.validateAndGetUserId("a")).thenAnswer(call -> {
            remove();
            return "member";
        });
        when(members.existsByFamily_IdAndUser_IdAndDeletedFalse("f", "member")).thenReturn(false);
        when(members.existsByFamily_IdAndUser_IdAndDeletedFalse("g", "member")).thenReturn(true);
        var phone = connect("phone", "a");
        subscribe(phone, "g");
        assertThat(presence.onlineUserIds("g")).containsExactly("member");
        subscribe(phone, "f");
        verify(members).existsByFamily_IdAndUser_IdAndDeletedFalse("f", "member");
        assertThat(presence.onlineUserIds("f")).isEmpty();
        assertThat(subscribers("f")).isEmpty();
    }

    private void remove() {
        families.removeMember("f", "member", "owner");
    }

    private static void assertOpen(WebSocketSession session) {
        try {
            verify(session, never()).close(any());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private WebSocketSession connect(String id, String token) throws Exception {
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        when(session.getAttributes()).thenReturn(new HashMap<>());
        when(session.getAcceptedProtocol()).thenReturn("v12.stomp");
        handler.afterConnectionEstablished(session);
        opened.add(session);
        handler.handleMessage(session, new TextMessage(
                "CONNECT\naccept-version:1.2\nAuthorization:Bearer " + token + "\n\n\0"));
        // Esperar el CONNECTED antes de configurar el cierre en el mismo mock.
        verify(session, timeout(5000)).sendMessage(any());
        return session;
    }

    private void subscribe(WebSocketSession session, String family) throws Exception {
        subscribeTo(session, "/topic/families/" + family + "/presence");
    }

    private void subscribeTo(WebSocketSession session, String topic) throws Exception {
        handler.handleMessage(session, new TextMessage("SUBSCRIBE\nid:" + topic
                + "\ndestination:" + topic + "\n\n\0"));
    }

    private Map<String, ?> subscribers(String family) {
        return subscribersOf("/topic/families/" + family + "/presence");
    }

    private Map<String, ?> subscribersOf(String topic) {
        var headers = SimpMessageHeaderAccessor.create();
        headers.setDestination(topic);
        return broker.getSubscriptionRegistry().findSubscriptions(
                MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders()));
    }
}
