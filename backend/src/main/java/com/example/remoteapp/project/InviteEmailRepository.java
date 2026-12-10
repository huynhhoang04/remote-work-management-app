package com.example.remoteapp.project;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
public interface InviteEmailRepository extends JpaRepository<InviteEmail,UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    Optional<InviteEmail> findByActorIdAndClientRequestId(UUID actorId, UUID requestId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    Optional<InviteEmail> findFirstByInviteIdOrderByCreatedAtDescIdDesc(UUID inviteId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    Optional<InviteEmail> findFirstByProjectIdAndTargetEmailOrderByCreatedAtDescIdDesc(UUID projectId,String email);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    long countByActorIdAndCreatedAtAfter(UUID actorId,Instant after);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Query(value="select id from project_invite_emails where state='PENDING' or (state='SENDING' and lease_until<=:now) order by created_at,id limit 50",nativeQuery=true)
    List<UUID> pending(Instant now);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Query(value="select * from project_invite_emails where id=:id for update skip locked",nativeQuery=true)
    Optional<InviteEmail> lock(UUID id);
}
