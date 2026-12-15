package com.teamflow.realtime;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 定时关闭 Access Token 已过期的 WebSocket 会话，客户端需用刷新后的 Token 重连。 */
@Component
public class RealtimeSessionJanitor {

    private static final Logger log = LoggerFactory.getLogger(RealtimeSessionJanitor.class);

    private final RealtimeSessionRegistry registry;
    private final RefreshSessionMapper sessionMapper;

    public RealtimeSessionJanitor(RealtimeSessionRegistry registry, RefreshSessionMapper sessionMapper) {
        this.registry = registry;
        this.sessionMapper = sessionMapper;
    }

    @Scheduled(fixedDelayString = "${app.realtime.session-check-ms:60000}")
    public void closeExpiredSessions() {
        Instant now = Instant.now();
        int closed = registry.closeExpired(now);
        try {
            for (RealtimeSessionRegistry.TokenFamilyRef ref : registry.activeTokenFamilies()) {
                if (!sessionMapper.isAccessSessionActive(ref.userId(), ref.tokenFamily(), now)) {
                    closed += registry.closeTokenFamily(ref.tokenFamily());
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to validate realtime session families: {}", ex.getMessage());
        }
        if (closed > 0) {
            log.info("Closed {} expired or revoked WebSocket sessions", closed);
        }
    }
}
