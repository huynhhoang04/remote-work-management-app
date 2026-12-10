package com.example.remoteapp.user.dto;
import jakarta.validation.constraints.NotNull;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
public record NotificationPreferenceDto(@NotNull(message = "Thiếu lựa chọn thông báo") Boolean pushEnabled) { }
