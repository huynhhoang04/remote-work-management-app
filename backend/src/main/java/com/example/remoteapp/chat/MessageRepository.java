package com.example.remoteapp.chat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository cho {@link Message}.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
 */
public interface MessageRepository extends JpaRepository<Message, UUID> {

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    Optional<Message> findByBotOccurrenceId(UUID occurrenceId);

    /** Tin AI theo job — chống tạo trùng khi worker retry. */
    Optional<Message> findByAiJobId(UUID aiJobId);

    /**
     * Tin trong một khoảng thời gian, mới nhất trước (dùng cho harness AI).
     *
     * @param conversation hội thoại
     * @param from         mốc bắt đầu
     * @param to           mốc kết thúc
     * @param pageable     giới hạn số lượng
     * @return tin mới nhất trước
     */
    @org.springframework.data.jpa.repository.Query("select m from Message m where m.conversationId=:conversation "
            + "and m.deletedAt is null and m.createdAt >= :from and m.createdAt < :to "
            + "order by m.createdAt desc, m.id desc")
    List<Message> range(@org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("from") Instant from,
            @org.springframework.data.repository.query.Param("to") Instant to, Pageable pageable);

    /**
     * Tìm tin cũ theo khoảng thời gian + từ khoá (tool search_chat_messages).
     *
     * @param conversation hội thoại
     * @param from         mốc bắt đầu
     * @param to           mốc kết thúc
     * @param query        từ khoá (null = không lọc)
     * @param pageable     giới hạn số lượng
     * @return tin mới nhất trước
     */
    @org.springframework.data.jpa.repository.Query("select m from Message m where m.conversationId=:conversation "
            + "and m.deletedAt is null and m.createdAt >= :from and m.createdAt < :to "
            + "and lower(m.content) like lower(concat('%', :query, '%')) "
            + "order by m.createdAt desc, m.id desc")
    List<Message> search(@org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("from") Instant from,
            @org.springframework.data.repository.query.Param("to") Instant to,
            @org.springframework.data.repository.query.Param("query") String query, Pageable pageable);

    /** Cursor ổn định với các tin có cùng timestamp.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @org.springframework.data.jpa.repository.Query(value = "select * from messages where conversation_id=:conversation and deleted_at is null "
            + "and (created_at,id) < (:before,:beforeId) order by created_at desc,id desc", nativeQuery = true)
    List<Message> cursor(@org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("before") Instant before,
            @org.springframework.data.repository.query.Param("beforeId") UUID beforeId, Pageable pageable);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @org.springframework.data.jpa.repository.Query(value = "select count(*) from messages where conversation_id=:conversation and deleted_at is null "
            + "and (sender_id is null or sender_id<>:actor) and (created_at,id) > (:after,:afterId)", nativeQuery = true)
    long countUnread(@org.springframework.data.repository.query.Param("conversation") UUID conversation,
            @org.springframework.data.repository.query.Param("actor") UUID actor,
            @org.springframework.data.repository.query.Param("after") Instant after,
            @org.springframework.data.repository.query.Param("afterId") UUID afterId);

    /** Liên kết được tìm trong message, không trả nội dung hội thoại khác.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @org.springframework.data.jpa.repository.Query("select m from Message m where m.conversationId=:conversation and m.deletedAt is null "
            + "and (m.content like '%https://%' or m.content like '%http://%') order by m.createdAt desc, m.id desc")
    org.springframework.data.domain.Page<Message> links(@org.springframework.data.repository.query.Param("conversation") UUID conversation, Pageable pageable);

    /**
     * Trang tin nhắn mới nhất (phân trang ngược, không có mốc before).
     *
     * @param conversationId hội thoại
     * @param pageable       phân trang
     * @return danh sách mới nhất trước
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @org.springframework.data.jpa.repository.Query("select m from Message m where m.conversationId=?1 and m.deletedAt is null order by m.createdAt desc,m.id desc")
    List<Message> findByConversationIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID conversationId, Pageable pageable);

    /**
     * Trang tin nhắn trước một mốc thời gian (phân trang ngược).
     *
     * @param conversationId hội thoại
     * @param before         mốc thời gian
     * @param pageable       phân trang
     * @return danh sách mới nhất trước trong khoảng
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    List<Message> findByConversationIdAndDeletedAtIsNullAndCreatedAtBeforeOrderByCreatedAtDesc(
            UUID conversationId, Instant before, Pageable pageable);

    /**
     * Tìm tin theo id client (idempotent khi retry).
     *
     * @param conversationId  hội thoại
     * @param clientMessageId id client sinh
     * @return tin nhắn nếu đã tồn tại
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    Optional<Message> findByConversationIdAndClientMessageId(UUID conversationId,
                                                            UUID clientMessageId);

    /**
     * Tìm tin chưa bị xoá.
     *
     * @param id id tin nhắn
     * @return tin nhắn nếu tồn tại
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    Optional<Message> findByIdAndDeletedAtIsNull(UUID id);

    /**
     * Tin nhắn mới nhất của hội thoại.
     *
     * @param conversationId hội thoại
     * @return tin mới nhất nếu có
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    Optional<Message> findFirstByConversationIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
            UUID conversationId);

    /**
     * Đếm tin của người khác trong hội thoại (khi chưa đọc gì).
     *
     * @param conversationId hội thoại
     * @param senderId       người dùng hiện tại
     * @return số tin chưa đọc
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    @org.springframework.data.jpa.repository.Query("select count(m) from Message m where m.conversationId=?1 and m.deletedAt is null and (m.senderId is null or m.senderId<>?2)")
    long countByConversationIdAndSenderIdNot(UUID conversationId, UUID senderId);

    /**
     * Đếm tin của người khác sau một mốc thời gian (unread count).
     *
     * @param conversationId hội thoại
     * @param senderId       người dùng hiện tại
     * @param after          mốc đọc cuối
     * @return số tin chưa đọc
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    long countByConversationIdAndSenderIdNotAndCreatedAtAfter(UUID conversationId, UUID senderId,
                                                              Instant after);
}
