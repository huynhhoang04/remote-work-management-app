package com.example.remoteapp.user.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** Giữ thông tin presence của PATCH mà vẫn dùng DTO record có validation.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
public class ProfilePatchDeserializer extends StdDeserializer<UpdateProfileRequest> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public ProfilePatchDeserializer() { super(UpdateProfileRequest.class); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    @Override
    public UpdateProfileRequest deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.getCodec().readTree(parser);
        if (!node.isObject()) return context.reportInputMismatch(UpdateProfileRequest.class, "Hồ sơ cần là object");
        Set<String> fields = new HashSet<>();
        node.fieldNames().forEachRemaining(fields::add);
        String expires = value(node, "statusExpiresAt", context);
        Instant expiry = null;
        if (expires != null) {
            try { expiry = Instant.parse(expires); }
            catch (java.time.DateTimeException ex) { return context.reportInputMismatch(UpdateProfileRequest.class, "Hạn trạng thái không hợp lệ"); }
        }
        return new UpdateProfileRequest(value(node, "fullName", context), value(node, "avatarUrl", context),
            value(node, "coverKey", context), value(node, "aboutMe", context), value(node, "customStatus", context),
            expiry, Set.copyOf(fields));
    }
    private String value(JsonNode node, String field, DeserializationContext context) throws IOException {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isTextual()) return context.reportInputMismatch(UpdateProfileRequest.class, "Trường %s cần là chuỗi hoặc null", field);
        return value.textValue();
    }
}
