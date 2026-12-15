package com.teamflow.auth.service;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.realtime.RealtimeSessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * 令牌族撤销必须独立提交：刷新流程检测到重放后会抛异常，
 * 若与业务事务共用，撤销会被回滚，攻击者仍可继续使用已泄露的令牌。
 */
@Service
public class SessionRevocationService {

    private final RefreshSessionMapper sessionMapper;
    private final RealtimeSessionRegistry sessionRegistry;

    public SessionRevocationService(RefreshSessionMapper sessionMapper,
                                    RealtimeSessionRegistry sessionRegistry) {
        this.sessionMapper = sessionMapper;
        this.sessionRegistry = sessionRegistry;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID tokenFamily) {
        sessionMapper.revokeFamily(tokenFamily);
        closeFamilyAfterCommit(tokenFamily);
    }

    /** 将同一令牌族的 WebSocket 会话在事务提交后关闭，避免旧订阅继续接收事件。 */
    public void closeFamilyAfterCommit(UUID tokenFamily) {
        Runnable close = () -> sessionRegistry.closeTokenFamily(tokenFamily);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    close.run();
                }
            });
        } else {
            close.run();
        }
    }
}
