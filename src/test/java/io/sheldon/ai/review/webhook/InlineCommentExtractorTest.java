package io.sheldon.ai.review.webhook;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InlineCommentExtractorTest {

    private static final String SAMPLE_DIFF = """
            diff --git a/src/main/App.java b/src/main/App.java
            --- a/src/main/App.java
            +++ b/src/main/App.java
            @@ -10,3 +10,4 @@
             public void run() {
            -    int x = 1;
            +    String sql = "SELECT * FROM t WHERE id=" + id;
            +    execute(sql);
             }
            """;

    @Test
    void shouldParseValidNewLinesFromUnifiedDiff() {
        Map<String, Set<Integer>> validLines = InlineCommentExtractor.parseDiffValidLines(SAMPLE_DIFF);

        assertTrue(validLines.containsKey("src/main/App.java"));
        assertEquals(Set.of(10, 11, 12, 13), validLines.get("src/main/App.java"));
    }

    @Test
    void shouldExtractMatchingInlineCommentsFromMarkdownTableAndFilterOutInvalidLines() {
        String reviewMarkdown = """
                #### 3. 代码优化建议汇总
                | 序号 | 问题类型 | 文件位置 | 问题描述 | 优先级 | 修改建议 |
                |------|----------|----------|----------|--------|----------|
                | 1 | 安全性 | `App.java:11` | 存在 SQL 注入风险 | 高 | 使用参数化查询 |
                | 2 | 规范 | `src/main/App.java:99` | 超出 diff 范围的行号 | 低 | 应被过滤 |
                | 3 | 可靠性 | `src/main/App.java:12` | 未捕获异常 | 中 | 添加 try-catch |
                """;

        List<InlineCommentExtractor.InlineComment> comments =
                InlineCommentExtractor.extract(reviewMarkdown, SAMPLE_DIFF, 10);

        assertEquals(2, comments.size());
        assertEquals("src/main/App.java", comments.get(0).path());
        assertEquals(11, comments.get(0).line());
        assertTrue(comments.get(0).body().contains("SQL 注入"));
        assertEquals(12, comments.get(1).line());
    }

    @Test
    void shouldExtractInlineCommentsFromVue3SevenColumnTable() {
        String vueDiff = """
                diff --git a/src/views/UserProfile.vue b/src/views/UserProfile.vue
                --- a/src/views/UserProfile.vue
                +++ b/src/views/UserProfile.vue
                @@ -14,2 +14,4 @@
                +<script setup lang="ts">
                +let count = 0
                +</script>
                """;
        String vueReview = """
                | 序号 | 问题类型 | 文件位置 | 组件名 | 问题描述 | 优先级 | Vue3修改建议 |
                |------|----------|----------|--------|----------|--------|--------------|
                | 1 | Composition API | `UserProfile.vue:15` | UserProfile | 未使用ref()响应式 | 高 | 使用ref(0)替代普通变量 |
                """;

        List<InlineCommentExtractor.InlineComment> comments =
                InlineCommentExtractor.extract(vueReview, vueDiff, 10);

        assertEquals(1, comments.size());
        assertEquals("src/views/UserProfile.vue", comments.get(0).path());
        assertEquals(15, comments.get(0).line());
        assertTrue(comments.get(0).body().contains("优先级: 高"));
        assertTrue(comments.get(0).body().contains("未使用ref()响应式"));
        assertTrue(comments.get(0).body().contains("使用ref(0)替代普通变量"));
    }
}
