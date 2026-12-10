import { router, Stack, useLocalSearchParams } from 'expo-router';
import React, { useEffect, useState } from 'react';
import { Alert, ScrollView, StyleSheet, View } from 'react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Button, Switch, Text, TextInput, useTheme } from 'react-native-paper';
import { ConversationMedia } from '@/features/chat/ConversationMedia';
import { chatApi } from '@/api/chat';
import { normalizeError } from '@/api/errors';
import { MemberRow } from '@/components/MemberRow';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useConversation } from '@/features/chat/hooks';
import { useMembers, useProject } from '@/features/projects/hooks';
import { channelNameSchema } from '@/schemas/project';
import { spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';

/** Thông tin kênh, thành viên dự án và quản lý tên/xóa theo vai trò. */
export default function ConversationSettingsScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const theme = useTheme();
  const queryClient = useQueryClient();
  const { show } = useSnackbar();
  const conversation = useConversation(id);
  const projectId = conversation.data?.projectId ?? '';
  const project = useProject(projectId);
  const members = useMembers(projectId);
  const [name, setName] = useState('');
  const [tab, setTab] = useState<'MEMBER' | 'IMAGE' | 'LINK' | 'FILE'>('MEMBER');
  const canManage = project.data?.role === 'OWNER' || project.data?.role === 'ADMIN';

  useEffect(() => {
    setName(conversation.data?.name ?? '');
  }, [conversation.data?.name]);

  async function refresh() {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['conversation', id] }),
      queryClient.invalidateQueries({ queryKey: ['conversations'] }),
      queryClient.invalidateQueries({ queryKey: ['channels', projectId] }),
    ]);
  }

  const update = useMutation({
    mutationFn: () => chatApi.updateChannel(id, name.trim(), conversation.data!.version!),
    onSuccess: async () => { await refresh(); show(STR.common.saved); },
    onError: (error) => { show(normalizeError(error).message); void refresh(); },
  });
  const preference = useMutation({
    mutationFn: (muted: boolean) => chatApi.preference(id, muted),
    onSuccess: async (value) => { queryClient.setQueryData(['conversation', id], value); await queryClient.invalidateQueries({ queryKey: ['conversations'] }); },
    onError: (error) => show(normalizeError(error).message),
  });
  const remove = useMutation({
    mutationFn: () => chatApi.deleteChannel(id, conversation.data!.version!),
    onSuccess: async () => { await refresh(); router.replace(`/projects/${projectId}`); },
    onError: (error) => show(normalizeError(error).message),
  });

  function confirmDelete() {
    Alert.alert(STR.common.delete, STR.common.deleteConfirm, [
      { text: STR.cancel, style: 'cancel' },
      { text: STR.common.delete, style: 'destructive', onPress: () => remove.mutate() },
    ]);
  }

  if (conversation.isPending) return <StateView status="loading" />;
  if (conversation.isError) return <StateView status="error" errorText={normalizeError(conversation.error).message} onRetry={() => conversation.refetch()} />;

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <Stack.Screen options={{ title: STR.projects.manageResource }} />
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <Text variant="headlineSmall" style={styles.title}>{conversation.data.name}</Text>
        {canManage ? (
          <>
            <TextInput mode="outlined" label={STR.projects.channelName} value={name} onChangeText={setName} maxLength={80} />
            <Button mode="contained" disabled={!channelNameSchema.safeParse(name).success || remove.isPending} loading={update.isPending} onPress={() => update.mutate()}>{STR.save}</Button>
            {!conversation.data.defaultChannel ? <Button textColor={theme.colors.error} loading={remove.isPending} disabled={update.isPending} onPress={confirmDelete}>{STR.common.delete}</Button> : null}
          </>
        ) : null}
        {conversation.data.type === 'GROUP' ? <Button icon="calendar-clock-outline" mode="contained-tonal" onPress={() => router.push(`/chat/${id}/reminders`)}>{STR.bot.title}</Button> : null}
        {conversation.data.peerId ? <Button icon="account-outline" onPress={() => router.push(`/users/${conversation.data.peerId}`)}>{STR.account.profileTitle}</Button> : null}
        <View style={styles.preference}><Text style={styles.flex}>{STR.chat.mute}</Text><Switch accessibilityLabel={STR.chat.mute} value={conversation.data.muted ?? false} disabled={preference.isPending} onValueChange={(value) => preference.mutate(value)} /></View>
        <View style={styles.tabs}>{([['MEMBER', STR.chat.members], ['IMAGE', STR.chat.media], ['LINK', STR.chat.links], ['FILE', STR.chat.files]] as const).map(([key, label]) => <Button key={key} compact mode={tab === key ? 'contained-tonal' : 'text'} onPress={() => setTab(key)}>{label}</Button>)}</View>
        {tab !== 'MEMBER' ? <ConversationMedia id={id} kind={tab} /> : conversation.data.type === 'GROUP' ? (
          <>
            <Text variant="titleMedium" style={styles.title}>{STR.projects.membersTitle}</Text>
            {members.isPending ? <StateView status="loading" /> : members.isError ? <StateView status="error" errorText={normalizeError(members.error).message} onRetry={() => members.refetch()} /> : members.data?.map((member) => <MemberRow key={member.userId} member={member} onPress={() => router.push(`/users/${member.userId}`)} />)}
          </>
        ) : null}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl },
  flex: { flex: 1 },
  tabs: { flexDirection: 'row', flexWrap: 'wrap' },
  preference: { flexDirection: 'row', alignItems: 'center' },
  title: { fontWeight: '700', marginTop: spacing.sm },
});
