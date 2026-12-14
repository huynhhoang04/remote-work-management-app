package com.example.remoteapp.ai;

import java.util.List;

/**
 * Cổng gọi model — tách interface để unit test không cần OpenRouter thật.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public interface AiClient {

    /**
     * Gọi chat completions.
     *
     * @param messages lịch sử hội thoại
     * @param tools    tool được phép gọi (rỗng nếu không dùng)
     * @return nội dung/tool call
     */
    AiCompletion chat(List<AiMessage> messages, List<AiTool> tools);
}
