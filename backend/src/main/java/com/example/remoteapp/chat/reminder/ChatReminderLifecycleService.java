package com.example.remoteapp.chat.reminder;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Hủy occurrence tương lai khi resource sở hữu bị xóa, kể cả rule đang PAUSED.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
@Service
public class ChatReminderLifecycleService {
    private final ChatReminderRuleRepository rules;
    private final ChatReminderOccurrenceRepository occurrences;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public ChatReminderLifecycleService(ChatReminderRuleRepository rules, ChatReminderOccurrenceRepository occurrences) { this.rules=rules; this.occurrences=occurrences; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void cancelConversation(UUID channelId) {
        for (var id : rules.idsForConversation(channelId)) cancel(id);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void cancelProject(UUID projectId) {
        for (var id : rules.liveIdsForProject(projectId)) cancel(id);
    }
    private void cancel(UUID id) {
        ChatReminderRule rule = rules.lock(id).orElse(null);
        if (rule == null || rule.getState()==RuleState.CANCELLED || rule.getState()==RuleState.COMPLETED) return;
        rule.setState(RuleState.CANCELLED); occurrences.cancelPending(id,"Kênh hoặc dự án đã xóa");
    }
}
