package com.example.remoteapp.file;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository cho {@link FileMeta}.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
 */
public interface FileRepository extends JpaRepository<FileMeta, UUID> {

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select f from FileMeta f where f.id = :id")
    java.util.Optional<FileMeta> findForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @org.springframework.data.jpa.repository.Query("select f from FileMeta f where f.conversationId = :id and f.messageId is not null "
            + "and ((:images = true and f.mimeType like 'image/%') or (:images = false and f.mimeType not like 'image/%')) order by f.createdAt desc, f.id desc")
    org.springframework.data.domain.Page<FileMeta> media(@org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("images") boolean images, org.springframework.data.domain.Pageable pageable);

    /**
     * Liệt kê file đính kèm của một task.
     *
     * @param taskId id task
     * @return danh sách file (cũ nhất trước)
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    List<FileMeta> findByTaskIdOrderByCreatedAtAsc(UUID taskId);

    /**
     * Liệt kê file đính kèm của một tin nhắn.
     *
     * @param messageId id tin nhắn
     * @return danh sách file
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    List<FileMeta> findByMessageIdOrderByCreatedAtAsc(UUID messageId);

    /**
     * Danh sách tài liệu đã gửi trong một hội thoại (chỉ file có messageId).
     *
     * @param conversationId hội thoại
     * @param pageable       giới hạn số lượng
     * @return file mới nhất trước
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    org.springframework.data.domain.Page<FileMeta> findByConversationIdAndMessageIdIsNotNullOrderByCreatedAtDesc(
            UUID conversationId, org.springframework.data.domain.Pageable pageable);
}
