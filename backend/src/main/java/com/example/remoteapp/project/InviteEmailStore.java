package com.example.remoteapp.project;
import com.example.remoteapp.common.AppException;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
/** Claim/finish ngắn; không giữ transaction trong lúc gọi SMTP.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@Service
public class InviteEmailStore {
    private final InviteEmailRepository emails; private final ProjectInviteRepository invites;
    private final ProjectPermissionService permissions; private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public InviteEmailStore(InviteEmailRepository emails,ProjectInviteRepository invites,ProjectPermissionService permissions,Clock clock) {
        this.emails=emails;this.invites=invites;this.permissions=permissions;this.clock=clock;
    }
    /** Kết quả SMTP không chắc chắn sau crash/timeout chuyển FAILED, không tự phát lại email.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public Job claim(UUID id) {
        var row=emails.lock(id).orElse(null); if(row==null) return null;
        if("SENDING".equals(row.getState()) && row.getLeaseUntil()!=null && !row.getLeaseUntil().isAfter(clock.instant())) {
            row.setState("FAILED"); row.setLastError("Chưa xác nhận được kết quả gửi. Bạn có thể gửi lại lời mời.");return null;
        }
        if(!"PENDING".equals(row.getState())) return null;
        var invite=invites.findById(row.getInviteId()).orElse(null);
        if(invite==null || invite.isRevoked() || invite.getExpiresAt()==null || !invite.getExpiresAt().isAfter(clock.instant())) { row.setState("CANCELLED");return null; }
        String name;
        try { permissions.requireRole(row.getProjectId(),row.getActorId(),ProjectRole.ADMIN); name=permissions.requireProject(row.getProjectId()).getName(); }
        catch(AppException ex) { row.setState("CANCELLED");return null; }
        row.setState("SENDING");row.setLeaseToken(UUID.randomUUID());row.setLeaseUntil(clock.instant().plusSeconds(120));
        return new Job(row.getId(),row.getLeaseToken(),row.getTargetEmail(),invite.getCode(),name,invite.getExpiresAt());
    }
    /** Chỉ lease hiện tại được hoàn tất; lần chạy lại không gửi row SENT.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void finish(UUID id,UUID lease,boolean success) {
        emails.lock(id).filter(row -> "SENDING".equals(row.getState()) && lease.equals(row.getLeaseToken())).ifPresent(row -> {
            row.setState(success?"SENT":"FAILED");row.setSentAt(success?clock.instant():null);
            row.setLastError(success?null:"Chưa gửi được email. Kiểm tra địa chỉ và thử lại.");row.setLeaseUntil(null);
        });
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public record Job(UUID id,UUID leaseToken,String email,String code,String projectName,Instant expiresAt) { }
}
