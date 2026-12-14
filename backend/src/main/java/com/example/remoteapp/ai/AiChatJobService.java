package com.example.remoteapp.ai;

import com.example.remoteapp.chat.AiChatRequestedEvent;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo/claim/cập nhật job chat AI.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Service
public class AiChatJobService {

    private final AiChatJobRepository repository;

    public AiChatJobService(AiChatJobRepository repository) {
        this.repository = repository;
    }

    /** Tạo job sau commit; unique user_message_id chống trùng.
     *  REQUIRES_NEW vì listener chạy AFTER_COMMIT (transaction cũ đã đóng). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(AiChatRequestedEvent event) {
        if (repository.findByUserMessageId(event.messageId()).isPresent()) {
            return;
        }
        AiChatJob job = new AiChatJob();
        job.setConversationId(event.conversationId());
        job.setProjectId(event.projectId());
        job.setActorId(event.actorId());
        job.setUserMessageId(event.messageId());
        job.setQuestion(event.question());
        job.setState(AiChatJobState.PENDING);
        job.setNextAttemptAt(Instant.now());
        repository.save(job);
    }

    /** Claim một job đến hạn; trả null nếu không có. */
    @Transactional
    public UUID claimNext() {
        repository.recoverStale();
        AiChatJob job = repository
                .findFirstByStateAndNextAttemptAtBeforeOrderByCreatedAtAsc(AiChatJobState.PENDING, Instant.now())
                .orElse(null);
        if (job == null) {
            return null;
        }
        job.setState(AiChatJobState.PROCESSING);
        repository.save(job);
        return job.getId();
    }

    @Transactional(readOnly = true)
    public AiChatJob get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.AI_FAILED, "Không tìm thấy job AI"));
    }

    @Transactional
    public void markSent(UUID id) {
        AiChatJob job = get(id);
        job.setState(AiChatJobState.SENT);
        job.setLastError(null);
        repository.save(job);
    }

    @Transactional
    public void markFailed(UUID id, String error, boolean retry) {
        AiChatJob job = get(id);
        job.setAttempts(job.getAttempts() + 1);
        job.setLastError(error == null ? "Lỗi AI" : error.substring(0, Math.min(500, error.length())));
        if (retry) {
            job.setState(AiChatJobState.PENDING);
            job.setNextAttemptAt(Instant.now().plusSeconds(30));
        } else {
            job.setState(AiChatJobState.FAILED);
        }
        repository.save(job);
    }
}
