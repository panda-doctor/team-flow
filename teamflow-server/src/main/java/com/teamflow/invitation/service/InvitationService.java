package com.teamflow.invitation.service;

import com.teamflow.common.crypto.Tokens;
import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.invitation.dto.CreateInvitationRequest;
import com.teamflow.invitation.dto.InvitationCreatedDto;
import com.teamflow.invitation.dto.InvitationDto;
import com.teamflow.invitation.entity.InvitationEntity;
import com.teamflow.invitation.mapper.InvitationMapper;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import com.teamflow.workspace.dto.WorkspaceDto;
import com.teamflow.workspace.entity.WorkspaceEntity;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 邀请模块入口：邀请创建、查询、撤销，以及令牌校验与接受邀请。
 * Token 只存哈希、一次性使用、7 天有效；接受时校验邮箱并在事务内复用/创建成员行。
 */
@Service
public class InvitationService {

    private static final Duration TTL = Duration.ofDays(7);

    private final InvitationMapper invitationMapper;
    private final WorkspaceMemberMapper memberMapper;
    private final UserMapper userMapper;
    private final WorkspaceAccess access;
    private final AuditService auditService;
    private final MemberRoleCache memberRoleCache;
    private final OutboxService outboxService;

    public InvitationService(InvitationMapper invitationMapper, WorkspaceMemberMapper memberMapper,
                             UserMapper userMapper, WorkspaceAccess access, AuditService auditService,
                             MemberRoleCache memberRoleCache, OutboxService outboxService) {
        this.invitationMapper = invitationMapper;
        this.memberMapper = memberMapper;
        this.userMapper = userMapper;
        this.access = access;
        this.auditService = auditService;
        this.memberRoleCache = memberRoleCache;
        this.outboxService = outboxService;
    }

    @Transactional
    public InvitationCreatedDto create(Long workspaceId, Long actorId, CreateInvitationRequest request) {
        access.requireAtLeast(workspaceId, actorId, WorkspaceRole.ADMIN);
        if (request.role() == WorkspaceRole.OWNER) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请不能授予 OWNER");
        }

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        boolean alreadyMember = memberMapper.findActiveByWorkspace(workspaceId).stream()
                .anyMatch(row -> row.getEmail().equalsIgnoreCase(email));
        if (alreadyMember) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该用户已是工作区成员");
        }
        // 自然过期的邀请必须让出 pending 唯一约束，否则同邮箱无法再次邀请。
        invitationMapper.revokeExpired(workspaceId, email);
        if (invitationMapper.countPending(workspaceId, email) > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该邮箱已有待处理邀请");
        }

        String rawToken = Tokens.randomToken();
        InvitationEntity invitation = new InvitationEntity();
        invitation.setWorkspaceId(workspaceId);
        invitation.setEmail(email);
        invitation.setRole(request.role().name());
        invitation.setTokenHash(Tokens.sha256Hex(rawToken));
        invitation.setExpiresAt(Instant.now().plus(TTL));
        invitation.setCreatedBy(actorId);
        try {
            invitationMapper.insert(invitation);
        } catch (DuplicateKeyException ex) {
            // 并发创建同一邮箱邀请时由 uk_invitation_pending 兜底，映射为 409 而不是 500
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该邮箱已有待处理邀请");
        }
        auditService.record(workspaceId, actorId, "INVITATION_CREATED", "INVITATION", invitation.getId(),
                Map.of("email", email, "role", invitation.getRole(),
                        "expiresAt", invitation.getExpiresAt().toString()));

        return new InvitationCreatedDto(invitation.getId(), email, invitation.getRole(),
                invitation.getExpiresAt(), rawToken);
    }

    public List<InvitationDto> list(Long workspaceId, Long actorId) {
        access.requireAtLeast(workspaceId, actorId, WorkspaceRole.ADMIN);
        Instant now = Instant.now();
        return invitationMapper.findPendingByWorkspace(workspaceId).stream()
                .map(entity -> InvitationDto.from(entity, now))
                .toList();
    }

    @Transactional
    public void revoke(Long workspaceId, Long actorId, Long invitationId) {
        access.requireAtLeast(workspaceId, actorId, WorkspaceRole.ADMIN);
        invitationMapper.findByIdAndWorkspace(invitationId, workspaceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "邀请不存在"));
        if (invitationMapper.markRevoked(invitationId, workspaceId) == 0) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请已接受或已撤销");
        }
        auditService.record(workspaceId, actorId, "INVITATION_REVOKED", "INVITATION", invitationId, java.util.Map.of());
    }

    @Transactional
    public WorkspaceDto accept(String rawToken, Long userId) {
        InvitationEntity invitation = invitationMapper.findByTokenHash(Tokens.sha256Hex(rawToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "邀请不存在或已失效"));
        Instant now = Instant.now();
        if (invitation.getAcceptedAt() != null) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请已被使用");
        }
        if (invitation.getRevokedAt() != null) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请已被撤销");
        }
        if (invitation.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请已过期");
        }

        WorkspaceEntity workspace = access.requireWorkspace(invitation.getWorkspaceId());
        UserEntity user = userMapper.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在"));
        if (!invitation.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "邀请邮箱与当前账号不一致");
        }
        if (memberMapper.findActive(workspace.getId(), userId).isPresent()) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "已是该工作区成员");
        }
        if (invitationMapper.markAccepted(invitation.getId()) == 0) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "邀请已被使用");
        }

        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(workspace.getId());
        member.setUserId(userId);
        member.setRole(invitation.getRole());
        memberMapper.upsert(member);
        memberRoleCache.evictAfterCommit(workspace.getId(), userId);
        auditService.record(workspace.getId(), userId, "INVITATION_ACCEPTED", "INVITATION",
                invitation.getId(), java.util.Map.of("role", invitation.getRole()));
        LinkedHashSet<Long> recipients = new LinkedHashSet<>();
        if (workspace.getOwnerId() != null) {
            recipients.add(workspace.getOwnerId());
        }
        if (invitation.getCreatedBy() != null) {
            recipients.add(invitation.getCreatedBy());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("message", user.getDisplayName() + " 已接受邀请并加入工作区「" + workspace.getName() + "」");
        data.put("memberId", userId);
        data.put("role", invitation.getRole());
        outboxService.append("INVITATION_ACCEPTED", workspace.getId(), "INVITATION",
                invitation.getId(), userId, List.copyOf(recipients), data);
        return WorkspaceDto.of(workspace, invitation.getRole());
    }
}
