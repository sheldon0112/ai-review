package io.sheldon.ai.review.llm.deepseek;

import io.sheldon.ai.review.llm.BaseOpenAIClient;
import lombok.extern.slf4j.Slf4j;

/**
 * @author sheldon
 * @version 1.0.0
 * @description 对接DeepSeek
 */
@Slf4j
public class DeepSeekClient extends BaseOpenAIClient {

    public DeepSeekClient(String apiKey, String baseUrl, String provider, String model) {
        super(apiKey, baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl, provider, model);
        log.info("DeepSeek client initialized, model: {}, baseUrl: {}", model, baseUrl);
    }
}
