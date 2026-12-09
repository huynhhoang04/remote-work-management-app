package com.example.remoteapp.chat;

import java.util.Optional;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository cho {@link Conversation}.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
 */
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    /**
     * Kênh GROUP mặc định còn hoạt động của dự án.
     *
     * @param projectId dự án
     * @param type      loại hội thoại
     * @return hội thoại nếu đã tạo
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    @Query("select c from Conversation c where c.projectId = :projectId and c.type = :type "
            + "and c.defaultChannel = true and c.deletedAt is null")
    Optional<Conversation> findByProjectIdAndType(@Param("projectId") UUID projectId, @Param("type") ConversationType type);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    List<Conversation> findByProjectIdAndTypeAndDeletedAtIsNullOrderByCreatedAtAsc(UUID projectId, ConversationType type);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    boolean existsByProjectIdAndNameIgnoreCaseAndDeletedAtIsNull(UUID projectId, String name);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Conversation> findByIdAndDeletedAtIsNull(UUID id);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Modifying
    @Query(value = """
            insert into conversations(id, project_id, type, name, is_default)
            values (:id, :projectId, 'GROUP', 'chung', true)
            on conflict (project_id) where type = 'GROUP' and is_default and deleted_at is null do nothing
            """, nativeQuery = true)
    void initializeDefault(@Param("id") UUID id, @Param("projectId") UUID projectId);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Modifying
    @Query(value = "insert into conversations(id, type, direct_key) values (:id, 'DIRECT', :key) on conflict (direct_key) do nothing", nativeQuery = true)
    void initializeDirect(@Param("id") UUID id, @Param("key") String key);

    /**
     * Hội thoại 1-1 theo khoá cặp user.
     *
     * @param directKey khoá đã sắp xếp
     * @return hội thoại nếu tồn tại
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    Optional<Conversation> findByDirectKey(String directKey);
}
