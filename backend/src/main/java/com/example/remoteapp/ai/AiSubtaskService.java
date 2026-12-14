package com.example.remoteapp.ai;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectResponse;
import com.example.remoteapp.task.TaskService;
import com.example.remoteapp.task.dto.TaskResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Sinh việc con từ mô tả công việc bằng AI.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Service
public class AiSubtaskService {

    private final AiClient aiClient;
    private final AiProperties properties;
    private final TaskService taskService;
    private final ProjectService projectService;
    private final ObjectMapper objectMapper;

    public AiSubtaskService(AiClient aiClient, AiProperties properties, TaskService taskService,
                            ProjectService projectService, ObjectMapper objectMapper) {
        this.aiClient = aiClient;
        this.properties = properties;
        this.taskService = taskService;
        this.projectService = projectService;
        this.objectMapper = objectMapper;
    }

    /**
     * Gọi AI sinh và tạo việc con.
     *
     * @param taskId  task cha
     * @param actorId người yêu cầu
     * @return task sau khi thêm việc con
     */
    public TaskResponse generate(UUID taskId, UUID actorId) {
        TaskResponse task = taskService.get(taskId, actorId);
        if (task.parentTaskId() != null) {
            throw new AppException(ErrorCode.TASK_PARENT_INVALID,
                    "Chỉ dùng AI cho công việc cha, không dùng cho việc con");
        }
        if (task.description() == null || task.description().isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Cần mô tả công việc trước khi dùng AI gợi ý việc con");
        }
        taskService.requireWritable(taskId, actorId);
        if (!properties.isConfigured()) {
            throw new AppException(ErrorCode.AI_UNAVAILABLE,
                    "Trợ lý AI chưa được cấu hình");
        }
        ProjectResponse project = projectService.get(task.projectId(), actorId);
        List<AiMessage> messages = new ArrayList<>();
        messages.add(AiMessage.system(AiPrompts.SUBTASK_SYSTEM));
        if (project.aiPrompt() != null && !project.aiPrompt().isBlank()) {
            messages.add(AiMessage.system("QUY TẮC RIÊNG CỦA DỰ ÁN:\n" + project.aiPrompt()));
        }
        String existing = task.subtasks().stream().map(TaskResponse.SubtaskResponse::title)
                .reduce((left, right) -> left + "; " + right).orElse("(chưa có)");
        messages.add(AiMessage.user("""
                Tiêu đề công việc: %s
                Mô tả: %s
                Việc con hiện có: %s

                Hãy tạo danh sách việc con theo đúng JSON system prompt.
                """.formatted(task.title(), truncate(task.description(), 4_000), existing)));

        AiCompletion completion;
        try {
            completion = aiClient.chat(messages, List.of());
        } catch (AiException exception) {
            throw new AppException(ErrorCode.AI_FAILED,
                    "Trợ lý AI tạm thời không phản hồi: " + exception.getMessage());
        }
        List<String> titles = parseTitles(completion.content(), task.subtasks());
        if (titles.isEmpty()) {
            throw new AppException(ErrorCode.AI_FAILED,
                    "Trợ lý AI không tạo được việc con phù hợp");
        }
        return taskService.addSubtasks(taskId, actorId, titles);
    }

    private List<String> parseTitles(String content, List<TaskResponse.SubtaskResponse> existing) {
        List<String> raw = new ArrayList<>();
        if (content != null) {
            String cleaned = content.trim();
            if (cleaned.startsWith("```")) {
                int firstNewline = cleaned.indexOf('\n');
                if (firstNewline >= 0) cleaned = cleaned.substring(firstNewline + 1);
                if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
                cleaned = cleaned.trim();
            }
            int start = cleaned.indexOf('{');
            int end = cleaned.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try {
                    JsonNode root = objectMapper.readTree(cleaned.substring(start, end + 1));
                    for (JsonNode item : root.path("subtasks")) {
                        raw.add(item.asText(""));
                    }
                } catch (Exception ignored) {
                    raw.addAll(List.of(cleaned.split("\\R")));
                }
            } else {
                raw.addAll(List.of(cleaned.split("\\R")));
            }
        }
        Set<String> existingTitles = new LinkedHashSet<>();
        existing.forEach(item -> existingTitles.add(item.title().trim().toLowerCase(java.util.Locale.ROOT)));
        Set<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        for (String item : raw) {
            String title = item == null ? "" : item.trim()
                    .replaceFirst("^\\s*(?:[-*•]|\\d+[.)])\\s*", "").trim();
            if (title.isBlank()) continue;
            if (title.length() > 200) title = title.substring(0, 200);
            String key = title.toLowerCase(java.util.Locale.ROOT);
            if (existingTitles.contains(key) || !seen.add(key)) continue;
            result.add(title);
            if (result.size() >= 8) break;
        }
        return result;
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
