package com.teamflow.auth.api;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthSessionModuleApiImpl implements AuthSessionModuleApi {

    private final RefreshSessionMapper mapper;

    public AuthSessionModuleApiImpl(RefreshSessionMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean isAccessSessionActive(Long userId, UUID tokenFamily, Instant now) {
        return mapper.isAccessSessionActive(userId, tokenFamily, now);
    }

    @Override
    public List<RefreshSessionEntity> findActiveByUser(Long userId, Instant now) {
        return mapper.findActiveByUser(userId, now);
    }

    @Override
    public Optional<RefreshSessionEntity> findActiveByIdAndUser(Long id, Long userId, Instant now) {
        return mapper.findActiveByIdAndUser(id, userId, now);
    }

    @Override
    public boolean lockFamily(UUID tokenFamily) {
        return mapper.lockFamily(tokenFamily);
    }

    @Override
    public int revokeFamily(UUID tokenFamily) {
        return mapper.revokeFamily(tokenFamily);
    }
}
