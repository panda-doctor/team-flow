package com.teamflow.realtime;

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

    public RealtimeSessionJanitor(RealtimeSessionRegistry registry) {
        this.registry = registry;
    }

    @Scheduled(fixedDelayString = "${app.realtime.session-check-ms:60000}")
    public void closeExpiredSessions() {
        int closed = registry.closeExpired(Instant.now());
        if (closed > 0) {
            log.info("Closed {} expired WebSocket sessions", closed);
        }
    }
}
