package io.sheldon.ai.review.webhook;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathIgnoreMatcherTest {

    private static final String DEFAULT_PATTERNS =
            "package-lock.json,*.min.js,dist/**,**/generated/**,src/temp/?.java";

    @Test
    void shouldMatchGlobIgnorePatterns() {
        assertTrue(PathIgnoreMatcher.shouldIgnore("package-lock.json", DEFAULT_PATTERNS));
        assertTrue(PathIgnoreMatcher.shouldIgnore("frontend/package-lock.json", DEFAULT_PATTERNS));
        assertTrue(PathIgnoreMatcher.shouldIgnore("static/bundle.min.js", DEFAULT_PATTERNS));
        assertTrue(PathIgnoreMatcher.shouldIgnore("dist/assets/app.js", DEFAULT_PATTERNS));
        assertTrue(PathIgnoreMatcher.shouldIgnore("service/generated/UserDto.java", DEFAULT_PATTERNS));
        assertTrue(PathIgnoreMatcher.shouldIgnore("src/temp/A.java", DEFAULT_PATTERNS));

        assertFalse(PathIgnoreMatcher.shouldIgnore("src/main/java/App.java", DEFAULT_PATTERNS));
        assertFalse(PathIgnoreMatcher.shouldIgnore("src/temp/AB.java", DEFAULT_PATTERNS));
        assertFalse(PathIgnoreMatcher.shouldIgnore("src/App.java", ""));
    }

    @Test
    void shouldDetectReviewCommandInCommentBody() {
        assertTrue(PathIgnoreMatcher.isReviewCommand("/review"));
        assertTrue(PathIgnoreMatcher.isReviewCommand("  /REVIEW  "));
        assertTrue(PathIgnoreMatcher.isReviewCommand("请帮忙重新检查\n/review focus security"));

        assertFalse(PathIgnoreMatcher.isReviewCommand("looks good to me"));
        assertFalse(PathIgnoreMatcher.isReviewCommand("prefix /review inline"));
        assertFalse(PathIgnoreMatcher.isReviewCommand(""));
    }
}
