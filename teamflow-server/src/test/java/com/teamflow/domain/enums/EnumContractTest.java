package com.teamflow.domain.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 枚举取值与 docs/TECHNICAL_DESIGN.md 5.6 及 Flyway CHECK 约束的契约测试。
 * 任一处新增取值时，必须同步迁移脚本与文档，并更新本测试。
 */
class EnumContractTest {

    @Test
    void enumValuesMatchDocumentedSchema() {
        assertEquals(List.of("ACTIVE", "DISABLED"), names(UserStatus.values()));
        assertEquals(List.of("ACTIVE", "ARCHIVED"), names(ProjectStatus.values()));
        assertEquals(List.of("TODO", "IN_PROGRESS", "BLOCKED", "DONE", "CANCELLED"), names(TaskStatus.values()));
        assertEquals(List.of("LOW", "MEDIUM", "HIGH", "URGENT"), names(TaskPriority.values()));
        assertEquals(List.of("OWNER", "ADMIN", "MANAGER", "MEMBER", "VIEWER"), names(WorkspaceRole.values()));
        assertEquals(List.of("PENDING", "ACCEPTED", "REVOKED", "EXPIRED"), names(InvitationStatus.values()));
        assertEquals(List.of("TASK_ASSIGNED", "TASK_STATUS_CHANGED", "COMMENT_ADDED",
                "INVITATION_ACCEPTED", "MEMBER_ROLE_CHANGED"), names(NotificationType.values()));
        assertEquals(List.of("PENDING", "PUBLISHED", "DEAD"), names(OutboxEventStatus.values()));
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }
}
