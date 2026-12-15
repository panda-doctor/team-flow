package com.teamflow.task.api;

import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskModuleApiImplTest {

    @Mock
    private TaskMapper mapper;

    @Test
    void delegatesActiveTaskReadsAndAssigneeCleanup() {
        TaskModuleApi api = new TaskModuleApiImpl(mapper);
        TaskEntity task = new TaskEntity();
        task.setId(10L);
        when(mapper.findActive(1L, 10L)).thenReturn(Optional.of(task));
        when(mapper.clearAssignee(1L, 2L)).thenReturn(List.of(task));

        assertEquals(10L, api.findActive(1L, 10L).orElseThrow().getId());
        assertEquals(List.of(task), api.clearAssignee(1L, 2L));

        verify(mapper).findActive(1L, 10L);
        verify(mapper).clearAssignee(1L, 2L);
    }
}
