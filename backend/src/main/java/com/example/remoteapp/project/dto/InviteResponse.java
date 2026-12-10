package com.example.remoteapp.project.dto;
import com.example.remoteapp.project.ProjectInvite;
import com.example.remoteapp.project.InviteEmail;
import java.time.Instant;
import java.util.UUID;
/** DTO chỉ dành cho ADMIN+; targetEmail null là mã chung.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
public record InviteResponse(UUID id,String code,String inviteUrl,Instant expiresAt,String targetEmail,
        String emailDeliveryState,Instant sentAt,Instant nextResendAt,String lastError) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public static InviteResponse from(ProjectInvite invite,InviteEmail email) {
        return new InviteResponse(invite.getId(),invite.getCode(),"remoteapp://projects/join?code="+invite.getCode(),invite.getExpiresAt(),invite.getTargetEmail(),
            email==null?null:email.getState(),email==null?null:email.getSentAt(),email==null?null:email.getCreatedAt().plusSeconds(60),email==null?null:email.getLastError());
    }
}
