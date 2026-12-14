package com.example.remoteapp.ai;

import com.example.remoteapp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * Job trả lời AI trong chat — bền vững qua restart Render.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Entity
@Table(name = "ai_chat_jobs")
@Getter
@Setter
public class AiChatJob extends BaseEntity {

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "user_message_id", nullable = false, unique = true)
    private UUID userMessageId;

    @Column(name = "question", nullable = false, columnDefinition = "text")
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 16)
    private AiChatJobState state = AiChatJobState.PENDING;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();
}
