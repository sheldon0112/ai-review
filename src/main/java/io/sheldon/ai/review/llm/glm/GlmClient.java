package io.sheldon.ai.review.llm.glm;

import io.sheldon.ai.review.llm.BaseOpenAIClient;
import lombok.extern.slf4j.Slf4j;

/**
 * @author sheldon
 * @version 1.0.0
 * @description 智谱大模型
 */
@Slf4j
public class GlmClient extends BaseOpenAIClient {

    public GlmClient(String apiKey, String baseUrl, String provider, String model) {
        super(apiKey, baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl, provider, model);
        log.info("GLM client initialized, model: {}, baseUrl: {}", model, baseUrl);
    }
}
