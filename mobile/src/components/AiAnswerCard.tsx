import React, { useRef, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { Icon, IconButton, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { radius, spacing } from '@/theme/tokens';
import type { AiChatDto, AiChatLinkDto, FileDto } from '@/types/api';
import { STR } from '@/utils/constants';

interface Props {
  ai: AiChatDto;
  onFile?: (file: FileDto) => void;
  onUrl?: (url: string) => void;
}

const CELL_LABELS: Record<string, string> = {
  TODO: 'Cần làm',
  DOING: 'Đang làm',
  REVIEW: 'Chờ nghiệm thu',
  DONE: 'Đã nghiệm thu',
  LOW: 'Thấp',
  MEDIUM: 'Trung bình',
  HIGH: 'Cao',
  URGENT: 'Khẩn cấp',
};

function displayCell(value: string): string {
  return CELL_LABELS[value.trim()] ?? value;
}

/** Card trả lời của trợ lý AI: text + bảng tiến độ + link tài liệu. */
export function AiAnswerCard({ ai, onFile, onUrl }: Props) {
  const theme = useTheme();
  const failed = ai.status === 'FAILED';
  const tableScroll = useRef<React.ElementRef<typeof ScrollView>>(null);
  const [tableX, setTableX] = useState(0);

  function openLink(link: AiChatLinkDto) {
    if (link.fileId) {
      onFile?.({
        id: link.fileId,
        name: link.title,
        mimeType: link.mimeType ?? 'application/octet-stream',
        size: 0,
        url: `/api/v1/files/${link.fileId}`,
      });
      return;
    }
    if (link.url) onUrl?.(link.url);
  }

  return (
    <View style={[styles.card, {
      backgroundColor: theme.colors.surface,
      borderColor: failed ? theme.colors.error : theme.colors.outlineVariant,
    }]}>
      <View style={[styles.header, {
        backgroundColor: failed ? theme.colors.errorContainer : theme.colors.primaryContainer,
      }]}>
        <Icon source={failed ? 'alert-circle-outline' : 'sparkles-outline'} size={18}
          color={failed ? theme.colors.onErrorContainer : theme.colors.onPrimaryContainer} />
        <Text variant="labelLarge" style={[styles.headerTitle, {
          color: failed ? theme.colors.onErrorContainer : theme.colors.onPrimaryContainer,
        }]}>
          {STR.chat.mentionAi.toUpperCase()}
        </Text>
        <View style={[styles.badge, {
          backgroundColor: failed ? theme.colors.error : theme.colors.primary,
        }]}>
          <Text variant="labelSmall" style={[styles.badgeText, { color: theme.colors.onPrimary }]}>
            {STR.bot.ai}
          </Text>
        </View>
      </View>
      <View style={styles.body}>
        <Text variant="bodyMedium" style={{ color: failed ? theme.colors.error : theme.colors.onSurface }}>
          {ai.answer}
        </Text>

        {ai.table && ai.table.columns.length > 0 && ai.table.rows.length > 0 ? (
          <View style={styles.tableWrap}>
            {ai.table.title ? <Text variant="labelLarge" style={styles.tableTitle}>{ai.table.title}</Text> : null}
            <ScrollView
              ref={tableScroll}
              horizontal
              nestedScrollEnabled
              directionalLockEnabled
              showsHorizontalScrollIndicator
              onScroll={(event) => setTableX(event.nativeEvent.contentOffset.x)}
              scrollEventThrottle={16}
              contentContainerStyle={styles.tableScrollContent}
            >
              <View style={[styles.table, { borderColor: theme.colors.outlineVariant }]}>
                <View style={[styles.tableRow, { backgroundColor: theme.colors.primaryContainer }]}>
                  {ai.table.columns.map((column, index) => (
                    <View key={`head-${index}`} style={[styles.cell, styles.headerCell]}>
                      <Text variant="labelSmall" style={{ color: theme.colors.onPrimaryContainer }}>{column}</Text>
                    </View>
                  ))}
                </View>
                {ai.table.rows.map((row, rowIndex) => (
                  <View key={`row-${rowIndex}`} style={[styles.tableRow, {
                    backgroundColor: rowIndex % 2 ? theme.colors.surfaceVariant : theme.colors.surface,
                  }]}>
                    {ai.table!.columns.map((_, columnIndex) => (
                      <View key={`cell-${rowIndex}-${columnIndex}`} style={[styles.cell, {
                        borderTopColor: theme.colors.outlineVariant,
                      }]}>
                        <Text variant="bodySmall">{displayCell(row[columnIndex] ?? '')}</Text>
                      </View>
                    ))}
                  </View>
                ))}
              </View>
            </ScrollView>
            {ai.table.columns.length > 3 ? (
              <View style={styles.tableControls}>
                <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {STR.chat.aiTableHint}
                </Text>
                <View style={styles.tableArrows}>
                  <IconButton
                    icon="chevron-left"
                    size={18}
                    accessibilityLabel={STR.chat.aiTableLeft}
                    onPress={() => tableScroll.current?.scrollTo({
                      x: Math.max(0, tableX - 220), animated: true,
                    })}
                  />
                  <IconButton
                    icon="chevron-right"
                    size={18}
                    accessibilityLabel={STR.chat.aiTableRight}
                    onPress={() => tableScroll.current?.scrollTo({
                      x: tableX + 220, animated: true,
                    })}
                  />
                </View>
              </View>
            ) : null}
          </View>
        ) : null}

        {ai.links && ai.links.length > 0 ? (
          <View style={[styles.links, { borderTopColor: theme.colors.outlineVariant }]}>
            {ai.links.map((link, index) => (
              <TouchableRipple key={`${link.title}-${index}`} borderless onPress={() => openLink(link)}>
                <View style={styles.linkRow}>
                  <Icon source={link.fileId ? 'download-outline' : 'link-variant'} size={18}
                    color={theme.colors.primary} />
                  <Text variant="labelLarge" numberOfLines={2} style={[styles.linkText, {
                    color: theme.colors.primary,
                  }]}>
                    {link.title}
                  </Text>
                  <Icon source="chevron-right" size={18} color={theme.colors.primary} />
                </View>
              </TouchableRipple>
            ))}
          </View>
        ) : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: radius.md, borderWidth: 1, overflow: 'hidden' },
  header: { alignItems: 'center', flexDirection: 'row', gap: spacing.xs, paddingHorizontal: spacing.md, paddingVertical: spacing.sm },
  headerTitle: { flex: 1, fontWeight: '700' },
  badge: { borderRadius: radius.sm, paddingHorizontal: spacing.xs, paddingVertical: 1 },
  badgeText: { fontSize: 10, fontWeight: '700', lineHeight: 14 },
  body: { gap: spacing.sm, padding: spacing.md },
  tableWrap: { gap: spacing.xs },
  tableTitle: { fontWeight: '700' },
  tableScrollContent: { paddingRight: spacing.sm },
  tableControls: { alignItems: 'center', flexDirection: 'row', justifyContent: 'space-between' },
  tableArrows: { flexDirection: 'row' },
  table: { alignSelf: 'flex-start', borderWidth: 1, borderRadius: radius.sm, overflow: 'hidden' },
  tableRow: { flexDirection: 'row' },
  cell: { borderTopWidth: StyleSheet.hairlineWidth, minHeight: 34, paddingHorizontal: spacing.sm, paddingVertical: spacing.xs, width: 140 },
  headerCell: { borderTopWidth: 0 },
  links: { borderTopWidth: 1, gap: spacing.xs, paddingTop: spacing.sm },
  linkRow: { alignItems: 'center', flexDirection: 'row', gap: spacing.xs, paddingVertical: spacing.xs },
  linkText: { flex: 1 },
});
