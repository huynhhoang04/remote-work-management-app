import * as Clipboard from 'expo-clipboard';
import React, { useRef, useState } from 'react';
import { ScrollView, View } from 'react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Button, Dialog, HelperText, Portal, Text, TextInput, useTheme } from 'react-native-paper';
import { z } from 'zod';
import { projectsApi } from '@/api/projects';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { InviteCard } from '@/components/InviteCard';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useCreateInvite, useInvites, useRevokeInvite } from './hooks';
import { createClientMessageId } from '@/utils/id';
import { STR } from '@/utils/constants';
import { layout, spacing } from '@/theme/tokens';
import type { InviteDto } from '@/types/api';

/** Một nút thêm thành viên mở mã mời/email. Receipt giữ nguyên khi retry lỗi mạng. */
export function ProjectInviteDialog({ projectId, onDismiss }: { projectId: string; onDismiss: () => void }) {
  const theme = useTheme(); const { show } = useSnackbar(); const client = useQueryClient();
  const invites = useInvites(projectId, true); const create = useCreateInvite(projectId); const revoke = useRevokeInvite(projectId);
  const [mode, setMode] = useState('code'); const [email, setEmail] = useState(''); const [error, setError] = useState('');
  const receipt = useRef({ email: '', id: '' }); const resendReceipt = useRef<Record<string, string>>({});
  const refresh = () => client.invalidateQueries({ queryKey: ['projects', projectId, 'invites'] });
  const send = useMutation({ mutationFn: async () => {
    const normalized = email.trim().toLowerCase();
    if (receipt.current.email !== normalized || !receipt.current.id) receipt.current = { email: normalized, id: createClientMessageId() };
    return projectsApi.emailInvite(projectId, normalized, receipt.current.id);
  }, onSuccess: async () => { receipt.current = { email: '', id: '' }; setEmail(''); setError(''); await refresh(); show(STR.emailInvite.queued); }, onError: (err) => setError(normalizeError(err).message) });
  const resend = useMutation({ mutationFn: (inviteId: string) => {
    resendReceipt.current[inviteId] ||= createClientMessageId();
    return projectsApi.resendEmailInvite(projectId, inviteId, resendReceipt.current[inviteId]);
  }, onSuccess: async (_value, id) => { delete resendReceipt.current[id]; await refresh(); show(STR.emailInvite.queued); }, onError: (err, id) => { if (normalizeError(err).status === 429) delete resendReceipt.current[id]; show(normalizeError(err).message); } });
  const states = { PENDING: STR.emailInvite.pending, SENDING: STR.emailInvite.sending, SENT: STR.emailInvite.sent, FAILED: STR.emailInvite.failed, CANCELLED: STR.emailInvite.cancelled };
  const emailItems = invites.data?.filter((item) => item.targetEmail) || [];
  function row(item: InviteDto) {
    const expired = Boolean(item.expiresAt && new Date(item.expiresAt).getTime() <= Date.now());
    const pending = item.emailDeliveryState === 'PENDING' || item.emailDeliveryState === 'SENDING';
    return <View key={item.id} style={{ paddingVertical: spacing.md, gap: spacing.sm, borderTopWidth: 1, borderColor: theme.colors.outlineVariant }}>
      <Text variant="titleSmall">{item.targetEmail}</Text><Text>{expired ? STR.emailInvite.expired : item.emailDeliveryState ? states[item.emailDeliveryState] : '—'}</Text>
      {item.lastError ? <Text style={{ color: theme.colors.error }}>{item.lastError}</Text> : null}
      {item.nextResendAt ? <Text variant="bodySmall">{STR.emailInvite.retryAt} {new Date(item.nextResendAt).toLocaleTimeString('vi-VN')}</Text> : null}
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}><AppButton label={STR.emailInvite.resend} variant="outline" loading={resend.isPending && resend.variables === item.id} disabled={expired || pending || resend.isPending} onPress={() => resend.mutate(item.id)} />
        <AppButton label={STR.projects.revokeInviteCta} variant="text" disabled={revoke.isPending} onPress={() => revoke.mutate(item.id, { onError: (err) => show(normalizeError(err).message) })} /></View>
    </View>;
  }
  return <Portal><Dialog visible onDismiss={onDismiss} style={{ maxHeight: '85%', maxWidth: layout.contentMaxWidth, width: '92%', alignSelf: 'center' }}>
    <Dialog.Title>{STR.projects.addMember}</Dialog.Title>
    <Dialog.ScrollArea><ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ paddingVertical: spacing.lg, gap: spacing.md }}>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap' }}><Button mode={mode === 'code' ? 'contained-tonal' : 'text'} onPress={() => setMode('code')}>{STR.emailInvite.code}</Button><Button mode={mode === 'email' ? 'contained-tonal' : 'text'} onPress={() => setMode('email')}>{STR.emailInvite.email}</Button></View>
      {invites.isPending ? <StateView status="loading" /> : invites.isError ? <StateView status="error" errorText={normalizeError(invites.error).message} onRetry={() => invites.refetch()} /> : mode === 'code' ?
        <InviteCard invite={invites.data?.find((item) => !item.targetEmail && (!item.expiresAt || new Date(item.expiresAt).getTime() > Date.now()))} canManage creating={create.isPending}
          onCreate={() => create.mutate(undefined, { onError: (err) => show(normalizeError(err).message) })} onCopy={(code) => { void Clipboard.setStringAsync(code); show(STR.projects.copied); }}
          onRevoke={(id) => revoke.mutate(id, { onError: (err) => show(normalizeError(err).message) })} /> : <>
          <Text>{STR.emailInvite.hint}</Text><TextInput mode="outlined" label={STR.emailInvite.address} value={email} onChangeText={(v) => { setEmail(v); setError(''); }} keyboardType="email-address" autoCapitalize="none" autoCorrect={false} maxLength={255} error={Boolean(error)} editable={!send.isPending} />
          {error ? <HelperText type="error">{error}</HelperText> : null}
          <AppButton label={STR.emailInvite.send} icon="email-outline" loading={send.isPending} onPress={() => { if (!z.email().safeParse(email.trim()).success) setError(STR.emailInvite.invalid); else send.mutate(); }} />
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>{STR.emailInvite.cooldown}</Text>
          {emailItems.length ? emailItems.map(row) : <Text>{STR.emailInvite.empty}</Text>}
        </>}
    </ScrollView></Dialog.ScrollArea><Dialog.Actions><Button onPress={onDismiss}>{STR.common.close}</Button></Dialog.Actions>
  </Dialog></Portal>;
}
