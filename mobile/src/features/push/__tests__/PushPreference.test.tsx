import React from 'react';
import { act, renderHook, waitFor } from '@testing-library/react-native';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { usersApi } from '@/api/users';
import { usePushPreference } from '../PushPreference';
import { Notifications } from '../safeNotifications';
import { registerForPushNotifications } from '../push';
jest.mock('@/api/users', () => ({ usersApi: { notificationPreferences: jest.fn(), setNotificationPreferences: jest.fn() } }));
jest.mock('../safeNotifications', () => ({ Notifications: { getPermissionsAsync: jest.fn(), requestPermissionsAsync: jest.fn() } }));
jest.mock('../push', () => ({ registerForPushNotifications: jest.fn() }));
jest.mock('@/components/SnackbarProvider', () => ({ useSnackbar: () => ({ show: jest.fn() }) }));
function wrapper() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0, networkMode: 'always' }, mutations: { retry: false, gcTime: 0, networkMode: 'always' } } });
  return function Wrapper({ children }: { children: React.ReactNode }) { return <QueryClientProvider client={client}>{children}</QueryClientProvider>; };
}
beforeEach(() => {
  jest.clearAllMocks();
  (usersApi.notificationPreferences as jest.Mock).mockResolvedValue({ pushEnabled: false });
  (Notifications!.getPermissionsAsync as jest.Mock).mockResolvedValue({ status: 'denied', granted: false });
});
test('OS denial preserves account preference and does not register device', async () => {
  (Notifications!.requestPermissionsAsync as jest.Mock).mockResolvedValue({ status: 'denied', granted: false });
  const { result } = await renderHook(() => { const value = usePushPreference(); return { ...value, preferences: { ...value.preferences } }; }, { wrapper: wrapper() });
  await waitFor(() => { if (result.current.preferences.isError) throw result.current.preferences.error; expect(result.current.preferences.data?.pushEnabled).toBe(false); });
  await act(async () => { await result.current.toggle(); });
  expect(usersApi.setNotificationPreferences).not.toHaveBeenCalled();
  expect(registerForPushNotifications).not.toHaveBeenCalled();
});
test('turning off applies to both consumers without requesting OS permission', async () => {
  (usersApi.notificationPreferences as jest.Mock).mockResolvedValue({ pushEnabled: true });
  (usersApi.setNotificationPreferences as jest.Mock).mockResolvedValue({ pushEnabled: false });
  const { result } = await renderHook(() => { const first = usePushPreference(), second = usePushPreference(); return { first: {...first, preferences: {...first.preferences}}, second: {...second, preferences: {...second.preferences}} }; }, { wrapper: wrapper() });
  await waitFor(() => expect(result.current.first.preferences.data?.pushEnabled).toBe(true));
  await act(async () => { await result.current.first.toggle(); });
  await waitFor(() => expect(result.current.second.preferences.data?.pushEnabled).toBe(false));
  expect(usersApi.setNotificationPreferences).toHaveBeenCalledWith(false, expect.anything());
  expect(Notifications!.requestPermissionsAsync).not.toHaveBeenCalled();
});
test('granted device can enable account push and register token', async () => {
  (Notifications!.requestPermissionsAsync as jest.Mock).mockResolvedValue({ status: 'granted', granted: true });
  (Notifications!.getPermissionsAsync as jest.Mock).mockResolvedValue({ status: 'granted', granted: true });
  (usersApi.setNotificationPreferences as jest.Mock).mockResolvedValue({ pushEnabled: true });
  const { result } = await renderHook(() => { const value = usePushPreference(); return { ...value, preferences: { ...value.preferences } }; }, { wrapper: wrapper() });
  await waitFor(() => { if (result.current.preferences.isError) throw result.current.preferences.error; expect(result.current.preferences.data?.pushEnabled).toBe(false); });
  await act(async () => { await result.current.toggle(); });
  expect(registerForPushNotifications).toHaveBeenCalled();
  await waitFor(() => expect(result.current.preferences.data?.pushEnabled).toBe(true));
});
