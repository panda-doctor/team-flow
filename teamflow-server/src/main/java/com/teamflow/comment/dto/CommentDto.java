package com.teamflow.comment.dto;

import com.teamflow.comment.entity.CommentEntity;

import java.time.Instant;

/** 评论视图；软删除行返回占位文案，不暴露原内容。 */
public record CommentDto(Long id, Long authorId, String content, boolean deleted, Instant createdAt) {

    public static CommentDto from(CommentEntity entity) {
        boolean deleted = entity.getDeletedAt() != null;
        return new CommentDto(entity.getId(), entity.getAuthorId(),
                deleted ? "该评论已删除" : entity.getContent(), deleted, entity.getCreatedAt());
    }
}
