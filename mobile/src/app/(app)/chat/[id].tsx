import * as Clipboard from 'expo-clipboard';
import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, AppState, FlatList, Linking, KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View } from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, Chip, Dialog, Icon, IconButton, Portal, Surface, Text, TextInput, TouchableRipple, useTheme } from 'react-native-paper';
import { chatApi } from '@/api/chat';
import { filesApi } from '@/api/files';
import { tasksApi } from '@/api/tasks';
import { ApiError, normalizeError } from '@/api/errors';
import { parseStompBody, realtime } from '@/api/ws';
import { MessageBubble } from '@/components/MessageBubble';
import { useSnackbar } from '@/components/SnackbarProvider';
import { StateView } from '@/components/StateView';
import { removeMessageFromCache, upsertMessageToCache, useConversation, useMarkConversationRead, useMessages, useSendMessage } from '@/features/chat/hooks';
import { useMembers } from '@/features/projects/hooks';
import { useSession } from '@/store/session';
import { radius, spacing } from '@/theme/tokens';
import { MENTION_COLORS } from '@/theme/avatarPools';
import type { FileDto, MessageDto, ReactionDto, ReadReceiptDto } from '@/types/api';
import { STR } from '@/utils/constants';
import { createClientMessageId } from '@/utils/id';
import { pickDocument, pickImage } from '@/utils/pickers';

const ALL_EMOJI: { char: string; name: string }[] = require('emoji.json');
const REACTIONS = [['thumbsup', '👍'], ['heart', '❤️'], ['laugh', '😂'], ['tada', '🎉'], ['eyes', '👀'], ['check', '✅']] as const;

type MentionKind = 'everyone' | 'user' | 'task' | 'ai';
interface MentionOption {
  key: string;
  kind: MentionKind;
  id?: string;
  label: string;
  insert: string;
  description: string;
  icon: string;
  color: string;
}
interface ActiveMention {
  start: number;
  end: number;
  query: string;
}

/** Bỏ dấu tiếng Việt để tìm thành viên/task dễ hơn. */
function fold(value: string): string {
  return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
}

/** Chat căn trái, nhận realtime; gửi HTTP có ACK và idempotency chung với STOMP. */
export default function ChatRoomScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const theme = useTheme();
  const { show } = useSnackbar();
  const { user } = useSession();
  const cache = useQueryClient();
  const list = useRef<FlatList<MessageDto>>(null);
  const conversation = useConversation(id);
  const messages = useMessages(id);
  const send = useSendMessage(id);
  const markRead = useMarkConversationRead();
  const [text, setText] = useState('');
  const [activeMention, setActiveMention] = useState<ActiveMention | null>(null);
  const [mentions, setMentions] = useState<MentionOption[]>([]);
  const [files, setFiles] = useState<FileDto[]>([]);
  const [reply, setReply] = useState<MessageDto | null>(null);
  const [action, setAction] = useState<MessageDto | null>(null);
  const [emoji, setEmoji] = useState(false);
  const [attachmentMenu, setAttachmentMenu] = useState(false);
  const [connected, setConnected] = useState(realtime.isConnected);
  const [aiPending, setAiPending] = useState(false);
  const aiTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const [atBottom, setAtBottom] = useState(true);
  const [incoming, setIncoming] = useState(0);
  const [focused, setFocused] = useState(false);
  const [foreground, setForeground] = useState(AppState.currentState === 'active');
  const [otherReadId, setOtherReadId] = useState<string | null>(null);
  const receipt = useRef<{ fingerprint: string; id: string } | null>(null);
  const lastMarked = useRef<string | null>(null);
  const seenMessages = useRef(new Set<string>());
  const isReading = useRef(false);
  isReading.current = focused && foreground && atBottom;
  const readOnly = !conversation.data || conversation.data.canSend === false;
  const canMention = conversation.data?.type === 'GROUP' && !readOnly;
  const projectId = conversation.data?.projectId ?? '';
  const members = useMembers(canMention ? projectId : '');
  const tasks = useQuery({
    queryKey: ['tasks', projectId],
    queryFn: () => tasksApi.list(projectId),
    enabled: canMention && Boolean(activeMention) && Boolean(projectId),
    staleTime: 30000,
  });
  const mentionOptions = useMemo(() => {
    if (!activeMention || !canMention) return [];
    const query = fold(activeMention.query);
    const options: MentionOption[] = [];
    if (!query || fold(STR.chat.mentionEveryone).includes(query) || 'everyone'.includes(query)) {
      options.push({ key: 'everyone', kind: 'everyone', label: STR.chat.mentionEveryone, insert: '@everyone ', description: STR.chat.mentionEveryoneHint, icon: 'account-group', color: MENTION_COLORS.everyone });
    }
    if (!query || fold(STR.chat.mentionAi).includes(query) || 'ai'.includes(query) || 'trolyai'.includes(query)) {
      options.push({ key: 'ai', kind: 'ai', label: STR.chat.mentionAi, insert: '@TroLyAI ', description: STR.chat.mentionAiHint, icon: 'sparkles-outline', color: MENTION_COLORS.ai });
    }
    (members.data ?? [])
      .filter((member) => member.userId !== user?.id)
      .filter((member) => !query || fold(member.fullName).includes(query))
      .slice(0, 8)
      .forEach((member) => options.push({ key: `user-${member.userId}`, kind: 'user', id: member.userId, label: member.fullName, insert: `@${member.fullName} `, description: STR.chat.mentionMember, icon: 'account', color: MENTION_COLORS.user }));
    (tasks.data ?? [])
      .filter((task) => !query || fold(task.title).includes(query))
      .slice(0, 8)
      .forEach((task) => options.push({ key: `task-${task.id}`, kind: 'task', id: task.id, label: task.title, insert: `@${task.title} `, description: STR.chat.mentionTask, icon: 'clipboard-text-outline', color: MENTION_COLORS.task }));
    return options;
  }, [activeMention, canMention, members.data, tasks.data, user?.id]);
  const chronological = useMemo(() => [...(messages.data?.pages ?? [])].reverse().flat(), [messages.data]);
  const display = useMemo(() => [...chronological].reverse(), [chronological]);
  const byId = useMemo(() => new Map(chronological.map((message) => [message.id, message])), [chronological]);
  const readSet = useMemo(() => {
    const index = chronological.findIndex((item) => item.id === otherReadId);
    return new Set(index < 0 ? [] : chronological.slice(0, index + 1).map((item) => item.id));
  }, [chronological, otherReadId]);

  useEffect(() => { chronological.forEach((message) => seenMessages.current.add(message.id)); }, [chronological]);
  useEffect(() => { seenMessages.current.clear(); lastMarked.current = null; }, [id]);
  useEffect(() => () => { if (aiTimer.current) clearTimeout(aiTimer.current); }, []);

  useFocusEffect(useCallback(() => {
    setFocused(true);
    void cache.invalidateQueries({ queryKey: ['conversation', id] });
    void cache.invalidateQueries({ queryKey: ['messages', id] });
    return () => setFocused(false);
  }, [cache, id]));
  useEffect(() => { const subscription = AppState.addEventListener('change', (state) => setForeground(state === 'active')); return () => subscription.remove(); }, []);
  useEffect(() => realtime.onConnectionChange((value) => {
    setConnected(value);
    if (value) { void cache.invalidateQueries({ queryKey: ['messages', id] }); void cache.invalidateQueries({ queryKey: ['conversation', id] }); }
  }), [cache, id]);

  useEffect(() => {
    if (!focused || !foreground) return;
    realtime.start();
    const unsubscribe = realtime.subscribe(`/topic/conversations.${id}`, (frame) => {
      const payload = parseStompBody<MessageDto | ReadReceiptDto>(frame);
      if (!payload) return;
      if ('lastReadMessageId' in payload) { if (payload.userId !== user?.id) setOtherReadId(payload.lastReadMessageId); return; }
      if (!payload.id || payload.conversationId !== id) return;
      const alreadySeen = seenMessages.current.has(payload.id);
      seenMessages.current.add(payload.id);
      upsertMessageToCache(cache, payload, id);
      if (payload.kind === 'AI') {
        setAiPending(false);
        if (aiTimer.current) clearTimeout(aiTimer.current);
      }
      if (!alreadySeen && !isReading.current && payload.senderId !== user?.id) setIncoming((count) => count + 1);
      void cache.invalidateQueries({ queryKey: ['conversations'] });
    });
    const events = realtime.subscribe(`/topic/conversations.${id}.events`, (frame) => {
      const payload = parseStompBody<{ eventType: string; resourceId: string; payload: ReactionDto[] }>(frame);
      if (payload?.eventType === 'REACTION_CHANGED') {
        void cache.invalidateQueries({ queryKey: ['messages', id] });
      } else void cache.invalidateQueries({ queryKey: ['conversation', id] });
    });
    return () => { unsubscribe(); events(); };
  }, [cache, focused, foreground, id, user?.id]);

  const newest = display[0]?.id;
  const mark = markRead.mutate;
  useEffect(() => {
    if (!focused || !foreground || !atBottom || !newest || newest.startsWith('local-') || newest === lastMarked.current) return;
    lastMarked.current = newest;
    setIncoming(0);
    mark({ conversationId: id, lastReadMessageId: newest }, { onError: () => { lastMarked.current = null; } });
  }, [atBottom, focused, foreground, id, mark, newest]);

  const upload = useMutation({
    mutationFn: async (source: 'image' | 'file') => {
      const file = source === 'image' ? await pickImage() : await pickDocument();
      if (!file) return null;
      if (files.length >= 10 || (file.size ?? 0) > 10 * 1024 * 1024) throw new ApiError('MESSAGE_ATTACHMENT_INVALID', STR.chat.maxAttachments);
      return chatApi.upload(id, file);
    },
    onSuccess: (file) => { if (file) setFiles((current) => [...current, file]); },
    onError: (error) => show(normalizeError(error).message),
  });
  const removeUpload = useMutation({
    mutationFn: (file: FileDto) => chatApi.removeUpload(id, file.id),
    onSuccess: (_result, file) => setFiles((current) => current.filter((item) => item.id !== file.id)),
    onError: (error) => show(normalizeError(error).message),
  });
  const reaction = useMutation({
    mutationFn: ({ message, key, added }: { message: MessageDto; key: string; added: boolean }) => chatApi.react(message.id, key, added),
    onSuccess: (reactions, { message }) => { upsertMessageToCache(cache, { ...message, reactions }, id); },
    onError: (error) => show(normalizeError(error).message),
  });

  function syncMention(value: string, cursor: number) {
    const end = Math.max(0, Math.min(cursor, value.length));
    const match = value.slice(0, end).match(/@([^\s@]*)$/);
    setActiveMention(match ? { start: end - match[0].length, end, query: match[1] } : null);
  }

  function handleTextChange(value: string) {
    setText(value);
    syncMention(value, value.length);
  }

  function applyMention(option: MentionOption) {
    if (!activeMention) return;
    const next = `${text.slice(0, activeMention.start)}${option.insert}${text.slice(activeMention.end)}`;
    setText(next);
    setMentions((current) => [...current.filter((item) => item.key !== option.key), option]);
    setActiveMention(null);
  }

  async function onSend() {
    const content = text.trim();
    if ((!content && !files.length) || send.isPending || readOnly || !user || upload.isPending) return;
    const usedMentions = mentions.filter((mention) => text.includes(mention.insert.trim()));
    const mentionUserIds = usedMentions
      .filter((mention) => mention.kind === 'user')
      .map((mention) => mention.id)
      .filter((id): id is string => Boolean(id));
    const mentionTaskIds = usedMentions
      .filter((mention) => mention.kind === 'task')
      .map((mention) => mention.id)
      .filter((id): id is string => Boolean(id));
    const mentionEveryone = usedMentions.some((mention) => mention.kind === 'everyone');
    const mentionAi = usedMentions.some((mention) => mention.kind === 'ai');
    const fingerprint = JSON.stringify({ content, attachmentIds: files.map((file) => file.id), replyToId: reply?.id, mentionUserIds, mentionTaskIds, mentionEveryone, mentionAi });
    if (receipt.current?.fingerprint !== fingerprint) receipt.current = { fingerprint, id: createClientMessageId() };
    const clientMessageId = receipt.current.id;
    const optimistic: MessageDto = { id: `local-${clientMessageId}`, conversationId: id, senderId: user.id, senderName: user.fullName, senderAvatarUrl: user.avatarUrl, senderAvatarKey: user.avatarKey, content, replyToId: reply?.id, clientMessageId, createdAt: new Date().toISOString(), attachments: files };
    upsertMessageToCache(cache, optimistic, id);
    try {
      await send.mutateAsync({ content, replyToId: reply?.id, clientMessageId, attachmentIds: files.map((file) => file.id), mentionUserIds, mentionTaskIds, mentionEveryone, mentionAi });
      if (mentionAi) {
        setAiPending(true);
        if (aiTimer.current) clearTimeout(aiTimer.current);
        aiTimer.current = setTimeout(() => setAiPending(false), 90000);
      }
      setText(''); setFiles([]); setReply(null); setMentions([]); setActiveMention(null); receipt.current = null;
      list.current?.scrollToOffset({ offset: 0, animated: true }); setAtBottom(true); setIncoming(0);
    } catch (error) {
      removeMessageFromCache(cache, id, optimistic.id);
      setAiPending(false);
      if (aiTimer.current) clearTimeout(aiTimer.current);
      show(normalizeError(error).message);
      void cache.invalidateQueries({ queryKey: ['conversation', id] });
    }
  }
  async function openFile(file: FileDto) { try { await filesApi.downloadAndShare(file); } catch (error) { show(normalizeError(error).message); } }
  async function openUrl(url: string) { try { const target = new URL(url); if (target.protocol !== 'https:' || target.username || target.password) return; await Linking.openURL(url); } catch { show(STR.networkError); } }
  async function copyMessage(message: MessageDto) { try { await Clipboard.setStringAsync(message.content); show(STR.chat.copied); setAction(null); } catch (error) { show(normalizeError(error).message); } }
  function toggleReaction(message: MessageDto, item: ReactionDto) { if (!readOnly) reaction.mutate({ message, key: item.emojiKey, added: !item.userIds.includes(user?.id ?? '') }); }

  return <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
    <Stack.Screen options={{ title: conversation.data?.name ?? STR.chat.title, headerRight: () => <IconButton icon="cog-outline" accessibilityLabel={STR.projects.manageResource} onPress={() => router.push(`/chat/${id}/settings`)} /> }} />
    <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={styles.screen}>
      {!connected ? <Text variant="labelSmall" style={[styles.banner, { color: theme.colors.onSurfaceVariant }]}>{STR.chat.offline}</Text> : null}
      {conversation.isError ? <StateView status="error" errorText={normalizeError(conversation.error).message} onRetry={() => conversation.refetch()} /> : messages.isPending ? <StateView status="loading" /> : messages.isError ? <StateView status="error" errorText={normalizeError(messages.error).message} onRetry={() => messages.refetch()} /> :
        <FlatList ref={list} data={display} keyExtractor={(item) => item.id} inverted contentContainerStyle={styles.list} keyboardShouldPersistTaps="handled"
          onScroll={(event) => setAtBottom(event.nativeEvent.contentOffset.y < 80)} scrollEventThrottle={100}
          onEndReachedThreshold={0.3} onEndReached={() => { if (messages.hasNextPage && !messages.isFetchingNextPage) void messages.fetchNextPage(); }}
          ListFooterComponent={messages.isFetchingNextPage ? <StateView status="loading" /> : undefined}
          ListEmptyComponent={<View><StateView status="empty" icon="message-outline" emptyText={STR.chat.noMessages} emptyHint={STR.chat.noMessagesHint} /></View>}
          renderItem={({ item }) => <MessageBubble onAuthor={(userId) => router.push(`/users/${userId}`)} onTask={(taskId) => router.push(`/tasks/${taskId}`)} message={item} isMine={item.senderId === user?.id} isRead={readSet.has(item.id)} replyTo={item.replyToId ? byId.get(item.replyToId) : null} onLongPress={(message) => { if (!message.id.startsWith('local-')) setAction(message); }} onReaction={toggleReaction} onFile={(file) => void openFile(file)} onUrl={(url) => void openUrl(url)} />} />}
      {!atBottom ? <Button icon="chevron-double-down" mode="contained-tonal" style={styles.jump} onPress={() => { list.current?.scrollToOffset({ offset: 0, animated: true }); setAtBottom(true); setIncoming(0); }}>{STR.chat.jumpBottom}{incoming ? ` · ${incoming}` : ''}</Button> : null}
      {reply ? <View style={styles.inline}><Text style={styles.flex} numberOfLines={2}>{STR.chat.replyingTo} {reply.senderName}: {reply.content}</Text><IconButton icon="close" accessibilityLabel={STR.chat.cancelReply} onPress={() => setReply(null)} /></View> : null}
      {files.length ? <ScrollView horizontal contentContainerStyle={styles.drafts}>{files.map((file) => <Chip key={file.id} onClose={() => removeUpload.mutate(file)} disabled={send.isPending || removeUpload.isPending}>{file.name}</Chip>)}</ScrollView> : null}
      {upload.isPending ? <Text style={styles.banner}>{STR.chat.uploading}</Text> : null}
      {aiPending ? <View style={styles.aiPending}><ActivityIndicator size="small" color={theme.colors.primary} /><Text variant="labelMedium" style={{ color: theme.colors.onSurfaceVariant }}>{STR.chat.aiThinking}</Text></View> : null}
      {canMention && activeMention ? (
        <Surface elevation={3} style={[styles.mentionPanel, { backgroundColor: theme.colors.surface, borderColor: theme.colors.outlineVariant }]}>
          <ScrollView keyboardShouldPersistTaps="handled" style={styles.mentionScroll}>
            {mentionOptions.length ? mentionOptions.map((option) => (
              <TouchableRipple key={option.key} onPress={() => applyMention(option)} style={[styles.mentionRow, { borderBottomColor: theme.colors.outlineVariant }]}>
                <View style={styles.mentionRowContent}>
                  <Icon source={option.icon} size={22} color={option.color} />
                  <View style={styles.mentionLabel}>
                    <Text variant="bodyMedium" numberOfLines={1}>{option.label}</Text>
                    <Text variant="labelSmall" numberOfLines={1} style={{ color: theme.colors.onSurfaceVariant }}>{option.description}</Text>
                  </View>
                </View>
              </TouchableRipple>
            )) : <Text style={styles.mentionEmpty}>{members.isPending || tasks.isPending ? STR.chat.mentionLoading : STR.chat.mentionEmpty}</Text>}
          </ScrollView>
        </Surface>
      ) : null}
      {readOnly ? <Text style={styles.banner}>{conversation.data?.sendBlockedReason ?? STR.common.permissionDenied}</Text> :
        <View style={[styles.composer, { backgroundColor: theme.colors.surface, borderTopColor: theme.colors.outlineVariant }]}>
          <IconButton icon="plus" accessibilityLabel={STR.chat.attach} disabled={send.isPending || upload.isPending} onPress={() => setAttachmentMenu(true)} />
          <TextInput mode="flat" multiline dense placeholder={STR.chat.messagePlaceholder} value={text} onChangeText={handleTextChange} onSelectionChange={(event) => { if (activeMention) syncMention(text, event.nativeEvent.selection.end); }} maxLength={4000} disabled={send.isPending} style={styles.input} underlineColor="transparent" activeUnderlineColor="transparent" />
          <IconButton icon="emoticon-outline" accessibilityLabel={STR.chat.emoji} onPress={() => setEmoji(true)} disabled={send.isPending} />
          <IconButton icon="send" accessibilityLabel={STR.chat.send} mode="contained" onPress={() => void onSend()} disabled={send.isPending || upload.isPending || (!text.trim() && !files.length)} loading={send.isPending} />
        </View>}
    </KeyboardAvoidingView>
    <Portal>
      <Dialog visible={attachmentMenu} onDismiss={() => setAttachmentMenu(false)}><Dialog.Title>{STR.chat.attach}</Dialog.Title><Dialog.Content>
        <Button icon="image-outline" onPress={() => { setAttachmentMenu(false); upload.mutate('image'); }}>{STR.chat.choosePhoto}</Button><Button icon="file-outline" onPress={() => { setAttachmentMenu(false); upload.mutate('file'); }}>{STR.chat.chooseFile}</Button>
      </Dialog.Content><Dialog.Actions><Button onPress={() => setAttachmentMenu(false)}>{STR.cancel}</Button></Dialog.Actions></Dialog>
      <Dialog visible={emoji || Boolean(action)} onDismiss={() => { setEmoji(false); setAction(null); }} style={[styles.emojiDialog, { backgroundColor: theme.colors.surfaceVariant }]}>
        <Dialog.Title>{action ? STR.chat.reaction : STR.chat.emoji}</Dialog.Title>
        <Dialog.Content>{emoji && !action ? <FlatList data={ALL_EMOJI} numColumns={7} initialNumToRender={56} maxToRenderPerBatch={56} style={styles.emojiGrid} columnWrapperStyle={styles.emojiRow} keyExtractor={(item, index) => `${item.char}-${index}`} renderItem={({ item }) => <TouchableRipple onPress={() => { setText((value) => `${value}${item.char}`); setEmoji(false); }} accessibilityLabel={item.name} style={styles.emojiCell}><Text style={styles.emoji}>{item.char}</Text></TouchableRipple>} /> : <View style={styles.reactions}>{REACTIONS.map(([key, symbol]) => <Button key={key} disabled={Boolean(action) && readOnly} onPress={() => {
          if (action) reaction.mutate({ message: action, key, added: !(action.reactions?.find((item) => item.emojiKey === key)?.userIds.includes(user?.id ?? '')) });
          else setText((value) => `${value}${symbol}`);
          setEmoji(false); setAction(null);
        }} labelStyle={styles.emoji}>{symbol}</Button>)}</View>}</Dialog.Content>
        <Dialog.Actions style={{ flexWrap: 'wrap' }}>{action ? <Button icon="content-copy" onPress={() => void copyMessage(action)}>{STR.copy}</Button> : null}{action && !readOnly ? <Button icon="reply" onPress={() => { setReply(action); setAction(null); }}>{STR.chat.reply}</Button> : null}<Button onPress={() => { setEmoji(false); setAction(null); }}>{STR.common.close}</Button></Dialog.Actions>
      </Dialog>
    </Portal>
  </View>;
}
const styles = StyleSheet.create({
  screen: { flex: 1 }, flex: { flex: 1 }, list: { padding: spacing.md }, banner: { padding: spacing.md, textAlign: 'center' },
  aiPending: { alignItems: 'center', flexDirection: 'row', gap: spacing.xs, paddingHorizontal: spacing.md, paddingVertical: spacing.xs },
  emojiDialog: { borderRadius: radius.md, overflow: 'hidden' },
  emojiGrid: { height: 320, width: '100%' }, emojiRow: { width: '100%' }, emojiCell: { flex: 1, aspectRatio: 1, alignItems: 'center', justifyContent: 'center' },
  inline: { flexDirection: 'row', alignItems: 'center', paddingHorizontal: spacing.md }, drafts: { gap: spacing.sm, padding: spacing.sm },
  composer: { flexDirection: 'row', alignItems: 'flex-end', borderTopWidth: StyleSheet.hairlineWidth, paddingVertical: spacing.xs },
  input: { flex: 1, maxHeight: 140, backgroundColor: 'transparent' }, jump: { alignSelf: 'center', margin: spacing.sm },
  mentionPanel: { borderRadius: radius.md, borderWidth: StyleSheet.hairlineWidth, marginBottom: spacing.xs, marginHorizontal: spacing.sm, overflow: 'hidden' },
  mentionScroll: { maxHeight: 260 },
  mentionRow: { borderBottomWidth: StyleSheet.hairlineWidth },
  mentionRowContent: { alignItems: 'center', flexDirection: 'row', gap: spacing.md, paddingHorizontal: spacing.md, paddingVertical: spacing.sm },
  mentionLabel: { flex: 1 },
  mentionEmpty: { padding: spacing.md, textAlign: 'center' },
  reactions: { flexDirection: 'row', flexWrap: 'wrap' }, emoji: { fontSize: 24 },
});
