package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.chat.ChatService;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.chat.dto.BotEventPayload;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.notification.NotificationService;
import com.example.remoteapp.notification.NotificationType;
import com.example.remoteapp.project.ProjectService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Mỗi occurrence một transaction, thứ tự khóa rule → occurrence → conversation.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
@Service
public class ChatReminderOccurrenceWorker {
    private final ChatReminderRuleRepository rules;
    private final ChatReminderOccurrenceRepository occurrences;
    private final ChatReminderDeliveryRepository deliveries;
    private final ConversationAccessService access;
    private final ChatService chat;
    private final ProjectService projects;
    private final NotificationService notifications;
    private final Clock clock;
    private final long graceMinutes;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public ChatReminderOccurrenceWorker(ChatReminderRuleRepository rules, ChatReminderOccurrenceRepository occurrences,
            ChatReminderDeliveryRepository deliveries, ConversationAccessService access, ChatService chat,
            ProjectService projects, NotificationService notifications, Clock clock,
            @Value("${app.chat-reminder.late-grace-minutes:15}") long graceMinutes) {
        this.rules=rules; this.occurrences=occurrences; this.deliveries=deliveries; this.access=access;
        this.chat=chat; this.projects=projects; this.notifications=notifications; this.clock=clock; this.graceMinutes=graceMinutes;
    }

    /** Không gọi FCM/WS trong transaction này; message/notification/delivery commit cùng nhau.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional
    public void process(UUID occurrenceId) {
        UUID ruleId = occurrences.ruleId(occurrenceId).orElse(null);
        if (ruleId == null) return;
        ChatReminderRule rule = rules.tryLock(ruleId).orElse(null);
        if (rule == null || rule.getState() == RuleState.PAUSED) return;
        ChatReminderOccurrence occurrence = occurrences.lock(occurrenceId).orElse(null);
        if (occurrence == null || occurrence.getState() != OccurrenceState.PENDING) return;
        Instant now = clock.instant();
        if (rule.getState() != RuleState.ACTIVE || occurrence.getRevision() != rule.getRevision()) {
            occurrence.setState(OccurrenceState.CANCELLED); occurrence.setReason("Quy tắc không còn hoạt động"); return;
        }
        if (occurrence.getSendAt().isAfter(now)) return;
        try { access.activeChannelProject(rule.getConversationId()); }
        catch (AppException error) {
            if (error.getErrorCode() != ErrorCode.CONVERSATION_NOT_FOUND && error.getErrorCode() != ErrorCode.PROJECT_NOT_FOUND) throw error;
            rule.setState(RuleState.CANCELLED); occurrences.cancelPending(ruleId, "Kênh hoặc dự án đã xóa"); return;
        }
        if (Duration.between(occurrence.getSendAt(), now).compareTo(Duration.ofMinutes(Math.max(0, graceMinutes))) > 0
                || (rule.getSpec().leadMinutes() > 0 && !occurrence.getEventAt().isAfter(now))) {
            occurrence.setState(OccurrenceState.SKIPPED); occurrence.setReason("Đã quá cửa sổ nhắc sự kiện");
            occurrences.saveAndFlush(occurrence); completeIfFinished(rule); return;
        }
        ReminderSpec spec = rule.getSpec();
        var message = chat.appendBotEvent(rule.getConversationId(), new BotEventPayload(spec.title(), spec.body(), spec.eventUrl(),
                occurrence.getEventAt(), spec.timezone(), ruleId, occurrenceId));
        occurrence.setState(OccurrenceState.SENT); occurrence.setMessageId(message.id()); occurrence.setSentAt(now);
        occurrences.saveAndFlush(occurrence);
        for (UUID userId : projects.memberIdsForSystem(rule.getProjectId())) {
            var notification = notifications.storeOnly(userId, NotificationType.CHAT_EVENT_REMINDER, spec.title(), spec.body(),
                    "CONVERSATION", rule.getConversationId(), "CHAT_EVENT:" + occurrenceId + ":" + userId);
            ChatReminderDelivery delivery = new ChatReminderDelivery(); delivery.setOccurrenceId(occurrenceId); delivery.setUserId(userId);
            delivery.setNotificationId(notification.id()); delivery.setNextAttemptAt(now); deliveries.save(delivery);
        }
        completeIfFinished(rule);
    }
    private void completeIfFinished(ChatReminderRule rule) {
        if (occurrences.countByRuleIdAndState(rule.getId(), OccurrenceState.PENDING) == 0) rule.setState(RuleState.COMPLETED);
    }
}
