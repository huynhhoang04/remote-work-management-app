import dayjs from 'dayjs';
import React, { useEffect, useMemo, useState } from 'react';
import { useQueries } from '@tanstack/react-query';
import { Button, Text, TextInput, useTheme } from 'react-native-paper';
import { scheduleApi } from '@/api/schedule';
import type { MemberDto } from '@/types/api';
import { assignmentWindows } from '@/utils/availability';
import { STR } from '@/utils/constants';
import { spacing } from '@/theme/tokens';
import { MultiSelectDialog } from './MultiSelectDialog';

interface Props {
  visible: boolean;
  projectId: string;
  members: MemberDto[];
  selectedIds: string[];
  originalIds?: string[];
  initialReason?: string;
  startDate?: string | null;
  deadline?: string | null;
  submitting?: boolean;
  onClose: () => void;
  onConfirm: (ids: string[], reason: string) => void | Promise<void>;
}

/** Chọn thành viên kèm free/busy và lý do chuyển người thực hiện. */
export function AssigneeDialog({ visible, projectId, members, selectedIds, originalIds = [], initialReason = '', startDate, deadline, submitting = false, onClose, onConfirm }: Props) {
  const theme = useTheme();
  const [reason, setReason] = useState(initialReason);
  const [reasonError, setReasonError] = useState(false);
  const [checking, setChecking] = useState(false);
  useEffect(() => {
    if (visible) { setReason(initialReason); setReasonError(false); }
  }, [visible, initialReason]);

  const windows = useMemo(() => assignmentWindows(startDate, deadline), [startDate, deadline]);
  const groups = useMemo(() => {
    const result: string[][] = [];
    const ids = members.map((member) => member.userId).sort();
    for (let index = 0; index < ids.length; index += 50) result.push(ids.slice(index, index + 50));
    return result;
  }, [members]);
  const queries = useQueries({
    queries: groups.flatMap((ids) => windows.map((window) => ({
      queryKey: ['availability', projectId, window.from, window.to, ids],
      queryFn: () => scheduleApi.availability(projectId, ids, window.from, window.to),
      enabled: visible && Boolean(projectId), staleTime: 15000, retry: false,
    }))),
  });
  const pending = queries.some((query) => query.isPending);
  const failed = queries.some((query) => query.isError);
  const checkedAt = queries
    .map((query) => query.data?.checkedAt)
    .filter((value): value is string => Boolean(value))
    .sort()
    .at(-1);
  const options = members.map((member) => {
    const intervals = queries.flatMap((query) => query.data?.members.find((item) => item.userId === member.userId)?.busyIntervals ?? []);
    const summaries = [...new Set(intervals.map((interval) => `${dayjs(interval.startTime).format('DD/MM HH:mm')}–${dayjs(interval.endTime).format('DD/MM HH:mm')}`))];
    let description = STR.schedule.available as string;
    if (!windows.length) description = STR.schedule.chooseWindow;
    else if (summaries.length) description = `${STR.schedule.busy} · ${summaries.join(', ')}`;
    else if (failed) description = STR.schedule.unavailable;
    else if (pending) description = STR.schedule.checking;
    return { id: member.userId, label: member.fullName, description };
  });

  async function confirm(ids: string[]) {
    const removed = originalIds.some((id) => !ids.includes(id));
    if (removed && !reason.trim()) { setReasonError(true); return; }
    setChecking(true);
    try {
      await Promise.allSettled(queries.map((query) => query.refetch({ cancelRefetch: false })));
      await onConfirm(ids, reason.trim());
    } finally {
      setChecking(false);
    }
  }

  return (
    <MultiSelectDialog visible={visible} title={STR.tasks.selectAssignees} options={options} selectedIds={selectedIds}
      onClose={onClose} onConfirm={(ids) => { void confirm(ids); }} loading={checking || submitting}
      confirmLabel={failed && !pending ? STR.schedule.continueAssign : undefined}
      helper={<>
        <Text style={{ color: theme.colors.onSurfaceVariant }}>{STR.schedule.canAssign}</Text>
        {pending ? <Text style={{ color: theme.colors.onSurfaceVariant }}>{STR.schedule.checkingWindows}</Text> : null}
        {checkedAt ? <Text style={{ color: theme.colors.onSurfaceVariant }}>{STR.schedule.checkedAt} {dayjs(checkedAt).format('DD/MM HH:mm')}</Text> : null}
        {failed ? <><Text style={{ color: theme.colors.error }}>{STR.schedule.unavailable}</Text><Button onPress={() => { void Promise.allSettled(queries.map((query) => query.refetch())); }}>{STR.retry}</Button></> : null}
      </>}
    >
      {originalIds.length ? <TextInput mode="outlined" label={STR.tasks.assignmentReason} value={reason} onChangeText={(value) => { setReason(value); setReasonError(false); }} maxLength={1000} multiline error={reasonError} /> : null}
      {reasonError ? <Text style={{ color: theme.colors.error }}>{STR.tasks.reasonRequired}</Text> : null}
    </MultiSelectDialog>
  );
}
