import { MD3DarkTheme, MD3LightTheme, type MD3Theme } from 'react-native-paper';
import { colors, type AppColorScheme } from './tokens';

export type AppTheme = MD3Theme & { colors: MD3Theme['colors'] & Record<keyof typeof colors.dark, string> };

/**
 * Chuyển design tokens sang theme Material 3 của React Native Paper.
 * @reference docs/plan-app/01-phase-1.md §4.1
 */
export function getPaperTheme(scheme: AppColorScheme): AppTheme {
  const base = scheme === 'dark' ? MD3DarkTheme : MD3LightTheme;
  const c = colors[scheme];

  return {
    ...base,
    roundness: 12,
    colors: {
      ...base.colors,
      ...c,
      primary: scheme === 'dark' ? c.link : c.primary,
      onPrimary: scheme === 'dark' ? c.rail : c.onPrimary,
      primaryContainer: c.primaryContainer,
      onPrimaryContainer: c.onPrimaryContainer,
      secondary: c.accent,
      onSecondary: '#FFFFFF',
      secondaryContainer: c.primaryContainer,
      onSecondaryContainer: c.onPrimaryContainer,
      surface: c.surface,
      onSurface: c.onSurface,
      surfaceVariant: c.surfaceVariant,
      onSurfaceVariant: c.onSurfaceVariant,
      outline: c.outline,
      outlineVariant: c.divider,
      error: c.error,
      onError: c.onError,
      elevation: {
        level0: 'transparent', level1: c.surfaceRaised, level2: c.surfaceRaised,
        level3: c.surfaceRaised, level4: c.surfaceSelected, level5: c.surfaceSelected,
      },
      inverseSurface: scheme === 'dark' ? colors.light.surface : colors.dark.surface,
      inverseOnSurface: scheme === 'dark' ? colors.light.onSurface : colors.dark.onSurface,
      inversePrimary: scheme === 'dark' ? colors.light.link : colors.dark.link,
      background: c.surface,
      onBackground: c.onSurface,
    },
  };
}
