package com.teamflow.user.service;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.service.SessionRevocationService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.user.dto.SessionDto;
import com.teamflow.user.dto.UpdateProfileRequest;
import com.teamflow.user.dto.UserProfileDto;
import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 用户模块入口：用户资料读写，以及当前用户登录会话的查询与撤销。
 * 会话数据来自 refresh_sessions。
 */
@Service
public class UserService {

    private final UserMapper userMapper;
    private final RefreshSessionMapper refreshSessionMapper;
    private final SessionRevocationService sessionRevocationService;

    public UserService(UserMapper userMapper, RefreshSessionMapper refreshSessionMapper,
                       SessionRevocationService sessionRevocationService) {
        this.userMapper = userMapper;
        this.refreshSessionMapper = refreshSessionMapper;
        this.sessionRevocationService = sessionRevocationService;
    }

    public UserProfileDto profile(Long userId) {
        return UserProfileDto.from(requireUser(userId));
    }

    @Transactional
    public UserProfileDto updateProfile(Long userId, UpdateProfileRequest request) {
        requireUser(userId);
        userMapper.updateDisplayName(userId, request.displayName().trim(), Instant.now());
        return profile(userId);
    }

    public List<SessionDto> activeSessions(Long userId) {
        return refreshSessionMapper.findActiveByUser(userId, Instant.now()).stream()
                .map(SessionDto::from)
                .toList();
    }

    @Transactional
    public void revokeSession(Long userId, Long sessionId) {
        RefreshSessionEntity session = refreshSessionMapper
                .findActiveByIdAndUser(sessionId, userId, Instant.now())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "会话不存在"));
        refreshSessionMapper.lockFamily(session.getTokenFamily());
        refreshSessionMapper.revokeFamily(session.getTokenFamily());
        sessionRevocationService.closeFamilyAfterCommit(session.getTokenFamily());
    }

    private UserEntity requireUser(Long userId) {
        return userMapper.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "用户不存在"));
    }
}
