import React from 'react';
import { Image, StyleSheet, View } from 'react-native';
import { Avatar, Button, Chip, Icon, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { authImageSource } from '@/api/files';
import { radius, spacing } from '../theme/tokens';
import { MENTION_COLORS } from '../theme/avatarPools';
import type { FileDto, MessageDto, ReactionDto } from '../types/api';
import { formatRelative, formatZonedTime } from '../utils/format';
import { STR } from '@/utils/constants';
import { UserAvatar } from './EntityAvatar';
import { AiAnswerCard } from './AiAnswerCard';

interface Props {
  message: MessageDto;
  isMine: boolean;
  showSender?: boolean;
  isRead?: boolean;
  replyTo?: MessageDto | null;
  onLongPress?: (message: MessageDto) => void;
  onReaction?: (message: MessageDto, reaction: ReactionDto) => void;
  onFile?: (file: FileDto) => void;
  onUrl?: (url: string) => void;
  onAuthor?: (id: string) => void;
  onTask?: (id: string) => void;
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Tin nhắn cùng căn trái, avatar/tên/giờ rõ ràng, hỗ trợ reply/tệp/reaction. */
export function MessageBubble({ message, isMine, isRead, replyTo, onLongPress, onReaction, onFile, onUrl, onAuthor, onTask }: Props) {
  const theme = useTheme();
  const hasTasks = Boolean(message.mentions?.tasks?.length);

  function renderContent() {
    const mentions = message.mentions;
    if (!mentions) return <Text variant="bodyMedium">{message.content}</Text>;
    const tokens: { text: string; color: string }[] = [];
    if (mentions.everyone) tokens.push({ text: '@everyone', color: MENTION_COLORS.everyone });
    if (mentions.ai) tokens.push({ text: '@TroLyAI', color: MENTION_COLORS.ai });
    (mentions.users ?? []).forEach((user) => tokens.push({ text: `@${user.name}`, color: MENTION_COLORS.user }));
    (mentions.tasks ?? []).forEach((task) => tokens.push({ text: `@${task.title}`, color: MENTION_COLORS.task }));
    if (!tokens.length) return <Text variant="bodyMedium">{message.content}</Text>;
    const sorted = [...tokens].sort((left, right) => right.text.length - left.text.length);
    const pattern = new RegExp(`(${sorted.map((token) => escapeRegExp(token.text)).join('|')})`, 'g');
    const parts = message.content.split(pattern);
    return <Text variant="bodyMedium">{parts.map((part, index) => {
      const token = sorted.find((item) => item.text === part);
      return token
        ? <Text key={`${token.text}-${index}`} style={{ color: token.color, fontWeight: '600' }}>{part}</Text>
        : part;
    })}</Text>;
  }

  const BubbleWrapper = (message.ai ? View : TouchableRipple) as React.ComponentType<any>;
  const bubbleProps = message.ai
    ? { style: [styles.bubble, styles.botBubble] }
    : {
        onLongPress: () => onLongPress?.(message),
        style: [styles.bubble, message.botEvent || hasTasks ? styles.botBubble : null],
      };

  return <View style={styles.row}>
    <TouchableRipple disabled={!message.senderId || !onAuthor} onPress={() => { if (message.senderId) onAuthor?.(message.senderId); }} accessibilityLabel={message.senderName}>
    {message.kind === 'BOT_EVENT' ? <Avatar.Icon size={36} icon="calendar-clock-outline" />
      : message.kind === 'AI' ? <Avatar.Icon size={36} icon="sparkles-outline" />
      : <UserAvatar size={36} name={message.senderName || STR.chat.botName} avatarUrl={message.senderAvatarUrl} avatarKey={message.senderAvatarKey} />}
    </TouchableRipple>
    <View style={styles.body}>
      <View style={styles.meta}><Text variant="labelLarge" style={styles.sender}>{message.senderName || STR.chat.botName}</Text>{message.kind === 'BOT_EVENT' ? <View style={[styles.botBadge, { backgroundColor: theme.colors.primary }]}><Text variant="labelSmall" style={[styles.botBadgeText, { color: theme.colors.onPrimary }]}>{STR.bot.system}</Text></View> : message.kind === 'AI' ? <View style={[styles.botBadge, { backgroundColor: MENTION_COLORS.ai }]}><Text variant="labelSmall" style={[styles.botBadgeText, { color: '#FFFFFF' }]}>{STR.bot.ai}</Text></View> : null}<Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>{formatRelative(message.createdAt)}</Text></View>
      <BubbleWrapper {...bubbleProps}>
        <View>
          {replyTo ? <View style={[styles.reply, { borderLeftColor: theme.colors.primary }]}><Text variant="labelSmall" style={{ color: theme.colors.primary }}>{replyTo.senderName || STR.chat.botName}</Text><Text numberOfLines={2} variant="bodySmall">{replyTo.content}</Text></View> : null}
          {message.ai ? <AiAnswerCard ai={message.ai} onFile={onFile} onUrl={onUrl} /> : message.botEvent ? <View style={[styles.botCard, { backgroundColor: theme.colors.surface, borderColor: theme.colors.outlineVariant }]}>
            <View style={[styles.botHeader, { backgroundColor: theme.colors.primaryContainer }]}>
              <Text variant="titleSmall" style={[styles.botTitle, { color: theme.colors.onPrimaryContainer }]}>{message.botEvent.eventTitle}</Text>
            </View>
            <View style={styles.botBody}>
              {message.botEvent.eventBody ? <Text variant="bodyMedium" style={{ color: theme.colors.onSurface }}>{message.botEvent.eventBody}</Text> : null}
              <View style={styles.botMeta}>
                <Icon source="calendar-clock-outline" size={16} color={theme.colors.onSurfaceVariant} />
                <Text variant="labelMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                  {formatZonedTime(message.botEvent.eventAt, message.botEvent.timezone)} · {message.botEvent.timezone}
                </Text>
              </View>
              {message.botEvent.eventUrl ? <TouchableRipple borderless onPress={() => onUrl?.(message.botEvent!.eventUrl!)} style={[styles.botLink, { borderTopColor: theme.colors.outlineVariant }]}>
                <View style={styles.botLinkRow}>
                  <Icon source="link-variant" size={18} color={theme.colors.primary} />
                  <Text variant="labelLarge" numberOfLines={1} style={[styles.botLinkText, { color: theme.colors.primary }]}>{STR.bot.openLink}</Text>
                  <Icon source="chevron-right" size={18} color={theme.colors.primary} />
                </View>
              </TouchableRipple> : null}
            </View>
          </View> : message.content ? renderContent() : null}
          {hasTasks ? <View style={styles.taskCards}>
            {message.mentions!.tasks.map((task) => (
              <TouchableRipple key={task.id} onPress={() => onTask?.(task.id)} style={[styles.taskCard, { backgroundColor: theme.colors.surface, borderColor: theme.colors.outlineVariant }]}>
                <View>
                  <View style={[styles.taskCardHeader, { backgroundColor: theme.colors.primaryContainer }]}>
                    <Icon source="clipboard-text-outline" size={16} color={theme.colors.onPrimaryContainer} />
                    <Text variant="labelSmall" style={[styles.taskCardHeaderText, { color: theme.colors.onPrimaryContainer }]}>{STR.chat.mentionTask}</Text>
                    <Icon source="chevron-right" size={16} color={theme.colors.onPrimaryContainer} />
                  </View>
                  <View style={styles.taskCardBody}>
                    <Text variant="titleSmall" numberOfLines={2}>{task.title}</Text>
                    <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                      {(STR.tasks.statuses as Record<string, string>)[task.status] ?? task.status}
                    </Text>
                  </View>
                </View>
              </TouchableRipple>
            ))}
          </View> : null}
        </View>
      </BubbleWrapper>
          {message.attachments?.map((file) => <TouchableRipple key={file.id} onLongPress={() => onLongPress?.(message)} style={[styles.attachment, { backgroundColor: theme.colors.surfaceVariant }]}><View>
            {file.mimeType.startsWith('image/') ? <TouchableRipple accessibilityLabel={file.name} onPress={() => onFile?.(file)}><Image source={authImageSource(file.url)} style={styles.image} resizeMode="cover" /></TouchableRipple> : null}
            <Button icon="download" onPress={() => onFile?.(file)} contentStyle={styles.file} labelStyle={styles.fileLabel}>{file.name}</Button>
          </View></TouchableRipple>)}
      {message.reactions?.length ? <View style={styles.reactions}>{message.reactions.map((reaction) => <Chip key={reaction.emojiKey} compact onPress={() => onReaction?.(message, reaction)}>{reaction.emoji} {reaction.count}</Chip>)}</View> : null}
      {isMine && isRead ? <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>{STR.chat.read}</Text> : null}
    </View>
  </View>;
}
const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm, marginBottom: spacing.lg },
  body: { flex: 1 }, sender: { fontWeight: '700' }, meta: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: spacing.sm, marginBottom: spacing.xs },
  bubble: { borderRadius: radius.md, alignSelf: 'flex-start', maxWidth: '100%' },
  reply: { borderLeftWidth: 3, paddingLeft: spacing.sm, marginBottom: spacing.sm },
  botBubble: { alignSelf: 'stretch', maxWidth: 640 },
  botCard: { borderWidth: 1, borderRadius: radius.md, overflow: 'hidden' },
  botHeader: { paddingHorizontal: spacing.md, paddingVertical: spacing.sm },
  botTitle: { fontWeight: '700', textTransform: 'uppercase' },
  botBody: { padding: spacing.md, gap: spacing.sm },
  botMeta: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  botLink: { borderTopWidth: 1, paddingTop: spacing.sm, marginTop: spacing.xs },
  botLinkRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  botLinkText: { flex: 1 },
  botBadge: { borderRadius: radius.sm, paddingHorizontal: spacing.xs, paddingVertical: 1 },
  botBadgeText: { fontWeight: '700', fontSize: 10, lineHeight: 14 },
  taskCards: { alignSelf: 'stretch', gap: spacing.sm, marginTop: spacing.sm },
  taskCard: { borderRadius: radius.md, borderWidth: 1, overflow: 'hidden' },
  taskCardHeader: { alignItems: 'center', flexDirection: 'row', gap: spacing.xs, paddingHorizontal: spacing.md, paddingVertical: spacing.sm },
  taskCardHeaderText: { flex: 1, fontWeight: '700', textTransform: 'uppercase' },
  taskCardBody: { gap: 2, padding: spacing.md },
  attachment: { marginTop: spacing.sm, padding: spacing.sm, borderRadius: radius.md, alignSelf: 'flex-start', maxWidth: '100%' }, image: { width: 200, height: 150, borderRadius: radius.sm }, file: { justifyContent: 'flex-start' }, fileLabel: { flexShrink: 1 },
  reactions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs, marginTop: spacing.xs },
});
