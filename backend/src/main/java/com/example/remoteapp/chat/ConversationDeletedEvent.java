package com.example.remoteapp.chat;
import java.util.UUID;
/** Sự kiện nội bộ hủy lịch tương lai sau khi kênh xóa thành công.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ConversationDeletedEvent(UUID conversationId) { }
