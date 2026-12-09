import React from 'react';
import { Image, StyleSheet, View } from 'react-native';
import { Avatar, Button, Chip, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { authImageSource } from '@/api/files';
import { radius, spacing } from '../theme/tokens';
import type { FileDto, MessageDto, ReactionDto } from '../types/api';
import { formatRelative, initials } from '../utils/format';
import { STR } from '@/utils/constants';

interface Props {
  message: MessageDto;
  isMine: boolean;
  showSender?: boolean;
  isRead?: boolean;
  replyTo?: MessageDto | null;
  onLongPress?: (message: MessageDto) => void;
  onReaction?: (message: MessageDto, reaction: ReactionDto) => void;
  onFile?: (file: FileDto) => void;
}

/** Tin nhắn cùng căn trái, avatar/tên/giờ rõ ràng, hỗ trợ reply/tệp/reaction. */
export function MessageBubble({ message, isMine, isRead, replyTo, onLongPress, onReaction, onFile }: Props) {
  const theme = useTheme();
  return <View style={styles.row}>
    {message.senderAvatarUrl ? <Avatar.Image size={36} source={authImageSource(message.senderAvatarUrl)!} /> : <Avatar.Text size={36} label={initials(message.senderName || STR.chat.botName)} />}
    <View style={styles.body}>
      <View style={styles.meta}><Text variant="labelLarge" style={styles.sender}>{message.senderName || STR.chat.botName}</Text><Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>{formatRelative(message.createdAt)}</Text></View>
      <TouchableRipple onLongPress={() => onLongPress?.(message)} style={[styles.bubble, { backgroundColor: theme.colors.surfaceVariant }]}>
        <View>
          {replyTo ? <View style={[styles.reply, { borderLeftColor: theme.colors.primary }]}><Text variant="labelSmall" style={{ color: theme.colors.primary }}>{replyTo.senderName || STR.chat.botName}</Text><Text numberOfLines={2} variant="bodySmall">{replyTo.content}</Text></View> : null}
          {message.content ? <Text selectable variant="bodyMedium">{message.content}</Text> : null}
          {message.attachments?.map((file) => <View key={file.id} style={styles.attachment}>
            {file.mimeType.startsWith('image/') ? <TouchableRipple accessibilityLabel={file.name} onPress={() => onFile?.(file)}><Image source={authImageSource(file.url)} style={styles.image} resizeMode="cover" /></TouchableRipple> : null}
            <Button icon="download" onPress={() => onFile?.(file)} contentStyle={styles.file} labelStyle={styles.fileLabel}>{file.name}</Button>
          </View>)}
        </View>
      </TouchableRipple>
      {message.reactions?.length ? <View style={styles.reactions}>{message.reactions.map((reaction) => <Chip key={reaction.emojiKey} compact onPress={() => onReaction?.(message, reaction)}>{reaction.emoji} {reaction.count}</Chip>)}</View> : null}
      {isMine && isRead ? <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>{STR.chat.read}</Text> : null}
    </View>
  </View>;
}
const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm, marginBottom: spacing.lg },
  body: { flex: 1 }, sender: { fontWeight: '700' }, meta: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: spacing.sm, marginBottom: spacing.xs },
  bubble: { borderRadius: radius.md, padding: spacing.sm, alignSelf: 'flex-start', maxWidth: '100%' },
  reply: { borderLeftWidth: 3, paddingLeft: spacing.sm, marginBottom: spacing.sm },
  attachment: { marginTop: spacing.xs }, image: { width: 200, height: 150, borderRadius: radius.sm }, file: { justifyContent: 'flex-start' }, fileLabel: { flexShrink: 1 },
  reactions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs, marginTop: spacing.xs },
});
