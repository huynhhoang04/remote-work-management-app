import React from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import type { Href } from 'expo-router';
import { Badge, Icon, IconButton, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { SafeAreaView } from 'react-native-safe-area-context';
import { normalizeError } from '@/api/errors';
import { useConversations } from '@/features/chat/hooks';
import { useProjects } from '@/features/projects/hooks';
import { useBoards } from '@/features/tasks/hooks';
import type { AppTheme } from '@/theme/paperTheme';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { initials } from '@/utils/format';
import { ProjectAvatar, UserAvatar } from './EntityAvatar';
import { StateView } from './StateView';

interface Props { projectId: string | null; pathname: string; onProjectChange: (id: string | null) => void; onNavigate: (path: Href) => void; onClose: () => void; railOnly?: boolean }

/** Cùng rail/kênh cho drawer điện thoại và sidebar tablet, không tạo hai luồng điều hướng. */
export function NavigationDrawer({ projectId, pathname, onProjectChange, onNavigate, onClose, railOnly = false }: Props) {
  const theme = useTheme<AppTheme>();
  const projects = useProjects();
  const conversations = useConversations();
  const boards = useBoards(projectId ?? '');
  const active = projects.data?.find((project) => project.id === projectId);
  const chats = conversations.data?.filter((item) => item.type === 'DIRECT') ?? [];
  const recent = [...chats].sort((a, b) => (b.lastMessage?.createdAt ?? b.createdAt).localeCompare(a.lastMessage?.createdAt ?? a.createdAt) || a.id.localeCompare(b.id)).slice(0, 3);
  const channels = conversations.data?.filter((item) => item.type === 'GROUP' && item.projectId === projectId) ?? [];
  return <SafeAreaView edges={railOnly ? ['top'] : ['top', 'bottom']} style={[styles.drawer, { backgroundColor: railOnly ? 'transparent' : theme.colors.navigationSurface }]}>
    <ScrollView style={[styles.rail, railOnly && styles.roundedRail, { backgroundColor: theme.colors.rail }, railOnly && styles.railOnly]} contentContainerStyle={styles.railItems} showsVerticalScrollIndicator={false}>
      <RailItem icon="message-text-outline" label={STR.navigation.allChats} selected={!active && pathname === '/chat'} badge={chats.reduce((total, item) => total + item.unreadCount, 0)} onPress={() => onNavigate('/chat')} />
      {recent.map((chat) => <RailItem key={chat.id} label={chat.name} avatar={<UserAvatar size={layout.avatarSize} name={chat.name} avatarKey={chat.peerAvatarKey} />} badge={chat.unreadCount} selected={pathname === `/chat/${chat.id}`} onPress={() => onNavigate(`/chat/${chat.id}`)} />)}
      <View style={[styles.separator, { backgroundColor: theme.colors.divider }]} />
      {projects.data?.map((project) => <RailItem key={project.id} label={project.name} avatar={<ProjectAvatar size={layout.avatarSize} name={project.name} avatarKey={project.avatarKey} avatarUrl={project.avatarUrl} />} selected={project.id === projectId} badge={conversations.data?.filter((item) => item.projectId === project.id).reduce((total, item) => total + item.unreadCount, 0)} onPress={() => onProjectChange(project.id)} />)}
      <RailItem icon="plus" label={STR.navigation.addProject} onPress={() => onNavigate('/projects')} />
    </ScrollView>
    {!railOnly ? <View style={styles.body}>
      <View style={styles.header}>
        <TouchableRipple style={styles.titleButton} onPress={() => onNavigate(active ? `/projects/${active.id}` : '/chat')} accessibilityLabel={active?.name ?? STR.navigation.allChats}>
          <Text variant="titleMedium" style={styles.title} numberOfLines={2}>{active?.name ?? STR.navigation.allChats}</Text>
        </TouchableRipple>
        <IconButton icon="close" size={22} style={styles.close} accessibilityLabel={STR.navigation.closeMenu} onPress={onClose} />
      </View>
      {projects.isPending ? <StateView status="loading" /> : projects.isError ? <StateView status="error" errorText={normalizeError(projects.error).message} onRetry={() => projects.refetch()} /> : conversations.isPending ? <StateView status="loading" /> : conversations.isError ? <StateView status="error" errorText={normalizeError(conversations.error).message} onRetry={() => conversations.refetch()} /> :
        <ScrollView contentContainerStyle={styles.rows}>
          {active ? <>
            <Text style={[styles.section, { color: theme.colors.onSurfaceVariant }]}>{STR.navigation.channels}</Text>
            {channels.map((channel) => <DrawerRow key={channel.id} icon="pound" label={channel.name} badge={channel.unreadCount} selected={pathname === `/chat/${channel.id}`} onPress={() => onNavigate(`/chat/${channel.id}`)} />)}
            <Text style={[styles.section, { color: theme.colors.onSurfaceVariant }]}>{STR.navigation.boards}</Text>
            {boards.isPending ? <StateView status="loading" /> : boards.isError ? <StateView status="error" errorText={normalizeError(boards.error).message} onRetry={() => boards.refetch()} /> : boards.data?.map((board) => <DrawerRow key={board.id} icon="view-column-outline" label={board.name} onPress={() => onNavigate(`/projects/${active.id}/kanban?boardId=${board.id}`)} />)}
            <DrawerRow icon="account-group-outline" label={STR.projects.membersTitle} onPress={() => onNavigate(`/projects/${active.id}/members`)} />
          </> : <>
            <DrawerRow icon="message-plus-outline" label={STR.chat.newDirect} onPress={() => onNavigate('/chat/new')} />
            {chats.map((chat) => <DrawerRow key={chat.id} icon="account-outline" label={chat.name} badge={chat.unreadCount} selected={pathname === `/chat/${chat.id}`} onPress={() => onNavigate(`/chat/${chat.id}`)} />)}
            {!chats.length ? <StateView status="empty" icon="message-outline" emptyText={STR.chat.empty} /> : null}
          </>}
        </ScrollView>}
    </View> : null}
  </SafeAreaView>;
}

function RailItem({ label, icon, avatar, selected, badge = 0, onPress }: { label: string; icon?: string; avatar?: React.ReactNode; selected?: boolean; badge?: number; onPress: () => void }) {
  const theme = useTheme<AppTheme>();
  return <TouchableRipple onPress={onPress} accessibilityLabel={label} accessibilityRole="button" accessibilityState={{ selected }} style={styles.railItem}>
    <View style={styles.railTarget}>
      {selected ? <View style={[styles.activePill, { backgroundColor: theme.colors.onSurface }]} /> : null}
      <View style={[styles.avatar, { backgroundColor: avatar ? 'transparent' : selected ? theme.colors.brandPrimary : theme.colors.surfaceRaised, borderRadius: selected ? radius.lg : radius.pill }]}>
        {avatar ?? (icon ? <Icon source={icon} size={24} color={selected ? theme.colors.onBrandPrimary : theme.colors.onSurface} /> : <Text maxFontSizeMultiplier={1.2} style={{ color: selected ? theme.colors.onBrandPrimary : theme.colors.onSurface }}>{initials(label)}</Text>)}
        {badge > 0 ? <Badge style={styles.railBadge}>{badge > 99 ? '99+' : badge}</Badge> : null}
      </View>
    </View>
  </TouchableRipple>;
}

function DrawerRow({ label, icon, selected, badge = 0, onPress }: { label: string; icon: string; selected?: boolean; badge?: number; onPress: () => void }) {
  const theme = useTheme<AppTheme>();
  return <TouchableRipple onPress={onPress} accessibilityRole="button" accessibilityState={{ selected }} style={[styles.row, { backgroundColor: selected ? theme.colors.surfaceSelected : 'transparent' }]}>
    <View style={styles.rowContent}><Icon source={icon} size={22} color={selected ? theme.colors.onSurface : theme.colors.onSurfaceVariant} /><Text style={[styles.rowLabel, { color: selected || badge ? theme.colors.onSurface : theme.colors.onSurfaceVariant }]}>{label}</Text>{badge > 0 ? <Badge>{badge > 99 ? '99+' : badge}</Badge> : null}</View>
  </TouchableRipple>;
}
const styles = StyleSheet.create({
  drawer: { flex: 1, flexDirection: 'row' }, rail: { width: layout.railWidth, flexGrow: 0 }, railOnly: { flexGrow: 1 }, railItems: { alignItems: 'center', paddingBottom: spacing.lg, paddingTop: spacing.sm, gap: spacing.xs },
  roundedRail: { borderRadius: radius.pill, marginTop: spacing.sm, marginBottom: spacing.sm, marginLeft: spacing.xs, overflow: 'hidden' },
  railItem: { width: layout.railWidth }, railTarget: { minHeight: 56, alignItems: 'center', justifyContent: 'center' }, activePill: { position: 'absolute', left: 0, width: spacing.xs, height: spacing.xxl, borderRadius: radius.pill },
  avatar: { width: layout.avatarSize, height: layout.avatarSize, alignItems: 'center', justifyContent: 'center' }, railBadge: { position: 'absolute', right: -spacing.xs, bottom: -spacing.xs }, separator: { height: 1, width: spacing.xxl, marginVertical: spacing.sm },
  body: { flex: 1, minWidth: 0 }, header: { flexDirection: 'row', alignItems: 'center', paddingLeft: spacing.sm, minHeight: 56 }, titleButton: { flex: 1, borderRadius: radius.sm, minHeight: layout.touchTarget, justifyContent: 'center' }, title: { fontWeight: '700', paddingHorizontal: spacing.sm, paddingVertical: spacing.sm }, close: { margin: 0, width: layout.touchTarget, height: layout.touchTarget },
  rows: { padding: spacing.sm, paddingBottom: spacing.xl }, section: { paddingHorizontal: spacing.sm, marginTop: spacing.xl, marginBottom: spacing.sm, fontWeight: '700', fontSize: 12 },
  row: { borderRadius: radius.sm }, rowContent: { flexDirection: 'row', gap: spacing.sm, alignItems: 'center', padding: spacing.md, minHeight: layout.touchTarget }, rowLabel: { flex: 1 },
});
