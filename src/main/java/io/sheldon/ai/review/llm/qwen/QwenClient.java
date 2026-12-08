package io.sheldon.ai.review.llm.qwen;

import io.sheldon.ai.review.llm.BaseOpenAIClient;
import lombok.extern.slf4j.Slf4j;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description 对接通义千问
 */
@Slf4j
public class QwenClient extends BaseOpenAIClient {

    public QwenClient(String apiKey, String baseUrl, String provider, String model) {
        super(apiKey, baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl, provider, model);
        log.info("Qwen client initialized, model: {}, baseUrl: {}", model, baseUrl);
    }
}
