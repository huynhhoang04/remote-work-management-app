package com.example.remoteapp.project;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.remoteapp.audit.AuditService;
import com.example.remoteapp.common.*;
import com.example.remoteapp.project.dto.*;
import com.example.remoteapp.user.UserService;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@ExtendWith(MockitoExtension.class)
class EmailInviteServiceTest {
    @Mock ProjectInviteRepository invites;@Mock InviteEmailRepository emails;@Mock ProjectPermissionService permissions;
    @Mock UserService users;@Mock AuditService audit;
    final Instant now=Instant.parse("2026-12-10T04:00:00Z"); final UUID actor=UUID.randomUUID(),project=UUID.randomUUID();
    EmailInviteService service;
    @BeforeEach void setup() { service=new EmailInviteService(invites,emails,permissions,users,audit,Clock.fixed(now,ZoneOffset.UTC)); }
    @Test void rejectsInvalidInputAndMemberRole() {
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("bad",UUID.randomUUID()))).isInstanceOf(AppException.class);
        doThrow(new AppException(ErrorCode.PROJECT_FORBIDDEN,"Không có quyền")).when(permissions).requireRole(project,actor,ProjectRole.ADMIN);
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("valid@example.com",UUID.randomUUID()))).isInstanceOf(AppException.class);
        verifyNoInteractions(emails,invites,audit);
    }
    @Test void normalizesTargetAndPersistsQueueInsteadOfCallingSmtp() {
        when(invites.save(any())).thenAnswer(inv -> { ProjectInvite row=inv.getArgument(0);row.setId(UUID.randomUUID());return row; });
        when(emails.save(any())).thenAnswer(inv -> { InviteEmail row=inv.getArgument(0);row.setCreatedAt(now);return row; });
        var result=service.create(actor,project,new EmailInviteRequest(" User@Example.com ",UUID.randomUUID()));
        assertThat(result.targetEmail()).isEqualTo("user@example.com");assertThat(result.expiresAt()).isEqualTo(now.plus(Duration.ofDays(7)));assertThat(result.emailDeliveryState()).isEqualTo("PENDING");
        verify(users).lockForInvite(actor);
    }
    @Test void cooldownAcrossCreatorsAndHourlyQuotaBlockNewQueue() {
        InviteEmail last=new InviteEmail();last.setCreatedAt(now.minusSeconds(59));last.setState("FAILED");
        when(emails.findFirstByProjectIdAndTargetEmailOrderByCreatedAtDescIdDesc(project,"user@example.com")).thenReturn(Optional.of(last));
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("user@example.com",UUID.randomUUID()))).isInstanceOfSatisfying(AppException.class,e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVITE_EMAIL_RATE_LIMIT));
        last.setCreatedAt(now.minusSeconds(61));
        when(emails.countByActorIdAndCreatedAtAfter(actor,now.minusSeconds(3600))).thenReturn(10L);
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("user@example.com",UUID.randomUUID()))).isInstanceOf(AppException.class);
        verify(invites,never()).save(any());
    }
    @Test void pendingQueueBlocksEvenAfterCooldownAndExpiredInviteCannotResend() {
        InviteEmail last=new InviteEmail();last.setCreatedAt(now.minusSeconds(600));last.setState("PENDING");
        when(emails.findFirstByProjectIdAndTargetEmailOrderByCreatedAtDescIdDesc(project,"user@example.com")).thenReturn(Optional.of(last));
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("user@example.com",UUID.randomUUID()))).isInstanceOf(AppException.class);
        ProjectInvite invite=new ProjectInvite();invite.setId(UUID.randomUUID());invite.setTargetEmail("user@example.com");invite.setExpiresAt(now);
        when(invites.findByIdAndProjectId(invite.getId(),project)).thenReturn(Optional.of(invite));
        assertThatThrownBy(() -> service.resend(actor,project,invite.getId(),new ResendInviteRequest(UUID.randomUUID()))).isInstanceOfSatisfying(AppException.class,e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVITE_INVALID));
    }
    @Test void reusedKeyWithDifferentBodyRejectedBeforeQuota() {
        UUID request=UUID.randomUUID();InviteEmail row=new InviteEmail();row.setRequestHash("different");
        when(emails.findByActorIdAndClientRequestId(actor,request)).thenReturn(Optional.of(row));
        assertThatThrownBy(() -> service.create(actor,project,new EmailInviteRequest("user@example.com",request))).isInstanceOfSatisfying(AppException.class,e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED));
        verify(emails,never()).countByActorIdAndCreatedAtAfter(any(),any());
    }
}
