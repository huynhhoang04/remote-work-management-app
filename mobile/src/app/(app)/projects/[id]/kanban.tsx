import { router, Stack, useLocalSearchParams } from 'expo-router';
import React, { useCallback, useMemo, useState } from 'react';
import { RefreshControl, ScrollView, SectionList, StyleSheet, View } from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { Chip, FAB, Icon, IconButton, Menu, Searchbar, SegmentedButtons, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { KanbanBoard } from '@/components/KanbanBoard';
import { useSnackbar } from '@/components/SnackbarProvider';
import { SkeletonList } from '@/components/SkeletonList';
import { StateView } from '@/components/StateView';
import { TaskCard } from '@/components/TaskCard';
import { useMembers, useProject } from '@/features/projects/hooks';
import { useBoards, useChangeTaskPosition, useLabels, useProjectTasks } from '@/features/tasks/hooks';
import { layout, radius, spacing, statusColors } from '@/theme/tokens';
import type { TaskDto, TaskPriority, TaskStatus } from '@/types/api';
import { TaskTransferDialog } from '@/features/tasks/TaskTransferDialog';
import { useSession } from '@/store/session';
import { STR } from '@/utils/constants';

const STATUSES: TaskStatus[] = ['TODO', 'DOING', 'REVIEW', 'DONE'];
const PRIORITIES: TaskPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

interface FilterOption {
  value: string;
  label: string;
}

/**
 * Bảng công việc dự án: Kanban kéo thả + danh sách, tìm kiếm/lọc.
 * @reference docs/plan-app/02-phase-2.md §5.4
 */
export default function ProjectKanbanScreen() {
  const { id, boardId } = useLocalSearchParams<{ id: string; boardId?: string }>();
  const theme = useTheme();
  const { show } = useSnackbar();
  const queryClient = useQueryClient();

  const project = useProject(id);
  const tasks = useProjectTasks(id, boardId);
  const boards = useBoards(id);
  const { user } = useSession();
  const [mineOnly, setMineOnly] = useState(false);
  const members = useMembers(id);
  const labels = useLabels(id);
  const moveTask = useChangeTaskPosition(id);

  const [statusFilter, setStatusFilter] = useState<TaskStatus | null>(null);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [view, setView] = useState<'board' | 'list'>('board');
  const [query, setQuery] = useState('');
  const [transferTask, setTransferTask] = useState<TaskDto | null>(null);
  const [priority, setPriority] = useState<string | undefined>();
  const [assignee, setAssignee] = useState<string | undefined>();
  const [label, setLabel] = useState<string | undefined>();

  const canWrite = Boolean(project.data && project.data.role !== 'VIEWER');

  const filtered = useMemo(() => {
    const keyword = query.trim().toLowerCase();
    return (tasks.data ?? []).filter((task) => {
      if (mineOnly && !task.assignees.some((item) => item.userId === user?.id)) return false;
      if (keyword && !task.title.toLowerCase().includes(keyword) && !(task.description ?? '').toLowerCase().includes(keyword)) {
        return false;
      }
      if (priority && task.priority !== priority) return false;
      if (assignee && !task.assignees.some((item) => item.userId === assignee)) return false;
      if (label && !task.labels.some((item) => item.id === label)) return false;
      return true;
    });
  }, [tasks.data, query, priority, assignee, label, mineOnly, user?.id]);

  const visibleTasks = useMemo(() => statusFilter ? filtered.filter((task) => task.status === statusFilter) : filtered, [filtered, statusFilter]);

  const sections = useMemo(
    () =>
      STATUSES.map((status) => ({
        status,
        title: (STR.tasks.statuses as Record<string, string>)[status] ?? status,
        data: visibleTasks
          .filter((task) => task.status === status)
          .sort((a, b) => a.position - b.position),
      })).filter((section) => section.data.length > 0),
    [visibleTasks],
  );

  const handleMove = useCallback(
    (task: TaskDto, status: TaskStatus, position: number) => {
      queryClient.setQueryData<TaskDto[]>(boardId ? ['tasks', id, boardId] : ['tasks', id], (current) =>
        current?.map((item) => (item.id === task.id ? { ...item, status, position } : item)),
      );
      moveTask.mutate(
        { taskId: task.id, status, position },
        {
          onError: (error) => {
            show(normalizeError(error).message);
            void tasks.refetch();
          },
        },
      );
    },
    [boardId, id, moveTask, queryClient, show, tasks],
  );

  const openTask = useCallback((task: TaskDto) => {
    router.push(`/tasks/${task.id}`);
  }, []);

  const createTask = () => router.push(`/tasks/new?projectId=${id}${boardId ? `&boardId=${boardId}` : ''}`);

  const clearFilters = () => {
    setPriority(undefined);
    setAssignee(undefined);
    setLabel(undefined);
    setQuery('');
    setStatusFilter(null);
  };

  const memberOptions: FilterOption[] =
    members.data?.map((member) => ({ value: member.userId, label: member.fullName })) ?? [];
  const labelOptions: FilterOption[] =
    labels.data?.map((item) => ({ value: item.id, label: item.name })) ?? [];
  const priorityOptions: FilterOption[] = PRIORITIES.map((value) => ({
    value,
    label: (STR.tasks.priorities as Record<string, string>)[value],
  }));

  const hasFilter = Boolean(priority || assignee || label || query || statusFilter);
  const boardName = boards.data?.find((board) => board.id === boardId)?.name ?? STR.navigation.boards;
  const activeCount = Number(Boolean(priority)) + Number(Boolean(assignee)) + Number(Boolean(label));

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <Stack.Screen
        options={{
          title: boards.data?.find((board) => board.id === boardId)?.name ?? project.data?.name ?? STR.tasks.title,
          headerRight: () => <IconButton icon="filter-outline" selected={filtersOpen || Boolean(activeCount)} accessibilityLabel={STR.tasks.filters} onPress={() => setFiltersOpen((current) => !current)} />,
        }}
      />

      <ScrollView style={styles.filterPanel} contentContainerStyle={styles.filters} keyboardShouldPersistTaps="handled">
        <View style={styles.breadcrumb}>
          <TouchableRipple onPress={() => router.navigate(`/projects/${id}`)} style={styles.projectLink} accessibilityLabel={project.data?.name ?? STR.projects.title}><Text numberOfLines={1} style={{ color: theme.colors.primary }}>{project.data?.name ?? STR.projects.title}</Text></TouchableRipple>
          <Icon source="chevron-right" size={16} color={theme.colors.onSurfaceVariant} />
          <Text numberOfLines={1} style={styles.boardName}>{boardName}</Text>
        </View>
        <View style={styles.scope}>
          <Chip style={{ backgroundColor: mineOnly ? theme.colors.secondaryContainer : theme.colors.surfaceVariant }} selected={mineOnly} onPress={() => setMineOnly(true)}>{STR.tasks.mine}</Chip>
          <Chip style={{ backgroundColor: !mineOnly ? theme.colors.secondaryContainer : theme.colors.surfaceVariant }} selected={!mineOnly} onPress={() => setMineOnly(false)}>{STR.tasks.team}</Chip>
        </View>
        <Searchbar placeholder={STR.common.search} value={query} onChangeText={setQuery} style={styles.search} inputStyle={styles.searchInput} />
        <SegmentedButtons value={view} onValueChange={(value) => setView(value as 'board' | 'list')} buttons={[
          { value: 'board', label: STR.tasks.board, icon: 'view-column-outline' },
          { value: 'list', label: STR.tasks.list, icon: 'view-list-outline' },
        ]} />
        {filtersOpen ? <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chipRow}>
          <FilterMenu label={STR.tasks.priority} value={priority} options={priorityOptions} onSelect={setPriority} />
          <FilterMenu label={STR.tasks.assignees} value={assignee} options={memberOptions} onSelect={setAssignee} />
          <FilterMenu label={STR.tasks.labels} value={label} options={labelOptions} onSelect={setLabel} />
          {hasFilter ? <Chip icon="close" onPress={clearFilters}>{STR.common.clear}</Chip> : null}
        </ScrollView> : null}
        {view === 'board' ? <View style={styles.statuses}>{STATUSES.map((status) => <TouchableRipple key={status} accessibilityRole="button" accessibilityState={{ selected: statusFilter === status }} onPress={() => setStatusFilter((current) => current === status ? null : status)} style={[styles.statusButton, { backgroundColor: statusFilter === status ? theme.colors.secondaryContainer : theme.colors.surfaceVariant }]}>
          <View style={styles.statusContent}><View style={[styles.dot, { backgroundColor: statusColors[status] }]} /><Text style={styles.statusLabel}>{STR.tasks.statuses[status]}</Text><Text variant="labelLarge">{filtered.filter((task) => task.status === status).length}</Text></View>
        </TouchableRipple>)}</View> : null}
      </ScrollView>

      {tasks.isPending ? (
        <View style={styles.skeleton}>
          <SkeletonList count={4} />
        </View>
      ) : tasks.isError ? (
        <StateView status="error" errorText={normalizeError(tasks.error).message} onRetry={() => tasks.refetch()} />
      ) : (tasks.data?.length ?? 0) === 0 ? (
        <StateView status="empty" icon="clipboard-text-outline" emptyText={STR.tasks.empty} emptyHint={STR.tasks.emptyHint}>
          {canWrite ? <AppButton label={STR.tasks.createTitle} icon="plus" onPress={createTask} /> : null}
        </StateView>
      ) : visibleTasks.length === 0 ? (
        <StateView status="empty" icon="filter-off-outline" emptyText={STR.tasks.noMatch}>
          <AppButton label={STR.common.clear} icon="filter-off-outline" onPress={clearFilters} />
        </StateView>
      ) : view === 'board' ? (
        <ScrollView contentContainerStyle={styles.list}>{sections.map((section) => <View key={section.status}><View style={styles.sectionHeader}><View style={[styles.dot, { backgroundColor: statusColors[section.status] }]} /><Text style={styles.sectionTitle}>{section.title}</Text><Text>{section.data.length}</Text></View><ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: spacing.sm }}>{section.data.map((task) => <View key={task.id} style={{ width: 260 }}><TaskCard task={task} onPress={openTask} onTransfer={canWrite ? setTransferTask : undefined} /></View>)}</ScrollView></View>)}</ScrollView>
      ) : (
        <SectionList
          sections={sections}
          keyExtractor={(item) => item.id}
          renderItem={({ item }) => <TaskCard task={item} onPress={openTask} onTransfer={canWrite ? setTransferTask : undefined} />}
          renderSectionHeader={({ section }) => (
            <View style={[styles.sectionHeader, { backgroundColor: theme.colors.background }]}>
              <View style={[styles.dot, { backgroundColor: statusColors[section.status] }]} />
              <Text variant="titleSmall" style={styles.sectionTitle}>
                {section.title}
              </Text>
              <Text variant="labelMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                {section.data.length}
              </Text>
            </View>
          )}
          contentContainerStyle={styles.list}
          stickySectionHeadersEnabled={false}
          style={{ flex: 1 }}
          refreshControl={
            <RefreshControl
              refreshing={tasks.isRefetching}
              onRefresh={() => void tasks.refetch()}
              tintColor={theme.colors.primary}
            />
          }
        />
      )}

      {transferTask ? <TaskTransferDialog task={transferTask} onClose={() => setTransferTask(null)} /> : null}
      {canWrite && (tasks.data?.length ?? 0) > 0 ? (
        <FAB
          icon="plus"
          label={STR.tasks.createTitle}
          style={styles.fab}
          onPress={createTask}
        />
      ) : null}
    </View>
  );
}

function FilterMenu({
  label,
  value,
  options,
  onSelect,
}: {
  label: string;
  value?: string;
  options: FilterOption[];
  onSelect: (value: string | undefined) => void;
}) {
  const [visible, setVisible] = useState(false);
  const selected = options.find((option) => option.value === value);

  return (
    <Menu
      visible={visible}
      onDismiss={() => setVisible(false)}
      anchor={
        <Chip selected={Boolean(value)} icon="chevron-down" onPress={() => setVisible(true)} style={styles.filterChip}>
          {selected?.label ?? label}
        </Chip>
      }
    >
      <Menu.Item
        title={STR.common.all}
        onPress={() => {
          onSelect(undefined);
          setVisible(false);
        }}
      />
      {options.map((option) => (
        <Menu.Item
          key={option.value}
          title={option.label}
          onPress={() => {
            onSelect(option.value);
            setVisible(false);
          }}
        />
      ))}
    </Menu>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  filterPanel: { flexGrow: 0, maxHeight: '55%' },
  filters: { paddingHorizontal: spacing.lg, paddingBottom: spacing.sm, gap: spacing.sm, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' },
  breadcrumb: { flexDirection: 'row', gap: spacing.xs, alignItems: 'center' },
  projectLink: { maxWidth: '45%', minHeight: layout.touchTarget, justifyContent: 'center' }, boardName: { flex: 1 },
  scope: { flexDirection: 'row', gap: spacing.sm, flexWrap: 'wrap' },
  statuses: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  statusButton: { flexGrow: 1, flexBasis: '45%', borderRadius: radius.md },
  statusContent: { flexDirection: 'row', gap: spacing.sm, alignItems: 'center', padding: spacing.md, minHeight: layout.touchTarget },
  statusLabel: { flex: 1, fontSize: 13, fontWeight: '600' },
  search: { borderRadius: radius.lg },
  searchInput: { fontSize: 14 },
  chipRow: { gap: spacing.xs, paddingRight: spacing.lg },
  filterChip: { borderRadius: 999 },
  skeleton: { paddingTop: spacing.sm },
  list: { paddingHorizontal: spacing.lg, paddingBottom: 120 },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, paddingVertical: spacing.sm },
  dot: { width: 8, height: 8, borderRadius: 4 },
  sectionTitle: { flex: 1, fontWeight: '700' },
  fab: { position: 'absolute', right: spacing.lg, bottom: spacing.lg, borderRadius: radius.pill },
});
