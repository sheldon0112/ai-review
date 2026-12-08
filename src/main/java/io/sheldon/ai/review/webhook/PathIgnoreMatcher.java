package io.sheldon.ai.review.webhook;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 文件路径忽略匹配器，支持逗号分隔的 glob 规则（*、**、?）
 *
 * @author Sheldon
 */
public final class PathIgnoreMatcher {

    private PathIgnoreMatcher() {}

    /**
     * 判断文件路径是否匹配忽略规则
     */
    public static boolean shouldIgnore(String filePath, String ignorePatternsCsv) {
        if (filePath == null || filePath.isBlank() || ignorePatternsCsv == null || ignorePatternsCsv.isBlank()) {
            return false;
        }
        String normalizedPath = normalizePath(filePath);
        String fileName = normalizedPath.contains("/")
                ? normalizedPath.substring(normalizedPath.lastIndexOf('/') + 1)
                : normalizedPath;

        List<String> patterns = Arrays.stream(ignorePatternsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        for (String pattern : patterns) {
            String normalizedPattern = normalizePath(pattern);
            String regex = globToRegex(normalizedPattern);
            if (normalizedPath.matches(regex)) {
                return true;
            }
            // 不含路径分隔符的规则（如 package-lock.json、*.min.js）同时匹配任意层级的文件名
            if (!normalizedPattern.contains("/") && fileName.matches(regex)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断评论正文是否触发 /review 指令
     */
    public static boolean isReviewCommand(String commentBody) {
        if (commentBody == null || commentBody.isBlank()) {
            return false;
        }
        for (String rawLine : commentBody.split("\\r?\\n")) {
            String trimmed = rawLine.trim();
            if (trimmed.equalsIgnoreCase("/review")
                    || trimmed.toLowerCase().startsWith("/review ")) {
                return true;
            }
        }
        return false;
    }

    private static String normalizePath(String path) {
        String p = path.replace('\\', '/').trim();
        while (p.startsWith("./")) {
            p = p.substring(2);
        }
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        return p;
    }

    private static String globToRegex(String glob) {
        StringBuilder sb = new StringBuilder("^");
        int i = 0;
        int len = glob.length();
        while (i < len) {
            char c = glob.charAt(i);
            if (c == '*') {
                if (i + 1 < len && glob.charAt(i + 1) == '*') {
                    // 处理 **/ 表示零或多级目录
                    if (i + 2 < len && glob.charAt(i + 2) == '/') {
                        sb.append("(?:.*/)?");
                        i += 3;
                    } else {
                        sb.append(".*");
                        i += 2;
                    }
                } else {
                    sb.append("[^/]*");
                    i++;
                }
            } else if (c == '?') {
                sb.append("[^/]");
                i++;
            } else if ("\\.[]{}()+-^$|".indexOf(c) >= 0) {
                sb.append('\\').append(c);
                i++;
            } else {
                sb.append(c);
                i++;
            }
        }
        sb.append("$");
        return sb.toString();
    }
}
