package com.example.remoteapp.chat.dto;

import java.util.List;
import java.util.UUID;

/** Tổng hợp reaction, client suy ra lựa chọn của actor từ userIds.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
public record ReactionResponse(String emojiKey, String emoji, long count, List<UUID> userIds) { }
