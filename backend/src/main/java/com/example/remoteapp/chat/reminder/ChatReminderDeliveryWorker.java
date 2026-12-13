package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.chat.ChatService;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.notification.NotificationService;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Gọi external sau commit, không giữ transaction/khóa trong lúc WS/FCM chạy.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
@Service
public class ChatReminderDeliveryWorker {
    private final ChatReminderDeliveryStore store;
    private final ChatService chat;
    private final ConversationAccessService access;
    private final NotificationService notifications;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public ChatReminderDeliveryWorker(ChatReminderDeliveryStore store, ChatService chat, ConversationAccessService access, NotificationService notifications) {
        this.store=store; this.chat=chat; this.access=access; this.notifications=notifications;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public void process(UUID deliveryId) {
        var job = store.claim(deliveryId);
        if (job == null) return;
        String failure = null;
        try {
            if (!access.canRead(job.conversationId(), job.userId())) {
                store.recordChannel(job, true, DeliveryChannelState.SUPPRESSED);
                store.recordChannel(job, false, DeliveryChannelState.SUPPRESSED);
            } else {
                if (job.wsState() == DeliveryChannelState.PENDING) {
                    chat.publishBotMessage(chat.botMessage(job.messageId()));
                    notifications.deliverStoredRealtime(job.notificationId(), job.userId());
                    store.recordChannel(job, true, DeliveryChannelState.SENT);
                }
                if (job.pushState() == DeliveryChannelState.PENDING) {
                    boolean sent = notifications.deliverStoredPush(job.notificationId(), job.userId(), job.occurrenceId());
                    store.recordChannel(job, false, sent ? DeliveryChannelState.SENT : DeliveryChannelState.SUPPRESSED);
                }
            }
        } catch (RuntimeException error) { failure = "Tạm thời chưa giao được thông báo, sẽ thử lại"; }
        store.finish(job, failure);
    }
}
