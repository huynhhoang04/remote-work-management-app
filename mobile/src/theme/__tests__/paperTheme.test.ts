import { getPaperTheme } from '../paperTheme';

test.each(['dark', 'light'] as const)('dialog radius follows Material 3 dialog shape in %s theme', (scheme) => {
  const theme = getPaperTheme(scheme);
  expect(theme.roundness * 7).toBe(28);
});
