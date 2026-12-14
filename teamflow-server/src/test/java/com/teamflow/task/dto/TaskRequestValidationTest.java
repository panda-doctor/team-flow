package com.teamflow.task.dto;

import com.teamflow.domain.enums.TaskPriority;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 更新任务采用 PUT 全量语义：title、priority、version 必填；
 * description / assigneeId / dueDate 传 null 表示清空，避免省略字段被静默重置。
 */
class TaskRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void updateRequiresPriorityAndVersion() {
        UpdateTaskRequest request = new UpdateTaskRequest("Title", null, null, null, null, null);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void validUpdatePassesValidation() {
        UpdateTaskRequest request = new UpdateTaskRequest("Title", "desc", TaskPriority.HIGH, 2L, null, 3L);

        assertTrue(validator.validate(request).isEmpty());
    }
}
