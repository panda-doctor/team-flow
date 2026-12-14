package com.teamflow.notification.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.notification.NotificationService;
import com.teamflow.notification.dto.NotificationDto;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 通知接口，契约见 docs/API.md 第 8 节。 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * 当前用户通知分页列表
     */
    @GetMapping
    public ApiResponse<PageResponse<NotificationDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer size) {
        return ApiResponse.success(notificationService.list(CurrentUser.id(jwt), PageQuery.of(page, size, null)));
    }

    /**
     * 当前用户未读通知数量
     */
    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(Map.of("count", notificationService.unreadCount(CurrentUser.id(jwt))));
    }

    /**
     * 标记单条通知已读
     */
    @PatchMapping("/{notificationId}/read")
    public ApiResponse<Void> markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable Long notificationId) {
        notificationService.markRead(CurrentUser.id(jwt), notificationId);
        return ApiResponse.success(null);
    }

    /**
     * 当前用户全部通知标记已读
     */
    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Integer>> markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(Map.of("updated", notificationService.markAllRead(CurrentUser.id(jwt))));
    }
}
