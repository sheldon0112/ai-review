package io.sheldon.ai.review.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.sheldon.ai.review.entity.PushReviewLog;
import io.sheldon.ai.review.messaging.NotificationService;
import io.sheldon.ai.review.service.CodeReviewService;
import io.sheldon.ai.review.service.ReviewService;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GitHubWebhookHandlerTest {

    @Mock
    private CodeReviewService codeReviewService;

    @Mock
    private ReviewService reviewService;

    @Mock
    private NotificationService notificationService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private GitHubWebhookHandler handler;

    @BeforeEach
    void setUp() {
        String commitApiResponse = """
                {
                  "sha": "abc123",
                  "files": [
                    {
                      "filename": "src/App.java",
                      "patch": "@@ -1,2 +1,3 @@\\n-int a = 1;\\n+int a = 2;\\n+int b = 3;"
                    },
                    {
                      "filename": "README.bin",
                      "patch": "@@ -1 +1 @@\\n+binary"
                    }
                  ]
                }
                """;

        OkHttpClient mockClient = new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create(commitApiResponse, MediaType.parse("application/json")))
                        .build())
                .build();

        handler = new GitHubWebhookHandler(mockClient);
        ReflectionTestUtils.setField(handler, "codeReviewService", codeReviewService);
        ReflectionTestUtils.setField(handler, "reviewService", reviewService);
        ReflectionTestUtils.setField(handler, "notificationService", notificationService);
        ReflectionTestUtils.setField(handler, "supportedExtensions", ".java,.vue");
        ReflectionTestUtils.setField(handler, "ignorePaths", "dist/**,*.min.js");
        ReflectionTestUtils.setField(handler, "pushReviewEnabled", true);
    }

    @Test
    void shouldFetchRealCommitDiffAndCalculateLineChangesOnPush() throws Exception {
        String payloadJson = """
                {
                  "ref": "refs/heads/main",
                  "compare": "https://github.com/sheldon/demo/compare/000...abc123",
                  "repository": {
                    "name": "demo",
                    "full_name": "sheldon/demo"
                  },
                  "pusher": {
                    "name": "sheldon"
                  },
                  "commits": [
                    {
                      "id": "abc123",
                      "message": "feat: update App"
                    }
                  ]
                }
                """;
        JsonNode payload = objectMapper.readTree(payloadJson);

        when(codeReviewService.reviewAndStripCode(anyString(), anyString())).thenReturn("审查通过，总分:90分");
        when(codeReviewService.parseReviewScore("审查通过，总分:90分")).thenReturn(90);

        handler.handlePush(payload, "gh-token", "https://api.github.com");

        ArgumentCaptor<String> diffCaptor = ArgumentCaptor.forClass(String.class);
        verify(codeReviewService).reviewAndStripCode(diffCaptor.capture(), eq("feat: update App\n"));
        String actualDiff = diffCaptor.getValue();
        assertTrue(actualDiff.contains("diff --git a/src/App.java b/src/App.java"));
        assertTrue(actualDiff.contains("+int a = 2;"));
        assertFalse(actualDiff.contains("README.bin"));

        ArgumentCaptor<PushReviewLog> logCaptor = ArgumentCaptor.forClass(PushReviewLog.class);
        verify(reviewService).insertPushReviewLog(logCaptor.capture());
        PushReviewLog saved = logCaptor.getValue();
        assertEquals(2, saved.getAdditions());
        assertEquals(1, saved.getDeletions());
        assertEquals(90, saved.getScore());

        verify(notificationService).sendReviewNotification(
                eq("demo"), eq("sheldon"), eq("Push"), eq("main"), isNull(),
                eq("审查通过，总分:90分"), eq(90),
                eq("https://github.com/sheldon/demo/compare/000...abc123"),
                eq("api_github_com"), isNull());
    }

    @Test
    void shouldSkipDuplicateCommitShaOnPush() throws Exception {
        String payloadJson = """
                {
                  "ref": "refs/heads/main",
                  "after": "dup-sha-123",
                  "repository": {
                    "name": "demo",
                    "full_name": "sheldon/demo"
                  },
                  "pusher": {
                    "name": "sheldon"
                  },
                  "commits": [
                    {
                      "id": "dup-sha-123",
                      "message": "feat: duplicate push"
                    }
                  ]
                }
                """;
        when(reviewService.hasPushReviewForCommit("demo", "dup-sha-123")).thenReturn(true);

        handler.handlePush(objectMapper.readTree(payloadJson), "gh-token", "https://api.github.com");

        verify(codeReviewService, never()).reviewAndStripCode(anyString(), anyString());
        verify(reviewService, never()).insertPushReviewLog(any());
    }
}
