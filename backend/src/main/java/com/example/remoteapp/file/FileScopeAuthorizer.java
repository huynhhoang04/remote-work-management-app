package com.example.remoteapp.file;

import java.util.UUID;

/** Cổng kiểm scope, module sở hữu tài nguyên cung cấp adapter không phụ thuộc FileService.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
public interface FileScopeAuthorizer {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    String scope();
    /** Kiểm quyền ghi và trả projectId suy từ tài nguyên.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    UUID requireWrite(UUID resourceId, UUID actorId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    void requireRead(UUID resourceId, UUID actorId);
}
