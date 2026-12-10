import { api } from './client';
import type { PageDto, ReminderDto, ReminderOccurrenceDto, ReminderPayload, ReminderPreviewDto } from '@/types/api';

/** Lịch bot do backend tính preview/occurrence, không tự chạy timer trên điện thoại. */
export const chatRemindersApi = {
  list: (channelId: string) => api.get<ReminderDto[]>(`/conversations/${channelId}/reminders`).then((response) => response.data),
  preview: (channelId: string, payload: ReminderPayload) => api.post<ReminderPreviewDto>(`/conversations/${channelId}/reminders/preview`, payload).then((response) => response.data),
  create: (channelId: string, payload: ReminderPayload) => api.post<ReminderDto>(`/conversations/${channelId}/reminders`, payload).then((response) => response.data),
  update: (channelId: string, ruleId: string, payload: ReminderPayload) => api.patch<ReminderDto>(`/conversations/${channelId}/reminders/${ruleId}`, payload).then((response) => response.data),
  state: (channelId: string, ruleId: string, state: ReminderDto['state'], version: number) => api.patch<ReminderDto>(`/conversations/${channelId}/reminders/${ruleId}/state`, { state, version }).then((response) => response.data),
  history: (channelId: string, ruleId: string, page = 0) => api.get<PageDto<ReminderOccurrenceDto>>(`/conversations/${channelId}/reminders/${ruleId}/occurrences`, { params: { page, size: 20 } }).then((response) => response.data),
};
