package com.example.remoteapp.ai;

import com.example.remoteapp.chat.ChatService;
import com.example.remoteapp.chat.dto.AiChatPayload;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Xử lý một job AI: dựng context → gọi model → ghi message AI.
 *
 * <p>Không bọc toàn bộ trong transaction: HTTP có thể mất 45s, không được giữ
 * connection/lock DB. Các service con tự mở transaction ngắn.</p>
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Slf4j
@Component
public class AiChatJobWorker {

    private static final String FRIENDLY_ERROR =
            "Trợ lý AI tạm thời không trả lời được. Vui lòng thử lại sau.";

    private final AiChatJobService jobService;
    private final AiContextBuilder contextBuilder;
    private final AiHarness harness;
    private final ChatService chatService;
    private final AiProperties properties;

    public AiChatJobWorker(AiChatJobService jobService, AiContextBuilder contextBuilder,
                           AiHarness harness, ChatService chatService, AiProperties properties) {
        this.jobService = jobService;
        this.contextBuilder = contextBuilder;
        this.harness = harness;
        this.chatService = chatService;
        this.properties = properties;
    }

    /**
     * Chạy job đã được claim (state PROCESSING).
     *
     * @param jobId id job
     */
    public void process(UUID jobId) {
        AiChatJob job;
        try {
            job = jobService.get(jobId);
        } catch (RuntimeException exception) {
            log.error("Không đọc được job AI {}", jobId, exception);
            return;
        }
        if (job.getState() != AiChatJobState.PROCESSING) {
            return;
        }
        if (!properties.isConfigured()) {
            appendFailure(job, "Trợ lý AI chưa được cấu hình. Quản trị viên cần đặt "
                    + "OPENROUTER_API_KEY và OPENROUTER_MODEL.");
            jobService.markFailed(jobId, "AI chưa được cấu hình", false);
            return;
        }

        AiChatContext context;
        try {
            context = contextBuilder.build(job.getConversationId(), job.getProjectId(),
                    job.getActorId(), job.getQuestion(), job.getUserMessageId());
        } catch (RuntimeException exception) {
            log.warn("Không dựng được context AI cho job {}: {}", jobId, exception.getMessage());
            jobService.markFailed(jobId, exception.getMessage(), false);
            return;
        }

        try {
            AiChatPayload payload = harness.answer(context);
            chatService.appendAiMessage(job.getConversationId(), jobId, job.getUserMessageId(), payload);
            if ("READY".equals(payload.status())) {
                jobService.markSent(jobId);
            } else {
                jobService.markFailed(jobId, payload.error(), false);
            }
        } catch (AiException exception) {
            handleFailure(job, exception.getMessage());
        } catch (RuntimeException exception) {
            log.error("Lỗi xử lý job AI {}", jobId, exception);
            handleFailure(job, exception.getMessage());
        }
    }

    private void handleFailure(AiChatJob job, String error) {
        boolean retry = job.getAttempts() + 1 < Math.max(1, properties.getMaxAttempts());
        if (retry) {
            jobService.markFailed(job.getId(), error, true);
            return;
        }
        appendFailure(job, FRIENDLY_ERROR);
        jobService.markFailed(job.getId(), error, false);
    }

    private void appendFailure(AiChatJob job, String message) {
        try {
            chatService.appendAiMessage(job.getConversationId(), job.getId(), job.getUserMessageId(),
                    new AiChatPayload("FAILED", message, null, null, properties.getModel(), message));
        } catch (RuntimeException exception) {
            log.error("Không ghi được message lỗi AI cho job {}", job.getId(), exception);
        }
    }
}
