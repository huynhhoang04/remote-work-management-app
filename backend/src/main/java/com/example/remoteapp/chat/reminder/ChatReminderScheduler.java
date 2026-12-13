package com.example.remoteapp.chat.reminder;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Quét DB trong cùng modular monolith, từng lần gửi có transaction riêng.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md §6 */
@Component
@ConditionalOnProperty(name="app.chat-reminder.enabled", havingValue="true", matchIfMissing=true)
public class ChatReminderScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(ChatReminderScheduler.class);
    private final ChatReminderOccurrenceRepository occurrences;
    private final ChatReminderDeliveryRepository deliveries;
    private final ChatReminderOccurrenceWorker occurrenceWorker;
    private final ChatReminderDeliveryWorker deliveryWorker;
    private final Clock clock;
    private final int batchSize;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ChatReminderScheduler(ChatReminderOccurrenceRepository occurrences, ChatReminderDeliveryRepository deliveries,
            ChatReminderOccurrenceWorker occurrenceWorker, ChatReminderDeliveryWorker deliveryWorker, Clock clock,
            @Value("${app.chat-reminder.batch-size:50}") int batchSize) {
        this.occurrences=occurrences; this.deliveries=deliveries; this.occurrenceWorker=occurrenceWorker; this.deliveryWorker=deliveryWorker; this.clock=clock; this.batchSize=Math.max(1, Math.min(batchSize,500));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Scheduled(fixedDelayString="${app.chat-reminder.interval-ms:30000}", initialDelayString="${app.chat-reminder.initial-delay-ms:60000}")
    public void tick() {
        var page = PageRequest.of(0,batchSize);
        for (var id : occurrences.due(clock.instant(),page)) {
            try { occurrenceWorker.process(id); } catch (RuntimeException error) { LOG.warn("Chưa xử lý được occurrence {}",id); }
        }
        for (var id : deliveries.due(clock.instant(),page)) {
            try { deliveryWorker.process(id); } catch (RuntimeException error) { LOG.warn("Chưa giao được delivery {}",id); }
        }
    }
}
