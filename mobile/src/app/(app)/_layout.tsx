import { Redirect, Stack, useLocalSearchParams } from 'expo-router';
import React, { useEffect } from 'react';
import { StateView } from '@/components/StateView';
import { normalizeInviteCode } from '@/utils/invite';
import { Appbar, useTheme } from 'react-native-paper';
import { View } from 'react-native';
import { router } from 'expo-router';
import { AppShell } from '@/components/AppShell';
import { useAppNavigation } from '@/store/navigation';
import { useSession } from '@/store/session';
import { STR } from '@/utils/constants';

/**
 * Layout nhóm màn hình sau đăng nhập — chặn khi chưa có phiên.
 * Tabs là màn chính; chi tiết (dự án, task, lịch, chat) push đè lên.
 * Mỗi màn chi tiết tự khai báo tiêu đề qua <Stack.Screen options>.
 * @reference docs/plan-app/02-phase-2.md §2
 */
export default function AppLayout() {
  const { isReady, isAuthenticated } = useSession();
  const { code } = useLocalSearchParams<{ code?: string }>();
  const invite = normalizeInviteCode(code);

  if (!isReady) return null;
  if (!isAuthenticated) return invite ? <RememberInviteLogin code={invite} /> : <Redirect href="/login" />;

  return <AppShell><ApplicationStack /></AppShell>;
}

function ApplicationStack() {
  const theme = useTheme();
  const navigation = useAppNavigation();
  return (
    <Stack
      screenOptions={{
        animation: 'fade',
        statusBarStyle: theme.dark ? 'light' : 'dark',
        headerStyle: { backgroundColor: theme.colors.surface },
        headerTintColor: theme.colors.onSurface,
        headerTitleStyle: { fontWeight: '600', fontSize: 18 },
        headerShadowVisible: false,
        headerLeft: () => <View style={{ flexDirection: 'row' }}>{router.canGoBack() ? <Appbar.BackAction onPress={() => router.back()} /> : null}<Appbar.Action icon="menu" accessibilityLabel={STR.navigation.openMenu} onPress={navigation?.toggleRail} /></View>,
        headerBackButtonDisplayMode: 'minimal',
        contentStyle: { backgroundColor: theme.colors.background },
      }}
    >
      <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
      <Stack.Screen name="projects/new" options={{ title: STR.projects.createTitle }} />
      <Stack.Screen name="projects/join" options={{ title: STR.projects.joinTitle }} />
    </Stack>
  );
}

function RememberInviteLogin({ code }: { code: string }) {
  const { rememberInvite } = useSession();
  useEffect(() => {
    let active = true;
    void rememberInvite(code).catch(() => undefined).finally(() => { if (active) router.replace('/login'); });
    return () => { active = false; };
  }, [code, rememberInvite]);
  return <StateView status="loading" />;
}
