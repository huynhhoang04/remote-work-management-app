package com.example.remoteapp.ai;

import java.util.List;

/**
 * Kết quả một lượt gọi model.
 *
 * @param content   text trả lời (có thể null khi chỉ gọi tool)
 * @param toolCalls danh sách tool cần chạy
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiCompletion(String content, List<AiToolCall> toolCalls) {
}
