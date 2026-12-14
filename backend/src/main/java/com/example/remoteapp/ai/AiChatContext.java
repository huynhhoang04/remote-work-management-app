package com.example.remoteapp.ai;

import com.example.remoteapp.file.dto.FileResponse;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Dữ liệu đã bơm cho một lượt hỏi AI trong chat nhóm.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiChatContext(
        UUID conversationId,
        UUID projectId,
        UUID actorId,
        String projectName,
        String projectDescription,
        String projectPrompt,
        String actorName,
        String actorRole,
        String tasks,
        String documents,
        String messages,
        String question,
        Instant now,
        String timezone,
        Map<UUID, FileResponse> documentsById) {
}
