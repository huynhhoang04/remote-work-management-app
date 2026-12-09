package com.example.remoteapp.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Tên bảng và phiên bản khi đổi tên.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
public record BoardRequest(@NotBlank @Size(max = 100) String name, Long version) {
}
