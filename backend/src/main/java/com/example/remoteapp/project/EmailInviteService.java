package com.example.remoteapp.project;

import com.example.remoteapp.audit.*;
import com.example.remoteapp.common.*;
import com.example.remoteapp.project.dto.*;
import com.example.remoteapp.user.UserService;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lời mời email có receipt, cooldown và quota bền qua restart; SMTP chạy ngoài transaction.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@Service
public class EmailInviteService {
    private final ProjectInviteRepository invites;
    private final InviteEmailRepository emails;
    private final ProjectPermissionService permissions;
    private final UserService users;
    private final AuditService audit;
    private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public EmailInviteService(ProjectInviteRepository invites,InviteEmailRepository emails,ProjectPermissionService permissions,UserService users,AuditService audit,Clock clock) {
        this.invites=invites;this.emails=emails;this.permissions=permissions;this.users=users;this.audit=audit;this.clock=clock;
    }
    /** Tạo mã riêng cho email, replay cùng request không queue lại email.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional
    public InviteResponse create(UUID actorId,UUID projectId,EmailInviteRequest request) {
        String email=request.email()==null?"":request.email().trim().toLowerCase(Locale.ROOT);
        if(email.length()>255 || !email.matches("[^\\s@]+@[^\\s@]+") || request.clientRequestId()==null)
            throw new AppException(ErrorCode.VALIDATION_ERROR,"Email hoặc mã yêu cầu không hợp lệ");
        authorize(actorId,projectId);
        String hash=hash("CREATE:"+projectId+":"+email);
        var receipt=replay(actorId,request.clientRequestId(),hash);
        if(receipt!=null) return receipt;
        limits(actorId,projectId,email);
        ProjectInvite invite=new ProjectInvite();invite.setProjectId(projectId);invite.setCreatedBy(actorId);
        invite.setCode(InviteCodes.next());invite.setTargetEmail(email);invite.setExpiresAt(clock.instant().plus(Duration.ofDays(7)));
        invites.save(invite);
        return enqueue(actorId,invite,request.clientRequestId(),hash);
    }
    /** Thử lại cùng invite/code; mỗi thao tác mới có clientRequestId riêng.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional
    public InviteResponse resend(UUID actorId,UUID projectId,UUID inviteId,ResendInviteRequest request) {
        if(request.clientRequestId()==null) throw new AppException(ErrorCode.VALIDATION_ERROR,"Thiếu mã yêu cầu");
        authorize(actorId,projectId);
        String hash=hash("RESEND:"+projectId+":"+inviteId);
        var receipt=replay(actorId,request.clientRequestId(),hash);
        if(receipt!=null) return receipt;
        var invite=invites.findByIdAndProjectId(inviteId,projectId).orElseThrow(() -> new AppException(ErrorCode.INVITE_INVALID,"Không tìm thấy lời mời"));
        if(invite.isRevoked() || invite.getTargetEmail()==null || invite.getExpiresAt()==null || !invite.getExpiresAt().isAfter(clock.instant()))
            throw new AppException(ErrorCode.INVITE_INVALID,"Lời mời đã thu hồi, hết hạn hoặc không phải lời mời email");
        limits(actorId,projectId,invite.getTargetEmail());
        return enqueue(actorId,invite,request.clientRequestId(),hash);
    }
    private void authorize(UUID actorId,UUID projectId) {
        permissions.requireProjectForUpdate(projectId);
        permissions.requireRole(projectId,actorId,ProjectRole.ADMIN);
        users.lockForInvite(actorId);
    }
    private InviteResponse replay(UUID actorId,UUID requestId,String hash) {
        var receipt=emails.findByActorIdAndClientRequestId(actorId,requestId).orElse(null);
        if(receipt==null) return null;
        if(!receipt.getRequestHash().equals(hash)) throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED,"Mã yêu cầu đã được dùng với dữ liệu khác");
        var invite=invites.findById(receipt.getInviteId()).orElseThrow(() -> new AppException(ErrorCode.INVITE_INVALID,"Không tìm thấy lời mời"));
        return InviteResponse.from(invite,emails.findFirstByInviteIdOrderByCreatedAtDescIdDesc(invite.getId()).orElse(receipt));
    }
    private void limits(UUID actorId,UUID projectId,String email) {
        var last=emails.findFirstByProjectIdAndTargetEmailOrderByCreatedAtDescIdDesc(projectId,email).orElse(null);
        if(last!=null && (clock.instant().isBefore(last.getCreatedAt().plusSeconds(60)) || Set.of("PENDING","SENDING").contains(last.getState())))
            throw new AppException(ErrorCode.INVITE_EMAIL_RATE_LIMIT,"Email đang chờ gửi hoặc chưa qua 60 giây từ yêu cầu trước");
        if(emails.countByActorIdAndCreatedAtAfter(actorId,clock.instant().minusSeconds(3600))>=10)
            throw new AppException(ErrorCode.INVITE_EMAIL_RATE_LIMIT,"Bạn đã đạt giới hạn 10 yêu cầu gửi email mỗi giờ");
    }
    private InviteResponse enqueue(UUID actorId,ProjectInvite invite,UUID requestId,String hash) {
        InviteEmail email=new InviteEmail();email.setInviteId(invite.getId());email.setProjectId(invite.getProjectId());
        email.setActorId(actorId);email.setTargetEmail(invite.getTargetEmail());email.setClientRequestId(requestId);email.setRequestHash(hash);
        emails.save(email);
        audit.record(actorId,invite.getProjectId(),AuditAction.INVITE_EMAIL_QUEUED,"INVITE",invite.getId(),null);
        return InviteResponse.from(invite,email);
    }
    private String hash(String text) {
        try { return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException ex) { throw new AppException(ErrorCode.VALIDATION_ERROR,"Không tạo được mã xác nhận yêu cầu"); }
    }
}
