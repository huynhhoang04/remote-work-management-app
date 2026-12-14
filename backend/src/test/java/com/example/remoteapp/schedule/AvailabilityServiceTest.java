package com.example.remoteapp.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectMemberResponse;
import com.example.remoteapp.schedule.dto.AvailabilityRequest;
import com.example.remoteapp.task.TaskService;
import com.example.remoteapp.task.dto.TaskCalendarItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Quyền xem free/busy, giới hạn query và hợp nhất các khoảng bận.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
 */
@ExtendWith(MockitoExtension.class)
class AvailabilityServiceTest {
    @Mock private ScheduleEventRepository events;
    @Mock private ProjectPermissionService permissions;
    @Mock private ProjectService projects;
    @Mock private TaskService tasks;
    private AvailabilityService service;
    private final UUID actor = UUID.randomUUID();
    private final UUID project = UUID.randomUUID();
    private final Instant from = Instant.parse("2026-12-09T07:00:00Z");
    private final Instant to = Instant.parse("2026-12-09T12:00:00Z");

    @BeforeEach
    void setUp() {
        service = new AvailabilityService(events, permissions, projects, tasks);
    }

    private void givenMember() {
        when(projects.listMembers(project, actor)).thenReturn(List.of(
                new ProjectMemberResponse(actor, "Owner", "owner@example.com", null, "OWNER", from)));
    }

    private ScheduleEvent busy(Instant start, Instant end) {
        ScheduleEvent event = new ScheduleEvent();
        event.setUserId(actor);
        event.setTitle("Lịch riêng");
        event.setStartTime(start);
        event.setEndTime(end);
        return event;
    }

    @Test
    void mergesOverlappingAndAdjacentIntervals() {
        givenMember();
        when(events.findBusyOverlapping(List.of(actor), from, to)).thenReturn(List.of(
                busy(from, from.plusSeconds(3600)),
                busy(from.plusSeconds(1800), from.plusSeconds(7200)),
                busy(from.plusSeconds(7200), from.plusSeconds(10800))));
        var response = service.check(project, actor, new AvailabilityRequest(List.of(actor), from, to));
        assertThat(response.members()).hasSize(1);
        var intervals = response.members().getFirst().busyIntervals();
        assertThat(intervals).hasSize(1);
        assertThat(intervals.getFirst().startTime()).isEqualTo(from);
        assertThat(intervals.getFirst().endTime()).isEqualTo(from.plusSeconds(10800));
    }

    @Test
    void includesOnlyAssignedTasksInBusyTime() {
        UUID other = UUID.randomUUID();
        when(projects.listMembers(project, actor)).thenReturn(List.of(
                new ProjectMemberResponse(actor, "Owner", "owner@example.com", null, "OWNER", from),
                new ProjectMemberResponse(other, "Member", "member@example.com", null, "MEMBER", from)));
        when(events.findBusyOverlapping(List.of(actor, other), from, to)).thenReturn(List.of());
        when(tasks.calendarItems(List.of(actor, other), from, to, true)).thenReturn(List.of(
                new TaskCalendarItem(UUID.randomUUID(), project, "Do an", UUID.randomUUID(),
                        "Chung", "Task cua owner", from.plusSeconds(3600), from.plusSeconds(7200),
                        "TODO", List.of(actor))));
        var response = service.check(project, actor, new AvailabilityRequest(List.of(actor, other), from, to));
        assertThat(response.members().get(0).busyIntervals()).hasSize(1);
        assertThat(response.members().get(1).busyIntervals()).isEmpty();
    }

    @Test
    void rejectsTargetOutsideProjectBeforeReadingSchedule() {
        givenMember();
        assertThatThrownBy(() -> service.check(project, actor, new AvailabilityRequest(List.of(UUID.randomUUID()), from, to)))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.TASK_ASSIGNEE_INVALID));
        verify(events, never()).findBusyOverlapping(any(), any(), any());
    }

    @Test
    void rejectsViewerAndOversizedWindow() {
        assertThatThrownBy(() -> service.check(project, actor, new AvailabilityRequest(List.of(actor), from, from.plusSeconds(94L * 86400))))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.AVAILABILITY_RANGE_INVALID));
        doThrow(new AppException(ErrorCode.PROJECT_FORBIDDEN, "Thiếu quyền"))
                .when(permissions).requireRole(project, actor, ProjectRole.MEMBER);
        assertThatThrownBy(() -> service.check(project, actor, new AvailabilityRequest(List.of(actor), from, to)))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.PROJECT_FORBIDDEN));
    }
}
