package com.example.remoteapp.project;
import com.example.remoteapp.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
/** Outbox SMTP và receipt request, không chứa mật khẩu/token.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@Entity @Table(name="project_invite_emails") @Getter @Setter
public class InviteEmail extends BaseEntity {
    @Column(name="invite_id",nullable=false) private UUID inviteId;
    @Column(name="project_id",nullable=false) private UUID projectId;
    @Column(name="actor_id",nullable=false) private UUID actorId;
    @Column(name="target_email",nullable=false,length=255) private String targetEmail;
    @Column(name="client_request_id",nullable=false) private UUID clientRequestId;
    @Column(name="request_hash",nullable=false,length=64) private String requestHash;
    @Column(name="state",nullable=false,length=16) private String state="PENDING";
    @Column(name="lease_token") private UUID leaseToken;
    @Column(name="lease_until") private Instant leaseUntil;
    @Column(name="sent_at") private Instant sentAt;
    @Column(name="last_error",length=200) private String lastError;
}
