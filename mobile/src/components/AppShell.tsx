import { StatusBar } from 'expo-status-bar';
import { router, usePathname, type Href } from 'expo-router';
import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Dimensions, Keyboard, Modal, Platform, Pressable, StyleSheet, View, useWindowDimensions, type GestureResponderEvent } from 'react-native';
import { Gesture, GestureDetector, GestureHandlerRootView } from 'react-native-gesture-handler';
import Animated, { runOnJS, useAnimatedStyle, useSharedValue, withTiming } from 'react-native-reanimated';
import { Avatar, Badge, Icon, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { authImageSource } from '@/api/files';
import { useConversations } from '@/features/chat/hooks';
import { useUnreadNotificationCount } from '@/features/notifications/hooks';
import { AppNavigationContext } from '@/store/navigation';
import { useSession } from '@/store/session';
import type { AppTheme } from '@/theme/paperTheme';
import { layout, motion, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { initials } from '@/utils/format';
import { NavigationDrawer } from './NavigationDrawer';

const destinations: { path: Href; label: string; icon: string }[] = [
  { path: '/today', label: STR.navigation.home, icon: 'home-variant-outline' },
  { path: '/deadlines', label: STR.navigation.deadlines, icon: 'calendar-month-outline' },
  { path: '/notifications', label: STR.notifications.title, icon: 'bell-outline' },
  { path: '/profile', label: STR.navigation.personal, icon: 'account-circle-outline' },
];

/** Shell thích ứng: drawer trượt trên phone, cùng panel ghim/thu lại trên tablet rộng. */
export function AppShell({ children }: { children: React.ReactNode }) {
  const theme = useTheme<AppTheme>();
  const pathname = usePathname();
  const { width, fontScale } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const isChatRoom = /^\/chat\/[^/]+$/.test(pathname) && pathname !== '/chat/new';
  const activeTab = pathname.startsWith('/profile') || pathname.startsWith('/schedule') || pathname === '/settings' || pathname === '/stats'
    ? '/profile' : pathname === '/deadlines' ? '/deadlines' : pathname === '/notifications' ? '/notifications' : '/today';
  const { user } = useSession();
  const conversations = useConversations();
  const notifications = useUnreadNotificationCount();
  const pendingProject = useRef<string | null | undefined>(undefined);
  const touchStartX = useRef<number | null>(null);
  const touchStartY = useRef<number | null>(null);
  const [visible, setVisible] = useState(false);
  const [railVisible, setRailVisible] = useState(true);
  const [dockEnabled, setDockEnabled] = useState(true);
  const [selectedProject, setSelectedProject] = useState<string | null>(null);
  const [keyboardVisible, setKeyboardVisible] = useState(false);
  const [keyboardInset, setKeyboardInset] = useState(0);
  const wide = width >= layout.wideBreakpoint;
  const docked = wide && dockEnabled;
  const drawerWidth = Math.min(width - spacing.xxl, layout.drawerMaxWidth);
  const offset = useSharedValue(-drawerWidth);
  const drawerStyle = useAnimatedStyle(() => ({ transform: [{ translateX: offset.value }] }));
  const scrimStyle = useAnimatedStyle(() => ({ opacity: Math.max(0, 1 + offset.value / drawerWidth) }));

  useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', (event) => { setKeyboardVisible(true); const alreadyResized = Math.max(0, Dimensions.get('screen').height - Dimensions.get('window').height - insets.bottom); setKeyboardInset(Math.max(0, event.endCoordinates.height - alreadyResized)); });
    const hide = Keyboard.addListener('keyboardDidHide', () => { setKeyboardVisible(false); setKeyboardInset(0); });
    return () => { show.remove(); hide.remove(); };
  }, [insets.bottom]);
  useEffect(() => {
    if (visible && pendingProject.current !== undefined) return;
    const projectId = pathname.match(/^\/projects\/([^/]+)/)?.[1];
    const conversationId = pathname.match(/^\/chat\/([^/]+)/)?.[1];
    if (projectId && !['new', 'join'].includes(projectId)) setSelectedProject(projectId);
    else if (conversationId && conversationId !== 'new') setSelectedProject(conversations.data?.find((item) => item.id === conversationId)?.projectId ?? null);
    else if (pathname === '/chat') setSelectedProject(null);
  }, [pathname, conversations.data, visible]);

  const finishClose = useCallback(() => {
    setVisible(false);
    const nextProject = pendingProject.current;
    pendingProject.current = undefined;
    if (nextProject !== undefined) router.navigate(nextProject ? `/projects/${nextProject}` : '/chat');
  }, []);
  const closeDrawer = useCallback(() => {
    if (wide) { setDockEnabled(false); setVisible(false); return; }
    offset.value = withTiming(-drawerWidth, { duration: motion.drawerClose }, (finished) => { if (finished) runOnJS(finishClose)(); });
  }, [drawerWidth, finishClose, offset, wide]);
  const toggleRail = useCallback(() => {
    Keyboard.dismiss();
    setRailVisible((current) => !current);
  }, []);
  const navigation = useMemo(() => ({ toggleRail }), [toggleRail]);
  const hideRail = useCallback(() => setRailVisible(false), []);
  const showRail = useCallback(() => setRailVisible(true), []);
  const openDrawer = useCallback(() => {
    Keyboard.dismiss();
    if (wide) { setDockEnabled(true); return; }
    offset.value = -drawerWidth;
    setVisible(true);
  }, [drawerWidth, offset, wide]);
  const onShellTouchStart = useCallback((event: GestureResponderEvent) => {
    const singleTouch = event.nativeEvent.touches.length === 1;
    touchStartX.current = singleTouch ? event.nativeEvent.pageX : null;
    touchStartY.current = singleTouch ? event.nativeEvent.pageY : null;
  }, []);
  const shouldCaptureRailSwipe = useCallback((event: GestureResponderEvent) => {
    const startX = touchStartX.current;
    const startY = touchStartY.current;
    if (startX === null || startY === null || docked) return false;
    const deltaX = event.nativeEvent.pageX - startX;
    const deltaY = event.nativeEvent.pageY - startY;
    if (Math.abs(deltaX) < 25 || Math.abs(deltaY) > Math.abs(deltaX)) return false;
    return deltaX < 0
      ? railVisible && startX <= layout.railWidth + spacing.xs
      : !railVisible && startX <= layout.drawerEdge;
  }, [docked, railVisible]);
  const onRailSwipeRelease = useCallback((event: GestureResponderEvent) => {
    const startX = touchStartX.current;
    const endX = event.nativeEvent.pageX;
    touchStartX.current = null;
    touchStartY.current = null;
    if (startX === null || docked) return;
    if (endX - startX < -50 && railVisible && startX <= layout.railWidth + spacing.xs) hideRail();
    else if (endX - startX > 50 && !railVisible && startX <= layout.drawerEdge) showRail();
  }, [docked, hideRail, railVisible, showRail]);
  const closeGesture = Gesture.Pan().activeOffsetX(-20).failOffsetY([-16, 16])
    .onUpdate((event) => { offset.value = Math.min(0, event.translationX); })
    .onEnd((event) => {
      if (event.translationX < -drawerWidth * 0.25 || event.velocityX < -700) runOnJS(closeDrawer)();
      else offset.value = withTiming(0, { duration: motion.drawerOpen });
    });

  function navigate(path: Href) {
    pendingProject.current = undefined;
    if (!docked) closeDrawer();
    router.navigate(path);
  }
  function selectProject(id: string | null) {
    setSelectedProject(id);
    // Đổi dự án trong rail giữ panel mở, chọn kênh/bảng mới đóng trên phone.
    if (wide) router.navigate(id ? `/projects/${id}` : '/chat');
    // Android native stack đổi route sau khi Modal đóng; panel vẫn đổi dự án ngay.
    else pendingProject.current = id;
  }
  useEffect(() => {
    if (!wide || pendingProject.current === undefined) return;
    const nextProject = pendingProject.current;
    pendingProject.current = undefined;
    setVisible(false);
    router.navigate(nextProject ? `/projects/${nextProject}` : '/chat');
  }, [wide]);

  const panel = <NavigationDrawer projectId={selectedProject} pathname={pathname} onProjectChange={selectProject} onNavigate={navigate} onClose={closeDrawer} />;
  const footerVisible = !keyboardVisible && !isChatRoom;

  return <AppNavigationContext.Provider value={navigation}>
      <View onTouchStart={onShellTouchStart} onMoveShouldSetResponderCapture={shouldCaptureRailSwipe} onResponderRelease={onRailSwipeRelease} onResponderTerminate={() => { touchStartX.current = null; touchStartY.current = null; }} style={[styles.shell, { backgroundColor: theme.colors.background }]}>
        <View style={styles.body}>
          {docked ? railVisible ? <View style={{ width: layout.dockedDrawerWidth }}>{panel}</View> : null : railVisible ? <View style={{ width: layout.railWidth + spacing.xs }}><NavigationDrawer railOnly projectId={selectedProject} pathname={pathname} onProjectChange={(id) => { setSelectedProject(id); router.navigate(id ? `/projects/${id}` : '/chat'); }} onNavigate={(path) => router.navigate(path)} onClose={closeDrawer} /></View> : null}
          <View style={[styles.main, Platform.OS === 'android' && keyboardVisible && { paddingBottom: keyboardInset + (isChatRoom ? layout.footerHeight : 0) } ]}>
            <View style={[styles.content, isChatRoom && !keyboardVisible && { paddingBottom: insets.bottom }]}>{children}</View>
          </View>
        </View>
        {footerVisible ? <View style={[styles.footer, { paddingBottom: insets.bottom, backgroundColor: theme.colors.navigationSurface, borderTopColor: theme.colors.divider }]}>
          <View style={styles.destinations}>{destinations.map((item) => {
            const selected = activeTab === item.path;
            const badge = item.path === '/notifications' ? notifications.data?.count ?? 0 : 0;
            return <TouchableRipple key={String(item.path)} style={styles.destination} accessibilityRole="tab" accessibilityLabel={item.label} accessibilityState={{ selected }} onPress={() => router.navigate(item.path)}>
              <View style={styles.destinationContent}>
                <View style={[styles.destinationIcon, selected && { backgroundColor: theme.colors.surfaceSelected }]}>
                  {item.path === '/profile' ? user?.avatarUrl ? <Avatar.Image size={24} source={authImageSource(user.avatarUrl)!} /> : <Avatar.Text size={24} maxFontSizeMultiplier={1.2} label={initials(user?.fullName)} style={{ backgroundColor: theme.colors.brandPrimary }} color={theme.colors.onBrandPrimary} /> : <Icon source={item.icon} size={24} color={selected ? theme.colors.link : theme.colors.onSurfaceVariant} />}
                  {badge > 0 ? <Badge style={styles.badge}>{badge > 99 ? '99+' : badge}</Badge> : null}
                </View>
                <Text style={[styles.destinationLabel, { color: selected ? theme.colors.onSurface : theme.colors.onSurfaceVariant }]}>{item.path === '/deadlines' && fontScale > 1.3 ? STR.navigation.calendarShort : item.label}</Text>
              </View>
            </TouchableRipple>;
          })}</View>
        </View> : null}
        <Modal visible={visible && !wide} transparent animationType="none" onShow={() => { offset.value = withTiming(0, { duration: motion.drawerOpen }); }} onRequestClose={closeDrawer} statusBarTranslucent>
          <GestureHandlerRootView style={styles.modal}>
            <StatusBar style={theme.dark ? 'light' : 'dark'} />
            <Animated.View style={[StyleSheet.absoluteFill, scrimStyle]}><Pressable style={[StyleSheet.absoluteFill, { backgroundColor: theme.colors.backdrop }]} onPress={closeDrawer} accessibilityLabel={STR.navigation.closeMenu} /></Animated.View>
            <GestureDetector gesture={closeGesture}><Animated.View style={[styles.drawer, { width: drawerWidth }, drawerStyle]}>{panel}</Animated.View></GestureDetector>
          </GestureHandlerRootView>
        </Modal>
      </View>
  </AppNavigationContext.Provider>;
}
const styles = StyleSheet.create({
  shell: { flex: 1 }, body: { flex: 1, flexDirection: 'row' }, main: { flex: 1, minWidth: 0 }, content: { flex: 1 }, modal: { flex: 1 }, drawer: { height: '100%' },
  footer: { borderTopWidth: StyleSheet.hairlineWidth }, destinations: { flexDirection: 'row', alignSelf: 'center', width: '100%', maxWidth: layout.contentMaxWidth },
  destination: { flex: 1, minHeight: layout.footerHeight }, destinationContent: { alignItems: 'center', paddingVertical: spacing.sm, paddingHorizontal: spacing.xs, gap: spacing.xs },
  destinationIcon: { minWidth: layout.touchTarget, height: 28, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center' },
  destinationLabel: { fontSize: 11, fontWeight: '600', textAlign: 'center', maxWidth: '100%', alignSelf: 'stretch' }, badge: { position: 'absolute', top: -spacing.xs, right: -spacing.xs },
});
