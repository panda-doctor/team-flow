package com.teamflow.integration;

import com.jayway.jsonpath.JsonPath;
import com.teamflow.comment.CommentService;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.outbox.OutboxPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    private record Account(String email, String token, HttpClient client, long id) {
    }
}
