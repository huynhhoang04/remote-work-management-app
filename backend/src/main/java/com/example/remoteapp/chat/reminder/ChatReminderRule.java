package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Dữ liệu lịch bot, giữ trong cùng PostgreSQL.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
@Entity @Table(name="chat_reminder_rules") @Getter @Setter
public class ChatReminderRule extends BaseEntity {
    @Column(name="conversation_id", nullable=false) private UUID conversationId;
    @Column(name="project_id", nullable=false) private UUID projectId;
    @Column(name="created_by", nullable=false) private UUID createdBy;
    @Column(name="updated_by", nullable=false) private UUID updatedBy;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable=false, columnDefinition="jsonb") private ReminderSpec spec;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) private RuleState state = RuleState.ACTIVE;
    @Column(nullable=false) private int revision = 1;
    @Version @Column(nullable=false) private long version;
    @Column(name="client_request_id", nullable=false) private UUID clientRequestId;
    @Column(name="request_hash", nullable=false, length=64) private String requestHash;
}
