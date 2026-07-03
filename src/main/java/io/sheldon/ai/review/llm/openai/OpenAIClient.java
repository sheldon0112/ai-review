package io.sheldon.ai.review.llm.openai;

import io.sheldon.ai.review.llm.BaseOpenAIClient;
import lombok.extern.slf4j.Slf4j;
/**
 * @author sheldon
 * @version 1.0.0
 * @description 对接OpenAI
 */
@Slf4j
public class OpenAIClient extends BaseOpenAIClient {

    public OpenAIClient(String apiKey, String baseUrl, String provider, String model) {
        super(apiKey, baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl, provider, model);
        log.info("OpenAI client initialized, model: {}, baseUrl: {}", model, baseUrl);
    }
}
