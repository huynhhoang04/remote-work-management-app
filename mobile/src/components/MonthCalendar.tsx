import dayjs, { type Dayjs } from 'dayjs';
import React from 'react';
import { StyleSheet, View } from 'react-native';
import { IconButton, Text, TouchableRipple, useTheme } from 'react-native-paper';
import type { AppTheme } from '@/theme/paperTheme';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';

interface Props {
  month: Dayjs;
  selected: Dayjs;
  markers: Record<string, string[]>;
  onSelect: (day: Dayjs) => void;
  onMonthChange: (month: Dayjs) => void;
}

/** Lưới tháng dùng chung, tuần bắt đầu thứ Hai và marker theo ngày. */
export function MonthCalendar({ month, selected, markers, onSelect, onMonthChange }: Props) {
  const theme = useTheme<AppTheme>();
  const first = month.startOf('month');
  const gridStart = first.subtract((first.day() + 6) % 7, 'day');
  const dayCount = Math.ceil(((first.day() + 6) % 7 + month.daysInMonth()) / 7) * 7;

  function changeMonth(offset: number) {
    const next = month.add(offset, 'month');
    onMonthChange(next);
    onSelect(next.date(Math.min(selected.date(), next.daysInMonth())));
  }

  return (
    <View style={[styles.card, { backgroundColor: theme.colors.navigationSurface }]}>
      <View style={styles.header}>
        <IconButton icon="chevron-left" accessibilityLabel={STR.navigation.previousMonth} onPress={() => changeMonth(-1)} />
        <Text variant="titleMedium" style={styles.title}>{`${STR.navigation.month} ${month.month() + 1} ${STR.navigation.year} ${month.year()}`}</Text>
        <IconButton icon="chevron-right" accessibilityLabel={STR.navigation.nextMonth} onPress={() => changeMonth(1)} />
      </View>
      <View style={styles.week}>
        {STR.schedule.weekdays.map((day) => <Text key={day} numberOfLines={1} maxFontSizeMultiplier={1.4} style={[styles.weekday, { color: theme.colors.onSurfaceVariant }]}>{day}</Text>)}
      </View>
      <View style={styles.grid}>
        {Array.from({ length: dayCount / 7 }, (_, weekIndex) => (
          <View key={weekIndex} testID={`calendar-week-${weekIndex}`} style={styles.weekRow}>
            {Array.from({ length: 7 }, (_, weekdayIndex) => {
              const day = gridStart.add(weekIndex * 7 + weekdayIndex, 'day');
              const key = day.format('YYYY-MM-DD');
              const selectedDay = day.isSame(selected, 'day');
              const today = day.isSame(dayjs(), 'day');
              const dots = markers[key] ?? [];
              return (
                <TouchableRipple
                  key={key}
                  style={styles.cell}
                  accessibilityRole="button"
                  accessibilityState={{ selected: selectedDay }}
                  accessibilityLabel={`${day.format('DD/MM/YYYY')}${today ? `, ${STR.common.today}` : ''}, ${dots.length} ${STR.schedule.eventCount}`}
                  onPress={() => onSelect(day)}
                >
                  <View style={styles.dayContent}>
                    <View style={[styles.number, {
                      backgroundColor: selectedDay ? theme.colors.brandPrimary : theme.colors.navigationSurface,
                      borderColor: today ? theme.colors.link : 'transparent',
                    }]}>
                      <Text numberOfLines={1} maxFontSizeMultiplier={1.4} style={{ color: selectedDay ? theme.colors.onBrandPrimary : theme.colors.onSurface, opacity: day.isSame(month, 'month') ? 1 : 0.5 }}>
                        {day.date()}
                      </Text>
                    </View>
                    <View style={styles.dots}>
                      {dots.slice(0, 3).map((color, dotIndex) => <View key={dotIndex} style={[styles.dot, { backgroundColor: color }]} />)}
                      {dots.length > 3 ? <Text style={[styles.more, { color: theme.colors.onSurfaceVariant }]}>+</Text> : null}
                    </View>
                  </View>
                </TouchableRipple>
              );
            })}
          </View>
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: layout.calendarRadius, padding: spacing.sm, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' },
  header: { flexDirection: 'row', alignItems: 'center' },
  title: { flex: 1, textAlign: 'center', fontWeight: '700' },
  week: { flexDirection: 'row', paddingBottom: spacing.sm },
  weekday: { flex: 1, textAlign: 'center', fontSize: 12 },
  grid: { flexDirection: 'column' },
  weekRow: { flexDirection: 'row' },
  cell: { flex: 1, minWidth: 0, minHeight: layout.touchTarget, borderRadius: radius.sm },
  dayContent: { alignItems: 'center', paddingVertical: spacing.xs },
  number: { width: 32, minHeight: 32, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center', borderWidth: 1 },
  dots: { flexDirection: 'row', gap: spacing.xs, height: spacing.sm, alignItems: 'center' },
  dot: { width: 3, height: 3, borderRadius: radius.pill },
  more: { fontSize: 10 },
});
