package com.example.remoteapp.project.dto;
import jakarta.validation.constraints.*;
import java.util.UUID;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
public record EmailInviteRequest(@NotBlank @Email @Size(max=255) String email,@NotNull UUID clientRequestId) {
    /** Chuẩn hóa trước validation, service vẫn kiểm lại input nội bộ.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public EmailInviteRequest { if(email!=null) email=email.trim().toLowerCase(java.util.Locale.ROOT); }
}
