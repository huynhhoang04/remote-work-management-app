package com.example.remoteapp.user;

import com.example.remoteapp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Lựa chọn push toàn tài khoản, tách khỏi quyền OS trên mỗi thiết bị.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
@Entity @Table(name = "notification_preferences") @Getter @Setter
public class NotificationPreference extends BaseEntity {
    @Column(name = "user_id", nullable = false, unique = true) private UUID userId;
    @Column(name = "push_enabled", nullable = false) private boolean pushEnabled = true;
}
