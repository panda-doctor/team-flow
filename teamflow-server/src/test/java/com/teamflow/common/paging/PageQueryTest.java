package com.teamflow.common.paging;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageQueryTest {

    @Test
    void appliesDefaultsWhenParametersMissing() {
        PageQuery query = PageQuery.of(null, null, null);

        assertEquals(0, query.page());
        assertEquals(PageQuery.DEFAULT_SIZE, query.size());
        assertEquals(0L, query.offset());
    }

    @Test
    void computesOffsetFromPageAndSize() {
        PageQuery query = PageQuery.of(2, 50, "createdAt,desc");

        assertEquals(100L, query.offset());
        assertEquals("createdAt,desc", query.sort());
    }

    @Test
    void rejectsNegativePageAndOutOfRangeSize() {
        BusinessException negativePage = assertThrows(BusinessException.class,
                () -> PageQuery.of(-1, 20, null));
        assertEquals(ErrorCode.VALIDATION_ERROR, negativePage.errorCode());

        BusinessException zeroSize = assertThrows(BusinessException.class,
                () -> PageQuery.of(0, 0, null));
        assertEquals(ErrorCode.VALIDATION_ERROR, zeroSize.errorCode());

        BusinessException tooLarge = assertThrows(BusinessException.class,
                () -> PageQuery.of(0, PageQuery.MAX_SIZE + 1, null));
        assertEquals(ErrorCode.VALIDATION_ERROR, tooLarge.errorCode());
    }
}
