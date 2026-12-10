import { fireEvent, render, within } from '@testing-library/react-native';
import dayjs from 'dayjs';
import React from 'react';
import { PaperProvider } from 'react-native-paper';
import { getPaperTheme } from '@/theme/paperTheme';
import { MonthCalendar } from '../MonthCalendar';

describe('MonthCalendar', () => {
  test('chuyển tháng từ ngày 31 giữ ngày hợp lệ của tháng mới', async () => {
    const onSelect = jest.fn();
    const onMonthChange = jest.fn();
    const screen = await render(<PaperProvider theme={getPaperTheme('dark')}><MonthCalendar
      month={dayjs('2026-01-01')} selected={dayjs('2026-01-31')} markers={{}}
      onSelect={onSelect} onMonthChange={onMonthChange}
    /></PaperProvider>);
    await fireEvent.press(screen.getByLabelText('Tháng sau'));
    expect(onSelect.mock.calls[0][0].format('YYYY-MM-DD')).toBe('2026-02-28');
    expect(onMonthChange.mock.calls[0][0].month()).toBe(1);
  });

  test('hiển thị ngày cuối tháng sáu hàng và chọn được ngày có marker', async () => {
    const onSelect = jest.fn();
    const screen = await render(<PaperProvider theme={getPaperTheme('light')}><MonthCalendar
      month={dayjs('2026-03-01')} selected={dayjs('2026-03-01')}
      markers={{ '2026-03-31': ['red', 'blue'] }} onSelect={onSelect} onMonthChange={jest.fn()}
    /></PaperProvider>);
    await fireEvent.press(screen.getByLabelText('31/03/2026, 2 sự kiện'));
    expect(onSelect.mock.calls[0][0].format('YYYY-MM-DD')).toBe('2026-03-31');
  });
});

test.each([
  ['2026-12-01', 5, '30/11/2026', '06/12/2026'],
  ['2026-08-01', 6, '27/07/2026', '02/08/2026'],
  ['2028-02-01', 5, '31/01/2028', '06/02/2028'],
])('month %s keeps seven day cells in every row starting Monday', async (date, rowCount, monday, sunday) => {
  const screen = await render(<PaperProvider theme={getPaperTheme('dark')}><MonthCalendar month={dayjs(date)} selected={dayjs(date)} markers={{}} onSelect={jest.fn()} onMonthChange={jest.fn()} /></PaperProvider>);
  const rows = screen.getAllByTestId(/^calendar-week-/);
  expect(rows).toHaveLength(rowCount);
  for (const row of rows) expect(within(row).getAllByRole('button')).toHaveLength(7);
  const days = within(rows[0]).getAllByRole('button');
  expect(days[0].props.accessibilityLabel).toContain(monday);
  expect(days[6].props.accessibilityLabel).toContain(sunday);
});
