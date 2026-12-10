import React from 'react';
import { fireEvent, render } from '@testing-library/react-native';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PaperProvider } from 'react-native-paper';
import ProjectDetailScreen from '@/app/(app)/projects/[id]/index';
import { SnackbarProvider } from '@/components/SnackbarProvider';
import { getPaperTheme } from '@/theme/paperTheme';
import { STR } from '@/utils/constants';

jest.mock('expo-router', () => ({ useLocalSearchParams: () => ({ id: 'qa-project' }), router: { push: jest.fn() }, Stack: { Screen: () => null } }));
jest.mock('@/features/chat/hooks', () => ({ useChannels: () => ({ data: [], isPending: false }) }));
jest.mock('@/features/tasks/hooks', () => ({ useBoards: () => ({ data: [], isPending: false }) }));
jest.mock('@/features/projects/hooks', () => ({
  ...jest.requireActual('@/features/projects/hooks'),
  useProject: () => ({ data: { id: 'qa-project', name: 'QA project', role: 'OWNER' }, isPending: false }),
  useMembers: () => ({ data: [], isPending: false }),
  useInvites: () => ({ data: [], isPending: false, isError: false }),
}));

test('project invite opens through the real Portal without losing snackbar/query context', async () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false, gcTime: 0 } } });
  const screen = await render(<PaperProvider theme={getPaperTheme('dark')}><QueryClientProvider client={client}><SnackbarProvider><ProjectDetailScreen /></SnackbarProvider></QueryClientProvider></PaperProvider>);
  await fireEvent.press(screen.getByText(STR.projects.addMember));
  await fireEvent.press(await screen.findByText(STR.emailInvite.email));
  expect(await screen.findByText(STR.emailInvite.hint)).toBeTruthy();
  await fireEvent.press(screen.getByText(STR.emailInvite.send));
  expect(await screen.findByText(STR.emailInvite.invalid)).toBeTruthy();
  await screen.unmount(); client.clear();
});
