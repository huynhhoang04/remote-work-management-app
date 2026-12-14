import '@/utils/polyfills';

import { QueryClientProvider } from '@tanstack/react-query';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import React, { useEffect } from 'react';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { PaperProvider } from 'react-native-paper';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ServerWakeBanner } from '@/components/ServerWakeBanner';
import { SnackbarProvider } from '@/components/SnackbarProvider';
import { RealtimeBridge } from '@/features/notifications/RealtimeBridge';
import { configureForegroundNotifications } from '@/features/push/push';
import { queryClient } from '@/store/queryClient';
import { SessionProvider } from '@/store/session';
import { paperIconSettings } from '@/theme/icons';
import { getPaperTheme } from '@/theme/paperTheme';
import { AppearanceProvider, useAppearance } from '@/store/appearance';

/**
 * Root layout: providers + Stack toàn app.
 * @reference docs/plan-app/01-phase-1.md §5.10
 */
export default function RootLayout() {
  return <AppearanceProvider><ThemedApplication /></AppearanceProvider>;
}

function ThemedApplication() {
  const { scheme } = useAppearance();
  const theme = getPaperTheme(scheme);

  useEffect(() => {
    configureForegroundNotifications();
  }, []);

  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <SafeAreaProvider>
        <PaperProvider theme={theme} settings={paperIconSettings}>
          <QueryClientProvider client={queryClient}>
            <SessionProvider>
              <SnackbarProvider>
                <ServerWakeBanner />
                <RealtimeBridge />
                <Stack screenOptions={{ headerShown: false, animation: 'fade', statusBarStyle: scheme === 'dark' ? 'light' : 'dark' }}>
                  <Stack.Screen name="index" />
                  <Stack.Screen name="(auth)" />
                  <Stack.Screen name="(app)" />
                </Stack>
                <StatusBar style={scheme === 'dark' ? 'light' : 'dark'} />
              </SnackbarProvider>
            </SessionProvider>
          </QueryClientProvider>
        </PaperProvider>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}
