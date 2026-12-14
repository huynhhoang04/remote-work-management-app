package com.example.remoteapp.ai;

import com.example.remoteapp.chat.ChatService;
import com.example.remoteapp.chat.dto.MessageResponse;
import com.example.remoteapp.chat.reminder.ChatReminderService;
import com.example.remoteapp.chat.reminder.ReminderRequest;
import com.example.remoteapp.chat.reminder.ReminderResponse;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.file.FileService;
import com.example.remoteapp.file.dto.DocumentContent;
import com.example.remoteapp.file.dto.FileResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Chạy tool do model yêu cầu, chỉ qua public service của module khác.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Component
public class AiToolExecutor {

    private final ChatService chatService;
    private final FileService fileService;
    private final ChatReminderService reminderService;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final ZoneId zone;

    public AiToolExecutor(ChatService chatService, FileService fileService,
                          ChatReminderService reminderService, AiProperties properties,
                          ObjectMapper objectMapper,
                          @Value("${app.timezone:Asia/Ho_Chi_Minh}") String timezone) {
        this.chatService = chatService;
        this.fileService = fileService;
        this.reminderService = reminderService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.zone = ZoneId.of(timezone);
    }

    /**
     * Chạy một tool call.
     *
     * @param name        tên tool
     * @param arguments   JSON tham số
     * @param context     context chat hiện tại
     * @param toolCallId  id tool call (dùng làm idempotency cho reminder)
     * @return JSON kết quả gửi lại model
     */
    public String execute(String name, String arguments, AiChatContext context, String toolCallId) {
        try {
            JsonNode args = objectMapper.readTree(arguments == null || arguments.isBlank() ? "{}" : arguments);
            return switch (name) {
                case "search_chat_messages" -> searchMessages(args, context);
                case "get_chat_document" -> getDocument(args, context);
                case "create_chat_reminder" -> createReminder(args, context, toolCallId);
                default -> error("unknown_tool", "Tool không hỗ trợ: " + name);
            };
        } catch (AppException exception) {
            return error(exception.getErrorCode().name(), exception.getMessage());
        } catch (Exception exception) {
            return error("tool_failed", exception.getMessage() == null ? "Không chạy được tool" : exception.getMessage());
        }
    }

    private String searchMessages(JsonNode args, AiChatContext context) throws Exception {
        Instant from = parseInstant(text(args, "from"), false);
        Instant to = parseInstant(text(args, "to"), true);
        String query = text(args, "query");
        int limit = args.path("limit").asInt(50);
        List<MessageResponse> messages = chatService.searchMessages(context.conversationId(),
                context.actorId(), from, to, query, limit);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MessageResponse message : messages) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("createdAt", message.createdAt().toString());
            row.put("sender", message.senderName());
            row.put("content", truncate(message.content(), 1_000));
            row.put("attachments", message.attachments() == null ? List.of()
                    : message.attachments().stream().map(FileResponse::name).toList());
            rows.add(row);
        }
        return objectMapper.writeValueAsString(rows);
    }

    private String getDocument(JsonNode args, AiChatContext context) throws Exception {
        String raw = text(args, "fileId");
        if (raw == null || raw.isBlank()) return error("file_id_required", "Thiếu fileId");
        UUID fileId = UUID.fromString(raw);
        DocumentContent content = fileService.extractText(context.conversationId(), fileId,
                context.actorId(), properties.getDocumentChars());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileId", content.id().toString());
        result.put("name", content.name());
        result.put("mimeType", content.mimeType());
        result.put("size", content.size());
        result.put("url", content.url());
        result.put("text", content.text());
        result.put("truncated", content.truncated());
        if (content.text() == null) {
            result.put("note", "Không hỗ trợ trích xuất nội dung loại tệp này; chỉ có metadata và link.");
        }
        return objectMapper.writeValueAsString(result);
    }

    private String createReminder(JsonNode args, AiChatContext context, String toolCallId) throws Exception {
        String title = text(args, "title");
        if (title == null || title.isBlank()) return error("title_required", "Thiếu tên sự kiện");
        String body = text(args, "body");
        String eventUrl = text(args, "eventUrl");
        if (eventUrl != null && !eventUrl.isBlank() && !eventUrl.startsWith("https://")) {
            return error("event_url_invalid", "Liên kết họp phải bắt đầu bằng https://");
        }
        String recurrence = text(args, "recurrenceType");
        recurrence = recurrence == null || recurrence.isBlank() ? "ONCE" : recurrence.toUpperCase();
        if (!recurrence.equals("ONCE") && !recurrence.equals("WEEKLY")) {
            return error("recurrence_invalid", "recurrenceType chỉ nhận ONCE hoặc WEEKLY");
        }
        String timezone = text(args, "timezone");
        if (timezone == null || timezone.isBlank()) timezone = context.timezone();
        String startText = text(args, "startDate");
        LocalDate startDate = startText == null || startText.isBlank()
                ? LocalDate.now(zone) : LocalDate.parse(startText);
        String timeText = text(args, "eventTime");
        if (timeText == null || timeText.isBlank()) return error("time_required", "Thiếu giờ sự kiện");
        LocalTime eventTime = LocalTime.parse(timeText);
        List<Integer> weekdays = new ArrayList<>();
        for (JsonNode day : args.path("weekdays")) {
            weekdays.add(day.asInt());
        }
        int weekCount = Math.min(Math.max(args.path("weekCount").asInt(1), 1), 52);
        int leadMinutes = Math.min(Math.max(args.path("leadMinutes").asInt(0), 0), 10_080);
        UUID clientRequestId = toolCallId == null || toolCallId.isBlank()
                ? UUID.randomUUID()
                : UUID.nameUUIDFromBytes((context.conversationId() + ":" + toolCallId)
                        .getBytes(StandardCharsets.UTF_8));
        ReminderRequest request = new ReminderRequest(truncate(title, 200), truncate(body, 3_000),
                eventUrl == null || eventUrl.isBlank() ? null : truncate(eventUrl, 2_000), timezone,
                recurrence, startDate, eventTime, weekdays, weekCount, leadMinutes, "ACTIVE",
                clientRequestId, null);
        ReminderResponse response = reminderService.create(context.conversationId(),
                context.actorId(), request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", true);
        result.put("reminderId", response.id().toString());
        result.put("state", response.state());
        result.put("nextSendAt", response.nextSendAt() == null ? null : response.nextSendAt().toString());
        result.put("total", response.pendingCount() + response.sentCount());
        return objectMapper.writeValueAsString(result);
    }

    private Instant parseInstant(String value, boolean endOfDay) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (RuntimeException ignored) {
            // thử các định dạng địa phương bên dưới
        }
        try {
            LocalDateTime local = LocalDateTime.parse(value);
            return local.atZone(zone).toInstant();
        } catch (RuntimeException ignored) {
            // thử date-only
        }
        LocalDate date = LocalDate.parse(value);
        return endOfDay
                ? date.plusDays(1).atStartOfDay(zone).toInstant()
                : date.atStartOfDay(zone).toInstant();
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private String error(String code, String message) {
        try {
            return objectMapper.writeValueAsString(Map.of("ok", false, "code", code,
                    "message", message == null ? "Lỗi" : message));
        } catch (Exception exception) {
            return "{\"ok\":false,\"code\":\"tool_failed\",\"message\":\"Lỗi tool\"}";
        }
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
