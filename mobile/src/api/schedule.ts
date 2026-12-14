import type { AvailabilityDto, PersonalCalendarItemDto, ScheduleEventDto, ScheduleEventPayload } from '../types/api';
import { api } from './client';

/** API lịch cá nhân — docs/plan-backend/02-danh-sach-api.md §6. */
export const scheduleApi = {
  get(eventId: string): Promise<ScheduleEventDto> {
    return api.get<ScheduleEventDto>(`/schedule/events/${eventId}`).then((response) => response.data);
  },
  availability(projectId: string, userIds: string[], from: string, to: string): Promise<AvailabilityDto> {
    return api.post<AvailabilityDto>(`/projects/${projectId}/availability`, { userIds, from, to }, { timeout: 10000 }).then((response) => response.data);
  },
  list(from: string, to: string): Promise<PersonalCalendarItemDto[]> {
    return api
      .get<PersonalCalendarItemDto[]>('/schedule/events', { params: { from, to } })
      .then((response) => response.data);
  },

  create(payload: ScheduleEventPayload): Promise<ScheduleEventDto> {
    return api.post<ScheduleEventDto>('/schedule/events', payload).then((response) => response.data);
  },

  update(eventId: string, payload: Partial<ScheduleEventPayload>): Promise<ScheduleEventDto> {
    return api
      .patch<ScheduleEventDto>(`/schedule/events/${eventId}`, payload)
      .then((response) => response.data);
  },

  remove(eventId: string, version?: number): Promise<void> {
    return api.delete<void>(`/schedule/events/${eventId}`, { params: { version } }).then(() => undefined);
  },
};
