package com.example.remoteapp.project.dto;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
public record ResendInviteRequest(@NotNull(message="Thiếu mã yêu cầu") UUID clientRequestId) { }
