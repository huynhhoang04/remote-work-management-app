import dayjs from 'dayjs';
import { assignmentWindows } from '../availability';

test('thiếu thời gian hoặc khoảng sai thì chưa kiểm lịch', () => {
  expect(assignmentWindows()).toEqual([]);
  expect(assignmentWindows('invalid')).toEqual([]);
  expect(assignmentWindows('2026-12-10T12:00:00Z', '2026-12-09T12:00:00Z')).toEqual([]);
});

test('chỉ có deadline kiểm cả ngày chứa deadline', () => {
  const deadline = '2026-12-09T12:00:00Z';
  const windows = assignmentWindows(null, deadline);
  expect(windows).toHaveLength(1);
  expect(dayjs(windows[0].from).isSame(dayjs(deadline).startOf('day'))).toBe(true);
  expect(dayjs(windows[0].to).diff(dayjs(windows[0].from), 'day')).toBe(1);
});

test('khoảng dài chia thành các request liên tục tối đa 93 ngày', () => {
  const from = '2026-01-01T00:00:00Z';
  const to = '2026-12-01T00:00:00Z';
  const windows = assignmentWindows(from, to);
  expect(windows.length).toBeGreaterThan(1);
  expect(windows[0].from).toBe(dayjs(from).toISOString());
  expect(windows.at(-1)?.to).toBe(dayjs(to).toISOString());
  windows.forEach((window, index) => {
    expect(dayjs(window.to).diff(dayjs(window.from), 'day')).toBeLessThanOrEqual(93);
    if (index) expect(window.from).toBe(windows[index - 1].to);
  });
});
