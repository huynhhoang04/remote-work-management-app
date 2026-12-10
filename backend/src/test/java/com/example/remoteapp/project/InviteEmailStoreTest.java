package com.example.remoteapp.project;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import com.example.remoteapp.common.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
class InviteEmailStoreTest {
    @Test void expiredLeaseNeverAutomaticallyResendsAndStaleWorkerCannotFinish() {
        var emails=mock(InviteEmailRepository.class);var invites=mock(ProjectInviteRepository.class);var permissions=mock(ProjectPermissionService.class);
        Instant now=Instant.parse("2026-12-10T04:00:00Z");var store=new InviteEmailStore(emails,invites,permissions,Clock.fixed(now,ZoneOffset.UTC));
        InviteEmail row=new InviteEmail();row.setId(UUID.randomUUID());row.setState("SENDING");row.setLeaseToken(UUID.randomUUID());row.setLeaseUntil(now);
        when(emails.lock(row.getId())).thenReturn(Optional.of(row));
        assertThat(store.claim(row.getId())).isNull();assertThat(row.getState()).isEqualTo("FAILED");
        store.finish(row.getId(),row.getLeaseToken(),true);assertThat(row.getState()).isEqualTo("FAILED");verifyNoInteractions(invites,permissions);
    }
    @Test void removedAdminCancelsBeforeSmtpAndAnotherLeaseCannotFinish() {
        var emails=mock(InviteEmailRepository.class);var invites=mock(ProjectInviteRepository.class);var permissions=mock(ProjectPermissionService.class);
        Instant now=Instant.parse("2026-12-10T04:00:00Z");var store=new InviteEmailStore(emails,invites,permissions,Clock.fixed(now,ZoneOffset.UTC));
        InviteEmail row=new InviteEmail();row.setId(UUID.randomUUID());row.setInviteId(UUID.randomUUID());row.setProjectId(UUID.randomUUID());row.setActorId(UUID.randomUUID());
        ProjectInvite invite=new ProjectInvite();invite.setExpiresAt(now.plusSeconds(60));
        when(emails.lock(row.getId())).thenReturn(Optional.of(row));when(invites.findById(row.getInviteId())).thenReturn(Optional.of(invite));
        doThrow(new AppException(ErrorCode.PROJECT_FORBIDDEN,"Đã rời dự án")).when(permissions).requireRole(row.getProjectId(),row.getActorId(),ProjectRole.ADMIN);
        assertThat(store.claim(row.getId())).isNull();assertThat(row.getState()).isEqualTo("CANCELLED");
        row.setState("SENDING");row.setLeaseToken(UUID.randomUUID());store.finish(row.getId(),UUID.randomUUID(),true);assertThat(row.getState()).isEqualTo("SENDING");
    }
}
