package com.teamflow.domain.task;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.TaskStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 领域模块入口：业务枚举与任务状态机等不依赖框架的领域规则。
 * 本类实现状态转换矩阵，转移规则以 docs/TECHNICAL_DESIGN.md 7.1 为准。
 */
public final class TaskStateMachine {

    private static final Map<TaskStatus, Set<TaskStatus>> ALLOWED = new EnumMap<>(TaskStatus.class);

    static {
        ALLOWED.put(TaskStatus.TODO, EnumSet.of(TaskStatus.IN_PROGRESS, TaskStatus.CANCELLED));
        ALLOWED.put(TaskStatus.IN_PROGRESS,
                EnumSet.of(TaskStatus.TODO, TaskStatus.BLOCKED, TaskStatus.DONE));
        ALLOWED.put(TaskStatus.BLOCKED, EnumSet.of(TaskStatus.IN_PROGRESS, TaskStatus.CANCELLED));
        ALLOWED.put(TaskStatus.DONE, EnumSet.of(TaskStatus.IN_PROGRESS));
        ALLOWED.put(TaskStatus.CANCELLED, EnumSet.of(TaskStatus.TODO));
    }

    private TaskStateMachine() {
    }

    public static boolean canTransit(TaskStatus from, TaskStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void requireTransition(TaskStatus from, TaskStatus to) {
        if (!canTransit(from, to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot transit task status from " + from + " to " + to);
        }
    }
}
