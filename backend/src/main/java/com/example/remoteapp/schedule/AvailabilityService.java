package com.example.remoteapp.schedule;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectMemberResponse;
import com.example.remoteapp.schedule.dto.AvailabilityRequest;
import com.example.remoteapp.schedule.dto.AvailabilityResponse;
import com.example.remoteapp.schedule.dto.AvailabilityResponse.BusyInterval;
import com.example.remoteapp.schedule.dto.AvailabilityResponse.MemberBusy;
import com.example.remoteapp.task.TaskService;
import com.example.remoteapp.task.dto.TaskCalendarItem;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chia sẻ free/busy có giới hạn theo dự án cho thao tác giao việc.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
 */
@Service
public class AvailabilityService {
    private final ScheduleEventRepository events;
    private final ProjectPermissionService permissions;
    private final ProjectService projects;
    private final TaskService tasks;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    public AvailabilityService(ScheduleEventRepository events, ProjectPermissionService permissions,
                               ProjectService projects, TaskService tasks) {
        this.events = events;
        this.permissions = permissions;
        this.projects = projects;
        this.tasks = tasks;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    @Transactional(readOnly = true)
    public AvailabilityResponse check(UUID projectId, UUID actorId, AvailabilityRequest request) {
        permissions.requireRole(projectId, actorId, ProjectRole.MEMBER);
        if (request.from() == null || request.to() == null || !request.from().isBefore(request.to())
                || Duration.between(request.from(), request.to()).compareTo(Duration.ofDays(93)) > 0) {
            throw new AppException(ErrorCode.AVAILABILITY_RANGE_INVALID, "Khoảng kiểm tra phải từ 1 đến 93 ngày");
        }
        if (request.userIds() == null || request.userIds().isEmpty() || request.userIds().size() > 50
                || request.userIds().stream().anyMatch(java.util.Objects::isNull)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Chọn từ 1 đến 50 thành viên");
        }
        Set<UUID> allowed = projects.listMembers(projectId, actorId).stream()
                .map(ProjectMemberResponse::userId).collect(Collectors.toSet());
        List<UUID> users = new ArrayList<>(new LinkedHashSet<>(request.userIds()));
        if (!allowed.containsAll(users)) {
            throw new AppException(ErrorCode.TASK_ASSIGNEE_INVALID, "Thành viên cần kiểm tra phải thuộc dự án");
        }
        Map<UUID, List<BusyInterval>> byUser = events.findBusyOverlapping(users, request.from(), request.to())
                .stream().collect(Collectors.groupingBy(
                        ScheduleEvent::getUserId,
                        Collectors.mapping(event -> new BusyInterval(event.getStartTime(), event.getEndTime()),
                                Collectors.toList())));
        for (TaskCalendarItem task : tasks.calendarItems(users, request.from(), request.to(), true)) {
            for (UUID userId : task.assigneeIds()) {
                if (!users.contains(userId)) continue;
                byUser.computeIfAbsent(userId, ignored -> new ArrayList<>())
                        .add(new BusyInterval(task.startTime(), task.endTime()));
            }
        }
        List<MemberBusy> results = users.stream()
                .map(userId -> new MemberBusy(userId, mergeIntervals(byUser.getOrDefault(userId, List.of()))))
                .toList();
        return new AvailabilityResponse(Instant.now(), results);
    }

    private List<BusyInterval> mergeIntervals(List<BusyInterval> intervals) {
        List<BusyInterval> result = new ArrayList<>();
        for (BusyInterval interval : intervals.stream()
                .sorted(java.util.Comparator.comparing(BusyInterval::startTime))
                .toList()) {
            if (result.isEmpty() || interval.startTime().isAfter(result.getLast().endTime())) {
                result.add(interval);
            } else {
                BusyInterval previous = result.getLast();
                Instant end = interval.endTime().isAfter(previous.endTime()) ? interval.endTime() : previous.endTime();
                result.set(result.size() - 1, new BusyInterval(previous.startTime(), end));
            }
        }
        return result;
    }
}
