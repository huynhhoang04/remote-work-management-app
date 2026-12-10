import { useQuery } from '@tanstack/react-query';
import React, { useEffect, useRef, useState } from 'react';
import { AppState, Linking, View } from 'react-native';
import { List, Switch, Text, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useNotificationPreferences, useSetNotificationPreferences } from '@/features/profile/hooks';
import { Notifications } from './safeNotifications';
import { registerForPushNotifications } from './push';
import { spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';

/** Cùng một lựa chọn server cho nút chuông và trang cài đặt, quyền OS đọc lại khi resume. */
export function usePushPreference() {
  const preferences = useNotificationPreferences();
  const update = useSetNotificationPreferences();
  const inFlight = useRef(false);
  const [requesting, setRequesting] = useState(false);
  const { show } = useSnackbar();
  const permission = useQuery({ queryKey: ['device-push-permission'], queryFn: async () => {
    try { return Notifications ? (await Notifications.getPermissionsAsync()).status : 'unavailable'; }
    catch { return 'unavailable'; }
  } });
  useEffect(() => {
    const listener = AppState.addEventListener('change', (state) => {
      if (state === 'active') { void permission.refetch(); void preferences.refetch(); }
    });
    return () => listener.remove();
  }, [permission.refetch, preferences.refetch]);
  const toggle = async () => {
    if (!preferences.data || update.isPending || inFlight.current) return;
    inFlight.current = true; setRequesting(true);
    try {
      const enabled = !preferences.data.pushEnabled;
      if (enabled) {
        if (!Notifications) { show(STR.account.permissionUnavailable); return; }
        const status = await Notifications.requestPermissionsAsync();
        await permission.refetch();
        if (!status.granted) { show(STR.account.deviceBlocked); return; }
        await registerForPushNotifications();
      }
      await update.mutateAsync(enabled);
      show(STR.account.pushChanged);
    } catch (error) { show(normalizeError(error).message); }
    finally { inFlight.current = false; setRequesting(false); }
  };
  return { preferences, update, permission, toggle, requesting };
}
export function PushPreference() {
  const theme = useTheme();
  const { preferences, update, permission, toggle, requesting } = usePushPreference();
  if (preferences.isError) return <StateView status="error" errorText={normalizeError(preferences.error).message} onRetry={() => preferences.refetch()} />;
  return <View style={{ gap: spacing.sm }}>
    <List.Item title={STR.account.push} titleNumberOfLines={3} description={STR.account.pushHint} descriptionNumberOfLines={0}
      left={(p) => <List.Icon {...p} icon={preferences.data?.pushEnabled ? 'bell-outline' : 'bell-off-outline'} />}
      right={() => <Switch style={{ alignSelf: 'flex-start', marginTop: spacing.sm }} accessibilityLabel={STR.account.push} value={preferences.data?.pushEnabled ?? false} disabled={!preferences.data || update.isPending || requesting} onValueChange={() => void toggle()} />} />
    {permission.data && permission.data !== 'granted' ? <View style={{ paddingHorizontal: spacing.lg, gap: spacing.sm }}>
      <Text style={{ color: theme.colors.onSurfaceVariant }}>{permission.data === 'unavailable' ? STR.account.permissionUnavailable : STR.account.deviceBlocked}</Text>
      {permission.data !== 'unavailable' ? <AppButton variant="text" label={STR.account.openSettings} onPress={() => { void Linking.openSettings(); }} /> : null}
    </View> : null}
  </View>;
}
