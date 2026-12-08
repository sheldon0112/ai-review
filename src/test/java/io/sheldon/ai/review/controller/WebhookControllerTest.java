package io.sheldon.ai.review.controller;

import io.sheldon.ai.review.constants.AiReviewConstants;
import io.sheldon.ai.review.webhook.GitHubWebhookHandler;
import io.sheldon.ai.review.webhook.GitLabWebhookHandler;
import io.sheldon.ai.review.webhook.GiteaWebhookHandler;
import io.sheldon.ai.review.webhook.WebhookSignatureVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WebhookControllerTest {

    @Mock
    private GitLabWebhookHandler gitLabWebhookHandler;

    @Mock
    private GitHubWebhookHandler gitHubWebhookHandler;

    @Mock
    private GiteaWebhookHandler giteaWebhookHandler;

    @InjectMocks
    private WebhookController controller;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "githubToken", "gh-token");
        ReflectionTestUtils.setField(controller, "githubUrl", "https://api.github.com");
        ReflectionTestUtils.setField(controller, "githubWebhookSecret", "gh-secret");

        ReflectionTestUtils.setField(controller, "gitlabToken", "gl-token");
        ReflectionTestUtils.setField(controller, "gitlabUrl", "https://gitlab.com");
        ReflectionTestUtils.setField(controller, "gitlabWebhookSecret", "gl-secret");

        ReflectionTestUtils.setField(controller, "giteaToken", "gt-token");
        ReflectionTestUtils.setField(controller, "giteaUrl", "https://gitea.example.com");
        ReflectionTestUtils.setField(controller, "giteaWebhookSecret", "gt-secret");
    }

    @Test
    void shouldRejectUnsignedGitHubWebhook() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITHUB_EVENT, AiReviewConstants.EVENT_PUSH);

        ResponseEntity<Map<String, String>> response = controller.handleWebhook("{\"ref\":\"refs/heads/main\"}", request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(gitHubWebhookHandler, never()).handlePush(any(), any(), any());
    }

    @Test
    void shouldAcceptValidGitHubWebhook() {
        String body = "{\"ref\":\"refs/heads/main\"}";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITHUB_EVENT, AiReviewConstants.EVENT_PUSH);
        request.addHeader(AiReviewConstants.HEADER_GITHUB_SIGNATURE_256,
                "sha256=" + computeHmac(body, "gh-secret"));

        ResponseEntity<Map<String, String>> response = controller.handleWebhook(body, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(gitHubWebhookHandler).handlePush(any(), eq("gh-token"), eq("https://api.github.com"));
    }

    @Test
    void shouldRejectInvalidGitLabToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITLAB_TOKEN, "wrong-secret");

        ResponseEntity<Map<String, String>> response = controller.handleWebhook("{\"object_kind\":\"push\"}", request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(gitLabWebhookHandler, never()).handlePush(any(), any(), any());
    }

    @Test
    void shouldAcceptValidGitLabToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITLAB_TOKEN, "gl-secret");

        ResponseEntity<Map<String, String>> response = controller.handleWebhook("{\"object_kind\":\"push\"}", request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(gitLabWebhookHandler).handlePush(any(), eq("gl-token"), eq("https://gitlab.com"));
    }

    @Test
    void shouldRejectInvalidGiteaSignature() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITEA_EVENT, AiReviewConstants.EVENT_PUSH);
        request.addHeader(AiReviewConstants.HEADER_GITEA_SIGNATURE, "bad-sig");

        ResponseEntity<Map<String, String>> response = controller.handleWebhook("{\"ref\":\"refs/heads/main\"}", request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(giteaWebhookHandler, never()).handlePush(any(), any(), any());
    }

    @Test
    void shouldAcceptValidGiteaSignature() {
        String body = "{\"ref\":\"refs/heads/main\"}";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(AiReviewConstants.HEADER_GITEA_EVENT, AiReviewConstants.EVENT_PUSH);
        request.addHeader(AiReviewConstants.HEADER_GITEA_SIGNATURE, computeHmac(body, "gt-secret"));

        ResponseEntity<Map<String, String>> response = controller.handleWebhook(body, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(giteaWebhookHandler).handlePush(any(), eq("gt-token"), eq("https://gitea.example.com"));
    }

    @Test
    void shouldRouteCommentEventsToHandlersForReviewCommand() {
        String ghBody = "{\"action\":\"created\",\"comment\":{\"body\":\"/review\"}}";
        MockHttpServletRequest ghReq = new MockHttpServletRequest();
        ghReq.addHeader(AiReviewConstants.HEADER_GITHUB_EVENT, AiReviewConstants.EVENT_ISSUE_COMMENT);
        ghReq.addHeader(AiReviewConstants.HEADER_GITHUB_SIGNATURE_256, "sha256=" + computeHmac(ghBody, "gh-secret"));
        assertEquals(HttpStatus.OK, controller.handleWebhook(ghBody, ghReq).getStatusCode());
        verify(gitHubWebhookHandler).handleIssueComment(any(), eq("gh-token"), eq("https://api.github.com"));

        MockHttpServletRequest glReq = new MockHttpServletRequest();
        glReq.addHeader(AiReviewConstants.HEADER_GITLAB_TOKEN, "gl-secret");
        assertEquals(HttpStatus.OK, controller.handleWebhook("{\"object_kind\":\"note\"}", glReq).getStatusCode());
        verify(gitLabWebhookHandler).handleNote(any(), eq("gl-token"), eq("https://gitlab.com"));

        String gtBody = "{\"action\":\"created\",\"comment\":{\"body\":\"/review\"}}";
        MockHttpServletRequest gtReq = new MockHttpServletRequest();
        gtReq.addHeader(AiReviewConstants.HEADER_GITEA_EVENT, AiReviewConstants.EVENT_ISSUE_COMMENT);
        gtReq.addHeader(AiReviewConstants.HEADER_GITEA_SIGNATURE, computeHmac(gtBody, "gt-secret"));
        assertEquals(HttpStatus.OK, controller.handleWebhook(gtBody, gtReq).getStatusCode());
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
