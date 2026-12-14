import type { PersonalCalendarItemDto } from '@/types/api';

/** IDs of every event that intersects another event in the visible range. */
export function conflictingEventIds(events: Pick<PersonalCalendarItemDto, 'id' | 'startTime' | 'endTime'>[]): Set<string> {
  const conflicts = new Set<string>();
  for (let leftIndex = 0; leftIndex < events.length; leftIndex += 1) {
    const left = events[leftIndex];
    const leftStart = new Date(left.startTime).getTime();
    const leftEnd = new Date(left.endTime).getTime();
    for (let rightIndex = leftIndex + 1; rightIndex < events.length; rightIndex += 1) {
      const right = events[rightIndex];
      const rightStart = new Date(right.startTime).getTime();
      const rightEnd = new Date(right.endTime).getTime();
      if (leftStart < rightEnd && rightStart < leftEnd) {
        conflicts.add(left.id);
        conflicts.add(right.id);
      }
    }
  }
  return conflicts;
}
