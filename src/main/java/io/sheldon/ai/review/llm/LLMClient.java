package io.sheldon.ai.review.llm;

import java.util.List;
import java.util.Map;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description 大模型客户端接口
 */
public interface LLMClient {

    /**
     * 调用LLM进行对话
     * @param messages 消息列表，每个消息包含role和content
     * @return AI返回的文本内容
     */
    String completions(List<Map<String, String>> messages);
}
