import * as SecureStore from 'expo-secure-store';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { AppColorScheme } from '@/theme/tokens';

const APPEARANCE_KEY = 'remoteapp.appearance';
const AppearanceContext = createContext({
  scheme: 'dark' as AppColorScheme,
  setScheme: async (_scheme: AppColorScheme): Promise<void> => {},
});

/** Lựa chọn giao diện trên thiết bị, khôi phục độc lập với phiên đăng nhập. */
export function AppearanceProvider({ children }: { children: React.ReactNode }) {
  const [scheme, updateScheme] = useState<AppColorScheme>('dark');
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let active = true;
    SecureStore.getItemAsync(APPEARANCE_KEY).then((saved) => {
      if (active && (saved === 'light' || saved === 'dark')) updateScheme(saved);
    }).catch(() => {}).finally(() => { if (active) setReady(true); });
    return () => { active = false; };
  }, []);

  const setScheme = useCallback(async (next: AppColorScheme) => {
    await SecureStore.setItemAsync(APPEARANCE_KEY, next);
    updateScheme(next);
  }, []);
  const value = useMemo(() => ({ scheme, setScheme }), [scheme, setScheme]);
  return <AppearanceContext.Provider value={value}>{ready ? children : null}</AppearanceContext.Provider>;
}

/** Đọc và thay đổi theme của thiết bị. */
export function useAppearance() {
  return useContext(AppearanceContext);
}
