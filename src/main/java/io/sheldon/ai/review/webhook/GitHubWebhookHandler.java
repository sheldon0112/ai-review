package io.sheldon.ai.review.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.sheldon.ai.review.constants.AiReviewConstants;
import io.sheldon.ai.review.entity.MrReviewLog;
import io.sheldon.ai.review.entity.PushReviewLog;
import io.sheldon.ai.review.messaging.NotificationService;
import io.sheldon.ai.review.service.CodeReviewService;
import io.sheldon.ai.review.service.ReviewService;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description GitHubWebhookHandler
 */
@Slf4j
@Component
public class GitHubWebhookHandler {

    @Autowired
    private CodeReviewService codeReviewService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private NotificationService notificationService;

    @Value("${review.supported-extensions:.java,.py,.php,.yml,.vue,.go,.c,.cpp,.h,.js,.css,.md,.sql,.ts,.tsx,.jsx}")
    private String supportedExtensions;

    @Value("${review.push-enabled:false}")
    private boolean pushReviewEnabled;

    @Value("${review.only-protected-branches:false}")
    private boolean onlyProtectedBranches;

    @Value("${review.only-branch-name:}")
    private String onlyBranchName;

    @Value("${review.ignore-paths:package-lock.json,yarn.lock,pnpm-lock.yaml,*.min.js,*.min.css,dist/**,build/**,target/**,node_modules/**,vendor/**}")
    private String ignorePaths;

    @Value("${review.inline-comments-enabled:true}")
    private boolean inlineCommentsEnabled = true;

    @Value("${review.max-inline-comments:10}")
    private int maxInlineComments = 10;

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public GitHubWebhookHandler() {
        this(new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .hostnameVerifier((hostname, session) -> true)
                .build());
    }

    GitHubWebhookHandler(OkHttpClient httpClient) {
        this.objectMapper = new ObjectMapper();
        this.httpClient = httpClient;
    }

    @Async
    public void handlePullRequest(JsonNode payload, String githubToken, String githubUrl) {
        try {
            log.info("Processing GitHub PR webhook");

            String action = payload.path(AiReviewConstants.ACTION).asText();
            if (!List.of(AiReviewConstants.ACTION_OPENED, AiReviewConstants.ACTION_SYNCHRONIZE, AiReviewConstants.ACTION_REOPENED).contains(action)) {
                log.info("GitHub PR action '{}' ignored", action);
                return;
            }

            processPullRequest(
                    payload.path(AiReviewConstants.PULL_REQUEST),
                    payload.path(AiReviewConstants.REPOSITORY),
                    githubToken, githubUrl, false
            );
        } catch (Exception e) {
            log.error("Error handling GitHub PR webhook: {}", e.getMessage(), e);
            notificationService.sendErrorNotification(AiReviewConstants.MSG_ERROR_SERVICE_PREFIX + e.getMessage());
        }
    }

    @Async
    public void handleIssueComment(JsonNode payload, String githubToken, String githubUrl) {
        try {
            String action = payload.path(AiReviewConstants.ACTION).asText();
            if (!AiReviewConstants.ACTION_CREATED.equals(action)) {
                return;
            }
            JsonNode issue = payload.path("issue");
            if (issue.path(AiReviewConstants.PULL_REQUEST).isMissingNode()) {
                return;
            }
            String commentBody = payload.path("comment").path(AiReviewConstants.BODY).asText("");
            if (!PathIgnoreMatcher.isReviewCommand(commentBody)) {
                return;
            }

            JsonNode repository = payload.path(AiReviewConstants.REPOSITORY);
            String repoFullName = repository.path(AiReviewConstants.FULL_NAME).asText();
            int prNumber = issue.path(AiReviewConstants.NUMBER).asInt();
            String apiBase = resolveApiBase(githubUrl);

            log.info("Triggered /review command on GitHub PR {}/#{}", repoFullName, prNumber);
            JsonNode pr = fetchPullRequest(apiBase, githubToken, repoFullName, prNumber);
            if (pr == null || pr.isMissingNode()) {
                log.warn("Failed to fetch GitHub PR {}/#{} for /review command", repoFullName, prNumber);
                return;
            }
            processPullRequest(pr, repository, githubToken, githubUrl, true);
        } catch (Exception e) {
            log.error("Error handling GitHub issue_comment webhook: {}", e.getMessage(), e);
            notificationService.sendErrorNotification(AiReviewConstants.MSG_ERROR_SERVICE_PREFIX + e.getMessage());
        }
    }

    void processPullRequest(JsonNode pr, JsonNode repository, String githubToken, String githubUrl, boolean forceReview) throws IOException {
        String projectName = repository.path(AiReviewConstants.NAME).asText();
        String author = pr.path(AiReviewConstants.USER).path(AiReviewConstants.LOGIN).asText();
        String sourceBranch = pr.path(AiReviewConstants.HEAD).path(AiReviewConstants.REF).asText();
        String targetBranch = pr.path(AiReviewConstants.BASE).path(AiReviewConstants.REF).asText();
        String commitSha = pr.path(AiReviewConstants.HEAD).path("sha").asText("");
        long updatedAt = System.currentTimeMillis() / 1000;
        String prUrl = normalizeUrl(pr.path(AiReviewConstants.HTML_URL).asText(), githubUrl);
        String repoFullName = repository.path(AiReviewConstants.FULL_NAME).asText();
        int prNumber = pr.path(AiReviewConstants.NUMBER).asInt();

        if (!forceReview && !commitSha.isBlank() && reviewService.hasMrReviewForCommit(projectName, commitSha)) {
            log.info("GitHub PR {}/#{} commit {} already reviewed, skipping", projectName, prNumber, commitSha);
            return;
        }

        // 过滤目标分支（如果配置了仅审查指定分支，支持逗号分隔多分支）
        if (!forceReview && onlyBranchName != null && !onlyBranchName.isBlank()) {
            List<String> allowedBranches = Arrays.stream(onlyBranchName.split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
            if (!allowedBranches.isEmpty() && !allowedBranches.contains(targetBranch)) {
                log.info("GitHub PR target branch '{}' not in allowed branches {}, skipping", targetBranch, allowedBranches);
                return;
            }
        }

        // 过滤受保护分支
        if (!forceReview && onlyProtectedBranches && !isTargetBranchProtected(githubToken, repoFullName, targetBranch)) {
            log.info("GitHub PR target branch '{}' not in protected branches, skipping", targetBranch);
            return;
        }

        // 获取PR的diff
        String apiBase = resolveApiBase(githubUrl);
        String prApiUrl = pr.path(AiReviewConstants.URL).asText("");
        String diffUrl = (!prApiUrl.isBlank() ? prApiUrl : apiBase + "/repos/" + repoFullName + "/pulls/" + prNumber) + "/files";
        String changesText = fetchPrFiles(diffUrl, githubToken);

        if (changesText == null || changesText.isBlank()) {
            log.info("No supported changes found in PR");
            return;
        }

        // 获取提交信息
        String commitsUrl = pr.path(AiReviewConstants.COMMITS_URL).asText("");
        if (commitsUrl.isBlank()) {
            commitsUrl = apiBase + "/repos/" + repoFullName + "/pulls/" + prNumber + "/commits";
        }
        String commitsText = fetchCommits(commitsUrl, githubToken);

        // 执行AI代码审查
        log.info("Starting AI review for GitHub PR: {}/#{}", projectName, prNumber);
        String reviewResult = codeReviewService.reviewAndStripCode(changesText, commitsText);
        int score = codeReviewService.parseReviewScore(reviewResult);

        // 发布PR整体总结评论
        postPrComment(apiBase, githubToken, repoFullName, prNumber, reviewResult);

        // 发布行级评论（Inline Comment）
        if (inlineCommentsEnabled) {
            List<InlineCommentExtractor.InlineComment> inlineComments =
                    InlineCommentExtractor.extract(reviewResult, changesText, maxInlineComments);
            if (!inlineComments.isEmpty()) {
                postPrInlineComments(apiBase, githubToken, repoFullName, prNumber, commitSha, inlineComments);
            }
        }

        // 计算代码行数
        int[] additions = {0};
        int[] deletions = {0};
        calculateChanges(changesText, additions, deletions);

        // 保存到数据库
        MrReviewLog mrLog = MrReviewLog.builder()
                .projectName(projectName)
                .author(author)
                .sourceBranch(sourceBranch)
                .targetBranch(targetBranch)
                .updatedAt(updatedAt)
                .commitMessages(commitsText)
                .score(score)
                .url(prUrl)
                .reviewResult(reviewResult)
                .additions(additions[0])
                .deletions(deletions[0])
                .commitSha(commitSha.isBlank() ? null : commitSha)
                .build();
        reviewService.insertMrReviewLog(mrLog);

        // 发送通知
        notificationService.sendReviewNotification(
                projectName, author, AiReviewConstants.REVIEW_TYPE_PULL_REQUEST, sourceBranch, targetBranch, reviewResult, score, prUrl,
                slugifyUrl(githubUrl), null);
    }

    @Async
    public void handlePush(JsonNode payload, String githubToken, String githubUrl) {
        try {
            log.info("Processing GitHub Push webhook");

            String projectName = payload.path(AiReviewConstants.REPOSITORY).path(AiReviewConstants.NAME).asText();
            String repoFullName = payload.path(AiReviewConstants.REPOSITORY).path(AiReviewConstants.FULL_NAME).asText();
            String author = payload.path(AiReviewConstants.PUSHER).path(AiReviewConstants.NAME).asText();
            String ref = payload.path(AiReviewConstants.REF).asText();
            String branch = ref.replace(AiReviewConstants.GIT_REFS_HEADS_PREFIX, "");
            long updatedAt = System.currentTimeMillis() / 1000;
            JsonNode commits = payload.path(AiReviewConstants.COMMITS);
            String commitSha = payload.path("after").asText("");
            if (commitSha.isBlank() && commits.isArray() && !commits.isEmpty()) {
                commitSha = commits.get(0).path(AiReviewConstants.ID).asText("");
            }

            if (pushReviewEnabled && !commitSha.isBlank() && reviewService.hasPushReviewForCommit(projectName, commitSha)) {
                log.info("GitHub push {}/{} commit {} already reviewed, skipping", projectName, branch, commitSha);
                return;
            }

            // 提取 push 链接：优先使用 compare（变更对比页），fallback 到 head_commit.url
            String pushUrl = payload.path(AiReviewConstants.COMPARE).asText(null);
            if (pushUrl == null || pushUrl.isBlank()) {
                pushUrl = payload.path(AiReviewConstants.HEAD_COMMIT).path(AiReviewConstants.URL).asText(null);
            }
            pushUrl = normalizeUrl(pushUrl, githubUrl);

            StringBuilder commitsBuilder = new StringBuilder();
            for (JsonNode commit : commits) {
                commitsBuilder.append(commit.path(AiReviewConstants.MESSAGE).asText()).append("\n");
            }
            String commitsText = commitsBuilder.toString();

            String reviewResult = null;
            int score = 0;
            int[] additions = {0};
            int[] deletions = {0};

            if (pushReviewEnabled) {
                String apiBase = (githubUrl != null && !githubUrl.isBlank())
                        ? githubUrl.replaceAll("/+$", "")
                        : AiReviewConstants.GITHUB_DEFAULT_API_URL;

                StringBuilder changesBuilder = new StringBuilder();
                for (JsonNode commit : commits) {
                    String commitId = commit.path(AiReviewConstants.ID).asText();
                    if (commitId == null || commitId.isBlank()) continue;
                    String commitDiff = fetchCommitFiles(apiBase, githubToken, repoFullName, commitId);
                    if (commitDiff != null && !commitDiff.isBlank()) {
                        changesBuilder.append(commitDiff);
                    }
                }

                String changesText = changesBuilder.toString();
                if (changesText.isBlank()) {
                    log.info("No supported changes found in push");
                    reviewResult = AiReviewConstants.MSG_NO_WATCHED_FILES_CHANGED;
                } else {
                    log.info("Starting AI review for GitHub push: {}/{}", projectName, branch);
                    reviewResult = codeReviewService.reviewAndStripCode(changesText, commitsText);
                    score = codeReviewService.parseReviewScore(reviewResult);
                    calculateChanges(changesText, additions, deletions);
                }
            }

            // 保存到数据库（无论是否开启push review，都记录push事件）
            PushReviewLog pushLog = PushReviewLog.builder()
                    .projectName(projectName)
                    .author(author)
                    .branch(branch)
                    .updatedAt(updatedAt)
                    .commitMessages(commitsText)
                    .score(score)
                    .url(pushUrl)
                    .reviewResult(reviewResult)
                    .additions(additions[0])
                    .deletions(deletions[0])
                    .commitSha(commitSha.isBlank() ? null : commitSha)
                    .build();
            reviewService.insertPushReviewLog(pushLog);

            // 发送通知（仅当有审查结果时）
            if (reviewResult != null && !reviewResult.isBlank()) {
                notificationService.sendReviewNotification(
                        projectName, author, AiReviewConstants.REVIEW_TYPE_PUSH, branch, null, reviewResult, score, pushUrl,
                        slugifyUrl(githubUrl), null);
            }

        } catch (Exception e) {
            log.error("Error handling GitHub push webhook: {}", e.getMessage(), e);
            notificationService.sendErrorNotification(AiReviewConstants.MSG_ERROR_SERVICE_PREFIX + e.getMessage());
        }
    }

    private String fetchPrFiles(String filesUrl, String token) throws IOException {
        Set<String> supported = getSupportedExtensions();
        StringBuilder sb = new StringBuilder();
        int page = 1;

        while (true) {
            String url = filesUrl + "?per_page=100&page=" + page;
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                    .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                    .get()
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) break;
                String body = response.body() != null ? response.body().string() : "";
                JsonNode files = objectMapper.readTree(body);
                if (!files.isArray() || files.size() == 0) break;

                for (JsonNode file : files) {
                    String filename = file.path(AiReviewConstants.FILENAME).asText();
                    if (PathIgnoreMatcher.shouldIgnore(filename, ignorePaths)) continue;
                    String ext = getExtension(filename);
                    if (!supported.contains(ext)) continue;

                    String patch = file.path(AiReviewConstants.PATCH).asText("");
                    if (!patch.isBlank()) {
                        sb.append("diff --git a/").append(filename).append(" b/").append(filename).append("\n");
                        sb.append("--- a/").append(filename).append("\n");
                        sb.append("+++ b/").append(filename).append("\n");
                        sb.append(patch).append("\n");
                    }
                }
                if (files.size() < 100) break;
                page++;
            }
        }
        return sb.toString();
    }

    String fetchCommitFiles(String apiBase, String token, String repoFullName, String commitSha) throws IOException {
        Set<String> supported = getSupportedExtensions();
        String url = apiBase.replaceAll("/+$", "") + "/repos/" + repoFullName + "/commits/" + commitSha;
        Request request = new Request.Builder()
                .url(url)
                .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                .get()
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.warn("Failed to fetch GitHub commit {}: HTTP {}", commitSha, response.code());
                return "";
            }
            String body = response.body() != null ? response.body().string() : "";
            JsonNode files = objectMapper.readTree(body).path(AiReviewConstants.FILES);
            if (!files.isArray() || files.isEmpty()) {
                return "";
            }

            StringBuilder sb = new StringBuilder();
            for (JsonNode file : files) {
                String filename = file.path(AiReviewConstants.FILENAME).asText();
                if (PathIgnoreMatcher.shouldIgnore(filename, ignorePaths)) continue;
                String ext = getExtension(filename);
                if (!supported.contains(ext)) continue;

                String patch = file.path(AiReviewConstants.PATCH).asText("");
                if (!patch.isBlank()) {
                    sb.append("diff --git a/").append(filename).append(" b/").append(filename).append("\n");
                    sb.append("--- a/").append(filename).append("\n");
                    sb.append("+++ b/").append(filename).append("\n");
                    sb.append(patch).append("\n");
                }
            }
            return sb.toString();
        }
    }

    private String fetchCommits(String commitsUrl, String token) throws IOException {
        Request request = new Request.Builder()
                .url(commitsUrl)
                .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                .get()
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) return "";
            String body = response.body() != null ? response.body().string() : "";
            JsonNode commits = objectMapper.readTree(body);
            StringBuilder sb = new StringBuilder();
            for (JsonNode commit : commits) {
                sb.append(commit.path(AiReviewConstants.COMMIT).path(AiReviewConstants.MESSAGE).asText()).append("\n");
            }
            return sb.toString();
        }
    }

    private void postPrComment(String apiBase, String token, String repoFullName, int prNumber, String comment) {
        try {
            String url = apiBase.replaceAll("/+$", "") + "/repos/" + repoFullName + "/issues/" + prNumber + "/comments";
            ObjectNode body = objectMapper.createObjectNode();
            body.put(AiReviewConstants.BODY, comment);

            RequestBody requestBody = RequestBody.create(
                    objectMapper.writeValueAsString(body),
                    MediaType.parse(AiReviewConstants.MEDIA_TYPE_JSON)
            );

            Request request = new Request.Builder()
                    .url(url)
                    .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                    .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                    .post(requestBody)
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                log.info("Posted PR comment: {}", response.code());
            }
        } catch (Exception e) {
            log.error("Failed to post PR comment: {}", e.getMessage(), e);
        }
    }

    private void postPrInlineComments(String apiBase, String token, String repoFullName, int prNumber,
                                      String commitSha, List<InlineCommentExtractor.InlineComment> inlineComments) {
        try {
            String url = apiBase.replaceAll("/+$", "") + "/repos/" + repoFullName + "/pulls/" + prNumber + "/reviews";
            ObjectNode body = objectMapper.createObjectNode();
            if (commitSha != null && !commitSha.isBlank()) {
                body.put("commit_id", commitSha);
            }
            body.put("event", "COMMENT");
            body.put(AiReviewConstants.BODY, "AI Review 行级建议");

            ArrayNode commentsNode = objectMapper.createArrayNode();
            for (InlineCommentExtractor.InlineComment c : inlineComments) {
                ObjectNode item = objectMapper.createObjectNode();
                item.put("path", c.path());
                item.put("line", c.line());
                item.put("side", "RIGHT");
                item.put(AiReviewConstants.BODY, c.body());
                commentsNode.add(item);
            }
            body.set("comments", commentsNode);

            RequestBody requestBody = RequestBody.create(
                    objectMapper.writeValueAsString(body),
                    MediaType.parse(AiReviewConstants.MEDIA_TYPE_JSON)
            );
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                    .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                    .post(requestBody)
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                log.info("Posted {} GitHub inline comments on PR #{}: HTTP {}", inlineComments.size(), prNumber, response.code());
            }
        } catch (Exception e) {
            log.warn("Failed to post GitHub inline comments: {}", e.getMessage());
        }
    }

    private JsonNode fetchPullRequest(String apiBase, String token, String repoFullName, int prNumber) throws IOException {
        String url = apiBase.replaceAll("/+$", "") + "/repos/" + repoFullName + "/pulls/" + prNumber;
        Request request = new Request.Builder()
                .url(url)
                .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                .get()
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return null;
            }
            String body = response.body() != null ? response.body().string() : "";
            return objectMapper.readTree(body);
        }
    }

    private String resolveApiBase(String githubUrl) {
        if (githubUrl != null && !githubUrl.isBlank()) {
            return githubUrl.replaceAll("/+$", "");
        }
        return AiReviewConstants.GITHUB_DEFAULT_API_URL;
    }

    private Set<String> getSupportedExtensions() {
        Set<String> set = new HashSet<>();
        for (String ext : supportedExtensions.split(",")) {
            set.add(ext.trim());
        }
        return set;
    }

    private void calculateChanges(String diff, int[] additions, int[] deletions) {
        for (String line : diff.split("\n")) {
            if (line.startsWith("+") && !line.startsWith("+++")) additions[0]++;
            else if (line.startsWith("-") && !line.startsWith("---")) deletions[0]++;
        }
    }

    private String getExtension(String filePath) {
        if (filePath == null) return "";
        int lastDot = filePath.lastIndexOf('.');
        if (lastDot < 0) return "";
        return filePath.substring(lastDot);
    }

    private boolean isTargetBranchProtected(String token, String repoFullName, String targetBranch) {
        try {
            String url = AiReviewConstants.GITHUB_DEFAULT_API_URL + "/repos/" + repoFullName + "/branches?protected=true";
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_TOKEN_PREFIX + token)
                    .addHeader(AiReviewConstants.HEADER_ACCEPT, AiReviewConstants.GITHUB_ACCEPT_HEADER)
                    .get()
                    .build();
            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) return false;
                String body = response.body() != null ? response.body().string() : "[]";
                JsonNode branches = objectMapper.readTree(body);
                for (JsonNode branch : branches) {
                    String name = branch.path("name").asText();
                    if (fnmatch(targetBranch, name)) return true;
                }
            }
        } catch (Exception e) {
            log.warn("Failed to check GitHub protected branches: {}", e.getMessage());
        }
        return false;
    }

    private boolean fnmatch(String name, String pattern) {
        String regex = pattern.replace(".", "\\.").replace("*", ".*").replace("?", ".");
        return name.matches(regex);
    }

    private String slugifyUrl(String url) {
        if (url == null || url.isBlank()) return "";
        String s = url.replaceAll("^https?://", "");
        s = s.replaceAll("[^a-zA-Z0-9]", "_");
        s = s.replaceAll("_+$", "");
        return s;
    }

    private String normalizeUrl(String payloadUrl, String platformUrl) {
        if (payloadUrl == null || payloadUrl.isBlank()
                || platformUrl == null || platformUrl.isBlank()) {
            return payloadUrl;
        }
        try {
            java.net.URI payloadUri = new java.net.URI(payloadUrl);
            java.net.URI platformUri = new java.net.URI(platformUrl.replaceAll("/+$", ""));
            if (payloadUri.getHost() != null
                    && payloadUri.getHost().equals(platformUri.getHost())
                    && platformUri.getPort() > 0
                    && payloadUri.getPort() == -1) {
                return new java.net.URI(
                        payloadUri.getScheme(), payloadUri.getUserInfo(),
                        payloadUri.getHost(), platformUri.getPort(),
                        payloadUri.getPath(), payloadUri.getQuery(),
                        payloadUri.getFragment()).toString();
            }
        } catch (Exception ignored) {}
        return payloadUrl;
    }
}
