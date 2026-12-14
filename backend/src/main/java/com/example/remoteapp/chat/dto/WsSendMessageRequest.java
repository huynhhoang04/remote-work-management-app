package com.example.remoteapp.chat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Payload gửi tin nhắn qua STOMP ({@code /app/chat.send}).
 *
 * @param conversationId  hội thoại
 * @param content         nội dung (1–4000)
 * @param replyToId       tin được trả lời
 * @param clientMessageId id client sinh để chống trùng
 * @param attachmentIds   tệp đính kèm
 * @param mentionUserIds  thành viên được nhắc
 * @param mentionTaskIds  công việc được nhắc
 * @param mentionEveryone nhắc mọi người trong kênh
 * @param mentionAi       nhắc trợ lý AI (chỉ kênh nhóm dự án)
 * @reference docs/plan-backend/02-danh-sach-api.md §12
 */
public record WsSendMessageRequest(
        @NotNull(message = "Hội thoại không được để trống")
        UUID conversationId,

        @Size(max = 4000, message = "Nội dung tối đa 4000 ký tự")
        String content,

        UUID replyToId,
        UUID clientMessageId,
        @Size(max = 10) java.util.List<UUID> attachmentIds,
        @Size(max = 20) java.util.List<UUID> mentionUserIds,
        @Size(max = 20) java.util.List<UUID> mentionTaskIds,
        Boolean mentionEveryone,
        Boolean mentionAi) {

    /** @reference docs/plan-backend/02-danh-sach-api.md §12 */
    public WsSendMessageRequest(UUID conversationId, String content, UUID replyToId,
                                UUID clientMessageId, java.util.List<UUID> attachmentIds) {
        this(conversationId, content, replyToId, clientMessageId, attachmentIds,
                java.util.List.of(), java.util.List.of(), false, false);
    }
}
