package io.sheldon.ai.review.llm;

import io.sheldon.ai.review.llm.openai.OpenAIClient;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BaseOpenAIClientTest {

    @Test
    void shouldRetryOn429And500AndEventuallySucceed() {
        AtomicInteger callCount = new AtomicInteger(0);
        OkHttpClient mockClient = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    int attempt = callCount.incrementAndGet();
                    if (attempt == 1) {
                        return buildResponse(chain, 429, "{\"error\":\"rate limit\"}");
                    }
                    if (attempt == 2) {
                        return buildResponse(chain, 502, "Bad Gateway");
                    }
                    return buildResponse(chain, 200,
                            "{\"choices\":[{\"message\":{\"content\":\"审查完成，总分:95分\"}}]}");
                })
                .build();

        BaseOpenAIClient client = new OpenAIClient("key", "https://api.example.com/v1", "openai", "gpt-4o");
        client.configureResilience(3, 0L, false);
        client.setHttpClient(mockClient);

        String result = client.completions(List.of(Map.of("role", "user", "content", "hello")));

        assertEquals("审查完成，总分:95分", result);
        assertEquals(3, callCount.get());
    }

    @Test
    void shouldNotRetryOnNonRetryable400Error() {
        AtomicInteger callCount = new AtomicInteger(0);
        OkHttpClient mockClient = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    callCount.incrementAndGet();
                    return buildResponse(chain, 400, "{\"error\":\"bad request\"}");
                })
                .build();

        BaseOpenAIClient client = new OpenAIClient("key", "https://api.example.com/v1", "openai", "gpt-4o");
        client.configureResilience(3, 0L, false);
        client.setHttpClient(mockClient);

        assertThrows(RuntimeException.class,
                () -> client.completions(List.of(Map.of("role", "user", "content", "hello"))));
        assertEquals(1, callCount.get());
    }

    private Response buildResponse(okhttp3.Interceptor.Chain chain, int code, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(code == 200 ? "OK" : "ERROR")
                .body(ResponseBody.create(body, MediaType.parse("application/json")))
                .build();
    }
}
