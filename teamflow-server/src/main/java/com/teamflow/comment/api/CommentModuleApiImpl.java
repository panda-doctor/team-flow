package com.teamflow.comment.api;

import com.teamflow.comment.mapper.CommentMapper;
import org.springframework.stereotype.Service;

@Service
public class CommentModuleApiImpl implements CommentModuleApi {

    private final CommentMapper mapper;

    public CommentModuleApiImpl(CommentMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean isActive(Long workspaceId, Long taskId, Long commentId) {
        return mapper.findActive(workspaceId, taskId, commentId).isPresent();
    }
}
