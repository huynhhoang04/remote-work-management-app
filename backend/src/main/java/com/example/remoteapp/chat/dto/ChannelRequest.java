package com.example.remoteapp.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Tên kênh chat dự án và version khi sửa.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
 */
public record ChannelRequest(@NotBlank @Size(max = 80) String name, Long version) {
}
