import { router, usePathname, type Href } from 'expo-router';
import React, { useCallback, useMemo, useState } from 'react';
import { Keyboard, Modal, Pressable, ScrollView, StyleSheet, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector, GestureHandlerRootView } from 'react-native-gesture-handler';
import { runOnJS } from 'react-native-reanimated';
import { Avatar, Badge, Icon, IconButton, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import { normalizeError } from '@/api/errors';
import { useConversations } from '@/features/chat/hooks';
import { useUnreadNotificationCount } from '@/features/notifications/hooks';
import { useProjects } from '@/features/projects/hooks';
import { useBoards } from '@/features/tasks/hooks';
import { AppNavigationContext } from '@/store/navigation';
import { useSession } from '@/store/session';
import type { AppTheme } from '@/theme/paperTheme';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { initials } from '@/utils/format';
import { StateView } from './StateView';

const destinations: { path: Href; label: string; icon: string }[] = [
  { path: '/today', label: STR.navigation.home, icon: 'home-variant-outline' },
  { path: '/deadlines', label: STR.navigation.deadlines, icon: 'calendar-month-outline' },
  { path: '/notifications', label: STR.notifications.title, icon: 'bell-outline' },
  { path: '/profile', label: STR.navigation.personal, icon: 'account-circle-outline' },
];

/** Điều hướng toàn cục sau đăng nhập, drawer và footer dùng chung cho cả màn chi tiết. */
export function AppShell({ children }: { children: React.ReactNode }) {
  const theme = useTheme<AppTheme>();
  const pathname = usePathname();
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const { user } = useSession();
  const [visible, setVisible] = useState(false);
  const [selectedProject, setSelectedProject] = useState<string | null>(null);
  const projects = useProjects();
  const conversations = useConversations();
  const notifications = useUnreadNotificationCount();
  const [keyboardVisible, setKeyboardVisible] = useState(false);

  React.useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', () => setKeyboardVisible(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setKeyboardVisible(false));
    return () => { show.remove(); hide.remove(); };
  }, []);

  const openDrawer = useCallback(() => {
    Keyboard.dismiss();
    const projectId = pathname.match(/^\/projects\/([^/]+)/)?.[1];
    const conversationId = pathname.match(/^\/chat\/([^/]+)/)?.[1];
    setSelectedProject(projectId ?? conversations.data?.find((item) => item.id === conversationId)?.projectId ?? null);
    setVisible(true);
  }, [pathname, conversations.data]);
  const closeDrawer = useCallback(() => setVisible(false), []);
  const navigation = useMemo(() => ({ openDrawer }), [openDrawer]);
  const edgeGesture = Gesture.Pan()
    .activeOffsetX(20)
    .failOffsetY([-16, 16])
    .onTouchesDown((event, manager) => {
      if ((event.allTouches[0]?.absoluteX ?? width) > layout.drawerEdge) manager.fail();
    })
    .onEnd((event) => { if (event.translationX > 50) runOnJS(openDrawer)(); });
  const closeGesture = Gesture.Pan().activeOffsetX(-20).failOffsetY([-16, 16])
    .onEnd((event) => { if (event.translationX < -50) runOnJS(closeDrawer)(); });

  const recent = [...(conversations.data ?? [])].filter((item) => item.type === 'DIRECT')
    .sort((a, b) => (b.lastMessage?.createdAt ?? b.createdAt).localeCompare(a.lastMessage?.createdAt ?? a.createdAt) || a.id.localeCompare(b.id))
    .slice(0, 3);
  const activeProject = projects.data?.find((item) => item.id === selectedProject);
  const boards = useBoards(visible ? activeProject?.id ?? '' : '');
  const groupChannels = conversations.data?.filter((item) => item.type === 'GROUP' && item.projectId === activeProject?.id) ?? [];
  const directChats = conversations.data?.filter((item) => item.type === 'DIRECT') ?? [];

  function navigate(path: Href) {
    closeDrawer();
    router.push(path);
  }

  return (
    <AppNavigationContext.Provider value={navigation}>
      <GestureDetector gesture={edgeGesture}>
        <View style={[styles.shell, { backgroundColor: theme.colors.background }]}>
          <View style={styles.content}>{children}</View>
          {!keyboardVisible ? (
            <View style={[styles.footer, { paddingBottom: insets.bottom, backgroundColor: theme.colors.navigationSurface, borderTopColor: theme.colors.divider }]}>
              {destinations.map((item) => {
                const selected = pathname === item.path;
                const badge = item.path === '/notifications' ? notifications.data?.count ?? 0 : 0;
                return (
                  <TouchableRipple key={String(item.path)} style={styles.destination} accessibilityRole="tab" accessibilityState={{ selected }} onPress={() => router.navigate(item.path)}>
                    <View style={styles.destinationContent}>
                      <View style={[styles.destinationIcon, selected && { backgroundColor: theme.colors.surfaceSelected }]}>
                        {item.path === '/profile' ? <Avatar.Text size={24} label={initials(user?.fullName)} style={{ backgroundColor: theme.colors.primary }} color={theme.colors.onPrimary} /> : <Icon source={item.icon} size={24} color={selected ? theme.colors.link : theme.colors.onSurfaceVariant} />}
                        {badge > 0 ? <Badge style={styles.badge}>{badge > 99 ? '99+' : badge}</Badge> : null}
                      </View>
                      <Text style={[styles.destinationLabel, { color: selected ? theme.colors.onSurface : theme.colors.onSurfaceVariant }]}>{item.label}</Text>
                    </View>
                  </TouchableRipple>
                );
              })}
            </View>
          ) : null}
          <Modal visible={visible} transparent animationType="fade" onRequestClose={closeDrawer} statusBarTranslucent>
            <GestureHandlerRootView style={styles.shell}>
              <View style={styles.modal}>
                <Pressable style={[StyleSheet.absoluteFill, { backgroundColor: theme.colors.backdrop }]} onPress={closeDrawer} accessibilityLabel={STR.navigation.closeMenu} />
                <GestureDetector gesture={closeGesture}>
                  <SafeAreaView style={[styles.drawer, { width: Math.min(width - spacing.xxl, layout.drawerMaxWidth), backgroundColor: theme.colors.navigationSurface }]}>
                    <View style={[styles.rail, { backgroundColor: theme.colors.rail }]}>
                      <RailItem icon="message-text-outline" label={STR.navigation.allChats} selected={!activeProject} onPress={() => setSelectedProject(null)} />
                      {recent.map((item) => <RailItem key={item.id} label={item.name} badge={item.unreadCount} onPress={() => navigate(`/chat/${item.id}`)} />)}
                      <View style={[styles.separator, { backgroundColor: theme.colors.divider }]} />
                      <ScrollView showsVerticalScrollIndicator={false} contentContainerStyle={styles.railList}>
                        {projects.data?.map((project) => <RailItem key={project.id} label={project.name} selected={activeProject?.id === project.id} onPress={() => { setSelectedProject(project.id); navigate(`/projects/${project.id}`); }} />)}
                        <RailItem icon="plus" label={STR.navigation.addProject} onPress={() => { setSelectedProject(null); navigate('/projects'); }} />
                      </ScrollView>
                    </View>
                    <View style={styles.drawerBody}>
                      <View style={styles.drawerHeader}>
                        <Text variant="titleLarge" style={styles.drawerTitle} numberOfLines={2}>{activeProject?.name ?? STR.navigation.allChats}</Text>
                        <IconButton icon="close" accessibilityLabel={STR.navigation.closeMenu} onPress={closeDrawer} />
                      </View>
                      {projects.isError ? <StateView status="error" errorText={normalizeError(projects.error).message} onRetry={() => projects.refetch()} /> : null}
                      {conversations.isPending ? <StateView status="loading" /> : conversations.isError ? <StateView status="error" errorText={normalizeError(conversations.error).message} onRetry={() => conversations.refetch()} /> : (
                        <ScrollView contentContainerStyle={styles.channelList}>
                          {activeProject ? (
                            <>
                              <Text style={[styles.sectionLabel, { color: theme.colors.onSurfaceVariant }]}>{STR.navigation.channels}</Text>
                              {groupChannels.map((item) => <DrawerRow key={item.id} icon="pound" label={item.name} onPress={() => navigate(`/chat/${item.id}`)} />)}
                              <Text style={[styles.sectionLabel, { color: theme.colors.onSurfaceVariant }]}>{STR.navigation.boards}</Text>
                              {boards.isPending ? <StateView status="loading" /> : boards.isError ? <StateView status="error" errorText={normalizeError(boards.error).message} onRetry={() => boards.refetch()} /> : boards.data?.map((board) => <DrawerRow key={board.id} icon="view-column-outline" label={board.name} onPress={() => navigate(`/projects/${activeProject.id}/kanban?boardId=${board.id}`)} />)}
                              <DrawerRow icon="account-group-outline" label={STR.projects.membersTitle} onPress={() => navigate(`/projects/${activeProject.id}/members`)} />
                            </>
                          ) : (
                            <>
                              <DrawerRow icon="message-plus-outline" label={STR.chat.newDirect} onPress={() => navigate('/chat/new')} />
                              {directChats.map((item) => <DrawerRow key={item.id} icon="account-outline" label={item.name} badge={item.unreadCount} onPress={() => navigate(`/chat/${item.id}`)} />)}
                              {directChats.length === 0 ? <StateView status="empty" emptyText={STR.chat.empty} /> : null}
                            </>
                          )}
                        </ScrollView>
                      )}
                    </View>
                  </SafeAreaView>
                </GestureDetector>
              </View>
            </GestureHandlerRootView>
          </Modal>
        </View>
      </GestureDetector>
    </AppNavigationContext.Provider>
  );
}

function RailItem({ label, icon, selected, badge = 0, onPress }: { label: string; icon?: string; selected?: boolean; badge?: number; onPress: () => void }) {
  const theme = useTheme<AppTheme>();
  return (
    <TouchableRipple onPress={onPress} accessibilityLabel={label} accessibilityRole="button" accessibilityState={{ selected }} style={styles.railItem}>
      <View style={[styles.railAvatar, { backgroundColor: selected ? theme.colors.primary : theme.colors.surfaceRaised, borderRadius: selected ? radius.lg : radius.pill }]}>
        {icon ? <Icon source={icon} size={24} color={selected ? theme.colors.onPrimary : theme.colors.onSurface} /> : <Text style={{ color: selected ? theme.colors.onPrimary : theme.colors.onSurface }}>{initials(label)}</Text>}
        {badge > 0 ? <Badge style={styles.railBadge}>{badge > 99 ? '99+' : badge}</Badge> : null}
      </View>
    </TouchableRipple>
  );
}

function DrawerRow({ label, icon, badge = 0, onPress }: { label: string; icon: string; badge?: number; onPress: () => void }) {
  const theme = useTheme();
  return <TouchableRipple onPress={onPress} style={styles.channelRow}><View style={styles.channelContent}><Icon source={icon} size={22} color={theme.colors.onSurfaceVariant} /><Text style={styles.rowLabel}>{label}</Text>{badge > 0 ? <Badge>{badge}</Badge> : null}</View></TouchableRipple>;
}

const styles = StyleSheet.create({
  shell: { flex: 1 }, content: { flex: 1 }, modal: { flex: 1, flexDirection: 'row' },
  drawer: { flexDirection: 'row', height: '100%' }, rail: { width: layout.railWidth, alignItems: 'center' },
  railList: { alignItems: 'center', paddingBottom: spacing.lg },
  railItem: { width: layout.railWidth, minHeight: 56, alignItems: 'center', justifyContent: 'center' },
  railAvatar: { width: layout.avatarSize, height: layout.avatarSize, alignItems: 'center', justifyContent: 'center' },
  railBadge: { position: 'absolute', right: -spacing.xs, bottom: -spacing.xs },
  separator: { height: 1, width: spacing.xxl, marginVertical: spacing.sm },
  drawerBody: { flex: 1 }, drawerHeader: { flexDirection: 'row', alignItems: 'center', paddingLeft: spacing.lg },
  drawerTitle: { flex: 1, fontWeight: '700' }, channelList: { padding: spacing.sm },
  sectionLabel: { paddingHorizontal: spacing.sm, marginTop: spacing.xl, marginBottom: spacing.sm, fontWeight: '700', fontSize: 12 },
  channelRow: { borderRadius: radius.sm }, channelContent: { flexDirection: 'row', gap: spacing.sm, alignItems: 'center', padding: spacing.md, minHeight: layout.touchTarget },
  rowLabel: { flex: 1 }, footer: { flexDirection: 'row', borderTopWidth: StyleSheet.hairlineWidth },
  destination: { flex: 1, minHeight: layout.footerHeight }, destinationContent: { alignItems: 'center', paddingVertical: spacing.sm, gap: spacing.xs },
  destinationIcon: { minWidth: 48, height: 28, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center' },
  destinationLabel: { fontSize: 11, fontWeight: '600', textAlign: 'center' }, badge: { position: 'absolute', top: -spacing.xs, right: -spacing.xs },
});
