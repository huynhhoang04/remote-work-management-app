package com.example.remoteapp.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectResponse;
import com.example.remoteapp.task.TaskService;
import com.example.remoteapp.task.dto.TaskResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AiSubtaskServiceTest {

    @Mock private AiClient aiClient;
    @Mock private TaskService taskService;
    @Mock private ProjectService projectService;

    private AiProperties properties;
    private AiSubtaskService service;
    private UUID taskId;
    private UUID projectId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        taskId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        properties = new AiProperties();
        properties.setApiKey("test-key");
        properties.setModel("test-model");
        service = new AiSubtaskService(aiClient, properties, taskService, projectService,
                new ObjectMapper());
        lenient().when(projectService.get(projectId, actorId)).thenReturn(project());
        lenient().when(taskService.requireWritable(taskId, actorId)).thenReturn(null);
        lenient().when(taskService.addSubtasks(eq(taskId), eq(actorId), anyList()))
                .thenAnswer(invocation -> {
                    List<String> titles = invocation.getArgument(2);
                    return task("Mô tả", titles.stream()
                            .map(title -> new TaskResponse.SubtaskResponse(UUID.randomUUID(), title, false, 0))
                            .toList());
                });
    }

    @Test
    void createsParsedAndDeduplicatedSubtasks() {
        when(taskService.get(taskId, actorId)).thenReturn(task("Mô tả", List.of()));
        when(aiClient.chat(anyList(), anyList())).thenReturn(new AiCompletion(
                "{\"subtasks\":[\"A\",\"B\",\"A\",\"  \"]}", List.of()));

        TaskResponse result = service.generate(taskId, actorId);

        assertThat(result.subtasks()).extracting(TaskResponse.SubtaskResponse::title)
                .containsExactly("A", "B");
        verify(taskService).addSubtasks(taskId, actorId, List.of("A", "B"));
    }

    @Test
    void rejectsTaskWithoutDescription() {
        when(taskService.get(taskId, actorId)).thenReturn(task("  ", List.of()));

        assertThatThrownBy(() -> service.generate(taskId, actorId))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.VALIDATION_ERROR));
        verifyNoInteractions(aiClient);
    }

    @Test
    void reportsAiFailure() {
        when(taskService.get(taskId, actorId)).thenReturn(task("Mô tả", List.of()));
        when(aiClient.chat(anyList(), anyList())).thenThrow(new AiException("down"));

        assertThatThrownBy(() -> service.generate(taskId, actorId))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.AI_FAILED));
    }

    @Test
    void skipsExistingSubtaskTitles() {
        when(taskService.get(taskId, actorId)).thenReturn(task("Mô tả",
                List.of(new TaskResponse.SubtaskResponse(UUID.randomUUID(), "A", false, 0))));
        when(aiClient.chat(anyList(), anyList())).thenReturn(new AiCompletion(
                "{\"subtasks\":[\"A\",\"B\"]}", List.of()));

        service.generate(taskId, actorId);

        verify(taskService).addSubtasks(taskId, actorId, List.of("B"));
    }

    private TaskResponse task(String description, List<TaskResponse.SubtaskResponse> subtasks) {
        return new TaskResponse(taskId, projectId, null, "Thiết kế", description, "TODO", "MEDIUM",
                null, null, 0, actorId, null, 0, List.of(), List.of(), subtasks, List.of(), 0,
                Instant.now(), Instant.now(), null);
    }

    private ProjectResponse project() {
        return new ProjectResponse(projectId, "Dự án", "Mô tả", actorId, "OWNER",
                "project-1", "cover-1", null, null, "Trả lời ngắn", Instant.now());
    }
}
