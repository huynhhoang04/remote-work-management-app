package com.example.remoteapp.chat.reminder;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Claim/ghi kết quả bằng transaction ngắn, lease token chặn worker cũ ghi đè lần retry mới.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
@Service
public class ChatReminderDeliveryStore {
    private final ChatReminderDeliveryRepository deliveries;
    private final ChatReminderOccurrenceRepository occurrences;
    private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public ChatReminderDeliveryStore(ChatReminderDeliveryRepository deliveries, ChatReminderOccurrenceRepository occurrences, Clock clock) {
        this.deliveries=deliveries; this.occurrences=occurrences; this.clock=clock;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public Job claim(UUID id) {
        ChatReminderDelivery delivery = deliveries.tryLock(id).orElse(null);
        Instant now = clock.instant();
        if (delivery == null || delivery.getState() == DeliveryState.SENT || delivery.getState() == DeliveryState.FAILED
                || delivery.getNextAttemptAt().isAfter(now) || (delivery.getState() == DeliveryState.PROCESSING && delivery.getLeaseUntil() != null && delivery.getLeaseUntil().isAfter(now))) return null;
        if (delivery.getAttempts() >= 3) { delivery.setState(DeliveryState.FAILED); delivery.setLastError("Đã hết số lần thử giao"); return null; }
        var occurrence = occurrences.findById(delivery.getOccurrenceId()).orElse(null);
        if (occurrence == null || occurrence.getMessageId() == null) return null;
        UUID token = UUID.randomUUID();
        delivery.setState(DeliveryState.PROCESSING); delivery.setAttempts(delivery.getAttempts()+1);
        delivery.setLeaseUntil(now.plusSeconds(120)); delivery.setLeaseToken(token);
        return new Job(id, token, delivery.getOccurrenceId(), delivery.getUserId(), delivery.getNotificationId(), occurrence.getMessageId(), occurrence.getConversationId(), delivery.getWsState(), delivery.getPushState());
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void recordChannel(Job job, boolean ws, DeliveryChannelState state) {
        ChatReminderDelivery delivery = locked(job);
        if (delivery == null) return;
        if (ws) delivery.setWsState(state); else delivery.setPushState(state);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void finish(Job job, String failure) {
        ChatReminderDelivery delivery = locked(job);
        if (delivery == null) return;
        boolean finished = delivery.getWsState() != DeliveryChannelState.PENDING && delivery.getPushState() != DeliveryChannelState.PENDING;
        delivery.setState(finished ? DeliveryState.SENT : delivery.getAttempts() >= 3 ? DeliveryState.FAILED : DeliveryState.RETRY);
        delivery.setLastError(failure); delivery.setLeaseUntil(null); delivery.setLeaseToken(null);
        delivery.setNextAttemptAt(clock.instant().plusSeconds(delivery.getAttempts() == 1 ? 60 : 300));
    }
    private ChatReminderDelivery locked(Job job) {
        return deliveries.tryLock(job.id()).filter(delivery -> delivery.getState() == DeliveryState.PROCESSING && job.leaseToken().equals(delivery.getLeaseToken())).orElse(null);
    }
    /** Snapshot tách entity khỏi transaction trước khi gọi network.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public record Job(UUID id, UUID leaseToken, UUID occurrenceId, UUID userId, UUID notificationId, UUID messageId,
            UUID conversationId, DeliveryChannelState wsState, DeliveryChannelState pushState) { }
}
