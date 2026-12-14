package com.teamflow.search;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.document.mapper.DocumentMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private DocumentMapper documentMapper;
    @Mock
    private WorkspaceAccess access;

    private SearchService service;

    @BeforeEach
    void setUp() {
        service = new SearchService(documentMapper, access);
    }

    @Test
    void rejectsEmptyAndOverlongQueries() {
        BusinessException empty = assertThrows(BusinessException.class,
                () -> service.search(1L, 2L, "   ", PageQuery.of(0, 20, null)));
        assertEquals(ErrorCode.VALIDATION_ERROR, empty.errorCode());

        BusinessException longQuery = assertThrows(BusinessException.class,
                () -> service.search(1L, 2L, "x".repeat(101), PageQuery.of(0, 20, null)));
        assertEquals(ErrorCode.VALIDATION_ERROR, longQuery.errorCode());
    }

    @Test
    void escapesLikeWildcardsAndFiltersByWorkspace() {
        when(documentMapper.countSearch(eq(1L), any())).thenReturn(0L);
        when(documentMapper.search(eq(1L), any(), eq("50%_off"), eq(20), eq(0L))).thenReturn(List.of());

        service.search(1L, 2L, "50%_off", PageQuery.of(0, 20, null));

        ArgumentCaptor<String> pattern = ArgumentCaptor.forClass(String.class);
        verify(documentMapper).countSearch(eq(1L), pattern.capture());
        assertEquals("%50\\%\\_off%", pattern.getValue());
        verify(documentMapper).search(eq(1L), eq(pattern.getValue()), eq("50%_off"), eq(20), eq(0L));
    }

    @Test
    void nonMemberCannotSearch() {
        org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "工作区不存在"))
                .when(access).requireMember(1L, 2L);

        assertThrows(BusinessException.class,
                () -> service.search(1L, 2L, "release", PageQuery.of(0, 20, null)));
        verify(documentMapper, never()).search(anyLong(), any(), any(), any(Integer.class), anyLong());
    }
}
