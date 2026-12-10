package com.example.remoteapp.user;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.project.ProjectCollaborationService;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
class UserProfileServiceTest {
    @Test void strangerDeniedAndHistoricalDirectAllowedWithoutExposingEmail() {
        var users = mock(UserRepository.class); var projects = mock(ProjectCollaborationService.class); var chats = mock(ConversationAccessService.class);
        var service = new UserProfileService(users, projects, chats, Clock.systemUTC());
        UUID actor = UUID.randomUUID(), peer = UUID.randomUUID();
        assertThatThrownBy(() -> service.read(actor,peer)).isInstanceOf(AppException.class); verifyNoInteractions(users);
        when(chats.hasExistingDirect(actor,peer)).thenReturn(true);
        User user = new User(); user.setId(peer); user.setFullName("Peer"); user.setEmail("private@example.com");
        when(users.findById(peer)).thenReturn(Optional.of(user));
        assertThat(service.read(actor,peer).fullName()).isEqualTo("Peer");
        assertThat(UserProfileService.PublicProfile.class.getRecordComponents()).extracting(java.lang.reflect.RecordComponent::getName).doesNotContain("email");
    }
    @Test void teammateAllowedAndExpiredStatusHidden() {
        var users = mock(UserRepository.class); var projects = mock(ProjectCollaborationService.class); var chats = mock(ConversationAccessService.class);
        var now = Instant.parse("2026-12-10T04:00:00Z");
        var service = new UserProfileService(users, projects, chats, Clock.fixed(now,ZoneOffset.UTC));
        UUID actor = UUID.randomUUID(), peer = UUID.randomUUID();
        when(projects.hasCommonProject(actor,peer)).thenReturn(true);
        User user = new User(); user.setId(peer); user.setCustomStatus("Expired"); user.setStatusExpiresAt(now);
        when(users.findById(peer)).thenReturn(Optional.of(user));
        assertThat(service.read(actor,peer).customStatus()).isNull(); verifyNoInteractions(chats);
    }
}
