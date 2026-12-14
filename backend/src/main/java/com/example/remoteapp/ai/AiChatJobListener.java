package com.example.remoteapp.ai;

import com.example.remoteapp.chat.AiChatRequestedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Nhận sự kiện chat sau commit và tạo job AI bền vững.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Slf4j
@Component
public class AiChatJobListener {

    private final AiChatJobService jobService;

    public AiChatJobListener(AiChatJobService jobService) {
        this.jobService = jobService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onChatRequested(AiChatRequestedEvent event) {
        try {
            jobService.create(event);
        } catch (RuntimeException exception) {
            log.error("Không tạo được job AI cho message {}", event.messageId(), exception);
        }
    }
}
