package com.example.remoteapp.schedule;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository cho {@link ScheduleEvent}.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
 */
public interface ScheduleEventRepository extends JpaRepository<ScheduleEvent, UUID> {

    /**
     * Sự kiện của một người trong khoảng thời gian.
     *
     * @param userId người dùng
     * @param from   từ thời điểm
     * @param to     đến thời điểm
     * @return danh sách sự kiện theo thời gian bắt đầu
     * @reference docs/plan-backend/02-danh-sach-api.md §6
     */
    @Query("select e from ScheduleEvent e where e.userId = :userId and e.startTime < :to and e.endTime > :from order by e.startTime")
    List<ScheduleEvent> findOverlapping(@Param("userId") UUID userId, @Param("from") Instant from, @Param("to") Instant to);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    @Query("select e from ScheduleEvent e where e.userId in :userIds and e.blocksAssignment = true "
            + "and e.startTime < :to and e.endTime > :from order by e.startTime")
    List<ScheduleEvent> findBusyOverlapping(@Param("userIds") List<UUID> userIds,
            @Param("from") Instant from, @Param("to") Instant to);

    /**
     * Tìm sự kiện thuộc đúng chủ sở hữu.
     *
     * @param id     id sự kiện
     * @param userId chủ sở hữu
     * @return sự kiện nếu khớp
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
     */
    Optional<ScheduleEvent> findByIdAndUserId(UUID id, UUID userId);
}
