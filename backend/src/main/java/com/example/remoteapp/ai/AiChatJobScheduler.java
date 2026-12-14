package com.example.remoteapp.ai;

import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Quét job AI định kỳ. HTTP call chạy ngoài transaction DB (worker tự quản lý).
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.ai.worker-enabled", havingValue = "true",
        matchIfMissing = true)
public class AiChatJobScheduler {

    private final AiChatJobService jobService;
    private final AiChatJobWorker worker;

    public AiChatJobScheduler(AiChatJobService jobService, AiChatJobWorker worker) {
        this.jobService = jobService;
        this.worker = worker;
    }

    @Scheduled(fixedDelayString = "${app.ai.worker-interval-ms:5000}",
            initialDelayString = "${app.ai.worker-initial-delay-ms:15000}")
    public void tick() {
        try {
            UUID jobId = jobService.claimNext();
            if (jobId != null) {
                worker.process(jobId);
            }
        } catch (RuntimeException exception) {
            log.error("Lỗi vòng quét job AI", exception);
        }
    }
}
