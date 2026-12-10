package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.common.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** REST lịch bot trong kênh dự án, luôn truyền actor tường minh xuống service.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
@RestController
@RequestMapping("/api/v1/conversations/{channelId}/reminders")
public class ChatReminderController {
    private final ChatReminderService service;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ChatReminderController(ChatReminderService service) { this.service = service; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @GetMapping
    public List<ReminderResponse> list(@PathVariable UUID channelId) { return service.list(channelId, SecurityUtils.currentUserId()); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @PostMapping("/preview")
    public ReminderCalculator.Preview preview(@PathVariable UUID channelId, @Valid @RequestBody ReminderRequest request) {
        return service.preview(channelId, SecurityUtils.currentUserId(), request);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @PostMapping
    public ResponseEntity<ReminderResponse> create(@PathVariable UUID channelId, @Valid @RequestBody ReminderRequest request) {
        return ResponseEntity.status(201).body(service.create(channelId, SecurityUtils.currentUserId(), request));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @PatchMapping("/{ruleId}")
    public ReminderResponse update(@PathVariable UUID channelId, @PathVariable UUID ruleId, @Valid @RequestBody ReminderRequest request) {
        return service.update(channelId, ruleId, SecurityUtils.currentUserId(), request);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @PatchMapping("/{ruleId}/state")
    public ReminderResponse state(@PathVariable UUID channelId, @PathVariable UUID ruleId, @Valid @RequestBody StateRequest request) {
        return service.changeState(channelId, ruleId, SecurityUtils.currentUserId(), request.state(), request.version());
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @GetMapping("/{ruleId}/occurrences")
    public Page<OccurrenceResponse> history(@PathVariable UUID channelId, @PathVariable UUID ruleId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new AppException(ErrorCode.VALIDATION_ERROR, "Phân trang không hợp lệ");
        return service.history(channelId, ruleId, SecurityUtils.currentUserId(), PageRequest.of(page, size));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public record StateRequest(@NotBlank String state, @NotNull Long version) { }
}
