package com.teamflow.document.api;

import com.teamflow.document.entity.DocumentEntity;
import com.teamflow.document.mapper.DocumentMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentModuleApiImpl implements DocumentModuleApi {

    private final DocumentMapper mapper;

    public DocumentModuleApiImpl(DocumentMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public long countSearch(Long workspaceId, String pattern) {
        return mapper.countSearch(workspaceId, pattern);
    }

    @Override
    public List<DocumentEntity> search(Long workspaceId, String pattern, String query, int limit, long offset) {
        return mapper.search(workspaceId, pattern, query, limit, offset);
    }
}
