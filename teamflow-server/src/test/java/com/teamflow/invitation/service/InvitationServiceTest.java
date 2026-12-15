package com.teamflow.invitation.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.invitation.dto.CreateInvitationRequest;
import com.teamflow.invitation.dto.InvitationCreatedDto;
import com.teamflow.invitation.entity.InvitationEntity;
import com.teamflow.invitation.mapper.InvitationMapper;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import com.teamflow.workspace.entity.WorkspaceEntity;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {

    @Mock
    private InvitationMapper invitationMapper;
    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private AuditService auditService;
    @Mock
    private MemberRoleCache memberRoleCache;
    @Mock
    private OutboxService outboxService;

    private InvitationService service;

    @BeforeEach
    void setUp() {
        service = new InvitationService(invitationMapper, memberMapper, userMapper, access, auditService,
                memberRoleCache, outboxService);
    }

    @Test
    void rejectsOwnerRoleInvitation() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 100L, new CreateInvitationRequest("bob@example.com", WorkspaceRole.OWNER)));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void rejectsInvitingExistingMember() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of(memberRow("bob@example.com")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 100L, new CreateInvitationRequest("Bob@Example.com", WorkspaceRole.MEMBER)));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(invitationMapper, never()).insert(any());
    }

    @Test
    void rejectsDuplicatePendingInvitation() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of());
        when(invitationMapper.countPending(1L, "bob@example.com")).thenReturn(1);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 100L, new CreateInvitationRequest("bob@example.com", WorkspaceRole.MEMBER)));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void mapsConcurrentDuplicateInsertTo409() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of());
        when(invitationMapper.countPending(1L, "bob@example.com")).thenReturn(0);
        when(invitationMapper.insert(any())).thenThrow(new DuplicateKeyException("uk_invitation_pending"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 100L, new CreateInvitationRequest("bob@example.com", WorkspaceRole.MEMBER)));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void revokesExpiredInvitationBeforeCreatingReplacement() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of());
        when(invitationMapper.revokeExpired(1L, "bob@example.com")).thenReturn(1);
        when(invitationMapper.countPending(1L, "bob@example.com")).thenReturn(0);
        when(invitationMapper.insert(any())).thenAnswer(invocation -> {
            InvitationEntity inserted = invocation.getArgument(0);
            inserted.setId(9L);
            return 1;
        });

        InvitationCreatedDto created = service.create(1L, 100L,
                new CreateInvitationRequest("bob@example.com", WorkspaceRole.MEMBER));

        assertEquals(9L, created.id());
        var order = inOrder(invitationMapper);
        order.verify(invitationMapper).revokeExpired(1L, "bob@example.com");
        order.verify(invitationMapper).countPending(1L, "bob@example.com");
    }

    @Test
    void acceptsValidInvitationAndUpsertsMember() {
        InvitationEntity invitation = invitation(Instant.now().plusSeconds(3600));
        when(invitationMapper.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));
        when(access.requireWorkspace(1L)).thenReturn(workspace());
        when(userMapper.findById(200L)).thenReturn(Optional.of(user(200L, "bob@example.com")));
        when(memberMapper.findActive(1L, 200L)).thenReturn(Optional.empty());
        when(invitationMapper.markAccepted(5L)).thenReturn(1);

        var dto = service.accept("raw-token", 200L);

        assertEquals(WorkspaceRole.MEMBER.name(), dto.role());
        verify(memberMapper).upsert(any(WorkspaceMemberEntity.class));
        verify(outboxService).append(eq("INVITATION_ACCEPTED"), eq(1L), eq("INVITATION"), eq(5L),
                eq(200L), eq(List.of(100L)), anyMap());
    }

    @Test
    void rejectsExpiredInvitation() {
        when(invitationMapper.findByTokenHash(anyString()))
                .thenReturn(Optional.of(invitation(Instant.now().minusSeconds(60))));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.accept("raw-token", 200L));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void rejectsEmailMismatch() {
        when(invitationMapper.findByTokenHash(anyString()))
                .thenReturn(Optional.of(invitation(Instant.now().plusSeconds(3600))));
        when(access.requireWorkspace(1L)).thenReturn(workspace());
        when(userMapper.findById(300L)).thenReturn(Optional.of(user(300L, "dave@example.com")));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.accept("raw-token", 300L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
        verify(memberMapper, never()).upsert(any());
    }

    @Test
    void rejectsAlreadyAcceptedInvitation() {
        InvitationEntity invitation = invitation(Instant.now().plusSeconds(3600));
        invitation.setAcceptedAt(Instant.now());
        when(invitationMapper.findByTokenHash(anyString())).thenReturn(Optional.of(invitation));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.accept("raw-token", 200L));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    private static InvitationEntity invitation(Instant expiresAt) {
        InvitationEntity entity = new InvitationEntity();
        entity.setId(5L);
        entity.setWorkspaceId(1L);
        entity.setEmail("bob@example.com");
        entity.setRole(WorkspaceRole.MEMBER.name());
        entity.setCreatedBy(100L);
        entity.setExpiresAt(expiresAt);
        return entity;
    }

    private static WorkspaceEntity workspace() {
        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setId(1L);
        entity.setName("Team");
        entity.setOwnerId(100L);
        return entity;
    }

    private static UserEntity user(Long id, String email) {
        UserEntity entity = new UserEntity();
        entity.setId(id);
        entity.setEmail(email);
        entity.setDisplayName("User");
        return entity;
    }

    private static WorkspaceMemberEntity member(Long userId, WorkspaceRole role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(1L);
        entity.setUserId(userId);
        entity.setRole(role.name());
        return entity;
    }

    private static MemberRow memberRow(String email) {
        MemberRow row = new MemberRow();
        row.setEmail(email);
        return row;
    }
}
