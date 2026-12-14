package com.example.remoteapp.ai;

import com.example.remoteapp.chat.ChatService;
import com.example.remoteapp.chat.dto.MessageResponse;
import com.example.remoteapp.file.FileService;
import com.example.remoteapp.file.dto.FileResponse;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectResponse;
import com.example.remoteapp.task.TaskService;
import com.example.remoteapp.task.dto.TaskResponse;
import com.example.remoteapp.user.UserService;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gom dữ liệu dự án/chat/tài liệu cho harness AI.
 *
 * <p>Chỉ gọi public service của module khác; không đọc repository trực tiếp.</p>
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Component
public class AiContextBuilder {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final ProjectService projectService;
    private final TaskService taskService;
    private final FileService fileService;
    private final ChatService chatService;
    private final UserService userService;
    private final AiProperties properties;
    private final ZoneId zone;

    public AiContextBuilder(ProjectService projectService, TaskService taskService,
                            FileService fileService, ChatService chatService,
                            UserService userService, AiProperties properties,
                            @Value("${app.timezone:Asia/Ho_Chi_Minh}") String timezone) {
        this.projectService = projectService;
        this.taskService = taskService;
        this.fileService = fileService;
        this.chatService = chatService;
        this.userService = userService;
        this.properties = properties;
        this.zone = ZoneId.of(timezone);
    }

    /**
     * Build context cho một câu hỏi.
     *
     * @param conversationId  hội thoại nhóm
     * @param projectId       dự án
     * @param actorId         người hỏi
     * @param question        câu hỏi đã bỏ tag
     * @param excludeMessageId tin đang hỏi (không lặp lại trong lịch sử)
     * @return context
     */
    public AiChatContext build(UUID conversationId, UUID projectId, UUID actorId,
                               String question, UUID excludeMessageId) {
        ProjectResponse project = projectService.get(projectId, actorId);
        String actorName = userService.namesByIds(Set.of(actorId)).getOrDefault(actorId, "Thành viên");
        List<TaskResponse> tasks = taskService.list(projectId, actorId);
        List<FileResponse> documents = fileService.listChatDocuments(conversationId, actorId,
                properties.getDocumentLimit());
        Instant now = Instant.now();
        List<MessageResponse> messages = chatService.recentMessages(conversationId, actorId,
                now.minus(Duration.ofDays(properties.getHistoryDays())), properties.getHistoryLimit());

        String taskBlock = truncate(formatTasks(tasks), 8_000);
        String documentBlock = truncate(formatDocuments(documents), 4_000);
        String chatBlock = truncate(formatMessages(messages, excludeMessageId), 12_000);
        Map<UUID, FileResponse> documentsById = documents.stream().collect(Collectors.toMap(
                FileResponse::id, item -> item, (left, right) -> left, LinkedHashMap::new));

        return new AiChatContext(conversationId, projectId, actorId, project.name(),
                project.description(), project.aiPrompt(), actorName, project.role(),
                taskBlock, documentBlock, chatBlock, question, now, zone.getId(), documentsById);
    }

    private String formatTasks(List<TaskResponse> tasks) {
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (TaskResponse task : tasks) {
            if (count++ >= 80) break;
            String assignees = task.assignees().stream()
                    .map(TaskResponse.AssigneeResponse::fullName)
                    .collect(Collectors.joining(", "));
            long done = task.subtasks().stream().filter(TaskResponse.SubtaskResponse::done).count();
            builder.append("- ").append(task.title())
                    .append(" | trạng thái: ").append(statusLabel(task.status()))
                    .append(" | ưu tiên: ").append(priorityLabel(task.priority()))
                    .append(" | hạn: ").append(task.deadline() == null ? "-"
                            : DATE_TIME.format(task.deadline().atZone(zone)))
                    .append(" | người: ").append(assignees.isBlank() ? "-" : assignees)
                    .append(" | việc con: ").append(done).append('/').append(task.subtasks().size())
                    .append(" | mô tả: ").append(truncate(task.description(), 300))
                    .append('\n');
        }
        return builder.isEmpty() ? "(chưa có công việc)" : builder.toString();
    }

    private String formatDocuments(List<FileResponse> documents) {
        StringBuilder builder = new StringBuilder();
        for (FileResponse document : documents) {
            builder.append("- fileId=").append(document.id())
                    .append(" | tên: ").append(document.name())
                    .append(" | loại: ").append(document.mimeType())
                    .append(" | size: ").append(document.size())
                    .append(" | messageId: ").append(document.messageId())
                    .append('\n');
        }
        return builder.isEmpty() ? "(chưa có tài liệu trong chat)" : builder.toString();
    }

    private String formatMessages(List<MessageResponse> messages, UUID excludeMessageId) {
        StringBuilder builder = new StringBuilder();
        for (MessageResponse message : messages) {
            if (excludeMessageId != null && excludeMessageId.equals(message.id())) continue;
            builder.append('[').append(TIME.format(message.createdAt().atZone(zone))).append("] ")
                    .append(message.senderName().isBlank() ? "Ai đó" : message.senderName())
                    .append(": ").append(truncate(message.content(), 800));
            if (message.attachments() != null && !message.attachments().isEmpty()) {
                builder.append(" [tệp: ")
                        .append(message.attachments().stream().map(FileResponse::name)
                                .collect(Collectors.joining(", ")))
                        .append(']');
            }
            builder.append('\n');
        }
        return builder.isEmpty() ? "(chưa có tin nhắn trong 7 ngày gần nhất)" : builder.toString();
    }

    private String statusLabel(String value) {
        if (value == null) return "-";
        return switch (value) {
            case "TODO" -> "Cần làm";
            case "DOING" -> "Đang làm";
            case "REVIEW" -> "Chờ nghiệm thu";
            case "DONE" -> "Đã nghiệm thu";
            default -> value;
        };
    }

    private String priorityLabel(String value) {
        if (value == null) return "-";
        return switch (value) {
            case "LOW" -> "Thấp";
            case "MEDIUM" -> "Trung bình";
            case "HIGH" -> "Cao";
            case "URGENT" -> "Khẩn cấp";
            default -> value;
        };
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
