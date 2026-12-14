package com.example.remoteapp.ai;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Repository job chat AI.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public interface AiChatJobRepository extends JpaRepository<AiChatJob, UUID> {

    Optional<AiChatJob> findByUserMessageId(UUID userMessageId);

    Optional<AiChatJob> findFirstByStateAndNextAttemptAtBeforeOrderByCreatedAtAsc(
            AiChatJobState state, Instant now);

    @Modifying(clearAutomatically = true)
    @Query(value = "update ai_chat_jobs set state='PENDING', next_attempt_at=now() "
            + "where state='PROCESSING' and updated_at < now() - interval '5 minutes'",
            nativeQuery = true)
    int recoverStale();
}
