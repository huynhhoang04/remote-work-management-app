package com.example.remoteapp.chat;

import com.example.remoteapp.file.FileScopeAuthorizer;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapter quyền file chat dùng chung chính sách đọc/gửi.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H, §F */
@Component
public class ChatFileScopeAuthorizer implements FileScopeAuthorizer {
    private final ConversationAccessService access;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public ChatFileScopeAuthorizer(ConversationAccessService access) { this.access = access; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public String scope() { return "CONVERSATION"; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public UUID requireWrite(UUID id, UUID actor) { return access.requireWritable(id, actor); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public void requireRead(UUID id, UUID actor) { access.requireReadable(id, actor); }
}
