package com.example.remoteapp.ai;

import java.util.List;

/**
 * Một message trong Chat Completions (system/user/assistant/tool).
 *
 * @param role       system | user | assistant | tool
 * @param content    nội dung (assistant gọi tool có thể null)
 * @param toolCalls  tool model yêu cầu gọi
 * @param toolCallId id tool call khi role = tool
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiMessage(String role, String content, List<AiToolCall> toolCalls, String toolCallId) {

    public static AiMessage system(String content) {
        return new AiMessage("system", content, null, null);
    }

    public static AiMessage user(String content) {
        return new AiMessage("user", content, null, null);
    }

    public static AiMessage assistant(String content, List<AiToolCall> toolCalls) {
        return new AiMessage("assistant", content, toolCalls, null);
    }

    public static AiMessage tool(String toolCallId, String content) {
        return new AiMessage("tool", content, null, toolCallId);
    }
}
