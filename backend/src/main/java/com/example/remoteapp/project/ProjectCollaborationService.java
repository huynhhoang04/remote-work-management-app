package com.example.remoteapp.project;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Chính sách quan hệ đồng đội, không phụ thuộc file/user/chat.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
@Service
public class ProjectCollaborationService {
    private final ProjectMemberRepository members;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public ProjectCollaborationService(ProjectMemberRepository members) { this.members = members; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public boolean hasCommonProject(UUID first, UUID second) { return members.hasCommonProject(first, second); }
}
