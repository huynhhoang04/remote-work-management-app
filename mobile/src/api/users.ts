import type { UserDto, UpdateProfilePayload, NotificationPreferenceDto, PublicProfileDto } from '../types/api';
import { api } from './client';

/** API hồ sơ người dùng — docs/plan-backend/02-danh-sach-api.md §3. */
export const usersApi = {
  me(): Promise<UserDto> {
    return api.get<UserDto>('/users/me').then((response) => response.data);
  },

  updateMe(payload: UpdateProfilePayload): Promise<UserDto> {
    return api.patch<UserDto>('/users/me', payload).then((response) => response.data);
  },

  profile(id: string): Promise<PublicProfileDto> {
    return api.get<PublicProfileDto>(`/users/${id}/profile`).then((r) => r.data);
  },
  notificationPreferences(): Promise<NotificationPreferenceDto> {
    return api.get<NotificationPreferenceDto>('/users/me/notification-preferences').then((r) => r.data);
  },
  setNotificationPreferences(pushEnabled: boolean): Promise<NotificationPreferenceDto> {
    return api.patch<NotificationPreferenceDto>('/users/me/notification-preferences', { pushEnabled }).then((r) => r.data);
  },

  changePassword(payload: { oldPassword: string; newPassword: string }): Promise<void> {
    return api.post<void>('/users/me/password', payload).then(() => undefined);
  },
};
