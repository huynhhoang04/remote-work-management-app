package com.example.remoteapp.chat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository cho {@link ConversationMember}.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
 */
public interface ConversationMemberRepository extends JpaRepository<ConversationMember, UUID> {

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "insert into conversation_members(id, conversation_id, user_id) "
            + "values (:id, :conversation, :actor) on conflict (conversation_id,user_id) do nothing", nativeQuery = true)
    void initialize(@org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("actor") UUID actor);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select m from ConversationMember m where m.conversationId = :conversation and m.userId = :actor")
    Optional<ConversationMember> findLocked(@org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("actor") UUID actor);

    /**
     * Các hội thoại người dùng tham gia (dùng cho chat 1-1).
     *
     * @param userId người dùng
     * @return danh sách quan hệ thành viên
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    List<ConversationMember> findByUserId(UUID userId);

    /**
     * Quan hệ thành viên của một người trong hội thoại.
     *
     * @param conversationId hội thoại
     * @param userId         người dùng
     * @return quan hệ nếu có
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    Optional<ConversationMember> findByConversationIdAndUserId(UUID conversationId, UUID userId);

    /**
     * Kiểm tra người dùng có trong hội thoại không.
     *
     * @param conversationId hội thoại
     * @param userId         người dùng
     * @return true nếu là thành viên
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    boolean existsByConversationIdAndUserId(UUID conversationId, UUID userId);

    /**
     * Toàn bộ thành viên của hội thoại.
     *
     * @param conversationId hội thoại
     * @return danh sách thành viên
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    List<ConversationMember> findByConversationId(UUID conversationId);
}
