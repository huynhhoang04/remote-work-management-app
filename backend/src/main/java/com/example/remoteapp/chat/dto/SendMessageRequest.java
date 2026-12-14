package com.example.remoteapp.chat.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request gửi tin nhắn qua REST (fallback khi WebSocket lỗi).
 *
 * @param content         nội dung (1–4000)
 * @param replyToId       tin được trả lời (tuỳ chọn)
 * @param clientMessageId id client sinh để chống trùng khi retry
 * @param attachmentIds   tệp đính kèm
 * @param mentionUserIds  thành viên được nhắc
 * @param mentionTaskIds  công việc được nhắc
 * @param mentionEveryone nhắc mọi người trong kênh
 * @param mentionAi       nhắc trợ lý AI (chỉ kênh nhóm dự án)
 * @reference docs/plan-backend/02-danh-sach-api.md §8
 */
public record SendMessageRequest(
        @Size(max = 4000, message = "Nội dung tối đa 4000 ký tự")
        String content,

        UUID replyToId,
        UUID clientMessageId,
        @Size(max = 10) java.util.List<UUID> attachmentIds,
        @Size(max = 20, message = "Tối đa 20 người được nhắc") java.util.List<UUID> mentionUserIds,
        @Size(max = 20, message = "Tối đa 20 công việc được nhắc") java.util.List<UUID> mentionTaskIds,
        Boolean mentionEveryone,
        Boolean mentionAi) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public SendMessageRequest {
        content = content == null ? "" : content.trim();
        attachmentIds = attachmentIds == null ? java.util.List.of() : attachmentIds;
        mentionUserIds = mentionUserIds == null ? java.util.List.of() : mentionUserIds;
        mentionTaskIds = mentionTaskIds == null ? java.util.List.of() : mentionTaskIds;
        mentionEveryone = Boolean.TRUE.equals(mentionEveryone);
        mentionAi = Boolean.TRUE.equals(mentionAi);
    }

    /** Giữ tương thích cho caller cũ (7 tham số, chưa có mention AI). */
    public SendMessageRequest(String content, UUID replyToId, UUID clientMessageId,
                              java.util.List<UUID> attachmentIds,
                              java.util.List<UUID> mentionUserIds,
                              java.util.List<UUID> mentionTaskIds,
                              Boolean mentionEveryone) {
        this(content, replyToId, clientMessageId, attachmentIds, mentionUserIds,
                mentionTaskIds, mentionEveryone, false);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public SendMessageRequest(String content, UUID replyToId, UUID clientMessageId) {
        this(content, replyToId, clientMessageId, java.util.List.of(), java.util.List.of(),
                java.util.List.of(), false);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public SendMessageRequest(String content, UUID replyToId, UUID clientMessageId,
                              java.util.List<UUID> attachmentIds) {
        this(content, replyToId, clientMessageId, attachmentIds, java.util.List.of(),
                java.util.List.of(), false);
    }
}
