package com.example.remoteapp.user;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.file.FileService;
import com.example.remoteapp.user.dto.UpdateProfileRequest;
import com.example.remoteapp.user.dto.UserResponse;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4, §E2 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock UserRepository users; @Mock DeviceRepository devices; @Mock FileService files;
    @Mock NotificationPreferenceRepository preferences;
    UserService service; User user;
    final Instant now = Instant.parse("2026-12-10T04:00:00Z");
    @BeforeEach void setup() {
        service = new UserService(users, devices, files, preferences, Clock.fixed(now, ZoneOffset.UTC));
        user = new User(); user.setId(UUID.randomUUID()); user.setFullName("Original");
    }
    private void exists() { when(users.findById(user.getId())).thenReturn(Optional.of(user)); }
    @Test void omittedFieldsPreserveWhileNullClears() {
        exists(); user.setAboutMe("About"); user.setCustomStatus("Busy"); user.setStatusExpiresAt(now.plusSeconds(300));
        service.updateProfile(user.getId(), new UpdateProfileRequest(" New ", null, null, null, null, null, Set.of("fullName")));
        assertThat(user.getFullName()).isEqualTo("New"); assertThat(user.getAboutMe()).isEqualTo("About"); assertThat(user.getStatusExpiresAt()).isEqualTo(now.plusSeconds(300));
        service.updateProfile(user.getId(), new UpdateProfileRequest(null,null,null,null,null,null,Set.of("aboutMe","customStatus")));
        assertThat(user.getAboutMe()).isNull(); assertThat(user.getCustomStatus()).isNull(); assertThat(user.getStatusExpiresAt()).isNull();
    }
    @Test void changingStatusWithoutExpiryResetsOldExpiryAndExpiredResponseIsHidden() {
        exists(); user.setCustomStatus("Old"); user.setStatusExpiresAt(now.minusSeconds(1));
        assertThat(service.getProfile(user.getId()).customStatus()).isNull();
        service.updateProfile(user.getId(),new UpdateProfileRequest(null,null,null,null," New ",null,Set.of("customStatus")));
        assertThat(user.getCustomStatus()).isEqualTo("New"); assertThat(user.getStatusExpiresAt()).isNull();
    }
    @Test void rejectsEmptyNameLongTextAndPastExpiryEvenWithoutDtoValidation() {
        exists();
        assertThatThrownBy(() -> service.updateProfile(user.getId(),new UpdateProfileRequest("  ",null,null,null,null,null,Set.of("fullName")))).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.updateProfile(user.getId(),new UpdateProfileRequest(null,null,null,"x".repeat(501),null,null,Set.of("aboutMe")))).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.updateProfile(user.getId(),new UpdateProfileRequest(null,null,null,null,"Busy",now,Set.of("customStatus","statusExpiresAt")))).isInstanceOf(AppException.class);
        verify(users,never()).save(any());
    }
    @Test void rejectsInvalidProfileCover() {
        exists();
        assertThatThrownBy(() -> service.updateProfile(user.getId(),new UpdateProfileRequest(null,null,"profile-9",null,null,null,Set.of("coverKey")))).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.updateProfile(user.getId(),new UpdateProfileRequest(null,null,null,null,null,null,Set.of("coverKey")))).isInstanceOf(AppException.class);
        verify(users,never()).save(any());
    }
    @Test void preferenceDefaultsTrueAndUsesAtomicUpsert() {
        when(preferences.findByUserId(user.getId())).thenReturn(Optional.empty());
        assertThat(service.isPushEnabled(user.getId())).isTrue();
        exists(); assertThat(service.setPushEnabled(user.getId(),false).pushEnabled()).isFalse();
        verify(preferences).upsert(any(UUID.class),eq(user.getId()),eq(false));
        assertThatThrownBy(() -> service.setPushEnabled(user.getId(),null)).isInstanceOf(AppException.class);
    }
}
