package com.example.remoteapp.chat;

import java.util.UUID;

/**
 * Sự kiện nội bộ sau khi user gửi tin có tag trợ lý AI.
 *
 * <p>Chat module chỉ publish sự kiện; module {@code ai} lắng nghe sau commit để
 * tạo job bền vững, tránh phụ thuộc vòng giữa chat và ai.</p>
 *
 * @param conversationId hội thoại nhóm
 * @param projectId      dự án
 * @param actorId        người hỏi
 * @param messageId      tin nhắn chứa câu hỏi
 * @param question       nội dung câu hỏi đã bỏ token tag
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiChatRequestedEvent(UUID conversationId, UUID projectId, UUID actorId,
                                   UUID messageId, String question) {
}
