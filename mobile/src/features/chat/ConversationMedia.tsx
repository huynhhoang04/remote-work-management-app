import React from 'react';
import { Image, Linking, StyleSheet, View } from 'react-native';
import { useInfiniteQuery } from '@tanstack/react-query';
import { Button, List, Text, useTheme } from 'react-native-paper';
import { chatApi } from '@/api/chat';
import { authImageSource, filesApi } from '@/api/files';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import type { FileDto } from '@/types/api';
import { spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';

/** Trang nội dung đã gửi theo quyền hội thoại hiện tại; link chỉ cho HTTP/HTTPS. */
export function ConversationMedia({ id, kind }: { id: string; kind: 'IMAGE' | 'FILE' | 'LINK' }) {
  const theme = useTheme();
  const { show } = useSnackbar();
  const files = useInfiniteQuery({ queryKey: ['chat-media', id, kind], queryFn: ({ pageParam }) => chatApi.media(id, kind === 'IMAGE' ? 'IMAGE' : 'FILE', pageParam), initialPageParam: 0, getNextPageParam: (page) => page.number + 1 >= page.totalPages ? undefined : page.number + 1, enabled: kind !== 'LINK' });
  const links = useInfiniteQuery({ queryKey: ['chat-links', id], queryFn: ({ pageParam }) => chatApi.links(id, pageParam), initialPageParam: 0, getNextPageParam: (page) => page.number + 1 >= page.totalPages ? undefined : page.number + 1, enabled: kind === 'LINK' });
  const query = kind === 'LINK' ? links : files;
  async function download(file: FileDto) { try { await filesApi.downloadAndShare(file); } catch (error) { show(normalizeError(error).message); } }
  async function open(url: string) { try { await Linking.openURL(url); } catch { show(STR.networkError); } }
  if (query.isPending) return <StateView status="loading" />;
  if (query.isError) return <StateView status="error" errorText={normalizeError(query.error).message} onRetry={() => query.refetch()} />;
  const empty = query.data?.pages.every((page) => !page.content.length);
  return <View>
    {empty ? <StateView status="empty" emptyText={STR.chat.contentEmpty} /> : kind === 'LINK' ? links.data?.pages.flatMap((page) => page.content).flatMap((message) => {
      const urls = message.botEvent ? (message.botEvent.eventUrl ? [message.botEvent.eventUrl] : []) : [...new Set(message.content.match(/https?:\/\/[^\s<>"']+/gi) ?? [])];
      return urls.map((url) => <List.Item key={`${message.id}-${url}`} title={url} titleNumberOfLines={2} description={message.senderName || STR.chat.botName} left={(props) => <List.Icon {...props} icon="link-variant" />} onPress={() => void open(url)} />);
    }) : files.data?.pages.flatMap((page) => page.content).map((file) => <View key={file.id} style={styles.item}>
      {kind === 'IMAGE' ? <Image source={authImageSource(file.url)} style={styles.image} resizeMode="cover" /> : null}
      <Button icon="download" onPress={() => void download(file)}>{file.name}</Button>
      <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>{Math.ceil(file.size / 1024)} KB</Text>
    </View>)}
    {query.hasNextPage ? <Button loading={query.isFetchingNextPage} onPress={() => void query.fetchNextPage()}>{STR.chat.loadMore}</Button> : null}
  </View>;
}
const styles = StyleSheet.create({ item: { padding: spacing.sm }, image: { width: '100%', height: 200 } });
