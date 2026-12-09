import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { ScheduleEventPayload } from '../../types/api';
import { scheduleApi } from '../../api/schedule';

export function useScheduleEvents(from: string, to: string) {
  return useQuery({
    queryKey: ['schedule', from, to],
    queryFn: () => scheduleApi.list(from, to),
    enabled: Boolean(from && to),
  });
}

/** Đọc sự kiện cá nhân theo id, backend kiểm quyền sở hữu. */
export function useScheduleEvent(eventId: string) {
  return useQuery({
    queryKey: ['schedule', 'event', eventId],
    queryFn: () => scheduleApi.get(eventId),
    enabled: Boolean(eventId),
  });
}

function useInvalidateSchedule() {
  const queryClient = useQueryClient();
  return async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['schedule'] }),
      queryClient.invalidateQueries({ queryKey: ['today'] }),
      queryClient.invalidateQueries({ queryKey: ['availability'] }),
    ]);
  };
}

export function useCreateScheduleEvent() {
  const invalidate = useInvalidateSchedule();
  return useMutation({
    mutationFn: (payload: ScheduleEventPayload) => scheduleApi.create(payload),
    onSuccess: invalidate,
  });
}

export function useUpdateScheduleEvent() {
  const invalidate = useInvalidateSchedule();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: Partial<ScheduleEventPayload> }) =>
      scheduleApi.update(eventId, payload),
    onSuccess: invalidate,
  });
}

export function useDeleteScheduleEvent() {
  const invalidate = useInvalidateSchedule();
  return useMutation({
    mutationFn: ({ eventId, version }: { eventId: string; version?: number }) => scheduleApi.remove(eventId, version),
    onSuccess: invalidate,
  });
}
