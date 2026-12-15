package com.teamflow.web;

import com.teamflow.audit.AuditService;
import com.teamflow.audit.controller.AuditLogController;
import com.teamflow.comment.CommentService;
import com.teamflow.comment.controller.CommentController;
import com.teamflow.common.error.GlobalExceptionHandler;
import com.teamflow.common.ratelimit.RateLimitService;
import com.teamflow.document.DocumentService;
import com.teamflow.document.controller.DocumentController;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.invitation.controller.InvitationAcceptController;
import com.teamflow.invitation.controller.InvitationController;
import com.teamflow.invitation.service.InvitationService;
import com.teamflow.member.controller.MemberController;
import com.teamflow.member.service.MemberService;
import com.teamflow.notification.NotificationService;
import com.teamflow.notification.controller.NotificationController;
import com.teamflow.project.controller.ProjectController;
import com.teamflow.project.service.ProjectService;
import com.teamflow.search.SearchService;
import com.teamflow.task.controller.TaskController;
import com.teamflow.task.service.TaskService;
import com.teamflow.user.controller.UserController;
import com.teamflow.user.service.UserService;
import com.teamflow.workspace.controller.WorkspaceController;
import com.teamflow.workspace.service.WorkspaceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Controller 契约测试（不启动 Spring 容器）：
 * 覆盖请求绑定、Bean Validation、分页/枚举参数错误、统一响应与当前主体用户 ID 传递。
 * 安全过滤链与 CSRF/权限矩阵由真实容器集成测试覆盖。
 */
class ControllerContractTest {

    private static final long USER_ID = 42L;
    private static final long WORKSPACE_ID = 5L;
    private static final long PROJECT_ID = 9L;
    private static final long TASK_ID = 11L;
    private static final long RESOURCE_ID = 7L;

    private WorkspaceService workspaceService;
    private MemberService memberService;
    private InvitationService invitationService;
    private ProjectService projectService;
    private TaskService taskService;
    private DocumentService documentService;
    private CommentService commentService;
    private NotificationService notificationService;
    private UserService userService;
    private AuditService auditService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        workspaceService = mock(WorkspaceService.class);
        memberService = mock(MemberService.class);
        invitationService = mock(InvitationService.class);
        projectService = mock(ProjectService.class);
        taskService = mock(TaskService.class);
        documentService = mock(DocumentService.class);
        commentService = mock(CommentService.class);
        notificationService = mock(NotificationService.class);
        userService = mock(UserService.class);
        auditService = mock(AuditService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new WorkspaceController(workspaceService),
                        new MemberController(memberService),
                        new InvitationController(invitationService),
                        new InvitationAcceptController(invitationService),
                        new ProjectController(projectService),
                        new TaskController(taskService),
                        new DocumentController(documentService, mock(SearchService.class),
                                mock(RateLimitService.class), 60),
                        new CommentController(commentService),
                        new NotificationController(notificationService),
                        new UserController(userService),
                        new AuditLogController(auditService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void workspaceValidationIdentityAndLifecycle() throws Exception {
        mockMvc.perform(json(post("/api/workspaces"), "{\"name\":\"  \"}").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(json(post("/api/workspaces"), "{\"name\":\"Alpha\"}").with(asUser()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
        verify(workspaceService).create(eq(USER_ID), any());

        mockMvc.perform(delete("/api/workspaces/{id}", WORKSPACE_ID).with(asUser()))
                .andExpect(status().isNoContent());
        verify(workspaceService).delete(WORKSPACE_ID, USER_ID);

        mockMvc.perform(json(post("/api/workspaces/{id}/transfer-ownership", WORKSPACE_ID), "{}")
                        .with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{id}/transfer-ownership", WORKSPACE_ID),
                        "{\"userId\":7}").with(asUser()))
                .andExpect(status().isOk());
        verify(workspaceService).transferOwnership(eq(WORKSPACE_ID), eq(USER_ID), any());
    }

    @Test
    void memberRoleValidationAndRemoval() throws Exception {
        mockMvc.perform(json(patch("/api/workspaces/{workspaceId}/members/{userId}", WORKSPACE_ID, RESOURCE_ID), "{}")
                        .with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/workspaces/{workspaceId}/members/{userId}", WORKSPACE_ID, RESOURCE_ID),
                        "{\"role\":\"NOT_A_ROLE\"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/workspaces/{workspaceId}/members/{userId}", WORKSPACE_ID, RESOURCE_ID),
                        "{\"role\":\"MANAGER\"}").with(asUser()))
                .andExpect(status().isOk());
        verify(memberService).changeRole(WORKSPACE_ID, USER_ID, RESOURCE_ID, WorkspaceRole.MANAGER);

        mockMvc.perform(delete("/api/workspaces/{workspaceId}/members/{userId}", WORKSPACE_ID, RESOURCE_ID)
                        .with(asUser()))
                .andExpect(status().isNoContent());
        verify(memberService).remove(WORKSPACE_ID, USER_ID, RESOURCE_ID);
    }

    @Test
    void invitationCreateRevokeAndAcceptValidation() throws Exception {
        mockMvc.perform(json(post("/api/workspaces/{id}/invitations", WORKSPACE_ID),
                        "{\"email\":\"not-an-email\",\"role\":\"MEMBER\"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{id}/invitations", WORKSPACE_ID),
                        "{\"email\":\"new@example.com\",\"role\":\"MEMBER\"}").with(asUser()))
                .andExpect(status().isCreated());
        verify(invitationService).create(eq(WORKSPACE_ID), eq(USER_ID), any());

        mockMvc.perform(delete("/api/workspaces/{id}/invitations/{invitationId}", WORKSPACE_ID, RESOURCE_ID)
                        .with(asUser()))
                .andExpect(status().isNoContent());
        verify(invitationService).revoke(WORKSPACE_ID, USER_ID, RESOURCE_ID);

        mockMvc.perform(json(post("/api/invitations/accept"), "{}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/invitations/accept"), "{\"token\":\"invite-token\"}").with(asUser()))
                .andExpect(status().isOk());
        verify(invitationService).accept("invite-token", USER_ID);
    }

    @Test
    void projectAndTaskPayloadValidationAndDelegation() throws Exception {
        mockMvc.perform(json(post("/api/workspaces/{id}/projects", WORKSPACE_ID), "{\"name\":\" \"}")
                        .with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{id}/projects", WORKSPACE_ID), "{\"name\":\"P\"}")
                        .with(asUser()))
                .andExpect(status().isCreated());
        verify(projectService).create(eq(WORKSPACE_ID), eq(USER_ID), any());

        mockMvc.perform(json(post("/api/workspaces/{ws}/projects/{project}/tasks", WORKSPACE_ID, PROJECT_ID),
                        "{\"title\":\" \"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{ws}/projects/{project}/tasks", WORKSPACE_ID, PROJECT_ID),
                        "{\"title\":\"T\",\"priority\":\"NOT_A_PRIORITY\"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{ws}/projects/{project}/tasks", WORKSPACE_ID, PROJECT_ID),
                        "{\"title\":\"T\"}").with(asUser()))
                .andExpect(status().isCreated());
        verify(taskService).create(eq(WORKSPACE_ID), eq(PROJECT_ID), eq(USER_ID), any());

        mockMvc.perform(delete("/api/workspaces/{ws}/tasks/{task}", WORKSPACE_ID, TASK_ID).with(asUser()))
                .andExpect(status().isNoContent());
        verify(taskService).delete(WORKSPACE_ID, TASK_ID, USER_ID);
    }

    @Test
    void taskListRejectsUnknownEnumAndInvalidPaging() throws Exception {
        mockMvc.perform(get("/api/workspaces/{ws}/projects/{project}/tasks", WORKSPACE_ID, PROJECT_ID)
                        .param("status", "NOT_A_STATUS").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(get("/api/workspaces/{ws}/projects/{project}/tasks", WORKSPACE_ID, PROJECT_ID)
                        .param("page", "-1").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void documentValidationPagingAndDelegation() throws Exception {
        mockMvc.perform(json(post("/api/workspaces/{id}/documents", WORKSPACE_ID), "{\"title\":\" \"}")
                        .with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/workspaces/{id}/documents", WORKSPACE_ID).param("size", "101").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{id}/documents", WORKSPACE_ID),
                        "{\"title\":\"Doc\",\"contentMd\":\"body\"}").with(asUser()))
                .andExpect(status().isCreated());
        verify(documentService).create(eq(WORKSPACE_ID), eq(USER_ID), any());

        mockMvc.perform(delete("/api/workspaces/{ws}/documents/{id}", WORKSPACE_ID, RESOURCE_ID).with(asUser()))
                .andExpect(status().isNoContent());
        verify(documentService).delete(WORKSPACE_ID, RESOURCE_ID, USER_ID);
    }

    @Test
    void commentValidationAndDelegation() throws Exception {
        mockMvc.perform(json(post("/api/workspaces/{ws}/tasks/{task}/comments", WORKSPACE_ID, TASK_ID),
                        "{\"content\":\" \"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/workspaces/{ws}/tasks/{task}/comments", WORKSPACE_ID, TASK_ID),
                        "{\"content\":\"hello\"}").with(asUser()))
                .andExpect(status().isCreated());
        verify(commentService).create(eq(WORKSPACE_ID), eq(TASK_ID), eq(USER_ID), any());

        mockMvc.perform(delete("/api/workspaces/{ws}/tasks/{task}/comments/{comment}",
                        WORKSPACE_ID, TASK_ID, RESOURCE_ID).with(asUser()))
                .andExpect(status().isNoContent());
        verify(commentService).delete(WORKSPACE_ID, TASK_ID, USER_ID, RESOURCE_ID);
    }

    @Test
    void notificationEndpointsValidatePagingAndUseAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/api/notifications").param("size", "0").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/notifications").param("page", "0").param("size", "20").with(asUser()))
                .andExpect(status().isOk());
        verify(notificationService).list(eq(USER_ID), any());

        mockMvc.perform(get("/api/notifications/unread-count").with(asUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(0));
        mockMvc.perform(patch("/api/notifications/{id}/read", RESOURCE_ID).with(asUser()))
                .andExpect(status().isOk());
        verify(notificationService).markRead(USER_ID, RESOURCE_ID);
        mockMvc.perform(patch("/api/notifications/read-all").with(asUser()))
                .andExpect(status().isOk());
        verify(notificationService).markAllRead(USER_ID);
    }

    @Test
    void userProfileAndSessionEndpointsUseAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/api/users/me").with(asUser()))
                .andExpect(status().isOk());
        verify(userService).profile(USER_ID);
        mockMvc.perform(json(patch("/api/users/me"), "{\"displayName\":\" \"}").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/users/me"), "{\"displayName\":\"New Name\"}").with(asUser()))
                .andExpect(status().isOk());
        verify(userService).updateProfile(eq(USER_ID), any());
        mockMvc.perform(get("/api/users/sessions").with(asUser()))
                .andExpect(status().isOk());
        verify(userService).activeSessions(USER_ID);
        mockMvc.perform(delete("/api/users/sessions/{id}", RESOURCE_ID).with(asUser()))
                .andExpect(status().isNoContent());
        verify(userService).revokeSession(USER_ID, RESOURCE_ID);
    }

    @Test
    void auditLogsValidatePagingAndUseAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/api/workspaces/{id}/audit-logs", WORKSPACE_ID).param("page", "-1").with(asUser()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/workspaces/{id}/audit-logs", WORKSPACE_ID)
                        .param("page", "0").param("size", "50").with(asUser()))
                .andExpect(status().isOk());
        verify(auditService).list(eq(WORKSPACE_ID), eq(USER_ID), any());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor asUser() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(Long.toString(USER_ID))
                .build();
        return request -> {
            JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt);
            request.setUserPrincipal(authentication);
            SecurityContextHolder.getContext().setAuthentication(authentication);
            return request;
        };
    }
}
