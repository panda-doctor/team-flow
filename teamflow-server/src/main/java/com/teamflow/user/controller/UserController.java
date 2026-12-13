package com.teamflow.user.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.user.dto.SessionDto;
import com.teamflow.user.dto.UpdateProfileRequest;
import com.teamflow.user.dto.UserProfileDto;
import com.teamflow.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 当前用户与登录会话接口，契约见 docs/API.md 第 2 节。
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 查询当前登录用户资料
     * @param jwt
     * @return
     */
    @GetMapping("/me")
    public ApiResponse<UserProfileDto> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(userService.profile(CurrentUser.id(jwt)));
    }

    /**
     * 修改当前登录用户资料
     * @param jwt
     * @param request
     * @return
     */
    @PatchMapping("/me")
    public ApiResponse<UserProfileDto> updateMe(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.success(userService.updateProfile(CurrentUser.id(jwt), request));
    }

    /**
     * 查询当前用户的有效登录会话
     * @param jwt
     * @return
     */
    @GetMapping("/sessions")
    public ApiResponse<List<SessionDto>> sessions(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(userService.activeSessions(CurrentUser.id(jwt)));
    }

    /**
     *
     * @param jwt
     * @param sessionId
     * @return
     */
    /**
     * 撤销当前用户的指定会话
     * @param jwt
     * @param sessionId
     * @return
     */
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeSession(@AuthenticationPrincipal Jwt jwt,
                                              @PathVariable Long sessionId) {
        userService.revokeSession(CurrentUser.id(jwt), sessionId);
        return ResponseEntity.noContent().build();
    }
}
