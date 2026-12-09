import { createContext, useContext } from 'react';

export const AppNavigationContext = createContext<{ openDrawer: () => void } | null>(null);

/** Lối mở drawer cho header trong app shell. */
export function useAppNavigation() {
  return useContext(AppNavigationContext);
}
