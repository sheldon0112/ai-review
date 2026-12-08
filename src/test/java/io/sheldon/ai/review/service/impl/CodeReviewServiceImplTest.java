package io.sheldon.ai.review.service.impl;

import io.sheldon.ai.review.constants.AiReviewConstants;
import io.sheldon.ai.review.llm.LLMClient;
import io.sheldon.ai.review.llm.LLMFactory;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CodeReviewServiceImplTest {

    private final CodeReviewServiceImpl service = new CodeReviewServiceImpl();

    @Test
    void shouldRouteVue3DiffToVue3Prompt() {
        String vue3Diff = """
                diff --git a/src/components/UserCard.vue b/src/components/UserCard.vue
                --- a/src/components/UserCard.vue
                +++ b/src/components/UserCard.vue
                @@ -1,3 +1,6 @@
                +<script setup lang="ts">
                +const count = ref(0)
                +</script>
                """;

        String detected = service.detectLanguageFromDiff(vue3Diff);

        assertEquals(AiReviewConstants.LANG_VUE3, detected);
        assertEquals(AiReviewConstants.PROMPT_KEY_VUE3, service.resolvePromptKey(detected));
    }

    @Test
    void shouldRoutePlainVueFileToVue3Prompt() {
        String plainVueDiff = """
                diff --git a/src/views/Home.vue b/src/views/Home.vue
                --- a/src/views/Home.vue
                +++ b/src/views/Home.vue
                @@ -1,2 +1,2 @@
                -<template><div>Old</div></template>
                +<template><div>New</div></template>
                """;

        String detected = service.detectLanguageFromDiff(plainVueDiff);

        assertEquals(AiReviewConstants.LANG_VUE, detected);
        assertEquals(AiReviewConstants.PROMPT_KEY_VUE3, service.resolvePromptKey(detected));
    }

    @Test
    void shouldFallbackUnknownLanguageToGenericCodeReviewPrompt() {
        String sqlDiff = """
                diff --git a/db/init.sql b/db/init.sql
                --- a/db/init.sql
                +++ b/db/init.sql
                @@ -1 +1 @@
                +SELECT 1;
                """;

        String detected = service.detectLanguageFromDiff(sqlDiff);

        assertEquals(AiReviewConstants.LANG_DEFAULT, detected);
        assertEquals(AiReviewConstants.PROMPT_KEY_DEFAULT, service.resolvePromptKey(detected));
        assertEquals("code_review_prompt", service.resolvePromptKey(detected));
    }

    @Test
    void shouldParseReviewScoreFromMarkdown() {
        assertEquals(85, service.parseReviewScore("总结：代码清晰\n总分:85分"));
        assertEquals(92, service.parseReviewScore("总分： 92"));
        assertEquals(88, service.parseReviewScore("批次1 总分:80分\n批次2 总分:96分\n综合评分: 总分:88分"));
        assertEquals(0, service.parseReviewScore("无分数内容"));
    }

    @Test
    void shouldSplitLargePrDiffIntoMultipleFileBatchesAndAggregateScore() {
        LLMFactory mockFactory = Mockito.mock(LLMFactory.class);
        LLMClient mockClient = Mockito.mock(LLMClient.class);
        when(mockFactory.getClient()).thenReturn(mockClient);
        when(mockClient.completions(anyList()))
                .thenReturn("文件A审查完成，总分:80分")
                .thenReturn("文件B审查完成，总分:90分");

        CodeReviewServiceImpl batchService = new CodeReviewServiceImpl();
        ReflectionTestUtils.setField(batchService, "llmFactory", mockFactory);
        ReflectionTestUtils.setField(batchService, "reviewStyle", "professional");
        // 30 tokens -> maxChars = 120，使两个文件分别落入 2 个批次
        ReflectionTestUtils.setField(batchService, "maxTokens", 30);

        String largeDiff = """
                diff --git a/src/A.java b/src/A.java
                --- a/src/A.java
                +++ b/src/A.java
                @@ -1 +1 @@
                +public class A { int valueA = 1; }
                diff --git a/src/B.java b/src/B.java
                --- a/src/B.java
                +++ b/src/B.java
                @@ -1 +1 @@
                +public class B { int valueB = 2; }
                """;

        String merged = batchService.reviewAndStripCode(largeDiff, "feat: add A and B");

        verify(mockClient, times(2)).completions(anyList());
        assertTrue(merged.contains("拆分为 2 个批次"));
        assertTrue(merged.contains("批次 1 / 2"));
        assertTrue(merged.contains("批次 2 / 2"));
        assertEquals(85, batchService.parseReviewScore(merged));
    }
}
