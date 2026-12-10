import { router } from 'expo-router';
import React, { useCallback, useMemo, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { Surface, Text, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { SkeletonList } from '@/components/SkeletonList';
import { StateView } from '@/components/StateView';
import { TabHeader } from '@/components/TabHeader';
import { TaskBriefCard } from '@/components/TaskBriefCard';
import { useProjects } from '@/features/projects/hooks';
import { useToday } from '@/features/stats/hooks';
import { useSession } from '@/store/session';
import { layout, radius, spacing } from '@/theme/tokens';
import type { TaskBriefDto } from '@/types/api';
import { STR } from '@/utils/constants';
import { formatDayLabel } from '@/utils/format';

/**
 * Tab "Hôm nay": task quá hạn / đến hạn / sắp tới + sự kiện trong ngày.
 * @reference docs/plan-app/02-phase-2.md §5.1
 */
export default function TodayScreen() {
  const theme = useTheme();
  const { user } = useSession();
  const today = useToday();
  const projects = useProjects();
  const [refreshing, setRefreshing] = useState(false);

  const projectNames = useMemo(() => {
    const map = new Map<string, string>();
    projects.data?.forEach((project) => map.set(project.id, project.name));
    return map;
  }, [projects.data]);

  const openTask = useCallback((task: TaskBriefDto) => {
    router.push(`/tasks/${task.id}`);
  }, []);

  const onRefresh = useCallback(async () => {
    setRefreshing(true);
    try {
      await Promise.all([today.refetch(), projects.refetch()]);
    } finally {
      setRefreshing(false);
    }
  }, [today, projects]);

  const data = today.data;
  const totalTasks =
    (data?.overdueTasks.length ?? 0) + (data?.dueTodayTasks.length ?? 0) + (data?.upcomingTasks.length ?? 0);
  const isEmpty = totalTasks === 0;

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <TabHeader
        title={STR.navigation.home}
        subtitle={`${STR.today.greeting} ${user?.fullName ?? ''} · ${formatDayLabel(new Date())}`}
        actions={[
          { icon: 'calendar-month-outline', onPress: () => router.push('/deadlines') },
          { icon: 'chart-box-outline', onPress: () => router.push('/stats') },
        ]}
      />

      {today.isPending ? (
        <View style={styles.skeleton}>
          <SkeletonList count={4} />
        </View>
      ) : today.isError ? (
        <StateView
          status="error"
          errorText={normalizeError(today.error).message}
          onRetry={() => today.refetch()}
        />
      ) : (
        <ScrollView
          contentContainerStyle={styles.container}
          showsVerticalScrollIndicator={false}
          refreshControl={
            <RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={theme.colors.primary} />
          }
        >
          {isEmpty ? (
            <Surface elevation={0} style={[styles.quiet, { backgroundColor: theme.colors.surfaceVariant }]}>
              <Text variant="titleSmall" style={styles.quietTitle}>{STR.navigation.noDeadlines}</Text>
              <Text style={{ color: theme.colors.onSurfaceVariant, textAlign: 'center' }}>{STR.navigation.noDeadlinesHint}</Text>
            </Surface>
          ) : null}

          {data && data.overdueTasks.length > 0 ? (
            <Section title={STR.today.overdue} color={theme.colors.error} count={data.overdueTasks.length}>
              {data.overdueTasks.map((task) => (
                <TaskBriefCard
                  key={task.id}
                  task={task}
                  projectName={projectNames.get(task.projectId)}
                  onPress={openTask}
                />
              ))}
            </Section>
          ) : null}

          {data && data.dueTodayTasks.length > 0 ? (
            <Section title={STR.today.dueToday} color={theme.colors.primary} count={data.dueTodayTasks.length}>
              {data.dueTodayTasks.map((task) => (
                <TaskBriefCard
                  key={task.id}
                  task={task}
                  projectName={projectNames.get(task.projectId)}
                  onPress={openTask}
                />
              ))}
            </Section>
          ) : null}

          {data && data.upcomingTasks.length > 0 ? (
            <Section title={STR.today.upcoming} color={theme.colors.onSurfaceVariant} count={data.upcomingTasks.length}>
              {data.upcomingTasks.map((task) => (
                <TaskBriefCard
                  key={task.id}
                  task={task}
                  projectName={projectNames.get(task.projectId)}
                  onPress={openTask}
                />
              ))}
            </Section>
          ) : null}

          <View style={styles.bottomSpace} />
        </ScrollView>
      )}
    </View>
  );
}

function Section({
  title,
  color,
  count,
  children,
}: {
  title: string;
  color: string;
  count: number;
  children: React.ReactNode;
}) {
  const theme = useTheme();
  return (
    <View style={styles.section}>
      <View style={styles.sectionHeader}>
        <View style={[styles.sectionDot, { backgroundColor: color }]} />
        <Text variant="titleSmall" style={styles.sectionTitle}>
          {title}
        </Text>
        <Text variant="labelMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          {count}
        </Text>
      </View>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  skeleton: { paddingTop: spacing.sm },
  container: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' },
  quiet: { padding: spacing.lg, gap: spacing.sm, borderRadius: radius.lg }, quietTitle: { textAlign: 'center', fontWeight: '700' },
  statsGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  statTile: {
    flexBasis: '47%',
    flexGrow: 1,
    borderRadius: radius.lg,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: 2,
  },
  statIcon: { width: 32, height: 32, borderRadius: radius.md, alignItems: 'center', justifyContent: 'center', marginBottom: 2 },
  statValue: { fontWeight: '700' },
  section: { marginTop: spacing.sm },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, marginBottom: spacing.sm },
  sectionDot: { width: 8, height: 8, borderRadius: 4 },
  sectionTitle: { flex: 1, fontWeight: '700' },
  eventTouch: { borderRadius: radius.md, marginBottom: spacing.sm },
  eventRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
  },
  eventTime: { alignItems: 'center', borderRadius: radius.md, paddingHorizontal: spacing.sm, paddingVertical: spacing.xs },
  eventBody: { flex: 1, gap: 2 },
  bottomSpace: { height: spacing.xl },
});
