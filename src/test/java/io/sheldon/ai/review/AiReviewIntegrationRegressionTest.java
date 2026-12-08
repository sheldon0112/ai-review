package io.sheldon.ai.review;

import io.sheldon.ai.review.constants.AiReviewConstants;
import io.sheldon.ai.review.entity.MrReviewLog;
import io.sheldon.ai.review.repository.MrReviewLogRepository;
import io.sheldon.ai.review.service.ReviewService;
import io.sheldon.ai.review.webhook.GitHubWebhookHandler;
import io.sheldon.ai.review.webhook.GitLabWebhookHandler;
import io.sheldon.ai.review.webhook.GiteaWebhookHandler;
import io.sheldon.ai.review.webhook.WebhookSignatureVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 三阶段改动全链路集成回归测试：
 * 覆盖 Spring 容器装配、SQLite JPA 持久化与 commit_sha 幂等、大盘鉴权与分页、Actuator 健康检查、三平台 Webhook 签名与 /review 路由
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-regression.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.datasource.username=",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "dashboard.auth.username=admin",
        "dashboard.auth.password=pass123",
        "github.access-token=gh-token",
        "github.webhook-secret=gh-secret",
        "gitlab.access-token=gl-token",
        "gitlab.webhook-secret=gl-secret",
        "gitea.access-token=gt-token",
        "gitea.url=https://gitea.example.com",
        "gitea.webhook-secret=gt-secret"
})
class AiReviewIntegrationRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MrReviewLogRepository mrReviewLogRepository;

    @Autowired
    private ReviewService reviewService;

    @MockBean
    private GitHubWebhookHandler gitHubWebhookHandler;

    @MockBean
    private GitLabWebhookHandler gitLabWebhookHandler;

    @MockBean
    private GiteaWebhookHandler giteaWebhookHandler;

    private String basicAuthHeader;

    @BeforeEach
    void setUp() {
        mrReviewLogRepository.deleteAll();
        basicAuthHeader = "Basic " + Base64.getEncoder()
                .encodeToString("admin:pass123".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void shouldExposeHealthEndpointWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void shouldProtectDashboardAndPaginatePersistedLogsWithCommitShaDedup() throws Exception {
        // 未认证请求应返回 401
        mockMvc.perform(get("/api/review/logs"))
                .andExpect(status().isUnauthorized());

        // 真实写入 3 条记录验证 JPA 持久化与 commit_sha 幂等查询
        reviewService.insertMrReviewLog(MrReviewLog.builder()
                .projectName("demo").author("alice").sourceBranch("feat-1").targetBranch("main")
                .updatedAt(1700000100L).score(80).commitSha("sha-1").build());
        reviewService.insertMrReviewLog(MrReviewLog.builder()
                .projectName("demo").author("bob").sourceBranch("feat-2").targetBranch("main")
                .updatedAt(1700000200L).score(90).commitSha("sha-2").build());
        reviewService.insertMrReviewLog(MrReviewLog.builder()
                .projectName("demo").author("charlie").sourceBranch("feat-3").targetBranch("main")
                .updatedAt(1700000300L).score(100).commitSha("sha-3").build());

        assertTrue(reviewService.hasMrReviewForCommit("demo", "sha-2"));
        assertFalse(reviewService.hasMrReviewForCommit("demo", "sha-999"));

        // 第 1 页（每页 2 条）
        mockMvc.perform(get("/api/review/logs")
                        .param("type", "mr")
                        .param("page", "1")
                        .param("size", "2")
                        .header("Authorization", basicAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total_pages").value(2))
                .andExpect(jsonPath("$.average_score").value(90.0))
                .andExpect(jsonPath("$.data.length()").value(2));

        // 第 2 页（剩余 1 条）
        mockMvc.perform(get("/api/review/logs")
                        .param("type", "mr")
                        .param("page", "2")
                        .param("size", "2")
                        .header("Authorization", basicAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void shouldEnforceWebhookSignaturesAndRouteReviewCommandsEndToEnd() throws Exception {
        String ghPayload = "{\"action\":\"created\",\"comment\":{\"body\":\"/review\"}}";
        // 未签名应返回 401（且不被 DashboardAuthFilter 误拦）
        mockMvc.perform(post("/review/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AiReviewConstants.HEADER_GITHUB_EVENT, AiReviewConstants.EVENT_ISSUE_COMMENT)
                        .content(ghPayload))
                .andExpect(status().isUnauthorized());

        // 合法 GitHub 签名应返回 200 并路由至 handleIssueComment
        String ghSig = "sha256=" + computeHmac(ghPayload, "gh-secret");
        mockMvc.perform(post("/review/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AiReviewConstants.HEADER_GITHUB_EVENT, AiReviewConstants.EVENT_ISSUE_COMMENT)
                        .header(AiReviewConstants.HEADER_GITHUB_SIGNATURE_256, ghSig)
                        .content(ghPayload))
                .andExpect(status().isOk());
        verify(gitHubWebhookHandler).handleIssueComment(any(), eq("gh-token"), eq("https://api.github.com"));

        // 合法 GitLab token + note 事件应返回 200 并路由至 handleNote
        mockMvc.perform(post("/review/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AiReviewConstants.HEADER_GITLAB_TOKEN, "gl-secret")
                        .content("{\"object_kind\":\"note\",\"object_attributes\":{\"note\":\"/review\"}}"))
                .andExpect(status().isOk());
        verify(gitLabWebhookHandler).handleNote(any(), eq("gl-token"), eq("https://gitlab.com"));

        // 合法 Gitea 签名 + issue_comment 事件应返回 200 并路由至 handleIssueComment
        String gtPayload = "{\"action\":\"created\",\"comment\":{\"body\":\"/review\"}}";
        String gtSig = computeHmac(gtPayload, "gt-secret");
        mockMvc.perform(post("/review/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AiReviewConstants.HEADER_GITEA_EVENT, AiReviewConstants.EVENT_ISSUE_COMMENT)
                        .header(AiReviewConstants.HEADER_GITEA_SIGNATURE, gtSig)
                        .content(gtPayload))
                .andExpect(status().isOk());
        verify(giteaWebhookHandler).handleIssueComment(any(), eq("gt-token"), eq("https://gitea.example.com"));
    }

    private String computeHmac(String payload, String secret) {
        try {
            var method = WebhookSignatureVerifier.class.getDeclaredMethod("hmacSha256Hex", String.class, String.class);
            method.setAccessible(true);
            return (String) method.invoke(null, payload, secret);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
