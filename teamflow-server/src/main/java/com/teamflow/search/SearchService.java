package com.teamflow.search;

import com.teamflow.common.api.PageResponse;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.document.dto.DocumentDto;
import com.teamflow.document.dto.DocumentSummaryDto;
import com.teamflow.document.mapper.DocumentMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 文档搜索：工作区隔离 + ILIKE 部分匹配 + trigram 相似度排序。
 * 已知限制：PostgreSQL simple 配置不是完整中文分词，单字查询可能退化为全表扫描。
 */
@Service
public class SearchService {

    private final DocumentMapper documentMapper;
    private final WorkspaceAccess access;

    public SearchService(DocumentMapper documentMapper, WorkspaceAccess access) {
        this.documentMapper = documentMapper;
        this.access = access;
    }

    public PageResponse<DocumentSummaryDto> search(Long workspaceId, Long userId, String rawQuery, PageQuery page) {
        access.requireMember(workspaceId, userId);
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty() || query.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "搜索关键词长度需在 1-100 之间");
        }
        String pattern = "%" + escapeLike(query) + "%";
        long total = documentMapper.countSearch(workspaceId, pattern);
        List<DocumentSummaryDto> items = documentMapper.search(workspaceId, pattern, query, page.size(), page.offset())
                .stream()
                .map(DocumentSummaryDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    /** 转义 LIKE 通配符，避免用户输入 %/_ 扩大匹配范围。 */
    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
