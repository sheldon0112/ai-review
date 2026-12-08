package io.sheldon.ai.review.webhook;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从 AI Markdown 审查报告中提取行级评论，并与 Unified Diff 有效行号对齐
 *
 * @author Sheldon
 */
public final class InlineCommentExtractor {

    private static final Pattern DIFF_GIT_PATTERN = Pattern.compile("^diff --git a/.+ b/(.+)$");
    private static final Pattern HUNK_HEADER_PATTERN = Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,\\d+)? @@.*$");

    // 匹配 7 列 Markdown 汇总表格行（如 Vue3：| 序号 | 类型 | `file:line` | 组件名 | 问题描述 | 优先级 | 修改建议 |）
    private static final Pattern TABLE_ROW_7COL_PATTERN = Pattern.compile(
            "^\\|\\s*\\d+\\s*\\|([^|]+)\\|\\s*`?([^|`:\\s]+):(\\d+)`?\\s*\\|([^|]+)\\|([^|]+)\\|([^|]+)\\|([^|]+)\\|.*$");

    // 匹配 6 列 Markdown 汇总表格行（| 序号 | 类型 | `file:line` | 问题描述 | 优先级 | 修改建议 |）
    private static final Pattern TABLE_ROW_6COL_PATTERN = Pattern.compile(
            "^\\|\\s*\\d+\\s*\\|([^|]+)\\|\\s*`?([^|`:\\s]+):(\\d+)`?\\s*\\|([^|]+)\\|([^|]+)\\|([^|]+)\\|.*$");

    // 匹配通用 `path/to/file.ext:line` 引用
    private static final Pattern FILE_LINE_PATTERN = Pattern.compile(
            "`([A-Za-z0-9_./-]+\\.[A-Za-z0-9]+):(\\d+)`");

    private InlineCommentExtractor() {}

    public record InlineComment(String path, int line, String body) {}

    /**
     * 解析 Unified Diff 中每个文件的合法新文件行号（含新增行与上下文行）
     */
    public static Map<String, Set<Integer>> parseDiffValidLines(String diffText) {
        Map<String, Set<Integer>> validLines = new LinkedHashMap<>();
        if (diffText == null || diffText.isBlank()) {
            return validLines;
        }

        String currentFile = null;
        int currentNewLine = -1;

        for (String line : diffText.split("\\r?\\n")) {
            Matcher fileMatcher = DIFF_GIT_PATTERN.matcher(line);
            if (fileMatcher.matches()) {
                currentFile = fileMatcher.group(1).trim();
                validLines.computeIfAbsent(currentFile, k -> new LinkedHashSet<>());
                currentNewLine = -1;
                continue;
            }
            if (currentFile == null) {
                continue;
            }

            Matcher hunkMatcher = HUNK_HEADER_PATTERN.matcher(line);
            if (hunkMatcher.matches()) {
                currentNewLine = Integer.parseInt(hunkMatcher.group(1));
                continue;
            }

            if (currentNewLine < 0) {
                continue;
            }

            if (line.startsWith("+") && !line.startsWith("+++")) {
                validLines.get(currentFile).add(currentNewLine);
                currentNewLine++;
            } else if (line.startsWith("-") && !line.startsWith("---")) {
                // 删除行不推进新文件行号
            } else if (line.startsWith(" ") || line.isEmpty()) {
                validLines.get(currentFile).add(currentNewLine);
                currentNewLine++;
            }
        }
        return validLines;
    }

    /**
     * 从 AI 审查报告中提取可精准定位到 diff 行号的行级评论列表
     */
    public static List<InlineComment> extract(String reviewMarkdown, String diffText, int maxComments) {
        if (reviewMarkdown == null || reviewMarkdown.isBlank() || diffText == null || diffText.isBlank() || maxComments <= 0) {
            return List.of();
        }

        Map<String, Set<Integer>> validLines = parseDiffValidLines(diffText);
        if (validLines.isEmpty()) {
            return List.of();
        }

        List<InlineComment> results = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        // 优先解析汇总表格行（兼容 7 列 Vue3 表格与 6 列通用表格）
        for (String rawLine : reviewMarkdown.split("\\r?\\n")) {
            if (results.size() >= maxComments) {
                return results;
            }
            String trimmed = rawLine.trim();
            Matcher m7 = TABLE_ROW_7COL_PATTERN.matcher(trimmed);
            Matcher m6 = m7.matches() ? null : TABLE_ROW_6COL_PATTERN.matcher(trimmed);
            if (m7.matches()) {
                addTableComment(results, seenKeys, validLines,
                        m7.group(1).trim(), m7.group(2).trim(), Integer.parseInt(m7.group(3)),
                        m7.group(5).trim(), m7.group(6).trim(), m7.group(7).trim());
            } else if (m6 != null && m6.matches()) {
                addTableComment(results, seenKeys, validLines,
                        m6.group(1).trim(), m6.group(2).trim(), Integer.parseInt(m6.group(3)),
                        m6.group(4).trim(), m6.group(5).trim(), m6.group(6).trim());
            }
        }

        // 若表格未命中，退回匹配正文中 `file:line` 格式的行
        if (results.isEmpty()) {
            for (String rawLine : reviewMarkdown.split("\\r?\\n")) {
                if (results.size() >= maxComments) {
                    break;
                }
                Matcher m = FILE_LINE_PATTERN.matcher(rawLine);
                if (m.find()) {
                    String rawPath = m.group(1).trim();
                    int lineNo = Integer.parseInt(m.group(2));
                    String resolvedPath = resolveFilePath(rawPath, validLines);
                    if (resolvedPath != null && validLines.get(resolvedPath).contains(lineNo)) {
                        String key = resolvedPath + ":" + lineNo;
                        if (seenKeys.add(key)) {
                            results.add(new InlineComment(resolvedPath, lineNo, rawLine.trim()));
                        }
                    }
                }
            }
        }

        return results;
    }

    private static void addTableComment(List<InlineComment> results, Set<String> seenKeys,
                                        Map<String, Set<Integer>> validLines,
                                        String issueType, String rawPath, int lineNo,
                                        String desc, String priority, String suggestion) {
        String resolvedPath = resolveFilePath(rawPath, validLines);
        if (resolvedPath != null && validLines.get(resolvedPath).contains(lineNo)) {
            String key = resolvedPath + ":" + lineNo;
            if (seenKeys.add(key)) {
                String body = String.format("**[%s | 优先级: %s]** %s\n\n**建议**: %s",
                        issueType, priority, desc, suggestion);
                results.add(new InlineComment(resolvedPath, lineNo, body));
            }
        }
    }

    private static String resolveFilePath(String rawPath, Map<String, Set<Integer>> validLines) {
        String normalized = rawPath.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (validLines.containsKey(normalized)) {
            return normalized;
        }
        // 支持仅输出短路径或文件名时按后缀匹配唯一文件
        String matched = null;
        for (String candidate : validLines.keySet()) {
            if (candidate.endsWith("/" + normalized) || candidate.equals(normalized)) {
                if (matched != null) {
                    return null; // 存在歧义时跳过，避免评论错位
                }
                matched = candidate;
            }
        }
        return matched;
    }
}
