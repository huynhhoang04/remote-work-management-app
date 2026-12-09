import { router, Stack } from 'expo-router';
import React, { useMemo, useState } from 'react';
import { FlatList, StyleSheet, View } from 'react-native';
import { useQuery } from '@tanstack/react-query';
import { Avatar, Button, Searchbar, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { chatApi } from '@/api/chat';
import { authImageSource } from '@/api/files';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { useCreateDirectConversation } from '@/features/chat/hooks';
import { useSnackbar } from '@/components/SnackbarProvider';
import { spacing } from '@/theme/tokens';
import { initials } from '@/utils/format';
import { STR } from '@/utils/constants';

/** Chọn đúng một đồng đội từ mọi dự án chung, không có chat nhóm nhỏ. */
export default function NewChatScreen() {
  const theme = useTheme();
  const { show } = useSnackbar();
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<string | null>(null);
  const candidates = useQuery({ queryKey: ['direct-candidates'], queryFn: () => chatApi.candidates() });
  const create = useCreateDirectConversation();
  const filtered = useMemo(() => candidates.data?.filter((item) => `${item.fullName} ${item.projectNames.join(' ')}`.toLocaleLowerCase().includes(query.toLocaleLowerCase().trim())) ?? [], [candidates.data, query]);
  async function openChat() {
    if (!selected) return;
    try { const conversation = await create.mutateAsync(selected); router.replace(`/chat/${conversation.id}`); }
    catch (error) { show(normalizeError(error).message); }
  }
  return <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
    <Stack.Screen options={{ title: STR.chat.newDirect }} />
    <Text style={{ color: theme.colors.onSurfaceVariant }}>{STR.chat.candidateHint}</Text>
    <Searchbar placeholder={STR.chat.candidateSearch} value={query} onChangeText={setQuery} />
    {candidates.isPending ? <StateView status="loading" /> : candidates.isError ? <StateView status="error" errorText={normalizeError(candidates.error).message} onRetry={() => candidates.refetch()} /> :
      <FlatList data={filtered} keyExtractor={(item) => item.userId} ListEmptyComponent={<StateView status="empty" emptyText={STR.projects.noMembers} />}
        renderItem={({ item }) => <TouchableRipple onPress={() => setSelected(item.userId)} style={{ backgroundColor: selected === item.userId ? theme.colors.secondaryContainer : theme.colors.background }}>
          <View style={styles.row}>
            {item.avatarUrl ? <Avatar.Image size={40} source={authImageSource(item.avatarUrl)!} /> : <Avatar.Text size={40} label={initials(item.fullName)} />}
            <View style={styles.flex}><Text variant="titleSmall">{item.fullName}</Text><Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>{item.projectNames.join(' · ')}</Text></View>
            <Avatar.Icon size={28} icon={selected === item.userId ? 'check-circle' : 'circle-outline'} style={{ backgroundColor: 'transparent' }} color={selected === item.userId ? theme.colors.primary : theme.colors.onSurfaceVariant} />
          </View>
        </TouchableRipple>} />}
    <Button mode="contained" disabled={!selected || create.isPending} loading={create.isPending} onPress={() => void openChat()}>{STR.chat.newDirect}</Button>
  </View>;
}
const styles = StyleSheet.create({ screen: { flex: 1, padding: spacing.lg, gap: spacing.md }, flex: { flex: 1 }, row: { flexDirection: 'row', alignItems: 'center', gap: spacing.md, padding: spacing.md } });
