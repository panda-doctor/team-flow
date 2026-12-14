package com.teamflow.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 会话注册表：记录 sessionId 对应的用户与 Access Token 过期时间。
 * 成员被移除或令牌过期时主动关闭会话，避免旧订阅继续接收工作区事件。
 */
@Component
public class RealtimeSessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(RealtimeSessionRegistry.class);
    private static final int POLICY_VIOLATION = CloseStatus.POLICY_VIOLATION.getCode();

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, SessionEntry> entries = new ConcurrentHashMap<>();

    public void register(WebSocketSession session) {
        sessions.put(session.getId(), session);
    }

    public void unregister(String sessionId) {
        sessions.remove(sessionId);
        entries.remove(sessionId);
    }

    public void bindUser(String sessionId, Long userId, Instant expiresAt) {
        WebSocketSession session = sessions.get(sessionId);
        if (session != null) {
            entries.put(sessionId, new SessionEntry(session, userId, expiresAt));
        }
    }

    public int closeUserSessions(Long userId) {
        int closed = 0;
        for (Map.Entry<String, SessionEntry> entry : Map.copyOf(entries).entrySet()) {
            SessionEntry value = entry.getValue();
            if (userId.equals(value.userId()) && close(entry.getKey(), value.session(), "member removed")) {
                closed++;
            }
        }
        return closed;
    }

    public int closeExpired(Instant now) {
        int closed = 0;
        for (Map.Entry<String, SessionEntry> entry : Map.copyOf(entries).entrySet()) {
            SessionEntry value = entry.getValue();
            if (value.expiresAt() != null && !value.expiresAt().isAfter(now)
                    && close(entry.getKey(), value.session(), "token expired")) {
                closed++;
            }
        }
        return closed;
    }

    public int size() {
        return entries.size();
    }

    private boolean close(String sessionId, WebSocketSession session, String reason) {
        try {
            if (session.isOpen()) {
                session.close(new CloseStatus(POLICY_VIOLATION, reason));
            }
            sessions.remove(sessionId);
            entries.remove(sessionId);
            return true;
        } catch (IOException ex) {
            log.warn("Failed to close WebSocket session {}: {}", sessionId, ex.getMessage());
            return false;
        }
    }

    private record SessionEntry(WebSocketSession session, Long userId, Instant expiresAt) {
    }
}
