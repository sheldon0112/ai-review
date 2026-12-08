package io.sheldon.ai.review;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description 项目启动类
 */
@EnableAsync
@EnableScheduling
@SpringBootApplication
public class AiReviewApplication {
    public static void main(String[] args) {
        SpringApplication.run(AiReviewApplication.class, args);
    }
}
