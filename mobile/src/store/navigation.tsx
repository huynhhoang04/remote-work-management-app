import { createContext, useContext } from 'react';

export const AppNavigationContext = createContext<{ toggleRail: () => void } | null>(null);

/** Lối ẩn/hiện rail điều hướng trong header của app shell. */
export function useAppNavigation() {
  return useContext(AppNavigationContext);
}
