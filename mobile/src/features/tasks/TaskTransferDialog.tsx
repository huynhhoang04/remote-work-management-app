import React, { useMemo, useRef, useState } from 'react';
import { Button, Dialog, Portal } from 'react-native-paper';
import { tasksApi } from '@/api/tasks';
import { normalizeError } from '@/api/errors';
import { AssigneeDialog } from '@/components/AssigneeDialog';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useMembers } from '@/features/projects/hooks';
import type { TaskDto } from '@/types/api';
import { createClientMessageId } from '@/utils/id';
import { STR } from '@/utils/constants';
import { useSetTaskAssignees } from './hooks';

/** Chuyển người thực hiện với version và request id giữ ổn định khi gửi lại. */
export function TaskTransferDialog({ task, onClose }: { task: TaskDto; onClose: () => void }) {
  const members = useMembers(task.projectId);
  const mutation = useSetTaskAssignees(task.projectId);
  const { show } = useSnackbar();
  const [latest, setLatest] = useState(task);
  const initialIds = useMemo(() => task.assignees.map((item) => item.userId), [task]);
  const receipt = useRef<{ fingerprint: string; requestId: string } | null>(null);

  async function confirm(assigneeIds: string[], reason: string) {
    const fingerprint = JSON.stringify({ assigneeIds, reason, version: latest.version });
    if (receipt.current?.fingerprint !== fingerprint) {
      receipt.current = { fingerprint, requestId: createClientMessageId() };
    }
    try {
      await mutation.mutateAsync({ taskId: task.id, assigneeIds, reason, version: latest.version, clientRequestId: receipt.current.requestId });
      show(STR.common.saved);
      onClose();
    } catch (error) {
      const parsed = normalizeError(error);
      show(parsed.message);
      if (parsed.code === 'TASK_VERSION_CONFLICT') {
        try { setLatest(await tasksApi.get(task.id)); } catch { show(STR.networkError); }
      }
    }
  }

  if (members.isPending || members.isError) {
    return <Portal><Dialog visible onDismiss={onClose}><Dialog.Title>{STR.tasks.selectAssignees}</Dialog.Title><Dialog.Content><StateView status={members.isPending ? 'loading' : 'error'} errorText={normalizeError(members.error).message} onRetry={() => members.refetch()} /></Dialog.Content><Dialog.Actions><Button onPress={onClose}>{STR.common.close}</Button></Dialog.Actions></Dialog></Portal>;
  }

  return <AssigneeDialog visible projectId={task.projectId} members={members.data ?? []}
    selectedIds={initialIds} originalIds={latest.assignees.map((item) => item.userId)}
    startDate={latest.startDate} deadline={latest.deadline} submitting={mutation.isPending}
    onClose={onClose} onConfirm={confirm} />;
}
