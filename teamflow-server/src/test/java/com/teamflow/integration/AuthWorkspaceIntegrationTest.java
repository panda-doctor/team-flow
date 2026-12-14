package com.teamflow.integration;

import com.jayway.jsonpath.JsonPath;
import com.teamflow.comment.CommentService;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.outbox.OutboxPublisher;
import com.teamflow.outbox.mapper.OutboxMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 PostgreSQL 容器上的接口级集成测试：Flyway 迁移、认证与租户隔离、邀请流程。
 * 无 Docker 的环境（本地 Windows）自动跳过；CI 的 ubuntu runner 会实际执行。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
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

        HttpResult refresh = send(client, "POST", "/api/auth/refresh", "{}", null, csrfToken);
        assertEquals(200, refresh.status());
        String rotatedCookie = cookieValue(client, "tf_refresh");
        assertNotNull(rotatedCookie);
        assertNotEquals(refreshCookie, rotatedCookie);

        // 重放旧刷新令牌：401，并撤销令牌族，当前令牌也失效
        String replayCookie = "tf_refresh=" + refreshCookie + "; XSRF-TOKEN=" + xsrfCookie;
        assertEquals(401, sendWithoutCookies("POST", "/api/auth/refresh", "{}", replayCookie, csrfToken).status());
        assertEquals(401, send(client, "POST", "/api/auth/refresh", "{}", null, csrfToken).status());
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

        assertEquals(200, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());
        assertEquals(409, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());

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
        assertEquals(200, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());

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
        assertEquals(200, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());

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

        long unread = 0;
        for (int i = 0; i < 20 && unread == 0; i++) {
            Thread.sleep(300);
            unread = jsonLong(send(alice.client(), "GET", "/api/notifications/unread-count",
                    null, alice.token(), null).body(), "$.data.count");
        }
        assertTrue(unread >= 1);

        // 重复投递不增加未读数
        outboxPublisher.publishPending();
        Thread.sleep(300);
        assertEquals(unread, jsonLong(send(alice.client(), "GET", "/api/notifications/unread-count",
                null, alice.token(), null).body(), "$.data.count"));

        HttpResult notifications = send(alice.client(), "GET", "/api/notifications?page=0&size=10",
                null, alice.token(), null);
        long notificationId = jsonLong(notifications.body(), "$.data.items[0].id");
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
    }

    @Test
    void outboxRetryCounterAdvancesAfterDatabaseFailure() throws Exception {
        Account alice = registerAndLogin("it-outbox-fail");
        HttpResult workspace = send(alice.client(), "POST", "/api/workspaces",
                "{\"name\":\"IT Outbox Fail\"}", alice.token(), null);
        long workspaceId = jsonLong(workspace.body(), "$.data.id");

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
                    VALUES (gen_random_uuid(), ?, 'TASK_STATUS_CHANGED', 1, CAST(? AS jsonb), 'PENDING', now())
                    """, workspaceId, payload);

            long retry = 0;
            for (int i = 0; i < 20 && retry == 0; i++) {
                Thread.sleep(300);
                retry = jdbcTemplate.queryForObject(
                        "SELECT retry_count FROM outbox_events WHERE workspace_id = ?", Long.class, workspaceId);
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
        assertEquals(200, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());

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
            assertEquals(200, send(account.client(), "POST", "/api/invitations/" + token + "/accept",
                    "{}", account.token(), null).status());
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
        assertEquals(409, send(revokedUser.client(), "POST", "/api/invitations/" + revokedToken + "/accept",
                "{}", revokedUser.token(), null).status());

        Account expiredUser = registerAndLogin("it-role-expired");
        String expiredToken = json(send(owner.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(expiredUser.email()),
                owner.token(), null).body(), "$.data.token");
        jdbcTemplate.update("UPDATE workspace_invitations SET expires_at = now() - interval '1 day' WHERE token_hash = ?",
                com.teamflow.common.crypto.Tokens.sha256Hex(expiredToken));
        assertEquals(409, send(expiredUser.client(), "POST", "/api/invitations/" + expiredToken + "/accept",
                "{}", expiredUser.token(), null).status());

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
        assertFalse(indexes.contains("idx_document_search_fts"));
        Integer migrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success", Integer.class);
        assertEquals(6, migrations);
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
                        .claimBatch(claimAt, claimAt.plusSeconds(30), 8).stream()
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
        assertEquals(200, send(bob.client(), "POST", "/api/invitations/" + inviteToken + "/accept",
                "{}", bob.token(), null).status());
        String daveInvite = json(send(alice.client(), "POST",
                "/api/workspaces/" + workspaceId + "/invitations",
                "{\"email\":\"%s\",\"role\":\"MEMBER\"}".formatted(dave.email()),
                alice.token(), null).body(), "$.data.token");
        assertEquals(200, send(dave.client(), "POST", "/api/invitations/" + daveInvite + "/accept",
                "{}", dave.token(), null).status());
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
