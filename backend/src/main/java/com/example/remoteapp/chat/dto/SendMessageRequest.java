package com.example.remoteapp.chat.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request gửi tin nhắn qua REST (fallback khi WebSocket lỗi).
 *
 * @param content         nội dung (1–4000)
 * @param replyToId       tin được trả lời (tuỳ chọn)
 * @param clientMessageId id client sinh để chống trùng khi retry
 * @reference docs/plan-backend/02-danh-sach-api.md §8
 */
public record SendMessageRequest(
        @Size(max = 4000, message = "Nội dung tối đa 4000 ký tự")
        String content,

        UUID replyToId,
        UUID clientMessageId,
        @Size(max = 10) java.util.List<UUID> attachmentIds) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public SendMessageRequest {
        content = content == null ? "" : content.trim();
        attachmentIds = attachmentIds == null ? java.util.List.of() : attachmentIds;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public SendMessageRequest(String content, UUID replyToId, UUID clientMessageId) {
        this(content, replyToId, clientMessageId, java.util.List.of());
    }
}
