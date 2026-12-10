package com.example.remoteapp.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

/** PATCH phân biệt trường bỏ qua và null để xóa.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
@JsonDeserialize(using = ProfilePatchDeserializer.class)
public record UpdateProfileRequest(
        @Size(max = 100) String fullName,
        @Size(max = 500) String avatarUrl,
        @Size(max = 500) String aboutMe,
        @Size(max = 100) String customStatus,
        Instant statusExpiresAt,
        @JsonIgnore Set<String> providedFields) {
}
