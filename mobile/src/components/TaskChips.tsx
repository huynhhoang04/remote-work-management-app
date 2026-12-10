import React from 'react';
import { StyleSheet, View } from 'react-native';
import { Chip, Text, useTheme } from 'react-native-paper';
import { priorityInk, radius, spacing, statusInk } from '../theme/tokens';
import type { LabelDto, TaskPriority, TaskStatus } from '../types/api';
import { STR } from '../utils/constants';

export function TaskStatusChip({ status }: { status: TaskStatus | string }) {
  const theme = useTheme();
  const color = (statusInk[theme.dark ? 'dark' : 'light'] as Record<string, string>)[status] ?? theme.colors.onSurfaceVariant;
  return (
    <Chip compact textStyle={[styles.text, { color }]} style={[styles.chip, { backgroundColor: `${color}1A` }]}>
      {(STR.tasks.statuses as Record<string, string>)[status] ?? status}
    </Chip>
  );
}

export function TaskPriorityChip({ priority }: { priority: TaskPriority | string }) {
  const theme = useTheme();
  const color = (priorityInk[theme.dark ? 'dark' : 'light'] as Record<string, string>)[priority] ?? theme.colors.onSurfaceVariant;
  return (
    <Chip compact textStyle={[styles.text, { color }]} style={[styles.chip, { backgroundColor: `${color}1A` }]}>
      {(STR.tasks.priorities as Record<string, string>)[priority] ?? priority}
    </Chip>
  );
}

export function LabelChip({ label }: { label: LabelDto }) {
  const theme = useTheme();
  return (
    <View style={[styles.label, { backgroundColor: `${label.color}22`, borderColor: `${label.color}55` }]}>
      <View style={[styles.dot, { backgroundColor: label.color }]} />
      <Text variant="labelSmall" style={{ color: theme.colors.onSurface }} numberOfLines={1}>
        {label.name}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  chip: { alignSelf: 'flex-start', borderRadius: radius.pill },
  text: { fontSize: 11, fontWeight: '600' },
  label: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    borderRadius: radius.pill,
    borderWidth: StyleSheet.hairlineWidth,
    paddingHorizontal: spacing.sm,
    paddingVertical: 2,
    alignSelf: 'flex-start',
  },
  dot: { width: 6, height: 6, borderRadius: 3 },
});
