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
@Entity @Table(name="chat_reminder_deliveries") @Getter @Setter
public class ChatReminderDelivery extends BaseEntity {
    @Column(name="occurrence_id", nullable=false) private UUID occurrenceId;
    @Column(name="user_id", nullable=false) private UUID userId;
    @Column(name="notification_id", nullable=false) private UUID notificationId;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) private DeliveryState state = DeliveryState.PENDING;
    @Enumerated(EnumType.STRING) @Column(name="ws_state", nullable=false, length=16) private DeliveryChannelState wsState = DeliveryChannelState.PENDING;
    @Enumerated(EnumType.STRING) @Column(name="push_state", nullable=false, length=16) private DeliveryChannelState pushState = DeliveryChannelState.PENDING;
    @Column(nullable=false) private int attempts;
    @Column(name="next_attempt_at", nullable=false) private Instant nextAttemptAt;
    @Column(name="lease_until") private Instant leaseUntil;
    @Column(name="lease_token") private UUID leaseToken;
    @Column(name="last_error", length=200) private String lastError;
}
