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
@Entity @Table(name="chat_reminder_occurrences") @Getter @Setter
public class ChatReminderOccurrence extends BaseEntity {
    @Column(name="rule_id", nullable=false) private UUID ruleId;
    @Column(name="conversation_id", nullable=false) private UUID conversationId;
    @Column(nullable=false) private int revision;
    @Column(name="event_at", nullable=false) private Instant eventAt;
    @Column(name="send_at", nullable=false) private Instant sendAt;
    @Column(nullable=false,length=80) private String timezone;
    @Column(name="utc_offset",nullable=false,length=10) private String utcOffset;
    @Column(name="ambiguous_time",nullable=false) private boolean ambiguousTime;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) private OccurrenceState state = OccurrenceState.PENDING;
    @Column(name="message_id") private UUID messageId;
    @Column(name="sent_at") private Instant sentAt;
    @Column(length=200) private String reason;
}
