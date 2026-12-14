package com.teamflow.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建评论；作者与任务归属由服务端上下文决定。 */
public record CreateCommentRequest(@NotBlank @Size(max = 5000) String content) {
}
