package io.sheldon.ai.review.controller;

import io.sheldon.ai.review.entity.MrReviewLog;
import io.sheldon.ai.review.service.ReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewApiControllerTest {

    @Mock
    private ReviewService reviewService;

    @InjectMocks
    private ReviewApiController controller;

    @Test
    void shouldPaginateReviewLogsWhileKeepingGlobalAverageScore() {
        List<MrReviewLog> allLogs = List.of(
                MrReviewLog.builder().id(1L).projectName("demo").author("alice").score(80).build(),
                MrReviewLog.builder().id(2L).projectName("demo").author("bob").score(90).build(),
                MrReviewLog.builder().id(3L).projectName("demo").author("charlie").score(100).build()
        );
        when(reviewService.getMrReviewLogs(isNull(), isNull(), isNull(), isNull())).thenReturn(allLogs);

        ResponseEntity<Map<String, Object>> response = controller.getReviewLogs("mr", null, null, null, null, 2, 2);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertEquals(3, body.get("total"));
        assertEquals(2, body.get("page"));
        assertEquals(2, body.get("size"));
        assertEquals(2, body.get("total_pages"));
        assertEquals(90.0, (Double) body.get("average_score"), 0.01);

        List<?> pageData = (List<?>) body.get("data");
        assertEquals(1, pageData.size());
    }
}
