package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.audit.AuditAction;
import com.example.remoteapp.audit.AuditService;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản trị lịch bot theo quyền kênh, khóa rule trước khi sửa occurrence.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
@Service
public class ChatReminderService {
    private final ChatReminderRuleRepository rules;
    private final ChatReminderOccurrenceRepository occurrences;
    private final ChatReminderDeliveryRepository deliveries;
    private final ConversationAccessService access;
    private final ProjectPermissionService permissions;
    private final ReminderCalculator calculator;
    private final AuditService audit;
    private final ObjectMapper json;
    private final org.springframework.messaging.simp.SimpMessagingTemplate messaging;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    public ChatReminderService(ChatReminderRuleRepository rules, ChatReminderOccurrenceRepository occurrences,
            ChatReminderDeliveryRepository deliveries, ConversationAccessService access, ProjectPermissionService permissions,
            ReminderCalculator calculator, AuditService audit, ObjectMapper json, org.springframework.messaging.simp.SimpMessagingTemplate messaging) {
        this.rules = rules; this.occurrences = occurrences; this.deliveries = deliveries;
        this.access = access; this.permissions = permissions; this.calculator = calculator; this.audit = audit; this.json = json; this.messaging = messaging;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(readOnly=true)
    public List<ReminderResponse> list(UUID channelId, UUID actorId) {
        requireChannel(channelId, actorId, ProjectRole.VIEWER);
        return rules.findByConversationIdOrderByCreatedAtDesc(channelId).stream().map(this::response).toList();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(readOnly=true)
    public ReminderCalculator.Preview preview(UUID channelId, UUID actorId, ReminderRequest request) {
        requireChannel(channelId, actorId, ProjectRole.ADMIN);
        return calculator.calculate(request.spec());
    }

    /** Receipt create kiểm trước điều kiện tương lai, retry sau giờ gửi vẫn trả rule cũ.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional
    public ReminderResponse create(UUID channelId, UUID actorId, ReminderRequest request) {
        UUID projectId = access.requireChannelForUpdate(channelId, actorId, ProjectRole.ADMIN);
        if (request.clientRequestId() == null) throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Thiếu mã yêu cầu tạo lịch");
        ReminderSpec spec = calculator.normalize(request.spec());
        RuleState requestedState = requestState(request.state());
        String hash = hash(spec, requestedState);
        ChatReminderRule existing = rules.findByConversationIdAndCreatedByAndClientRequestId(channelId, actorId, request.clientRequestId()).orElse(null);
        if (existing != null) {
            if (!hash.equals(existing.getRequestHash()) || existing.getState() != requestedState)
                throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Mã tạo lịch đã dùng cho nội dung khác");
            return response(existing);
        }
        var preview = calculator.calculate(spec);
        ChatReminderRule rule = new ChatReminderRule();
        rule.setConversationId(channelId); rule.setProjectId(projectId); rule.setCreatedBy(actorId); rule.setUpdatedBy(actorId);
        rule.setSpec(spec); rule.setClientRequestId(request.clientRequestId()); rule.setRequestHash(hash);
        rule.setState(requestedState);
        rules.saveAndFlush(rule);
        generate(rule, preview);
        audit.record(actorId, projectId, AuditAction.CHAT_REMINDER_CREATED, "CHAT_REMINDER", rule.getId(), "channelId=" + channelId);
        ReminderResponse result = response(rule);
        changed(rule.getConversationId(), result);
        return result;
    }

    /** Thay revision tương lai, giữ nguyên message và occurrence đã xử lý.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional
    public ReminderResponse update(UUID channelId, UUID ruleId, UUID actorId, ReminderRequest request) {
        requireChannel(channelId, actorId, ProjectRole.ADMIN);
        ChatReminderRule rule = locked(channelId, ruleId, request.version());
        if (rule.getState() == RuleState.CANCELLED) throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Lịch đã hủy, hãy tạo lịch mới");
        var preview = calculator.calculate(request.spec());
        occurrences.cancelPending(ruleId, "Đã thay quy tắc");
        rule.setRevision(rule.getRevision() + 1); rule.setSpec(preview.spec()); rule.setUpdatedBy(actorId);
        if (rule.getState() == RuleState.COMPLETED) rule.setState(RuleState.ACTIVE);
        if (request.state() != null) rule.setState(requestState(request.state()));
        rules.saveAndFlush(rule);
        generate(rule, preview);
        audit.record(actorId, rule.getProjectId(), AuditAction.CHAT_REMINDER_UPDATED, "CHAT_REMINDER", ruleId, "revision=" + rule.getRevision());
        ReminderResponse result = response(rule);
        changed(rule.getConversationId(), result);
        return result;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional
    public ReminderResponse changeState(UUID channelId, UUID ruleId, UUID actorId, String state, Long version) {
        requireChannel(channelId, actorId, ProjectRole.ADMIN);
        ChatReminderRule rule = locked(channelId, ruleId, version);
        RuleState next;
        try { next = RuleState.valueOf(state); } catch (IllegalArgumentException | NullPointerException error) { throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Trạng thái lịch không hợp lệ"); }
        if (next == RuleState.COMPLETED || (rule.getState() == RuleState.CANCELLED && next != RuleState.CANCELLED)
                || (rule.getState() == RuleState.COMPLETED && next != RuleState.CANCELLED)) throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Lịch đã kết thúc, hãy tạo hoặc sửa lịch tương lai");
        if (next == RuleState.CANCELLED) occurrences.cancelPending(ruleId, "Đã hủy lịch");
        rule.setState(next); rule.setUpdatedBy(actorId); rules.saveAndFlush(rule);
        audit.record(actorId, rule.getProjectId(), AuditAction.CHAT_REMINDER_STATE_CHANGED, "CHAT_REMINDER", ruleId, "state=" + state);
        ReminderResponse result = response(rule);
        changed(rule.getConversationId(), result);
        return result;
    }

    /** Lịch sử occurrence có phân trang; trạng thái giao theo user chỉ ADMIN+ được xem.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
    @Transactional(readOnly=true)
    public Page<OccurrenceResponse> history(UUID channelId, UUID ruleId, UUID actorId, Pageable pageable) {
        requireChannel(channelId, actorId, ProjectRole.ADMIN);
        rules.findById(ruleId).filter(rule -> rule.getConversationId().equals(channelId))
                .orElseThrow(() -> new AppException(ErrorCode.CHAT_REMINDER_NOT_FOUND, "Không tìm thấy lịch trong kênh"));
        return occurrences.findByRuleIdOrderByEventAtDesc(ruleId, pageable).map(item -> new OccurrenceResponse(
                item.getId(), item.getRevision(), item.getEventAt(), item.getSendAt(), item.getTimezone(), item.getUtcOffset(), item.isAmbiguousTime(), item.getState().name(), item.getMessageId(), item.getSentAt(), item.getReason(),
                deliveries.findByOccurrenceId(item.getId()).stream().map(delivery -> new OccurrenceResponse.DeliveryResponse(delivery.getUserId(), delivery.getState().name(), delivery.getWsState().name(), delivery.getPushState().name(), delivery.getAttempts(), delivery.getLastError())).toList()));
    }

    private void changed(UUID channelId, ReminderResponse response) {
        var event = java.util.Map.of("eventType", "REMINDER_CHANGED", "conversationId", channelId, "resourceId", response.id(), "payload", response, "occurredAt", java.time.Instant.now());
        Runnable dispatch = () -> {
            try { messaging.convertAndSend("/topic/conversations." + channelId + ".events", event); }
            catch (RuntimeException ignored) { /* REST/notification lưu DB là nguồn phục hồi khi reconnect. */ }
        };
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md */
                @Override public void afterCommit() { dispatch.run(); }
            });
        } else dispatch.run();
    }

    private RuleState requestState(String value) {
        if (value == null || value.isBlank()) return RuleState.ACTIVE;
        try {
            RuleState state = RuleState.valueOf(value);
            if (state == RuleState.ACTIVE || state == RuleState.PAUSED) return state;
        } catch (IllegalArgumentException ignored) {
            // Rơi xuống lỗi nghiệp vụ chuẩn.
        }
        throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Trạng thái mới phải là Hoạt động hoặc Tạm dừng");
    }

    private UUID requireChannel(UUID channelId, UUID actorId, ProjectRole role) {
        access.requireReadable(channelId, actorId);
        UUID projectId = access.activeChannelProject(channelId);
        permissions.requireRole(projectId, actorId, role);
        return projectId;
    }
    private ChatReminderRule locked(UUID channelId, UUID ruleId, Long version) {
        ChatReminderRule rule = rules.lock(ruleId).filter(item -> item.getConversationId().equals(channelId))
                .orElseThrow(() -> new AppException(ErrorCode.CHAT_REMINDER_NOT_FOUND, "Không tìm thấy lịch trong kênh"));
        if (version == null || version != rule.getVersion()) throw new AppException(ErrorCode.RESOURCE_VERSION_CONFLICT, "Lịch vừa thay đổi, vui lòng tải lại");
        return rule;
    }
    private void generate(ChatReminderRule rule, ReminderCalculator.Preview preview) {
        for (var slot : preview.occurrences()) {
            ChatReminderOccurrence item = new ChatReminderOccurrence();
            item.setRuleId(rule.getId()); item.setConversationId(rule.getConversationId()); item.setRevision(rule.getRevision());
            item.setEventAt(slot.eventAt()); item.setSendAt(slot.sendAt()); item.setTimezone(rule.getSpec().timezone()); item.setUtcOffset(slot.offset()); item.setAmbiguousTime(slot.ambiguousTime()); occurrences.save(item);
        }
        occurrences.flush();
    }
    private ReminderResponse response(ChatReminderRule rule) {
        return new ReminderResponse(rule.getId(), rule.getConversationId(), rule.getSpec(), rule.getState().name(), rule.getRevision(), rule.getVersion(),
                occurrences.countByRuleIdAndState(rule.getId(), OccurrenceState.PENDING), occurrences.countByRuleIdAndState(rule.getId(), OccurrenceState.SENT),
                occurrences.countByRuleIdAndState(rule.getId(), OccurrenceState.SKIPPED), occurrences.countByRuleIdAndState(rule.getId(), OccurrenceState.CANCELLED),
                occurrences.findFirstByRuleIdAndStateOrderBySendAtAsc(rule.getId(), OccurrenceState.PENDING).map(ChatReminderOccurrence::getSendAt).orElse(null), rule.getCreatedAt());
    }
    private String hash(ReminderSpec spec, RuleState state) {
        try {
            var value = json.createObjectNode().putPOJO("spec", spec).put("state", state.name());
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(value)));
        }
        catch (NoSuchAlgorithmException | JsonProcessingException error) { throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Không xử lý được quy tắc lịch"); }
    }
}
