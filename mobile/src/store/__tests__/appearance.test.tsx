import { fireEvent, render, waitFor } from '@testing-library/react-native';
import * as SecureStore from 'expo-secure-store';
import React from 'react';
import { Button, Text } from 'react-native';
import { AppearanceProvider, useAppearance } from '../appearance';

function Preference() {
  const { scheme, setScheme } = useAppearance();
  return <><Text>{scheme}</Text><Button title="Chọn sáng" onPress={() => { void setScheme('light'); }} /></>;
}

beforeEach(async () => {
  await SecureStore.deleteItemAsync('remoteapp.appearance');
});

test('mặc định tối và lưu lựa chọn sáng vào thiết bị', async () => {
  const screen = await render(<AppearanceProvider><Preference /></AppearanceProvider>);
  await waitFor(() => expect(screen.getByText('dark')).toBeTruthy());
  await fireEvent.press(screen.getByText('Chọn sáng'));
  await waitFor(() => expect(screen.getByText('light')).toBeTruthy());
  expect(await SecureStore.getItemAsync('remoteapp.appearance')).toBe('light');
}, 15000);

test('khôi phục theme sáng đã lưu khi mở ứng dụng', async () => {
  await SecureStore.setItemAsync('remoteapp.appearance', 'light');
  const screen = await render(<AppearanceProvider><Preference /></AppearanceProvider>);
  await waitFor(() => expect(screen.getByText('light')).toBeTruthy());
}, 15000);

test('preference không hợp lệ khởi động bằng theme tối', async () => {
  await SecureStore.setItemAsync('remoteapp.appearance', 'invalid');
  const screen = await render(<AppearanceProvider><Preference /></AppearanceProvider>);
  await waitFor(() => expect(screen.getByText('dark')).toBeTruthy());
});
