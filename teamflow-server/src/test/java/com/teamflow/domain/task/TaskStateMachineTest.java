package com.teamflow.domain.task;

import com.teamflow.common.error.BusinessException;
import com.teamflow.domain.enums.TaskStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 状态机矩阵测试；任一处转移规则调整时，必须同步 docs/TECHNICAL_DESIGN.md 7.1。 */
class TaskStateMachineTest {

    @Test
    void allowsEveryTransitionInTheDocumentedMatrix() {
        assertTrue(TaskStateMachine.canTransit(TaskStatus.TODO, TaskStatus.IN_PROGRESS));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.TODO, TaskStatus.CANCELLED));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.IN_PROGRESS, TaskStatus.TODO));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.IN_PROGRESS, TaskStatus.BLOCKED));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.IN_PROGRESS, TaskStatus.DONE));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.BLOCKED, TaskStatus.CANCELLED));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.DONE, TaskStatus.IN_PROGRESS));
        assertTrue(TaskStateMachine.canTransit(TaskStatus.CANCELLED, TaskStatus.TODO));
    }

    @Test
    void rejectsTransitionsOutsideTheMatrix() {
        assertFalse(TaskStateMachine.canTransit(TaskStatus.TODO, TaskStatus.DONE));
        assertFalse(TaskStateMachine.canTransit(TaskStatus.TODO, TaskStatus.BLOCKED));
        assertFalse(TaskStateMachine.canTransit(TaskStatus.CANCELLED, TaskStatus.DONE));
        assertFalse(TaskStateMachine.canTransit(TaskStatus.DONE, TaskStatus.TODO));
        assertFalse(TaskStateMachine.canTransit(TaskStatus.BLOCKED, TaskStatus.DONE));
    }

    @Test
    void rejectsSameStatusAndNullArguments() {
        for (TaskStatus status : TaskStatus.values()) {
            assertFalse(TaskStateMachine.canTransit(status, status));
        }
        assertFalse(TaskStateMachine.canTransit(null, TaskStatus.TODO));
        assertFalse(TaskStateMachine.canTransit(TaskStatus.TODO, null));
    }

    @Test
    void requireTransitionThrowsWithStableErrorCode() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> TaskStateMachine.requireTransition(TaskStatus.TODO, TaskStatus.DONE));
        assertEquals("INVALID_STATE_TRANSITION", ex.errorCode().name());
        assertEquals(409, ex.errorCode().httpStatus().value());
    }
}
