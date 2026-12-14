package com.teamflow.document.controller;

import com.teamflow.common.ratelimit.RateLimitedException;
import com.teamflow.common.ratelimit.RateLimitService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.document.DocumentService;
import com.teamflow.search.SearchService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentControllerRateLimitTest {

    private final DocumentService documentService = mock(DocumentService.class);
    private final SearchService searchService = mock(SearchService.class);
    private final RateLimitService rateLimitService = mock(RateLimitService.class);
    private final Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("7").build();

    @Test
    void usesConfiguredSearchLimitAndRaises429() {
        when(rateLimitService.tryConsume(anyString(), anyInt(), any())).thenReturn(Optional.of(12L));
        DocumentController controller = new DocumentController(documentService, searchService,
                rateLimitService, 2);

        assertThrows(RateLimitedException.class, () -> controller.search(jwt, 1L, "q", 0, 20));
        verify(rateLimitService).tryConsume("rate:search:user:7", 2, Duration.ofMinutes(1));
    }

    @Test
    void invalidQueryDoesNotConsumeRateLimit() {
        DocumentController controller = new DocumentController(documentService, searchService,
                rateLimitService, 2);

        assertThrows(BusinessException.class, () -> controller.search(jwt, 1L, "   ", 0, 20));
        verify(rateLimitService, never()).tryConsume(anyString(), anyInt(), any());
    }
}
