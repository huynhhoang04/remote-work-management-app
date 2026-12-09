package com.example.remoteapp.task;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.task.dto.TaskResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Biên nhận cập nhật task, cùng transaction và khóa task với thay đổi assignee.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2
 */
@Repository
public class TaskAssignmentMutationStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2 */
    public TaskAssignmentMutationStore(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2 */
    public String fingerprint(String operation, Object request) {
        try {
            byte[] bytes = (operation + mapper.writeValueAsString(request)).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không chuẩn hóa được yêu cầu giao việc");
        }
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2 */
    public Optional<TaskResponse> find(UUID taskId, UUID actorId, UUID requestId, String hash) {
        List<Receipt> rows = jdbc.query("""
                select request_hash, response_snapshot::text from task_assignment_mutations
                where task_id = ? and actor_id = ? and client_request_id = ?
                """, (rs, index) -> new Receipt(rs.getString(1), rs.getString(2)), taskId, actorId, requestId);
        if (rows.isEmpty()) return Optional.empty();
        Receipt receipt = rows.getFirst();
        if (!receipt.hash().equals(hash)) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Yêu cầu đã được dùng với nội dung khác");
        }
        try {
            return Optional.of(mapper.readValue(receipt.response(), TaskResponse.class));
        } catch (JsonProcessingException exception) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không đọc được kết quả giao việc đã lưu");
        }
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2 */
    public void save(UUID taskId, UUID actorId, UUID requestId, String hash, List<UUID> previous,
                     List<UUID> target, String reason, TaskResponse response) {
        try {
            jdbc.update("""
                    insert into task_assignment_mutations
                    (id,task_id,actor_id,client_request_id,request_hash,previous_assignee_ids,target_assignee_ids,reason,response_snapshot)
                    values (?,?,?,?,?,?::jsonb,?::jsonb,?,?::jsonb)
                    """, UUID.randomUUID(), taskId, actorId, requestId, hash, mapper.writeValueAsString(previous),
                    mapper.writeValueAsString(target), reason, mapper.writeValueAsString(response));
        } catch (JsonProcessingException exception) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không lưu được kết quả giao việc");
        }
    }

    private record Receipt(String hash, String response) {
    }
}
