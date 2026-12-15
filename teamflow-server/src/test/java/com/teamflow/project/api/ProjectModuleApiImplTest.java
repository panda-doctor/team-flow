package com.teamflow.project.api;

import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectModuleApiImplTest {

    @Mock
    private ProjectMapper mapper;

    @Test
    void delegatesProjectReads() {
        ProjectModuleApi api = new ProjectModuleApiImpl(mapper);
        ProjectEntity project = new ProjectEntity();
        project.setId(10L);
        when(mapper.findActive(1L, 10L)).thenReturn(Optional.of(project));
        when(mapper.findActiveForShare(1L, 10L)).thenReturn(Optional.of(project));

        assertEquals(10L, api.findActive(1L, 10L).orElseThrow().getId());
        assertEquals(10L, api.findActiveForShare(1L, 10L).orElseThrow().getId());

        verify(mapper).findActive(1L, 10L);
        verify(mapper).findActiveForShare(1L, 10L);
    }
}
