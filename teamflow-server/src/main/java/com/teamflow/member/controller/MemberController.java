package com.teamflow.member.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.member.dto.MemberDto;
import com.teamflow.member.dto.UpdateMemberRoleRequest;
import com.teamflow.member.service.MemberService;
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

/** 工作区成员接口，契约见 docs/API.md 第 3 节。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/members")
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    /**
     * 查询工作区成员列表
     * @param jwt
     * @param workspaceId
     * @return
     */
    @GetMapping
    public ApiResponse<List<MemberDto>> list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId) {
        return ApiResponse.success(memberService.list(workspaceId, CurrentUser.id(jwt)));
    }

    /**
     * 修改工作区成员角色
     * @param jwt
     * @param workspaceId
     * @param userId
     * @param request
     * @return
     */
    @PatchMapping("/{userId}")
    public ApiResponse<MemberDto> changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                             @PathVariable Long userId,
                                             @Valid @RequestBody UpdateMemberRoleRequest request) {
        return ApiResponse.success(memberService.changeRole(workspaceId, CurrentUser.id(jwt), userId, request.role()));
    }

    /**
     * 移除工作区成员
     * @param jwt
     * @param workspaceId
     * @param userId
     * @return
     */
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long userId) {
        memberService.remove(workspaceId, CurrentUser.id(jwt), userId);
        return ResponseEntity.noContent().build();
    }
}
