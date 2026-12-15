package com.teamflow.comment.api;

/**
 * 评论模块跨模块 API。其他模块只能通过本接口确认评论是否仍可见，不得直接访问 CommentMapper。
 */
public interface CommentModuleApi {

    boolean isActive(Long workspaceId, Long taskId, Long commentId);
}
