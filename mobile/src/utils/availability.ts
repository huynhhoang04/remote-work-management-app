import dayjs from 'dayjs';

/** Khoảng cần kiểm lịch bận, chia tối đa 93 ngày cho mỗi request. */
export function assignmentWindows(startDate?: string | null, deadline?: string | null): { from: string; to: string }[] {
  const start = startDate ? dayjs(startDate) : null;
  const end = deadline ? dayjs(deadline) : null;
  if (!start && !end) return [];
  if ((start && !start.isValid()) || (end && !end.isValid())) return [];
  if (start && end && start.isAfter(end)) return [];
  const anchor = start ?? end!;
  let cursor = start && end && start.isBefore(end) ? start : anchor.startOf('day');
  const finish = start && end && start.isBefore(end) ? end : anchor.startOf('day').add(1, 'day');
  const windows: { from: string; to: string }[] = [];
  while (cursor.isBefore(finish)) {
    const next = cursor.add(93, 'day');
    const to = next.isAfter(finish) ? finish : next;
    windows.push({ from: cursor.toISOString(), to: to.toISOString() });
    cursor = to;
  }
  return windows;
}
