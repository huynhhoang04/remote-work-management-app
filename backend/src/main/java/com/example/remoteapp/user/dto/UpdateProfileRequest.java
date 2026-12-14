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
        @Size(max = 100, message = "Họ tên tối đa 100 ký tự") String fullName,
        @Size(max = 500, message = "Đường dẫn avatar tối đa 500 ký tự") String avatarUrl,
        @Size(max = 40, message = "Ảnh nền hồ sơ tối đa 40 ký tự") String coverKey,
        @Size(max = 500, message = "Giới thiệu tối đa 500 ký tự") String aboutMe,
        @Size(max = 100, message = "Trạng thái tối đa 100 ký tự") String customStatus,
        Instant statusExpiresAt,
        @JsonIgnore Set<String> providedFields) {
}
