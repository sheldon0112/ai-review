package io.sheldon.ai.review.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.sheldon.ai.review.constants.AiReviewConstants;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description 大模型基础客户端
 */
@Slf4j
public abstract class BaseOpenAIClient implements LLMClient {

    protected final String apiKey;
    protected final String baseUrl;
    protected final String model;
    protected final String provider;
    protected OkHttpClient httpClient;
    protected final ObjectMapper objectMapper;
    protected int maxRetries = 3;
    protected long retryBackoffMs = 1000L;

    protected BaseOpenAIClient(String apiKey, String baseUrl, String provider, String model) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
        this.provider = provider;
        this.objectMapper = new ObjectMapper();
        this.httpClient = buildHttpClient(false);
    }

    public void configureResilience(int maxRetries, long retryBackoffMs, boolean insecureSkipVerify) {
        this.maxRetries = Math.max(maxRetries, 1);
        this.retryBackoffMs = Math.max(retryBackoffMs, 0L);
        this.httpClient = buildHttpClient(insecureSkipVerify);
    }

    void setHttpClient(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    private OkHttpClient buildHttpClient(boolean insecureSkipVerify) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS);
        if (insecureSkipVerify) {
            builder.hostnameVerifier((hostname, session) -> true);
        }
        return builder.build();
    }

    @Override
    public String completions(List<Map<String, String>> messages) {
        try {
            ObjectNode requestBody = objectMapper.createObjectNode();
            requestBody.put(AiReviewConstants.MODEL, model);

            ArrayNode messagesNode = objectMapper.createArrayNode();
            for (Map<String, String> message : messages) {
                ObjectNode msgNode = objectMapper.createObjectNode();
                msgNode.put(AiReviewConstants.ROLE, message.get(AiReviewConstants.ROLE));
                msgNode.put(AiReviewConstants.CONTENT, message.get(AiReviewConstants.CONTENT));
                messagesNode.add(msgNode);
            }
            requestBody.set(AiReviewConstants.MESSAGES, messagesNode);
            requestBody.put(AiReviewConstants.TEMPERATURE, 0.1);

            String url = baseUrl;

            if (AiReviewConstants.LLM_PROVIDER_GLM.equals(provider) && AiReviewConstants.LLM_MODEL_GLM_47_FLASH.equals(model)) {
                url = url + AiReviewConstants.GLM_CHAT_COMPLETIONS_PATH;
            }else{
                url = url + AiReviewConstants.LLM_CHAT_COMPLETIONS_PATH;
            }

            RequestBody body = RequestBody.create(
                    objectMapper.writeValueAsString(requestBody),
                    MediaType.parse(AiReviewConstants.MEDIA_TYPE_JSON)
            );

            Request request = new Request.Builder()
                    .url(url)
                    .addHeader(AiReviewConstants.HEADER_AUTHORIZATION, AiReviewConstants.AUTH_BEARER_PREFIX + apiKey)
                    .addHeader(AiReviewConstants.HEADER_CONTENT_TYPE, AiReviewConstants.APPLICATION_JSON)
                    .post(body)
                    .build();

            log.info("Sending request to LLM API: {}, model: {}", url, model);

            int attempts = Math.max(maxRetries, 1);
            RuntimeException lastError = null;

            for (int attempt = 1; attempt <= attempts; attempt++) {
                try (Response response = httpClient.newCall(request).execute()) {
                    String responseBody = response.body() != null ? response.body().string() : "";

                    if (response.isSuccessful()) {
                        JsonNode responseJson = objectMapper.readTree(responseBody);
                        String content = responseJson
                                .path(AiReviewConstants.CHOICES)
                                .path(0)
                                .path(AiReviewConstants.MESSAGE)
                                .path(AiReviewConstants.CONTENT)
                                .asText();

                        log.info("LLM API call succeeded on attempt {}, response length: {}", attempt, content.length());
                        return content;
                    }

                    int code = response.code();
                    boolean retryable = (code == 429 || code >= 500);
                    lastError = new RuntimeException("LLM API call failed: " + code + " - " + responseBody);

                    if (!retryable || attempt == attempts) {
                        log.error("LLM API call failed (attempt {}/{}): {} - {}", attempt, attempts, code, responseBody);
                        throw lastError;
                    }

                    log.warn("LLM API returned retryable HTTP {} (attempt {}/{}), backing off before retry", code, attempt, attempts);
                    sleepBackoff(attempt);
                } catch (IOException e) {
                    lastError = new RuntimeException("LLM API call failed: " + e.getMessage(), e);
                    if (attempt == attempts) {
                        log.error("LLM API call IO error (attempt {}/{}): {}", attempt, attempts, e.getMessage(), e);
                        throw lastError;
                    }
                    log.warn("LLM API call IO error (attempt {}/{}): {}, backing off before retry", attempt, attempts, e.getMessage());
                    sleepBackoff(attempt);
                }
            }
            throw lastError != null ? lastError : new RuntimeException("LLM API call failed");
        } catch (IOException e) {
            log.error("LLM API request serialization error: {}", e.getMessage(), e);
            throw new RuntimeException("LLM API call failed: " + e.getMessage(), e);
        }
    }

    private void sleepBackoff(int attempt) {
        if (retryBackoffMs <= 0) {
            return;
        }
        long delay = retryBackoffMs * (1L << Math.min(attempt - 1, 5));
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
