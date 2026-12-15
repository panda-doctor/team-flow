package com.teamflow.integration;

import com.jayway.jsonpath.JsonPath;
import com.teamflow.comment.CommentService;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.document.entity.DocumentEntity;
import com.teamflow.document.mapper.DocumentMapper;
import com.teamflow.domain.enums.NotificationType;
import com.teamflow.outbox.OutboxPublisher;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.outbox.mapper.OutboxMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 PostgreSQL 容器上的接口级集成测试：Flyway 迁移、认证与租户隔离、邀请流程。
 * 无 Docker 的环境（本地 Windows）自动跳过；CI 的 ubuntu runner 会实际执行。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("dev")
class AuthWorkspaceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:17"));

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // 集成测试不依赖 Redis：指向不可达端口，限流组件按设计降级放行
        registry.add("spring.data.redis.port", () -> 1);
        registry.add("spring.data.redis.password", () -> "");
        // 集成类会创建大量账号；认证限流由独立 Redis 用例与 Controller 单测覆盖，本类提高窗口上限
        registry.add("app.rate-limit.auth-register-per-minute", () -> 10_000);
        registry.add("app.rate-limit.auth-login-per-minute", () -> 10_000);
        registry.add("app.rate-limit.auth-refresh-per-minute", () -> 10_000);
        registry.add("app.realtime.session-check-ms", () -> 1_000);
    }

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private CommentService commentService;
    @Autowired
    private OutboxPublisher outboxPublisher;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private OutboxMapper outboxMapper;
    @Autowired
    private DocumentMapper documentMapper;

    @Test
    void authenticationFlowIssuesTokensAndRejectsBadCredentials() throws Exception {
        String email = uniqueEmail("it-auth");
        HttpClient client = newClient();

        String registerBody = """
                {"email":"%s","password":"Password123","displayName":"IT"}
                """.formatted(email);
        assertEquals(201, send(client, "POST", "/api/auth/register", registerBody, null, null).status());
        assertEquals(409, send(client, "POST", "/api/auth/register", registerBody, null, null).status());

        String wrongPassword = """
                {"email":"%s","password":"WrongPass123"}
                """.formatted(email);
        assertEquals(401, send(client, "POST", "/api/auth/login", wrongPassword, null, null).status());

        String loginBody = """
                {"email":"%s","password":"Password123"}
                """.formatted(email);
        HttpResult login = send(client, "POST", "/api/auth/login", loginBody, null, null);
        assertEquals(200, login.status());
        String accessToken = json(login.body(), "$.data.accessToken");
        String refreshCookie = cookieValue(client, "tf_refresh");
        assertNotNull(accessToken);
        assertNotNull(refreshCookie);

        HttpResult me = send(client, "GET", "/api/users/me", null, accessToken, null);
        assertEquals(200, me.status());
        assertEquals(email, json(me.body(), "$.data.email"));
        assertEquals(401, send(client, "GET", "/api/users/me", null, null, null).status());

        // CSRF：refresh 依赖 Cookie，必须带 X-XSRF-TOKEN 头
        HttpResult csrfResponse = send(client, "GET", "/api/auth/csrf", null, null, null);
        String csrfToken = json(csrfResponse.body(), "$.data.token");
        String xsrfCookie = cookieValue(client, "XSRF-TOKEN");
        assertNotNull(xsrfCookie);
        assertEquals(403, send(client, "POST", "/api/auth/refresh", "{}", null, null).status());

        HttpResult refresh = send(client, "POST", "/api/auth/refresh", "{}", null, csrfToken);
        assertEquals(200, refresh.status());
        String rotatedCookie = cookieValue(client, "tf_refresh");
        assertNotNull(rotatedCookie);
        assertNotEquals(refreshCookie, rotatedCookie);

        // 重放旧刷新令牌：401，并撤销令牌族，当前令牌也失效
        jdbcTemplate.update("UPDATE refresh_sessions SET last_used_at = now() - interval '10 seconds' "
                + "WHERE token_hash = ?", com.teamflow.common.crypto.Tokens.sha256Hex(refreshCookie));
        String replayCookie = "tf_refresh=" + refreshCookie + "; XSRF-TOKEN=" + xsrfCookie;
        assertEquals(401, sendWithoutCookies("POST", "/api/auth/refresh", "{}", replayCookie, csrfToken).status());
        assertEquals(401, send(client, "POST", "/api/auth/refresh", "{}", null, csrfToken).status());
        assertEquals(401, send(client, "GET", "/api/users/me", null, accessToken, null).status());
    }

    @Test
    void workspaceInvitationAndTenantIsolationFlow() throws Exception {
        Account alice = registerAndLogin("it-alice");
        Account bob = registerAndLogin("it-bob");

        HttpResult created = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Workspace\",\"description\":\"integration\"}", alice.token(), null);
        assertEquals(201, created.status());
        long workspaceId = jsonLong(created.body(), "$.data.id");
        assertEquals("OWNER", json(created.body(), "$.data.role"));

        // 非成员不可见：统一 404
        assertEquals(404, send(bob.client(), "GET", "/api/workspaces/" + workspaceId, null,
                bob.token(), null).status());

        String inviteBody = """
                {"email":"%s","role":"MEMBER"}
                """.formatted(bob.email());
        HttpResult invitation = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations", inviteBody, alice.token(), null);
        assertEquals(201, invitation.status());
        String inviteToken = json(invitation.body(), "$.data.token");

        assertEquals(200, accept(bob, inviteToken).status());
        assertEquals(409, accept(bob, inviteToken).status());

        // MEMBER 无邀请权限；成员列表可读
        assertEquals(403, send(bob.client(), "POST", "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"someone@example.com\",\"role\":\"MEMBER\"}", bob.token(), null).status());
        assertEquals(200, send(bob.client(), "GET", "/api/workspaces/" + workspaceId + "/members",
                null, bob.token(), null).status());

        // 软删除后不可见
        assertEquals(204, send(alice.client(), "DELETE", "/api/workspaces/" + workspaceId,
                null, alice.token(), null).status());
        assertEquals(404, send(alice.client(), "GET", "/api/workspaces/" + workspaceId,
                null, alice.token(), null).status());
    }

    @Test
    void passwordOverBcryptByteLimitReturns400WithoutInternalDetails() throws Exception {
        HttpClient anonymous = HttpClient.newHttpClient();
        String overAscii = "A1" + "a".repeat(71);
        String overMultibyte = "密".repeat(40) + "A1";
        String email = uniqueEmail("it-bcrypt-400");
        HttpResult ascii = send(anonymous, "POST", "/api/auth/register",
                "{\"email\":\"%s\",\"password\":\"%s\",\"displayName\":\"Ascii\"}"
                        .formatted(email, overAscii), null, null);
        assertEquals(400, ascii.status());
        assertTrue(ascii.body().contains("VALIDATION_ERROR"));
        HttpResult multibyte = send(anonymous, "POST", "/api/auth/register",
                "{\"email\":\"%s\",\"password\":\"%s\",\"displayName\":\"Multi\"}"
                        .formatted(email, overMultibyte), null, null);
        assertEquals(400, multibyte.status());
        assertTrue(multibyte.body().contains("VALIDATION_ERROR"));
        assertFalse(multibyte.body().contains("BCrypt"));
        assertFalse(multibyte.body().contains("IllegalArgumentException"));

        String safePassword = "密".repeat(20) + "A1";
        String validEmail = uniqueEmail("it-bcrypt-ok");
        HttpResult valid = send(anonymous, "POST", "/api/auth/register",
                "{\"email\":\"%s\",\"password\":\"%s\",\"displayName\":\"Valid\"}"
                        .formatted(validEmail, safePassword), null, null);
        assertEquals(201, valid.status());
        HttpResult login = send(anonymous, "POST", "/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(validEmail, safePassword), null, null);
        assertEquals(200, login.status());
        HttpResult overlongLogin = send(anonymous, "POST", "/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(validEmail, overMultibyte), null, null);
        assertEquals(400, overlongLogin.status());
        assertFalse(overlongLogin.body().contains("BCrypt"));
    }

    @Test
    void invitationAcceptedAndRoleChangedNotificationsTargetExpectedUsers() throws Exception {
        Account owner = registerAndLogin("it-notify-owner");
        Account member = registerAndLogin("it-notify-member");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Notify Workspace\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());

        assertTrue(awaitNotificationType(owner, "INVITATION_ACCEPTED").contains("INVITATION_ACCEPTED"));
        assertFalse(notificationTypes(member).contains("INVITATION_ACCEPTED"),
                "邀请接受者不应收到自己触发的通知");

        assertEquals(200, send(owner.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/members/" + member.id(),
                "{\"role\":\"MANAGER\"}", owner.token(), null).status());
        assertTrue(awaitNotificationType(member, "MEMBER_ROLE_CHANGED").contains("MEMBER_ROLE_CHANGED"));
        assertFalse(notificationTypes(owner).contains("MEMBER_ROLE_CHANGED"),
                "执行角色变更的操作者不应收到角色变更通知");
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        Account account = registerAndLogin("it-logout");
        HttpClient client = account.client();
        String refreshCookie = cookieValue(client, "tf_refresh");
        assertNotNull(refreshCookie);

        HttpResult csrfResponse = send(client, "GET", "/api/auth/csrf", null, null, null);
        String csrfToken = json(csrfResponse.body(), "$.data.token");
        String xsrfCookie = cookieValue(client, "XSRF-TOKEN");
        assertNotNull(xsrfCookie);

        HttpResult logout = send(client, "POST", "/api/auth/logout", null, account.token(), csrfToken);
        assertEquals(204, logout.status());

        // 登出后旧刷新令牌已撤销：即使手工回放 Cookie 也应 401
        String replayCookie = "tf_refresh=" + refreshCookie + "; XSRF-TOKEN=" + xsrfCookie;
        assertEquals(401, sendWithoutCookies("POST", "/api/auth/refresh", "{}", replayCookie, csrfToken).status());
        assertEquals(401, send(client, "POST", "/api/auth/refresh", "{}", null, csrfToken).status());
        assertEquals(401, send(client, "GET", "/api/users/me", null, account.token(), null).status());
    }

    @Test
    void sessionRevocationInvalidatesAccessTokenFamily() throws Exception {
        Account account = registerAndLogin("it-session-revoke");
        HttpClient client = account.client();
        HttpResult sessions = send(client, "GET", "/api/users/sessions", null, account.token(), null);
        assertEquals(200, sessions.status());
        assertEquals(1, jsonListSize(sessions.body(), "$.data"));
        long sessionId = jsonLong(sessions.body(), "$.data[0].id");

        assertEquals(204, send(client, "DELETE", "/api/users/sessions/" + sessionId,
                null, account.token(), null).status());

        assertEquals(401, send(client, "GET", "/api/users/me", null, account.token(), null).status());
        assertThrows(Exception.class, () -> StompClient.connect(port, account.token()));
    }

    @Test
    void projectAndBoardFlowEnforcesRules() throws Exception {
        Account alice = registerAndLogin("it-proj");
        Account bob = registerAndLogin("it-proj-b");

        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Project\"}", alice.token(), null);
        assertEquals(201, workspace.status());
        long workspaceId = jsonLong(workspace.body(), "$.data.id");

        HttpResult invitation = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()), alice.token(), null);
        String inviteToken = json(invitation.body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());
        assertTrue(awaitNotificationType(alice, "INVITATION_ACCEPTED").contains("INVITATION_ACCEPTED"));

        HttpResult project = send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/projects",
                "{\"name\":\"Website\"}", alice.token(), null);
        assertEquals(201, project.status());
        long projectId = jsonLong(project.body(), "$.data.id");

        // 项目管理需要 MANAGER，MEMBER 只读
        assertEquals(403, send(bob.client(), "POST", "/api/workspaces/" + workspaceId + "/projects",
                "{\"name\":\"Hacked\"}", bob.token(), null).status());

        // MEMBER 可以创建任务
        HttpResult task = send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Task one\",\"priority\":\"HIGH\"}", bob.token(), null);
        assertEquals(201, task.status());
        long taskId = jsonLong(task.body(), "$.data.id");
        long version = jsonLong(task.body(), "$.data.version");

        HttpResult moved = send(bob.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/move",
                "{\"targetStatus\":\"IN_PROGRESS\",\"targetPosition\":1024,\"version\":%d}".formatted(version),
                bob.token(), null);
        assertEquals(200, moved.status());
        long newVersion = jsonLong(moved.body(), "$.data.version");

        // 旧版本写入 409；非法状态转换 409
        assertEquals(409, send(bob.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/move",
                "{\"targetStatus\":\"DONE\",\"targetPosition\":1024,\"version\":%d}".formatted(version),
                bob.token(), null).status());
        assertEquals(409, send(bob.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/move",
                "{\"targetStatus\":\"CANCELLED\",\"targetPosition\":1024,\"version\":%d}".formatted(newVersion),
                bob.token(), null).status());

        HttpResult history = send(bob.client(), "GET",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/history", null, bob.token(), null);
        assertEquals(200, history.status());
        assertEquals(1, jsonListSize(history.body(), "$.data"));

        // 归档后禁止新建任务；删除项目后任务不可见
        assertEquals(200, send(alice.client(), "PUT",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId,
                "{\"name\":\"Website\",\"status\":\"ARCHIVED\"}", alice.token(), null).status());
        assertEquals(409, send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Blocked\"}", bob.token(), null).status());
        assertEquals(204, send(alice.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId, null, alice.token(), null).status());
        assertEquals(404, send(bob.client(), "GET",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId, null, bob.token(), null).status());
    }

    @Test
    void taskSortUsesBusinessOrderAndStableIdWithPagination() throws Exception {
        Account owner = registerAndLogin("it-task-sort");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Task Sort\"}", owner.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Sort P\"}",
                owner.token(), null).body(), "$.data.id");
        String[] priorities = {"LOW", "URGENT", "MEDIUM", "HIGH", "URGENT", "LOW"};
        List<Long> taskIds = new ArrayList<>();
        for (int i = 0; i < priorities.length; i++) {
            long id = jsonLong(send(owner.client(), "POST",
                    "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                    "{\"title\":\"sort-%d\",\"priority\":\"%s\"}".formatted(i, priorities[i]),
                    owner.token(), null).body(), "$.data.id");
            taskIds.add(id);
        }

        assertEquals(List.of(taskIds.get(0), taskIds.get(5), taskIds.get(2), taskIds.get(3),
                        taskIds.get(1), taskIds.get(4)),
                sortedTaskIds(owner, workspaceId, projectId, "priority,asc", 2));

        String[] statuses = {"TODO", "BLOCKED", "TODO", "DONE", "BLOCKED", "CANCELLED"};
        for (int i = 0; i < taskIds.size(); i++) {
            jdbcTemplate.update("UPDATE tasks SET status = ? WHERE id = ?", statuses[i], taskIds.get(i));
        }
        assertEquals(List.of(taskIds.get(0), taskIds.get(2), taskIds.get(1), taskIds.get(4),
                        taskIds.get(3), taskIds.get(5)),
                sortedTaskIds(owner, workspaceId, projectId, "status,asc", 2));
    }

    @Test
    void concurrentMoveOnlyOneWriterWins() throws Exception {
        Account alice = registerAndLogin("it-conc");
        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Concurrent\"}", alice.token(), null);
        long workspaceId = jsonLong(workspace.body(), "$.data.id");
        HttpResult project = send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/projects",
                "{\"name\":\"Board\"}", alice.token(), null);
        long projectId = jsonLong(project.body(), "$.data.id");
        HttpResult task = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Race\"}", alice.token(), null);
        long taskId = jsonLong(task.body(), "$.data.id");
        long version = jsonLong(task.body(), "$.data.version");

        String path = "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/move";
        String body = "{\"targetStatus\":\"IN_PROGRESS\",\"targetPosition\":1024,\"version\":%d}".formatted(version);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = pool.submit(() -> {
                start.await();
                return send(alice.client(), "PATCH", path, body, alice.token(), null).status();
            });
            Future<Integer> second = pool.submit(() -> {
                start.await();
                return send(alice.client(), "PATCH", path, body, alice.token(), null).status();
            });
            start.countDown();

            List<Integer> statuses = new ArrayList<>(List.of(
                    first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)));
            statuses.sort(Comparator.naturalOrder());
            assertEquals(List.of(200, 409), statuses);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void commentOutboxAndNotificationAreConsistentAndIdempotent() throws Exception {
        Account alice = registerAndLogin("it-comment");
        Account bob = registerAndLogin("it-comment-b");

        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Comment\"}", alice.token(), null);
        long workspaceId = jsonLong(workspace.body(), "$.data.id");
        HttpResult invitation = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()), alice.token(), null);
        String inviteToken = json(invitation.body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());

        HttpResult project = send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/projects",
                "{\"name\":\"P\"}", alice.token(), null);
        long projectId = jsonLong(project.body(), "$.data.id");
        HttpResult task = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"T\"}", alice.token(), null);
        long taskId = jsonLong(task.body(), "$.data.id");

        HttpResult created = send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"Looks good\"}", bob.token(), null);
        assertEquals(201, created.status());
        long commentId = jsonLong(created.body(), "$.data.id");

        // 事务回滚时评论与 Outbox 都不应残留
        transactionTemplate.execute(status -> {
            commentService.create(workspaceId, taskId, alice.id(), new CreateCommentRequest("rollback"));
            status.setRollbackOnly();
            return null;
        });
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM comments WHERE task_id = ?", Integer.class, taskId));

        assertTrue(awaitNotificationType(alice, "COMMENT_ADDED").contains("COMMENT_ADDED"));
        HttpResult notifications = send(alice.client(), "GET", "/api/notifications?page=0&size=20",
                null, alice.token(), null);
        List<Map<String, Object>> commentNotifications = JsonPath.read(notifications.body(),
                "$.data.items[?(@.type == 'COMMENT_ADDED')]");
        assertEquals(1, commentNotifications.size());
        long notificationId = ((Number) commentNotifications.get(0).get("id")).longValue();
        assertFalse(notifications.body().contains("\"excerpt\""), "评论通知不得保存原文摘录");
        assertFalse(notifications.body().contains("Looks good"), "评论通知不得暴露评论正文");

        long unread = jsonLong(send(alice.client(), "GET", "/api/notifications/unread-count",
                null, alice.token(), null).body(), "$.data.count");
        assertTrue(unread >= 1);
        // 重复投递不增加未读数
        outboxPublisher.publishPending();
        Thread.sleep(300);
        assertEquals(unread, jsonLong(send(alice.client(), "GET", "/api/notifications/unread-count",
                null, alice.token(), null).body(), "$.data.count"));

        assertEquals(200, send(alice.client(), "PATCH", "/api/notifications/" + notificationId + "/read",
                null, alice.token(), null).status());
        assertEquals(404, send(bob.client(), "PATCH", "/api/notifications/" + notificationId + "/read",
                null, bob.token(), null).status());

        // 删除评论后列表保留占位
        assertEquals(204, send(bob.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments/" + commentId,
                null, bob.token(), null).status());
        HttpResult comments = send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                null, alice.token(), null);
        assertEquals("该评论已删除", json(comments.body(), "$.data.items[0].content"));
        HttpResult notificationsAfterDelete = send(alice.client(), "GET",
                "/api/notifications?page=0&size=20", null, alice.token(), null);
        assertFalse(notificationsAfterDelete.body().contains("\"excerpt\""),
                "删除评论后历史通知也不得暴露原文摘录");
        assertFalse(notificationsAfterDelete.body().contains("Looks good"));
    }

    @Test
    void outboxRetryCounterAdvancesAfterDatabaseFailure() throws Exception {
        Account alice = registerAndLogin("it-outbox-fail");
        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Outbox Fail\"}", alice.token(), null);
        long workspaceId = jsonLong(workspace.body(), "$.data.id");
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Outbox P\"}",
                alice.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Outbox T\"}", alice.token(), null).body(), "$.data.id");

        // 用触发器强制 notifications 插入失败，模拟投递阶段的数据库异常。
        // 旧实现中 markRetry 与投递同事务，事务已中止导致 retry_count 永远为 0。
        String payload = """
                {"resourceType":"TASK","actorId":null,"recipientIds":[%d],"data":{"message":"forced"}}
                """.formatted(alice.id());
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION tf_fail_notification() RETURNS trigger AS $$
                BEGIN RAISE EXCEPTION 'forced notification failure'; END;
                $$ LANGUAGE plpgsql
                """);
        jdbcTemplate.execute("""
                CREATE TRIGGER tf_fail_notification_trg BEFORE INSERT ON notifications
                FOR EACH ROW EXECUTE FUNCTION tf_fail_notification()
                """);
        try {
            jdbcTemplate.update("""
                    INSERT INTO outbox_events (event_id, workspace_id, event_type, aggregate_id, payload, status, next_attempt_at)
                    VALUES (gen_random_uuid(), ?, 'TASK_STATUS_CHANGED', ?, CAST(? AS jsonb), 'PENDING', now())
                    """, workspaceId, taskId, payload);

            long retry = 0;
            for (int i = 0; i < 20 && retry == 0; i++) {
                Thread.sleep(300);
                retry = jdbcTemplate.queryForObject(
                        "SELECT COALESCE(MAX(retry_count), 0) FROM outbox_events WHERE workspace_id = ?",
                        Long.class, workspaceId);
            }
            assertTrue(retry >= 1, "数据库异常后 retry_count 必须递增");
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS tf_fail_notification_trg ON notifications");
            jdbcTemplate.execute("DROP FUNCTION IF EXISTS tf_fail_notification()");
            jdbcTemplate.update("DELETE FROM outbox_events WHERE workspace_id = ?", workspaceId);
        }
    }

    @Test
    void documentCrudLinkSearchAndAuditRespectTenantBoundaries() throws Exception {
        Account alice = registerAndLogin("it-doc");
        Account bob = registerAndLogin("it-doc-b");
        Account carol = registerAndLogin("it-doc-c");

        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Docs\"}", alice.token(), null);
        long workspaceId = jsonLong(workspace.body(), "$.data.id");
        String inviteToken = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()), alice.token(), null)
                .body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());

        HttpResult document = send(bob.client(), "POST", "/api/workspaces/" + workspaceId + "/documents",
                "{\"title\":\"发布说明 Release Guide\",\"contentMd\":\"# 上线步骤\\n第一步\"}",
                bob.token(), null);
        assertEquals(201, document.status());
        long documentId = jsonLong(document.body(), "$.data.id");

        assertEquals(200, send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/" + documentId, null, alice.token(), null).status());
        assertEquals(404, send(carol.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/" + documentId, null, carol.token(), null).status());

        HttpResult search = send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/search?q=Release", null, alice.token(), null);
        assertEquals(200, search.status());
        assertTrue(jsonLong(search.body(), "$.data.total") >= 1);
        assertEquals(400, send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/search?q=", null, alice.token(), null).status());

        HttpResult project = send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/projects",
                "{\"name\":\"Docs P\"}", alice.token(), null);
        long projectId = jsonLong(project.body(), "$.data.id");
        HttpResult task = send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Docs T\"}", alice.token(), null);
        long taskId = jsonLong(task.body(), "$.data.id");

        assertEquals(200, send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents/" + documentId,
                null, bob.token(), null).status());
        assertEquals(1, jsonListSize(send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents",
                null, alice.token(), null).body(), "$.data"));
        assertEquals(200, send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents/" + documentId,
                null, bob.token(), null).status());
        assertEquals(204, send(bob.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents/" + documentId,
                null, bob.token(), null).status());
        assertEquals(204, send(bob.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents/" + documentId,
                null, bob.token(), null).status());

        HttpResult audit = send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs?page=0&size=20", null, alice.token(), null);
        assertEquals(200, audit.status());
        assertTrue(jsonLong(audit.body(), "$.data.total") >= 1);
        assertEquals(403, send(bob.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs", null, bob.token(), null).status());

        assertEquals(204, send(bob.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/documents/" + documentId, null, bob.token(), null).status());
        assertEquals(404, send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/" + documentId, null, alice.token(), null).status());
    }

    @Test
    void taskDocumentLinkEventsAreBroadcastAndAuditOnlyOnRealChanges() throws Exception {
        Account owner = registerAndLogin("it-doc-link-rt");
        Account member = registerAndLogin("it-doc-link-rt-b");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Doc Link Realtime\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Doc Link P\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Doc Link T\"}", owner.token(), null).body(), "$.data.id");
        long documentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents", "{\"title\":\"Doc Link D\"}",
                owner.token(), null).body(), "$.data.id");
        String linkPath = "/api/workspaces/" + workspaceId + "/tasks/" + taskId
                + "/documents/" + documentId;
        StompClient observer = StompClient.connect(port, member.token());
        observer.subscribe("documents", "/topic/workspaces/" + workspaceId + "/documents");
        Thread.sleep(300);
        try {
            assertEquals(200, send(member.client(), "POST", linkPath, null, member.token(), null).status());
            String linked = observer.await(frame -> frame.contains("TASK_DOCUMENT_LINKED"), 5_000);
            assertNotNull(linked, "link 成功后应广播文档事件");
            assertEquals(200, send(member.client(), "POST", linkPath, null, member.token(), null).status());
            assertEquals(1, countAudit(workspaceId, "TASK_DOCUMENT_LINKED", "TASK", taskId));
            assertEquals(1, countOutbox(workspaceId, "TASK_DOCUMENT_LINKED", documentId));

            assertEquals(204, send(member.client(), "DELETE", linkPath, null, member.token(), null).status());
            String unlinked = observer.await(frame -> frame.contains("TASK_DOCUMENT_UNLINKED"), 5_000);
            assertNotNull(unlinked, "unlink 成功后应广播文档事件");
            assertEquals(204, send(member.client(), "DELETE", linkPath, null, member.token(), null).status());
            assertEquals(1, countAudit(workspaceId, "TASK_DOCUMENT_UNLINKED", "TASK", taskId));
            assertEquals(1, countOutbox(workspaceId, "TASK_DOCUMENT_UNLINKED", documentId));
        } finally {
            observer.close();
        }
    }

    @Test
    void searchSupportsChineseEnglishDigitsSpecialCharsAndUsesTrigramPlan() throws Exception {
        Account alice = registerAndLogin("it-search");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Search Corpus\"}", alice.token(), null).body(), "$.data.id");
        String[] bodies = {
                "{\"title\":\"发布说明 Release Guide\",\"contentMd\":\"# 上线步骤\\n第一步：备份数据库 50%_off promo\"}",
                "{\"title\":\"发布说明 v2\",\"contentMd\":\"中文检索关键词：灰度发布与回滚 Release 2027\"}",
                "{\"title\":\"Numbers\",\"contentMd\":\"document 2027 alpha\"}"
        };
        for (String body : bodies) {
            assertEquals(201, send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/documents",
                    body, alice.token(), null).status());
        }

        assertEquals(200, search(alice, workspaceId, "发布").status());
        assertTrue(jsonLong(search(alice, workspaceId, "发布").body(), "$.data.total") >= 2);
        assertTrue(jsonLong(search(alice, workspaceId, "灰度").body(), "$.data.total") >= 1);
        assertTrue(jsonLong(search(alice, workspaceId, "2027").body(), "$.data.total") >= 2);
        assertEquals(1, jsonLong(search(alice, workspaceId, "50%_off").body(), "$.data.total"));
        assertEquals(0, jsonLong(search(alice, workspaceId, "不存在的关键词").body(), "$.data.total"));

        String plan = transactionTemplate.execute(status -> {
            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
            return String.join("\n", jdbcTemplate.queryForList("""
                    EXPLAIN (COSTS OFF)
                    SELECT id FROM documents
                    WHERE content_md ILIKE ? ESCAPE '\\'
                    """, String.class, "%上线步骤%"));
        });
        assertNotNull(plan);
        assertTrue(plan.contains("trgm"), plan);
    }

    @Test
    void associationAndNotificationQueriesUseExpectedIndexes() throws Exception {
        Account owner = registerAndLogin("it-index");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Index Workspace\"}", owner.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Index P\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Index T\"}", owner.token(), null).body(), "$.data.id");
        long documentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents", "{\"title\":\"Index D\"}",
                owner.token(), null).body(), "$.data.id");
        assertEquals(200, send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/documents/" + documentId,
                null, owner.token(), null).status());
        jdbcTemplate.update("""
                INSERT INTO notifications (workspace_id, user_id, source_event_id, type, read_at)
                VALUES (?, ?, ?, 'TASK_ASSIGNED', NULL)
                """, workspaceId, owner.id(), UUID.randomUUID());

        String associationPlan = transactionTemplate.execute(status -> {
            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
            return String.join("\n", jdbcTemplate.queryForList("""
                    EXPLAIN (COSTS OFF)
                    SELECT task_id FROM task_documents
                    WHERE workspace_id = ? AND document_id = ?
                    """, String.class, workspaceId, documentId));
        });
        assertNotNull(associationPlan);
        assertTrue(associationPlan.contains("idx_task_documents_workspace_document"), associationPlan);

        String listPlan = transactionTemplate.execute(status -> {
            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
            return String.join("\n", jdbcTemplate.queryForList("""
                    EXPLAIN (COSTS OFF)
                    SELECT id FROM notifications
                    WHERE user_id = ?
                    ORDER BY created_at DESC, id DESC
                    LIMIT 20
                    """, String.class, owner.id()));
        });
        assertNotNull(listPlan);
        assertTrue(listPlan.contains("idx_notification_user_time"), listPlan);

        String unreadPlan = transactionTemplate.execute(status -> {
            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
            return String.join("\n", jdbcTemplate.queryForList("""
                    EXPLAIN (COSTS OFF)
                    SELECT COUNT(*) FROM notifications
                    WHERE user_id = ? AND read_at IS NULL
                    """, String.class, owner.id()));
        });
        assertNotNull(unreadPlan);
        assertTrue(unreadPlan.contains("idx_notification_user_unread"), unreadPlan);
    }

    @Test
    void documentListAndSearchAvoidProjectingFullContent() throws Exception {
        Account alice = registerAndLogin("it-summary");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Summary Projection\"}", alice.token(), null).body(), "$.data.id");
        String largeContent = "A".repeat(3000) + " needle";
        assertEquals(201, send(alice.client(), "POST", "/api/workspaces/" + workspaceId + "/documents",
                "{\"title\":\"Large doc\",\"contentMd\":\"%s\"}".formatted(largeContent),
                alice.token(), null).status());

        List<DocumentEntity> page = documentMapper.findPage(workspaceId, 10, 0);
        assertEquals(1, page.size());
        assertEquals(1200, page.get(0).getContentMd().length());
        List<DocumentEntity> found = documentMapper.search(workspaceId, "%needle%", "needle", 10, 0);
        assertEquals(1, found.size());
        assertEquals(1200, found.get(0).getContentMd().length());

        HttpResult listed = send(alice.client(), "GET", "/api/workspaces/" + workspaceId + "/documents",
                null, alice.token(), null);
        assertEquals(200, listed.status());
        assertTrue(json(listed.body(), "$.data.items[0].summary").length() <= 161);
    }

    @Test
    void roleMatrixTenantIsolationAndInvitationGuards() throws Exception {
        Account owner = registerAndLogin("it-role-owner");
        Account admin = registerAndLogin("it-role-admin");
        Account manager = registerAndLogin("it-role-manager");
        Account member = registerAndLogin("it-role-member");
        Account viewer = registerAndLogin("it-role-viewer");
        Account outsider = registerAndLogin("it-role-out");

        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"RBAC\"}", owner.token(), null).body(), "$.data.id");
        for (Account account : List.of(admin, manager, member, viewer)) {
            String role = account == admin ? "ADMIN" : account == manager ? "MANAGER"
                    : account == member ? "MEMBER" : "VIEWER";
            String token = json(send(owner.client(), "POST",
                    "/api/workspaces/" + workspaceId + "/invitations",
                    "{\"email\":\"%s\",\"role\":\"%s\"}".formatted(account.email(), role),
                    owner.token(), null).body(), "$.data.token");
            assertEquals(200, accept(account, token).status());
        }

        String projectBody = "{\"name\":\"RBAC P\"}";
        assertEquals(201, send(admin.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", projectBody, admin.token(), null).status());
        assertEquals(201, send(manager.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"M P\"}", manager.token(), null).status());
        assertEquals(403, send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"M\"}", member.token(), null).status());
        assertEquals(403, send(viewer.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"V\"}", viewer.token(), null).status());

        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", projectBody, owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"RBAC T\"}", member.token(), null).body(), "$.data.id");
        assertEquals(403, send(viewer.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"V T\"}", viewer.token(), null).status());
        assertEquals(201, send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"member comment\"}", member.token(), null).status());
        assertEquals(403, send(viewer.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"viewer comment\"}", viewer.token(), null).status());

        assertEquals(200, send(owner.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs", null, owner.token(), null).status());
        assertEquals(200, send(admin.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs", null, admin.token(), null).status());
        assertEquals(403, send(manager.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs", null, manager.token(), null).status());
        assertEquals(403, send(viewer.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents", "{\"title\":\"V doc\"}", viewer.token(), null).status());
        assertEquals(200, send(viewer.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents", null, viewer.token(), null).status());

        // 跨租户统一 404；未认证 401
        assertEquals(404, send(outsider.client(), "GET",
                "/api/workspaces/" + workspaceId, null, outsider.token(), null).status());
        assertEquals(404, send(outsider.client(), "GET",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId, null, outsider.token(), null).status());
        assertEquals(401, send(HttpClient.newHttpClient(), "GET",
                "/api/workspaces/" + workspaceId, null, null, null).status());

        // 伪造 assigneeId 不能绕过成员校验
        assertEquals(400, send(member.client(), "PUT",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId,
                "{\"title\":\"RBAC T\",\"assigneeId\":%d,\"priority\":\"MEDIUM\",\"version\":0}"
                        .formatted(outsider.id()), member.token(), null).status());

        // 撤销后接受、过期后接受、重复接受
        Account revokedUser = registerAndLogin("it-role-revoked");
        HttpResult revokedInvitation = send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(revokedUser.email()),
                owner.token(), null);
        String revokedToken = json(revokedInvitation.body(), "$.data.token");
        long revokedInvitationId = jsonLong(revokedInvitation.body(), "$.data.id");
        assertEquals(204, send(owner.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/invitations/" + revokedInvitationId,
                null, owner.token(), null).status());
        assertEquals(409, accept(revokedUser, revokedToken).status());

        Account expiredUser = registerAndLogin("it-role-expired");
        String expiredToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(expiredUser.email()),
                owner.token(), null).body(), "$.data.token");
        jdbcTemplate.update("UPDATE workspace_invitations SET expires_at = now() - interval '1 day' WHERE token_hash = ?",
                com.teamflow.common.crypto.Tokens.sha256Hex(expiredToken));
        assertEquals(409, accept(expiredUser, expiredToken).status());
        HttpResult replacement = send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(expiredUser.email()),
                owner.token(), null);
        assertEquals(201, replacement.status(), "过期邀请必须先让出 pending 唯一约束");
        assertEquals(409, accept(expiredUser, expiredToken).status());

        // 降级后立即失去写权限，恢复后立即恢复
        assertEquals(200, send(owner.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/members/" + member.id(),
                "{\"role\":\"VIEWER\"}", owner.token(), null).status());
        assertEquals(403, send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"after demote\"}", member.token(), null).status());
        assertEquals(200, send(owner.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/members/" + member.id(),
                "{\"role\":\"MEMBER\"}", owner.token(), null).status());
        assertEquals(201, send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"after restore\"}", member.token(), null).status());
    }

    @Test
    void databaseConstraintsAndSoftDeleteAreEnforced() throws Exception {
        Account alice = registerAndLogin("it-db-a");
        Account bob = registerAndLogin("it-db-b");
        long workspaceA = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"DB A\"}", alice.token(), null).body(), "$.data.id");
        long workspaceB = jsonLong(send(bob.client(), "POST", "/api/workspaces",
                "{\"name\":\"DB B\"}", bob.token(), null).body(), "$.data.id");
        long projectA = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceA + "/projects", "{\"name\":\"P A\"}",
                alice.token(), null).body(), "$.data.id");
        long projectB = jsonLong(send(bob.client(), "POST",
                "/api/workspaces/" + workspaceB + "/projects", "{\"name\":\"P B\"}",
                bob.token(), null).body(), "$.data.id");
        Map<String, Object> projectOwner = jdbcTemplate.queryForMap(
                "SELECT owner_id, created_by FROM projects WHERE id = ?", projectA);
        assertEquals(alice.id(), ((Number) projectOwner.get("owner_id")).longValue());
        assertEquals(alice.id(), ((Number) projectOwner.get("created_by")).longValue());
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "UPDATE projects SET owner_id = NULL WHERE id = ?", projectA));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "UPDATE projects SET owner_id = ? WHERE id = ?", bob.id(), projectA));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "UPDATE projects SET owner_id = ? WHERE id = ?", 99_999_999L, projectA));
        long taskA = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceA + "/projects/" + projectA + "/tasks",
                "{\"title\":\"T A\"}", alice.token(), null).body(), "$.data.id");
        long docB = jsonLong(send(bob.client(), "POST",
                "/api/workspaces/" + workspaceB + "/documents", "{\"title\":\"D B\"}",
                bob.token(), null).body(), "$.data.id");

        // 复合外键：跨工作区任务-项目、任务-文档均被数据库拒绝
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO tasks (workspace_id, project_id, title, status, priority, position, created_by)
                VALUES (?, ?, 'bad', 'TODO', 'MEDIUM', 1024, ?)
                """, workspaceA, projectB, alice.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO task_documents (workspace_id, task_id, document_id) VALUES (?, ?, ?)
                """, workspaceA, taskA, docB));

        // 通知唯一约束
        UUID eventId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO notifications (workspace_id, user_id, source_event_id, type)
                VALUES (?, ?, ?, 'COMMENT_ADDED')
                """, workspaceA, alice.id(), eventId);
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO notifications (workspace_id, user_id, source_event_id, type)
                VALUES (?, ?, ?, 'COMMENT_ADDED')
                """, workspaceA, alice.id(), eventId));

        // 软删除：行保留但默认查询不可见
        long documentId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceA + "/documents", "{\"title\":\"soft\"}",
                alice.token(), null).body(), "$.data.id");
        assertEquals(204, send(alice.client(), "DELETE",
                "/api/workspaces/" + workspaceA + "/documents/" + documentId, null, alice.token(), null).status());
        assertEquals(404, send(alice.client(), "GET",
                "/api/workspaces/" + workspaceA + "/documents/" + documentId, null, alice.token(), null).status());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM documents WHERE workspace_id = ? AND id = ? AND deleted_at IS NOT NULL",
                Integer.class, workspaceA, documentId));

        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'", String.class);
        assertTrue(indexes.contains("idx_document_title_trgm"));
        assertTrue(indexes.contains("idx_document_content_trgm"));
        assertTrue(indexes.contains("idx_audit_workspace_time"));
        assertTrue(indexes.contains("idx_outbox_pending"));
        assertTrue(indexes.contains("idx_task_documents_workspace_document"));
        assertTrue(indexes.contains("idx_notification_user_time"));
        assertTrue(indexes.contains("idx_notification_user_unread"));
        assertFalse(indexes.contains("idx_notification_unread"));
        assertFalse(indexes.contains("idx_document_search_fts"));
        String notificationTypeCheck = jdbcTemplate.queryForObject("""
                SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'ck_notification_type'
                """, String.class);
        for (NotificationType type : NotificationType.values()) {
            assertTrue(notificationTypeCheck.contains("'" + type.name() + "'"),
                    "notifications.type CHECK 必须包含枚举值 " + type.name());
        }
        Integer migrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success", Integer.class);
        assertEquals(11, migrations);
    }

    @Test
    void concurrentMovesAndOutboxClaimsStayConsistent() throws Exception {
        Account alice = registerAndLogin("it-conc-week5");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"W5\"}", alice.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"W5 P\"}",
                alice.token(), null).body(), "$.data.id");
        List<long[]> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            HttpResult task = send(alice.client(), "POST",
                    "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                    "{\"title\":\"C " + i + "\"}", alice.token(), null);
            tasks.add(new long[]{jsonLong(task.body(), "$.data.id"), jsonLong(task.body(), "$.data.version")});
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<java.util.concurrent.Future<Integer>> futures = new ArrayList<>();
        for (long[] task : tasks) {
            futures.add(pool.submit(() -> {
                start.await();
                return send(alice.client(), "PATCH",
                        "/api/workspaces/" + workspaceId + "/tasks/" + task[0] + "/move",
                        "{\"targetStatus\":\"IN_PROGRESS\",\"targetPosition\":1024,\"version\":%d}"
                                .formatted(task[1]), alice.token(), null).status();
            }));
        }
        start.countDown();
        for (var future : futures) {
            assertEquals(200, future.get(15, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        HttpResult board = send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks?status=IN_PROGRESS&size=100",
                null, alice.token(), null);
        assertEquals(8, jsonLong(board.body(), "$.data.total"));
        List<Integer> positions = JsonPath.read(board.body(), "$.data.items[*].position");
        assertEquals(8, new HashSet<>(positions).size());

        // 两个 Worker 同时领取：租约 + SKIP LOCKED 保证事件不重复
        // 先清空业务写入产生的待投递事件，避免与本用例的基准事件混在一起
        jdbcTemplate.update("UPDATE outbox_events SET status = 'PUBLISHED', published_at = now() WHERE status = 'PENDING'");
        for (int i = 0; i < 10; i++) {
            jdbcTemplate.update("""
                    INSERT INTO outbox_events (event_id, workspace_id, event_type, aggregate_id, payload, status, next_attempt_at)
                    VALUES (gen_random_uuid(), ?, 'TASK_CREATED', 1, '{"bench":true}'::jsonb, 'PENDING', now() + interval '30 minutes')
                    """, workspaceId);
        }
        Instant claimAt = Instant.now().plusSeconds(3600);
        ExecutorService claimPool = Executors.newFixedThreadPool(2);
        CountDownLatch claimStart = new CountDownLatch(1);
        List<java.util.concurrent.Future<List<Long>>> claims = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            claims.add(claimPool.submit(() -> {
                claimStart.await();
                return transactionTemplate.execute(status -> outboxMapper
                        .claimBatch(claimAt, claimAt.plusSeconds(30), 8, java.util.UUID.randomUUID()).stream()
                        .map(event -> event.getId())
                        .toList());
            }));
        }
        claimStart.countDown();
        List<Long> first = claims.get(0).get(15, TimeUnit.SECONDS);
        List<Long> second = claims.get(1).get(15, TimeUnit.SECONDS);
        claimPool.shutdownNow();
        Set<Long> union = new HashSet<>(first);
        union.addAll(second);
        assertEquals(10, union.size());
        assertEquals(0, first.stream().filter(second::contains).count());
        jdbcTemplate.update("DELETE FROM outbox_events WHERE payload = '{\"bench\":true}'::jsonb");
    }

    @Test
    void taskCreationWaitsForProjectLifecycleLock() throws Exception {
        Account alice = registerAndLogin("it-project-lock");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Project Lock\"}", alice.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Locked Project\"}",
                alice.token(), null).body(), "$.data.id");

        CountDownLatch projectLocked = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        ExecutorService lifecyclePool = Executors.newSingleThreadExecutor();
        Future<?> lifecycle = lifecyclePool.submit(() -> transactionTemplate.execute(status -> {
            jdbcTemplate.queryForObject("SELECT id FROM projects WHERE id = ? FOR UPDATE",
                    Long.class, projectId);
            projectLocked.countDown();
            try {
                releaseLock.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            jdbcTemplate.update("UPDATE tasks SET deleted_at = now() "
                    + "WHERE workspace_id = ? AND project_id = ? AND deleted_at IS NULL",
                    workspaceId, projectId);
            jdbcTemplate.update("UPDATE projects SET deleted_at = now() WHERE workspace_id = ? AND id = ?",
                    workspaceId, projectId);
            return null;
        }));

        ExecutorService requestPool = Executors.newSingleThreadExecutor();
        try {
            assertTrue(projectLocked.await(5, TimeUnit.SECONDS));
            Future<HttpResult> create = requestPool.submit(() -> send(alice.client(), "POST",
                    "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                    "{\"title\":\"blocked by lifecycle lock\"}", alice.token(), null));

            Thread.sleep(500);
            assertFalse(create.isDone(), "任务创建应等待项目生命周期行锁");
            releaseLock.countDown();
            lifecycle.get(10, TimeUnit.SECONDS);

            assertEquals(404, create.get(15, TimeUnit.SECONDS).status());
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tasks WHERE workspace_id = ? AND project_id = ? AND deleted_at IS NULL",
                    Integer.class, workspaceId, projectId));
        } finally {
            releaseLock.countDown();
            requestPool.shutdownNow();
            lifecyclePool.shutdownNow();
        }
    }

    @Test
    void stompAuthorizationAndDelivery() throws Exception {
        Account alice = registerAndLogin("it-ws");
        Account bob = registerAndLogin("it-ws-b");
        Account outsider = registerAndLogin("it-ws-c");
        Account dave = registerAndLogin("it-ws-d");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"WS IT\"}", alice.token(), null).body(), "$.data.id");
        String inviteToken = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());
        String daveInvite = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(dave.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, accept(dave, daveInvite).status());
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"WS P\"}",
                alice.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"WS T\"}", alice.token(), null).body(), "$.data.id");

        StompClient aliceSocket = StompClient.connect(port, alice.token());
        aliceSocket.subscribe("t1", "/topic/workspaces/" + workspaceId + "/tasks");
        aliceSocket.subscribe("u1", "/user/queue/notifications");
        Thread.sleep(300);

        assertEquals(201, send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"WS T2\"}", alice.token(), null).status());
        String taskEvent = aliceSocket.await(frame -> frame.startsWith("MESSAGE")
                && frame.contains("TASK_CREATED"), 10_000);
        assertNotNull(taskEvent, "工作区成员应收到任务事件");
        assertFalse(taskEvent.contains("password"));
        assertFalse(taskEvent.contains("token"));

        assertEquals(201, send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"realtime\"}", bob.token(), null).status());
        assertNotNull(aliceSocket.await(frame -> frame.startsWith("MESSAGE")
                && frame.contains("destination:/user/queue/notifications"), 10_000),
                "任务创建者应收到个人通知");

        // 成员被移除后，服务端应立即关闭其既有 WebSocket 会话
        StompClient daveSocket = StompClient.connect(port, dave.token());
        daveSocket.subscribe("d1", "/topic/workspaces/" + workspaceId + "/tasks");
        Thread.sleep(300);
        assertEquals(204, send(alice.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/members/" + dave.id(),
                null, alice.token(), null).status());
        assertEquals(1008, daveSocket.awaitClose(5_000));
        daveSocket.close();

        assertThrows(Exception.class, () -> StompClient.connect(port, "invalid-token"));

        StompClient outsiderSocket = StompClient.connect(port, outsider.token());
        outsiderSocket.subscribe("x1", "/topic/workspaces/" + workspaceId + "/tasks");
        assertNotNull(outsiderSocket.await(frame -> frame.startsWith("ERROR"), 5_000),
                "非成员订阅应被拒绝");

        aliceSocket.send("SEND", Map.of("destination", "/topic/workspaces/" + workspaceId + "/tasks"), "{}");
        assertNotNull(aliceSocket.await(frame -> frame.startsWith("ERROR"), 5_000),
                "客户端向 topic 发送应被拒绝");

        aliceSocket.close();
        outsiderSocket.close();
    }

    @Test
    void removedMemberDoesNotReceiveNotificationsAfterReconnect() throws Exception {
        Account alice = registerAndLogin("it-removed-a");
        Account bob = registerAndLogin("it-removed-b");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Removed Member WS\"}", alice.token(), null).body(), "$.data.id");
        String inviteToken = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"WS P\"}",
                alice.token(), null).body(), "$.data.id");
        HttpResult task = send(bob.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Removed member task\",\"assigneeId\":%d}".formatted(bob.id()),
                bob.token(), null);
        assertEquals(201, task.status());
        long taskId = jsonLong(task.body(), "$.data.id");
        jdbcTemplate.update("""
                INSERT INTO notifications (workspace_id, user_id, source_event_id, type, payload_json)
                VALUES (?, ?, ?, 'TASK_ASSIGNED', '{}'::jsonb)
                """, workspaceId, bob.id(), UUID.randomUUID());
        assertEquals(1, jsonLong(send(bob.client(), "GET", "/api/notifications?page=0&size=10",
                null, bob.token(), null).body(), "$.data.total"));

        assertEquals(204, send(alice.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/members/" + bob.id(),
                null, alice.token(), null).status());
        HttpResult hiddenNotifications = send(bob.client(), "GET", "/api/notifications?page=0&size=10",
                null, bob.token(), null);
        assertEquals(200, hiddenNotifications.status());
        assertEquals(0, jsonLong(hiddenNotifications.body(), "$.data.total"));
        assertEquals(0, jsonLong(send(bob.client(), "GET", "/api/notifications/unread-count",
                null, bob.token(), null).body(), "$.data.count"));
        HttpResult currentTask = send(alice.client(), "GET",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId, null, alice.token(), null);
        assertEquals(200, currentTask.status());
        long currentVersion = jsonLong(currentTask.body(), "$.data.version");

        // 移除成员后用仍有效的账号重连；用户队列仍可连接，但不能收到原工作区的通知内容。
        StompClient bobSocket = StompClient.connect(port, bob.token());
        bobSocket.subscribe("n1", "/user/queue/notifications");
        Thread.sleep(300);

        assertEquals(200, send(alice.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/move",
                "{\"targetStatus\":\"IN_PROGRESS\",\"targetPosition\":1024,\"version\":%d}".formatted(currentVersion),
                alice.token(), null).status());

        assertNull(bobSocket.await(frame -> frame.startsWith("MESSAGE")
                && frame.contains("destination:/user/queue/notifications"), 3_000),
                "被移除成员不得收到原工作区的通知帧");
        bobSocket.close();
    }

    @Test
    void memberRemovalClearsTaskAssigneeAndKeepsTaskEditable() throws Exception {
        Account alice = registerAndLogin("it-remove-assignee");
        Account bob = registerAndLogin("it-remove-assignee-b");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Remove Assignee\"}", alice.token(), null).body(), "$.data.id");
        String inviteToken = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Assigned Project\"}",
                alice.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Assigned\",\"assigneeId\":%d}".formatted(bob.id()),
                alice.token(), null).body(), "$.data.id");

        assertEquals(204, send(alice.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/members/" + bob.id(), null, alice.token(), null).status());

        Map<String, Object> task = jdbcTemplate.queryForMap(
                "SELECT assignee_id, version FROM tasks WHERE id = ?", taskId);
        assertNull(task.get("assignee_id"));
        long version = ((Number) task.get("version")).longValue();
        assertEquals(1L, version);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE workspace_id = ? AND action = 'TASK_ASSIGNEE_CLEARED'",
                Integer.class, workspaceId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE workspace_id = ? AND event_type = 'TASK_ASSIGNEE_CLEARED'",
                Integer.class, workspaceId));

        HttpResult updated = send(alice.client(), "PUT",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId,
                "{\"title\":\"Updated after removal\",\"priority\":\"MEDIUM\",\"version\":%d}".formatted(version),
                alice.token(), null);
        assertEquals(200, updated.status());
    }

    @Test
    void reindexIncrementsVersionAndSameColumnMoveDoesNotEmitStatusEvent() throws Exception {
        Account alice = registerAndLogin("it-reindex");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Reindex\"}", alice.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Board\"}",
                alice.token(), null).body(), "$.data.id");
        long first = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"A\"}", alice.token(), null).body(), "$.data.id");
        long second = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"B\"}", alice.token(), null).body(), "$.data.id");
        long moving = jsonLong(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"C\"}", alice.token(), null).body(), "$.data.id");
        jdbcTemplate.update("UPDATE tasks SET position = 1 WHERE id = ?", first);
        jdbcTemplate.update("UPDATE tasks SET position = 2 WHERE id = ?", second);
        jdbcTemplate.update("UPDATE tasks SET position = 3 WHERE id = ?", moving);

        HttpResult moved = send(alice.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + moving + "/move",
                "{\"targetStatus\":\"TODO\",\"targetPosition\":1,\"version\":0}", alice.token(), null);
        assertEquals(200, moved.status());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT version FROM tasks WHERE id = ?", Long.class, first));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT version FROM tasks WHERE id = ?", Long.class, second));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE workspace_id = ? AND aggregate_id = ? "
                        + "AND event_type = 'TASK_REORDERED'", Integer.class, workspaceId, moving));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE workspace_id = ? AND aggregate_id = ? "
                        + "AND event_type = 'TASK_STATUS_CHANGED'", Integer.class, workspaceId, moving));

        assertEquals(409, send(alice.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/tasks/" + first + "/move",
                "{\"targetStatus\":\"TODO\",\"targetPosition\":1024,\"version\":0}",
                alice.token(), null).status());
    }

    @Test
    void viewerCannotDeleteOwnHistoricalDocumentOrComment() throws Exception {
        Account owner = registerAndLogin("it-viewer-author");
        Account member = registerAndLogin("it-viewer-author-b");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Viewer Author\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Docs\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Comment target\"}", owner.token(), null).body(), "$.data.id");
        long documentId = jsonLong(send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents",
                "{\"title\":\"Member doc\",\"contentMd\":\"body\"}", member.token(), null).body(), "$.data.id");
        long commentId = jsonLong(send(member.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"member comment\"}", member.token(), null).body(), "$.data.id");
        assertEquals(200, send(owner.client(), "PATCH",
                "/api/workspaces/" + workspaceId + "/members/" + member.id(),
                "{\"role\":\"VIEWER\"}", owner.token(), null).status());

        assertEquals(403, send(member.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/documents/" + documentId,
                null, member.token(), null).status());
        assertEquals(403, send(member.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments/" + commentId,
                null, member.token(), null).status());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM documents WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, documentId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM comments WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, commentId));
    }

    @Test
    void concurrentDeletesReturnSingleSuccessAndSingleAuditOrOutbox() throws Exception {
        Account owner = registerAndLogin("it-delete-conc");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Delete Concurrency\"}", owner.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Task Project\"}",
                owner.token(), null).body(), "$.data.id");
        long secondProjectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Delete Project\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Concurrent delete task\"}", owner.token(), null).body(), "$.data.id");
        long documentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents", "{\"title\":\"Concurrent doc\"}",
                owner.token(), null).body(), "$.data.id");
        long commentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"concurrent comment\"}", owner.token(), null).body(), "$.data.id");

        List<Integer> documentStatuses = concurrentDelete(owner,
                "/api/workspaces/" + workspaceId + "/documents/" + documentId);
        documentStatuses.sort(Integer::compareTo);
        assertEquals(List.of(204, 404), documentStatuses);
        assertEquals(1, countAudit(workspaceId, "DOCUMENT_DELETED", "DOCUMENT", documentId));
        assertEquals(1, countOutbox(workspaceId, "DOCUMENT_DELETED", documentId));

        List<Integer> commentStatuses = concurrentDelete(owner,
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments/" + commentId);
        commentStatuses.sort(Integer::compareTo);
        assertEquals(List.of(204, 404), commentStatuses);
        assertEquals(1, countOutbox(workspaceId, "COMMENT_DELETED", commentId));

        List<Integer> taskStatuses = concurrentDelete(owner,
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId);
        taskStatuses.sort(Integer::compareTo);
        assertEquals(List.of(204, 404), taskStatuses);
        assertEquals(1, countAudit(workspaceId, "TASK_DELETED", "TASK", taskId));
        assertEquals(1, countOutbox(workspaceId, "TASK_DELETED", taskId));

        List<Integer> projectStatuses = concurrentDelete(owner,
                "/api/workspaces/" + workspaceId + "/projects/" + secondProjectId);
        projectStatuses.sort(Integer::compareTo);
        assertEquals(List.of(204, 404), projectStatuses);
        assertEquals(1, countAudit(workspaceId, "PROJECT_DELETED", "PROJECT", secondProjectId));
    }

    @Test
    void deletedTaskSuppressesPendingTaskAndCommentNotifications() throws Exception {
        Account owner = registerAndLogin("it-stale-notify");
        Account member = registerAndLogin("it-stale-notify-b");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Stale Notifications\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Stale P\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Will be deleted\"}", owner.token(), null).body(), "$.data.id");
        long commentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"pending comment\"}", owner.token(), null).body(), "$.data.id");

        UUID taskEventId = UUID.randomUUID();
        UUID commentEventId = UUID.randomUUID();
        String taskPayload = """
                {"resourceType":"TASK","actorId":%d,"recipientIds":[%d],"data":{"message":"stale task"}}
                """.formatted(owner.id(), member.id());
        String commentPayload = """
                {"resourceType":"COMMENT","actorId":%d,"recipientIds":[%d],"data":{"message":"stale comment","taskId":%d}}
                """.formatted(owner.id(), member.id(), taskId);
        jdbcTemplate.update("""
                INSERT INTO outbox_events (event_id, workspace_id, event_type, aggregate_id, payload, status, next_attempt_at)
                VALUES (?, ?, 'TASK_STATUS_CHANGED', ?, CAST(? AS jsonb), 'PENDING', now() + interval '30 minutes')
                """, taskEventId, workspaceId, taskId, taskPayload);
        jdbcTemplate.update("""
                INSERT INTO outbox_events (event_id, workspace_id, event_type, aggregate_id, payload, status, next_attempt_at)
                VALUES (?, ?, 'COMMENT_ADDED', ?, CAST(? AS jsonb), 'PENDING', now() + interval '30 minutes')
                """, commentEventId, workspaceId, commentId, commentPayload);

        assertEquals(204, send(owner.client(), "DELETE",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId,
                null, owner.token(), null).status());
        jdbcTemplate.update("UPDATE outbox_events SET next_attempt_at = now() WHERE event_id IN (?, ?)",
                taskEventId, commentEventId);

        Integer published = 0;
        for (int i = 0; i < 20 && published < 2; i++) {
            outboxPublisher.publishPending();
            published = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM outbox_events
                    WHERE event_id IN (?, ?) AND status = 'PUBLISHED'
                    """, Integer.class, taskEventId, commentEventId);
            if (published < 2) {
                Thread.sleep(150);
            }
        }
        assertEquals(2, published, "待投递事件应被处理，而不是停在 PENDING");
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notifications
                WHERE user_id = ? AND source_event_id IN (?, ?)
                """, Integer.class, member.id(), taskEventId, commentEventId),
                "任务删除后，待投递的 TASK/COMMENT 事件不得生成通知");
    }

    @Test
    void archivedProjectBlocksDocumentLinksAndCommentDeletion() throws Exception {
        Account owner = registerAndLogin("it-archived");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Archived Project\"}", owner.token(), null).body(), "$.data.id");
        long projectId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects", "{\"name\":\"Archive P\"}",
                owner.token(), null).body(), "$.data.id");
        long taskId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId + "/tasks",
                "{\"title\":\"Archive task\"}", owner.token(), null).body(), "$.data.id");
        long documentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/documents", "{\"title\":\"Archive doc\"}",
                owner.token(), null).body(), "$.data.id");
        long commentId = jsonLong(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/tasks/" + taskId + "/comments",
                "{\"content\":\"archive comment\"}", owner.token(), null).body(), "$.data.id");
        String linkPath = "/api/workspaces/" + workspaceId + "/tasks/" + taskId
                + "/documents/" + documentId;
        String commentPath = "/api/workspaces/" + workspaceId + "/tasks/" + taskId
                + "/comments/" + commentId;

        assertEquals(200, send(owner.client(), "PUT",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId,
                "{\"name\":\"Archive P\",\"status\":\"ARCHIVED\"}", owner.token(), null).status());
        assertEquals(409, send(owner.client(), "POST", linkPath, null, owner.token(), null).status());
        assertEquals(409, send(owner.client(), "DELETE", linkPath, null, owner.token(), null).status());
        assertEquals(409, send(owner.client(), "DELETE", commentPath, null, owner.token(), null).status());

        assertEquals(200, send(owner.client(), "PUT",
                "/api/workspaces/" + workspaceId + "/projects/" + projectId,
                "{\"name\":\"Archive P\",\"status\":\"ACTIVE\"}", owner.token(), null).status());
        assertEquals(200, send(owner.client(), "POST", linkPath, null, owner.token(), null).status());
        assertEquals(204, send(owner.client(), "DELETE", linkPath, null, owner.token(), null).status());
        assertEquals(204, send(owner.client(), "DELETE", commentPath, null, owner.token(), null).status());
    }

    @Test
    void concurrentOwnershipTransferKeepsExactlyOneOwner() throws Exception {
        Account alice = registerAndLogin("it-transfer-a");
        Account bob = registerAndLogin("it-transfer-b");
        Account carol = registerAndLogin("it-transfer-c");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Transfer Race\"}", alice.token(), null).body(), "$.data.id");
        for (Account target : List.of(bob, carol)) {
            String inviteToken = json(send(alice.client(), "POST",
                    "/api/workspaces/" + workspaceId + "/invitations",
                    "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(target.email()),
                    alice.token(), null).body(), "$.data.token");
            assertEquals(200, accept(target, inviteToken).status());
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<HttpResult> toBob = pool.submit(() -> {
            start.await();
            return send(HttpClient.newHttpClient(), "POST",
                    "/api/workspaces/" + workspaceId + "/transfer-ownership",
                    "{\"userId\":%d}".formatted(bob.id()), alice.token(), null);
        });
        Future<HttpResult> toCarol = pool.submit(() -> {
            start.await();
            return send(HttpClient.newHttpClient(), "POST",
                    "/api/workspaces/" + workspaceId + "/transfer-ownership",
                    "{\"userId\":%d}".formatted(carol.id()), alice.token(), null);
        });
        start.countDown();
        List<HttpResult> results = List.of(toBob.get(20, TimeUnit.SECONDS),
                toCarol.get(20, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, results.stream().filter(result -> result.status() == 200).count());
        assertTrue(results.stream().allMatch(result -> result.status() < 500));
        assertSingleOwner(workspaceId);
    }

    @Test
    void concurrentTransferAndMemberRemovalLeavesConsistentOwner() throws Exception {
        Account alice = registerAndLogin("it-transfer-remove-a");
        Account bob = registerAndLogin("it-transfer-remove-b");
        long workspaceId = jsonLong(send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"Transfer Remove Race\"}", alice.token(), null).body(), "$.data.id");
        String inviteToken = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(bob.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, accept(bob, inviteToken).status());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<HttpResult> transfer = pool.submit(() -> {
            start.await();
            return send(HttpClient.newHttpClient(), "POST",
                    "/api/workspaces/" + workspaceId + "/transfer-ownership",
                    "{\"userId\":%d}".formatted(bob.id()), alice.token(), null);
        });
        Future<HttpResult> remove = pool.submit(() -> {
            start.await();
            return send(HttpClient.newHttpClient(), "DELETE",
                    "/api/workspaces/" + workspaceId + "/members/" + bob.id(),
                    null, alice.token(), null);
        });
        start.countDown();
        List<HttpResult> results = List.of(transfer.get(20, TimeUnit.SECONDS),
                remove.get(20, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, results.stream().filter(result -> result.status() == 200 || result.status() == 204).count());
        assertTrue(results.stream().allMatch(result -> result.status() < 500));
        assertSingleOwner(workspaceId);
    }

    @Test
    void ownershipTransferUsesFixedAdminDemotionAndHiddenNonMember() throws Exception {
        Account owner = registerAndLogin("it-transfer-contract-a");
        Account member = registerAndLogin("it-transfer-contract-b");
        Account outsider = registerAndLogin("it-transfer-contract-c");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Transfer Contract\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());
        String path = "/api/workspaces/" + workspaceId + "/transfer-ownership";

        assertEquals(409, send(owner.client(), "POST", path,
                "{\"userId\":%d}".formatted(owner.id()), owner.token(), null).status());
        assertEquals(404, send(owner.client(), "POST", path,
                "{\"userId\":%d}".formatted(outsider.id()), owner.token(), null).status());
        HttpResult transferred = send(owner.client(), "POST", path,
                "{\"userId\":%d}".formatted(member.id()), owner.token(), null);
        assertEquals(200, transferred.status());
        assertEquals("ADMIN", json(transferred.body(), "$.data.role"));
        assertEquals(member.id(), jsonLong(transferred.body(), "$.data.ownerId"));
        assertEquals("ADMIN", jdbcTemplate.queryForObject(
                "SELECT role FROM workspace_members WHERE workspace_id = ? AND user_id = ?",
                String.class, workspaceId, owner.id()));
        assertEquals("OWNER", jdbcTemplate.queryForObject(
                "SELECT role FROM workspace_members WHERE workspace_id = ? AND user_id = ?",
                String.class, workspaceId, member.id()));
        assertEquals(member.id(), jdbcTemplate.queryForObject(
                "SELECT owner_id FROM workspaces WHERE id = ?", Long.class, workspaceId));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM audit_logs
                WHERE workspace_id = ? AND action = 'OWNERSHIP_TRANSFERRED'
                """, Integer.class, workspaceId));
    }

    @Test
    void outboxLeaseFencingPreventsStaleWorkerPublish() {
        UUID eventId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO outbox_events (event_id, event_type, aggregate_id, payload, status, next_attempt_at)
                VALUES (?, 'TASK_UPDATED', 1, '{}'::jsonb, 'PENDING', now() + interval '1 hour')
                """, eventId);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM outbox_events WHERE event_id = ?", Long.class, eventId);
        Instant claimAt = Instant.now().plusSeconds(7200);
        UUID firstLease = UUID.randomUUID();
        List<OutboxEventEntity> firstClaim = transactionTemplate.execute(status ->
                outboxMapper.claimBatch(claimAt, claimAt.plusSeconds(30), 50, firstLease));
        assertNotNull(firstClaim);
        assertTrue(firstClaim.stream().anyMatch(event -> id.equals(event.getId())));
        jdbcTemplate.update("UPDATE outbox_events SET next_attempt_at = ? WHERE id = ?",
                java.sql.Timestamp.from(claimAt), id);

        UUID secondLease = UUID.randomUUID();
        List<OutboxEventEntity> secondClaim = transactionTemplate.execute(status ->
                outboxMapper.claimBatch(claimAt, claimAt.plusSeconds(30), 50, secondLease));
        assertNotNull(secondClaim);
        assertTrue(secondClaim.stream().anyMatch(event -> id.equals(event.getId())));

        assertEquals(0, outboxMapper.markPublished(id, Instant.now(), firstLease));
        assertEquals(1, outboxMapper.markPublished(id, Instant.now(), secondLease));
        jdbcTemplate.update("DELETE FROM outbox_events WHERE id = ?", id);
    }

    @Test
    void deletingWorkspaceClosesSubscribedWebSockets() throws Exception {
        Account owner = registerAndLogin("it-delete-ws-a");
        Account member = registerAndLogin("it-delete-ws-b");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Delete WS\"}", owner.token(), null).body(), "$.data.id");
        String inviteToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(member.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(member, inviteToken).status());

        StompClient memberSocket = StompClient.connect(port, member.token());
        memberSocket.subscribe("t1", "/topic/workspaces/" + workspaceId + "/tasks");
        Thread.sleep(300);
        assertEquals(204, send(owner.client(), "DELETE", "/api/workspaces/" + workspaceId,
                null, owner.token(), null).status());
        assertEquals(1008, memberSocket.awaitClose(5_000));
        memberSocket.close();
    }

    @Test
    void workspaceLifecycleAuditsAndDeletedOwnerQuery() throws Exception {
        Account owner = registerAndLogin("it-audit-lifecycle-a");
        Account admin = registerAndLogin("it-audit-lifecycle-b");
        long workspaceId = jsonLong(send(owner.client(), "POST", "/api/workspaces",
                "{\"name\":\"Audit Lifecycle\"}", owner.token(), null).body(), "$.data.id");
        String adminInvite = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"ADMIN\"}".formatted(admin.email()),
                owner.token(), null).body(), "$.data.token");
        assertEquals(200, accept(admin, adminInvite).status());
        assertEquals(201, send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(uniqueEmail("it-audit-invitee")),
                owner.token(), null).status());
        assertEquals(200, send(owner.client(), "PUT", "/api/workspaces/" + workspaceId,
                "{\"name\":\"Audit Lifecycle Renamed\",\"description\":\"updated\"}",
                owner.token(), null).status());
        assertEquals(204, send(owner.client(), "DELETE", "/api/workspaces/" + workspaceId,
                null, owner.token(), null).status());

        assertEquals(200, send(owner.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs?page=0&size=50",
                null, owner.token(), null).status());
        assertEquals(404, send(admin.client(), "GET",
                "/api/workspaces/" + workspaceId + "/audit-logs?page=0&size=50",
                null, admin.token(), null).status());
        for (String action : List.of("WORKSPACE_CREATED", "WORKSPACE_UPDATED", "WORKSPACE_DELETED",
                "INVITATION_CREATED")) {
            int expected = "INVITATION_CREATED".equals(action) ? 2 : 1;
            assertEquals(expected, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM audit_logs WHERE workspace_id = ? AND action = ?",
                    Integer.class, workspaceId, action), action);
        }
    }

    @Test
    void disablingUserInvalidatesAccessTokenAndClosesSocket() throws Exception {
        Account account = registerAndLogin("it-disable-user");
        StompClient socket = StompClient.connect(port, account.token());
        socket.subscribe("n1", "/user/queue/notifications");

        jdbcTemplate.update("UPDATE users SET status = 'DISABLED' WHERE id = ?", account.id());

        assertEquals(1008, socket.awaitClose(5_000));
        assertEquals(401, send(account.client(), "GET", "/api/users/me",
                null, account.token(), null).status());
        socket.close();
    }

    private void assertSingleOwner(long workspaceId) {
        Long ownerId = jdbcTemplate.queryForObject(
                "SELECT owner_id FROM workspaces WHERE id = ?", Long.class, workspaceId);
        List<Long> owners = jdbcTemplate.queryForList(
                "SELECT user_id FROM workspace_members WHERE workspace_id = ? AND role = 'OWNER' "
                        + "AND deleted_at IS NULL", Long.class, workspaceId);
        assertEquals(1, owners.size(), "工作区必须恰好有一个活跃 OWNER");
        assertEquals(ownerId, owners.get(0), "workspaces.owner_id 必须与唯一 OWNER 成员一致");
    }

    private HttpResult accept(Account account, String token) throws Exception {
        return send(account.client(), "POST", "/api/invitations/accept",
                "{\"token\":\"%s\"}".formatted(token), account.token(), null);
    }

    private List<Integer> concurrentDelete(Account account, String path) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return send(account.client(), "DELETE", path, null, account.token(), null).status();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(15, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    private int countAudit(long workspaceId, String action, String resourceType, long resourceId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM audit_logs
                WHERE workspace_id = ? AND action = ? AND resource_type = ? AND resource_id = ?
                """, Integer.class, workspaceId, action, resourceType, resourceId);
    }

    private int countOutbox(long workspaceId, String eventType, long aggregateId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM outbox_events
                WHERE workspace_id = ? AND event_type = ? AND aggregate_id = ?
                """, Integer.class, workspaceId, eventType, aggregateId);
    }

    private List<Long> sortedTaskIds(Account account, long workspaceId, long projectId,
                                     String sort, int size) throws Exception {
        List<Long> ids = new ArrayList<>();
        int page = 0;
        while (true) {
            HttpResult result = send(account.client(), "GET",
                    "/api/workspaces/" + workspaceId + "/projects/" + projectId
                            + "/tasks?sort=" + sort + "&page=" + page + "&size=" + size,
                    null, account.token(), null);
            assertEquals(200, result.status());
            List<Integer> pageIds = JsonPath.read(result.body(), "$.data.items[*].id");
            if (pageIds.isEmpty()) {
                break;
            }
            ids.addAll(pageIds.stream().map(Integer::longValue).toList());
            long totalPages = jsonLong(result.body(), "$.data.totalPages");
            page++;
            if (page >= totalPages) {
                break;
            }
        }
        return ids;
    }

    private HttpResult search(Account account, long workspaceId, String query) throws Exception {
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        return send(account.client(), "GET",
                "/api/workspaces/" + workspaceId + "/documents/search?q=" + encoded,
                null, account.token(), null);
    }

    private List<String> awaitNotificationType(Account account, String type) throws Exception {
        List<String> types = List.of();
        for (int i = 0; i < 20 && !types.contains(type); i++) {
            outboxPublisher.publishPending();
            types = notificationTypes(account);
            if (!types.contains(type)) {
                Thread.sleep(150);
            }
        }
        return types;
    }

    private List<String> notificationTypes(Account account) throws Exception {
        HttpResult notifications = send(account.client(), "GET", "/api/notifications?page=0&size=50",
                null, account.token(), null);
        assertEquals(200, notifications.status());
        return JsonPath.read(notifications.body(), "$.data.items[*].type");
    }

    private Account registerAndLogin(String prefix) throws Exception {
        String email = uniqueEmail(prefix);
        HttpClient client = newClient();
        String body = """
                {"email":"%s","password":"Password123","displayName":"%s"}
                """.formatted(email, prefix);
        assertEquals(201, send(client, "POST", "/api/auth/register", body, null, null).status());
        HttpResult login = send(client, "POST", "/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"Password123\"}".formatted(email), null, null);
        assertEquals(200, login.status());
        return new Account(email, json(login.body(), "$.data.accessToken"), client,
                jsonLong(login.body(), "$.data.user.id"));
    }

    private HttpClient newClient() {
        return HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    private HttpResult send(HttpClient client, String method, String path, String body,
                            String token, String csrf) throws Exception {
        return execute(client, method, path, body, token, csrf, null);
    }

    private HttpResult sendWithoutCookies(String method, String path, String body,
                                          String cookieHeader, String csrf) throws Exception {
        return execute(HttpClient.newHttpClient(), method, path, body, null, csrf, cookieHeader);
    }

    private HttpResult execute(HttpClient client, String method, String path, String body, String token,
                               String csrf, String cookieHeader) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (csrf != null) {
            builder.header("X-XSRF-TOKEN", csrf);
        }
        if (cookieHeader != null) {
            builder.header("Cookie", cookieHeader);
        }
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new HttpResult(response.statusCode(), response.body(), response.headers());
    }

    private static String cookieValue(HttpClient client, String name) {
        CookieManager manager = (CookieManager) client.cookieHandler().orElseThrow();
        List<HttpCookie> cookies = manager.getCookieStore().getCookies();
        return cookies.stream()
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private static String json(String body, String path) {
        return JsonPath.read(body, path);
    }

    /** JSON 数字在 JsonPath 中解析为 Integer/Long，统一按 Number 取值。 */
    private static long jsonLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static int jsonListSize(String body, String path) {
        List<?> values = JsonPath.read(body, path);
        return values.size();
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private record HttpResult(int status, String body, HttpHeaders headers) {
    }

    /** 最小 STOMP 客户端：JDK WebSocket 直接发送帧，用于验证 CONNECT/SUBSCRIBE/SEND 授权与推送。 */
    private static final class StompClient implements WebSocket.Listener {

        private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        private final CompletableFuture<Integer> closedCode = new CompletableFuture<>();
        private final StringBuilder buffer = new StringBuilder();
        private WebSocket socket;

        static StompClient connect(int port, String token) throws Exception {
            StompClient client = new StompClient();
            client.socket = HttpClient.newHttpClient()
                    .newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), client)
                    .get(5, TimeUnit.SECONDS);
            client.send("CONNECT", Map.of("accept-version", "1.2", "host", "localhost",
                    "Authorization", "Bearer " + token), "");
            String connected = client.await(frame -> frame.startsWith("CONNECTED"), 5_000);
            if (connected == null) {
                client.close();
                throw new IllegalStateException("STOMP CONNECT rejected");
            }
            return client;
        }

        void subscribe(String id, String destination) throws Exception {
            send("SUBSCRIBE", Map.of("id", id, "destination", destination), "");
        }

        void send(String command, Map<String, String> headers, String body) throws Exception {
            StringBuilder text = new StringBuilder(command).append('\n');
            headers.forEach((key, value) -> text.append(key).append(':').append(value).append('\n'));
            text.append('\n').append(body).append('\0');
            socket.sendText(text.toString(), true).get(5, TimeUnit.SECONDS);
        }

        String await(Predicate<String> predicate, long timeoutMs) throws InterruptedException {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                String frame = frames.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
                if (frame == null) {
                    break;
                }
                if (predicate.test(frame)) {
                    return frame;
                }
            }
            return null;
        }

        void close() {
            try {
                socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye").get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // 关闭失败不影响断言
            }
            socket.abort();
        }

        Integer awaitClose(long timeoutMs) {
            try {
                return closedCode.get(timeoutMs, TimeUnit.MILLISECONDS);
            } catch (Exception ex) {
                return null;
            }
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                frames.add(buffer.toString());
                buffer.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closedCode.complete(statusCode);
            return null;
        }
    }

    private record Account(String email, String token, HttpClient client, long id) {
    }
}
