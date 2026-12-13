import dayjs from 'dayjs';
import { router } from 'expo-router';
import React, { useMemo, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useQuery } from '@tanstack/react-query';
import { Chip, IconButton, Switch, Text, useTheme } from 'react-native-paper';
import { statsApi } from '@/api/stats';
import { normalizeError } from '@/api/errors';
import { MonthCalendar } from '@/components/MonthCalendar';
import { StateView } from '@/components/StateView';
import { TabHeader } from '@/components/TabHeader';
import { TaskBriefCard } from '@/components/TaskBriefCard';
import { spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { formatDayLabel } from '@/utils/format';

/** Lịch deadline của bản thân qua các dự án, chọn ngày để xem danh sách. */
export default function DeadlinesScreen() {
  const theme = useTheme();
  const [month, setMonth] = useState(() => dayjs().startOf('month'));
  const [selected, setSelected] = useState(() => dayjs());
  const [includeDone, setIncludeDone] = useState(false);
  const [projectId, setProjectId] = useState<string | null>(null);
  const first = month.startOf('month');
  const from = first.subtract((first.day() + 6) % 7, 'day');
  const to = from.add(42, 'day');
  const deadlines = useQuery({
    queryKey: ['deadlines', from.toISOString(), to.toISOString(), includeDone],
    queryFn: () => statsApi.deadlines(from.toISOString(), to.toISOString(), includeDone),
  });
  const markers = useMemo(() => {
    const result: Record<string, string[]> = {};
    for (const task of deadlines.data ?? []) {
      const key = dayjs(task.deadline).format('YYYY-MM-DD');
      const color = task.status === 'DONE' ? theme.colors.tertiary : dayjs(task.deadline).isBefore(dayjs()) ? theme.colors.error : theme.colors.primary;
      (result[key] ??= []).push(color);
    }
    return result;
  }, [deadlines.data, theme]);
  const projects = useMemo(() => {
    const values = new Map<string, string>();
    for (const task of deadlines.data ?? []) values.set(task.projectId, task.projectName);
    return [...values].map(([id, name]) => ({ id, name })).sort((a, b) => a.name.localeCompare(b.name, 'vi'));
  }, [deadlines.data]);
  const dayTasks = (deadlines.data ?? []).filter(
    (task) => dayjs(task.deadline).isSame(selected, 'day') && (!projectId || task.projectId === projectId),
  );

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <TabHeader title={STR.navigation.deadlines} actions={[{ icon: 'calendar-today', accessibilityLabel: STR.common.today, onPress: () => { setMonth(dayjs().startOf('month')); setSelected(dayjs()); } }]} />
      {deadlines.isError ? <StateView status="error" errorText={normalizeError(deadlines.error).message} onRetry={() => deadlines.refetch()} /> : (
        <ScrollView contentContainerStyle={styles.container} refreshControl={<RefreshControl refreshing={deadlines.isRefetching} onRefresh={() => { void deadlines.refetch(); }} />}>
          <MonthCalendar month={month} selected={selected} markers={markers} onSelect={setSelected} onMonthChange={setMonth} />
          <View style={styles.option}><Text style={styles.flex}>{STR.tasks.statuses.DONE}</Text><Switch value={includeDone} onValueChange={setIncludeDone} /></View>
          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.filters}>
            <Chip selected={!projectId} onPress={() => setProjectId(null)}>{STR.navigation.allProjects}</Chip>
            {projects.map((project) => <Chip key={project.id} selected={projectId === project.id} onPress={() => setProjectId(project.id)}>{project.name}</Chip>)}
          </ScrollView>
          <Text variant="titleMedium" style={styles.title}>{formatDayLabel(selected.toDate())}</Text>
          {deadlines.isPending ? <StateView status="loading" /> : dayTasks.length === 0 ? <StateView status="empty" emptyText={STR.navigation.noDeadlines} icon="calendar-check-outline" /> : dayTasks.map((task) => <TaskBriefCard key={task.id} task={task} projectName={task.projectName} boardName={task.boardName} onPress={() => router.push(`/tasks/${task.id}`)} />)}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({ screen: { flex: 1 }, container: { padding: spacing.lg, paddingBottom: spacing.xxl }, option: { flexDirection: 'row', alignItems: 'center', paddingVertical: spacing.sm }, filters: { gap: spacing.sm, paddingVertical: spacing.sm }, flex: { flex: 1 }, title: { marginVertical: spacing.md, fontWeight: '700' } });
