package com.teamflow.member.api;

import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberModuleApiImplTest {

    @Mock
    private WorkspaceMemberMapper mapper;

    @Test
    void delegatesMemberReadsAndMembershipChanges() {
        MemberModuleApi api = new MemberModuleApiImpl(mapper);
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setUserId(7L);
        MemberRow row = new MemberRow();
        row.setUserId(7L);
        row.setEmail("alice@example.com");
        when(mapper.findActive(1L, 7L)).thenReturn(Optional.of(member));
        when(mapper.findActiveForUpdate(1L, 7L)).thenReturn(Optional.of(member));
        when(mapper.findActiveByWorkspace(1L)).thenReturn(List.of(row));
        when(mapper.insert(member)).thenReturn(1);
        when(mapper.upsert(member)).thenReturn(1);
        when(mapper.updateRoleIfCurrent(1L, 7L, "MEMBER", "ADMIN")).thenReturn(1);
        when(mapper.softDeleteAllByWorkspace(1L)).thenReturn(2);

        assertTrue(api.findActive(1L, 7L).isPresent());
        assertTrue(api.findActiveForUpdate(1L, 7L).isPresent());
        assertTrue(api.hasActiveMemberWithEmail(1L, "ALICE@example.com"));
        assertFalse(api.hasActiveMemberWithEmail(1L, "bob@example.com"));
        assertEquals(List.of(7L), api.findActiveUserIds(1L));
        assertEquals(1, api.insert(member));
        assertEquals(1, api.upsert(member));
        assertEquals(1, api.updateRoleIfCurrent(1L, 7L, "MEMBER", "ADMIN"));
        assertEquals(2, api.softDeleteAllByWorkspace(1L));

        verify(mapper).findActive(1L, 7L);
        verify(mapper).findActiveForUpdate(1L, 7L);
        verify(mapper, org.mockito.Mockito.times(3)).findActiveByWorkspace(1L);
        verify(mapper).insert(member);
        verify(mapper).upsert(member);
        verify(mapper).updateRoleIfCurrent(1L, 7L, "MEMBER", "ADMIN");
        verify(mapper).softDeleteAllByWorkspace(1L);
    }
}
