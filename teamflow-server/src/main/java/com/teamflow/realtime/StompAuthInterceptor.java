package com.teamflow.realtime;

import com.teamflow.member.mapper.WorkspaceMemberMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * STOMP 鉴权：CONNECT 校验 Authorization 头中的 JWT 并建立 Principal；
 * SUBSCRIBE 只允许成员订阅所属工作区 topic 或自己的 /user 队列；SEND 仅允许 /app/**。
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAuthInterceptor.class);
    private static final String TOPIC_PREFIX = "/topic/workspaces/";
    private static final String USER_ATTRIBUTE = "tf.stomp.userId";

    private final JwtDecoder jwtDecoder;
    private final WorkspaceMemberMapper memberMapper;
    private final RealtimeSessionRegistry sessionRegistry;

    public StompAuthInterceptor(JwtDecoder jwtDecoder, WorkspaceMemberMapper memberMapper,
                                RealtimeSessionRegistry sessionRegistry) {
        this.jwtDecoder = jwtDecoder;
        this.memberMapper = memberMapper;
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        switch (accessor.getCommand()) {
            case CONNECT -> authenticate(accessor);
            case SUBSCRIBE -> authorizeSubscription(accessor);
            case SEND -> authorizeSend(accessor);
            default -> {
            }
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException("缺少 Bearer Token，拒绝 WebSocket 连接");
        }
        try {
            Jwt jwt = jwtDecoder.decode(header.substring(7));
            accessor.setUser(new JwtAuthenticationToken(jwt));
            if (accessor.getSessionAttributes() != null) {
                accessor.getSessionAttributes().put(USER_ATTRIBUTE, jwt.getSubject());
            }
            if (accessor.getSessionId() != null) {
                sessionRegistry.bindUser(accessor.getSessionId(), Long.valueOf(jwt.getSubject()),
                        tokenFamily(jwt), jwt.getExpiresAt());
            }
        } catch (JwtException ex) {
            throw new MessageDeliveryException("无效或过期的 Access Token");
        }
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) {
            throw new MessageDeliveryException("缺少订阅目的地");
        }
        if (destination.startsWith("/user/")) {
            if (resolveUserId(accessor) == null) {
                throw new MessageDeliveryException("未认证用户不能订阅用户队列");
            }
            return;
        }
        if (!destination.startsWith(TOPIC_PREFIX)) {
            throw new MessageDeliveryException("不允许订阅该目的地: " + destination);
        }
        Long workspaceId = parseWorkspaceId(destination);
        String userId = resolveUserId(accessor);
        if (userId == null) {
            throw new MessageDeliveryException("未认证用户不能订阅工作区 topic");
        }
        log.debug("STOMP subscribe workspace={} user={} destination={}", workspaceId, userId, destination);
        if (memberMapper.findActive(workspaceId, Long.valueOf(userId)).isEmpty()) {
            throw new MessageDeliveryException("非工作区成员不能订阅该 topic");
        }
    }

    private void authorizeSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith("/app/")) {
            throw new MessageDeliveryException("客户端只能向 /app/** 发送消息");
        }
    }

    private static Long parseWorkspaceId(String destination) {
        String rest = destination.substring(TOPIC_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0) {
            throw new MessageDeliveryException("订阅地址缺少工作区 ID");
        }
        try {
            return Long.valueOf(rest.substring(0, slash));
        } catch (NumberFormatException ex) {
            throw new MessageDeliveryException("订阅地址中的工作区 ID 非法");
        }
    }

    private static UUID tokenFamily(Jwt jwt) {
        String sid = jwt.getClaimAsString("sid");
        if (sid == null) {
            return null;
        }
        try {
            return UUID.fromString(sid);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** CONNECT 阶段把用户写入 session 属性，SUBSCRIBE 帧即使没有 Principal 也能恢复身份。 */
    private static String resolveUserId(StompHeaderAccessor accessor) {
        if (accessor.getUser() != null) {
            return accessor.getUser().getName();
        }
        Object value = accessor.getSessionAttributes() == null
                ? null
                : accessor.getSessionAttributes().get(USER_ATTRIBUTE);
        return value == null ? null : String.valueOf(value);
    }
}
