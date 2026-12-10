package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.chat.ConversationDeletedEvent;
import com.example.remoteapp.project.ProjectDeletedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Spring event trong process, chỉ hủy lịch sau commit xóa resource thành công.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
@Component
public class ChatReminderLifecycleListener {
    private final ChatReminderLifecycleService lifecycle;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ChatReminderLifecycleListener(ChatReminderLifecycleService lifecycle) { this.lifecycle=lifecycle; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void deleted(ProjectDeletedEvent event) { lifecycle.cancelProject(event.projectId()); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void deleted(ConversationDeletedEvent event) { lifecycle.cancelConversation(event.conversationId()); }
}
