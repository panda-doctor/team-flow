package com.teamflow.comment.api;

import com.teamflow.comment.entity.CommentEntity;
import com.teamflow.comment.mapper.CommentMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentModuleApiImplTest {

    @Mock
    private CommentMapper mapper;

    @Test
    void reportsWhetherCommentIsActive() {
        CommentModuleApi api = new CommentModuleApiImpl(mapper);
        when(mapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(new CommentEntity()));
        when(mapper.findActive(1L, 10L, 51L)).thenReturn(Optional.empty());

        assertTrue(api.isActive(1L, 10L, 50L));
        assertFalse(api.isActive(1L, 10L, 51L));

        verify(mapper).findActive(1L, 10L, 50L);
        verify(mapper).findActive(1L, 10L, 51L);
    }
}
