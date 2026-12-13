package com.teamflow.auth.service;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 令牌族撤销必须独立提交：刷新流程检测到重放后会抛异常，
 * 若与业务事务共用，撤销会被回滚，攻击者仍可继续使用已泄露的令牌。
 */
@Service
public class SessionRevocationService {

    private final RefreshSessionMapper sessionMapper;

    public SessionRevocationService(RefreshSessionMapper sessionMapper) {
        this.sessionMapper = sessionMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID tokenFamily) {
        sessionMapper.revokeFamily(tokenFamily);
    }
}
