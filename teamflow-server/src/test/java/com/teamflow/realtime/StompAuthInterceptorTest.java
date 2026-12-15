package com.teamflow.realtime;

import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class StompAuthInterceptorTest {

    @Mock
    private JwtDecoder jwtDecoder;
    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private RealtimeSessionRegistry sessionRegistry;

    private StompAuthInterceptor interceptor;
    private final MessageChannel channel = mock(MessageChannel.class);
    private final Jwt jwt = Jwt.withTokenValue("token")
            .header("alg", "HS256")
            .subject("7")
            .claim("sid", UUID.fromString("11111111-1111-1111-1111-111111111111"))
            .build();

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthInterceptor(jwtDecoder, memberMapper, sessionRegistry);
    }

    @Test
    void connectWithValidTokenEstablishesPrincipal() {
        when(jwtDecoder.decode("token")).thenReturn(jwt);
        StompHeaderAccessor accessor = frame(StompCommand.CONNECT);
        accessor.setSessionId("s1");
        accessor.setNativeHeader("Authorization", "Bearer token");

        interceptor.preSend(message(accessor), channel);

        assertNotNull(accessor.getUser());
        assertEquals("7", accessor.getUser().getName());
        verify(sessionRegistry).bindUser(eq("s1"), eq(7L),
                eq(UUID.fromString("11111111-1111-1111-1111-111111111111")), any());
    }

    @Test
    void connectWithoutTokenIsRejected() {
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(message(frame(StompCommand.CONNECT)), channel));
    }

    @Test
    void connectWithInvalidTokenIsRejected() {
        when(jwtDecoder.decode("bad")).thenThrow(new JwtException("invalid"));
        StompHeaderAccessor accessor = frame(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer bad");

        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(message(accessor), channel));
    }

    @Test
    void subscribeOtherWorkspaceIsRejectedForNonMember() {
        StompHeaderAccessor accessor = frame(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/workspaces/9/tasks");
        accessor.setUser(new JwtAuthenticationToken(jwt));
        when(memberMapper.findActive(9L, 7L)).thenReturn(Optional.empty());

        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(message(accessor), channel));
    }

    @Test
    void subscribeOwnWorkspaceIsAllowedForMember() {
        StompHeaderAccessor accessor = frame(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/workspaces/9/comments");
        accessor.setUser(new JwtAuthenticationToken(jwt));
        when(memberMapper.findActive(9L, 7L)).thenReturn(Optional.of(member()));

        interceptor.preSend(message(accessor), channel);
    }

    @Test
    void sendToTopicIsRejected() {
        StompHeaderAccessor accessor = frame(StompCommand.SEND);
        accessor.setDestination("/topic/workspaces/9/tasks");

        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(message(accessor), channel));
    }

    @Test
    void sendToAppDestinationIsAllowed() {
        StompHeaderAccessor accessor = frame(StompCommand.SEND);
        accessor.setDestination("/app/ping");

        interceptor.preSend(message(accessor), channel);
    }

    private static StompHeaderAccessor frame(StompCommand command) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setLeaveMutable(true);
        return accessor;
    }

    private static Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static WorkspaceMemberEntity member() {
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(9L);
        member.setUserId(7L);
        member.setRole("MEMBER");
        return member;
    }
}
