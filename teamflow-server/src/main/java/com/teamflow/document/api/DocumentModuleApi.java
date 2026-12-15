package com.teamflow.document.api;

import com.teamflow.document.entity.DocumentEntity;

import java.util.List;

/**
 * 文档模块跨模块 API。其他模块只能通过本接口执行文档检索，不得直接访问 DocumentMapper。
 */
public interface DocumentModuleApi {

    long countSearch(Long workspaceId, String pattern);

    List<DocumentEntity> search(Long workspaceId, String pattern, String query, int limit, long offset);
}
