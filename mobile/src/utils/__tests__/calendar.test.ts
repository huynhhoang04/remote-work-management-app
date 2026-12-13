import { conflictingEventIds } from '../calendar';

test('đánh dấu cả hai sự kiện giao nhau và bỏ qua lịch tiếp giáp', () => {
  const conflicts = conflictingEventIds([
    { id: 'a', startTime: '2026-12-09T06:00:00Z', endTime: '2026-12-09T08:00:00Z' },
    { id: 'b', startTime: '2026-12-09T07:00:00Z', endTime: '2026-12-09T09:00:00Z' },
    { id: 'c', startTime: '2026-12-09T09:00:00Z', endTime: '2026-12-09T10:00:00Z' },
  ]);
  expect([...conflicts].sort()).toEqual(['a', 'b']);
});
