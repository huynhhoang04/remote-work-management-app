import { router, Stack, useLocalSearchParams } from 'expo-router';
import React, { useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Button, Dialog, IconButton, List, Menu, Portal, Text, TextInput, useTheme } from 'react-native-paper';
import { chatApi } from '@/api/chat';
import { tasksApi } from '@/api/tasks';
import { normalizeError } from '@/api/errors';
import { ProjectInviteDialog } from '@/features/projects/ProjectInviteDialog';
import { ProjectAvatar } from '@/components/EntityAvatar';
import { ProjectCover } from '@/components/ProjectCover';
import { RoleChip } from '@/components/RoleChip';
import { useSnackbar } from '@/components/SnackbarProvider';
import { StateView } from '@/components/StateView';
import { useChannels } from '@/features/chat/hooks';
import { useBoards } from '@/features/tasks/hooks';
import { useMembers, useProject } from '@/features/projects/hooks';
import type { AppTheme } from '@/theme/paperTheme';
import { radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { boardNameSchema, channelNameSchema } from '@/schemas/project';

interface ResourceForm {
  kind: 'board' | 'channel';
  id?: string;
  name: string;
  version?: number;
  protected?: boolean;
}

/** Trang dự án với danh sách kênh chat và bảng công việc. */
export default function ProjectDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const theme = useTheme<AppTheme>();
  const { show } = useSnackbar();
  const queryClient = useQueryClient();
  const project = useProject(id);
  const members = useMembers(id);
  const boards = useBoards(id);
  const channels = useChannels(id);
  const canManage = project.data?.role === 'OWNER' || project.data?.role === 'ADMIN';
  const [inviteVisible, setInviteVisible] = useState(false);
  const [menuVisible, setMenuVisible] = useState(false);
  const [resource, setResource] = useState<ResourceForm | null>(null);
  const [name, setName] = useState('');
  const [formError, setFormError] = useState('');
  const [deleteConfirm, setDeleteConfirm] = useState(false);

  async function refreshResources() {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['boards', id] }),
      queryClient.invalidateQueries({ queryKey: ['channels', id] }),
      queryClient.invalidateQueries({ queryKey: ['conversations'] }),
    ]);
  }

  const saveResource = useMutation({
    mutationFn: async () => {
      if (!resource) return;
      const trimmed = name.trim();
      if (resource.kind === 'board') {
        return resource.id
          ? tasksApi.updateBoard(resource.id, trimmed, resource.version!)
          : tasksApi.createBoard(id, trimmed);
      }
      return resource.id
        ? chatApi.updateChannel(resource.id, trimmed, resource.version!)
        : chatApi.createChannel(id, trimmed);
    },
    onSuccess: async () => { setResource(null); await refreshResources(); },
    onError: (error) => setFormError(normalizeError(error).message),
  });
  const removeResource = useMutation({
    mutationFn: async () => {
      if (!resource?.id) return;
      return resource.kind === 'board'
        ? tasksApi.deleteBoard(resource.id, resource.version!)
        : chatApi.deleteChannel(resource.id, resource.version!);
    },
    onSuccess: async () => { setResource(null); await refreshResources(); },
    onError: (error) => setFormError(normalizeError(error).message),
  });

  function openResource(next: ResourceForm) {
    setDeleteConfirm(false);
    setName(next.name);
    setFormError('');
    setResource(next);
  }

  function submitResource() {
    const schema = resource?.kind === 'channel' ? channelNameSchema : boardNameSchema;
    if (!schema.safeParse(name).success) { setFormError(STR.projects.nameRequired); return; }
    saveResource.mutate();
  }

  const error = project.error ?? boards.error ?? channels.error;
  if (project.isPending || boards.isPending || channels.isPending) return <StateView status="loading" />;
  if (error || !project.data) return <StateView status="error" errorText={normalizeError(error).message} onRetry={() => { void project.refetch(); void boards.refetch(); void channels.refetch(); }} />;

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <Stack.Screen options={{ title: project.data.name, headerRight: () => (
        <Menu visible={menuVisible} onDismiss={() => setMenuVisible(false)} anchor={<IconButton icon="dots-horizontal" accessibilityLabel={STR.projects.manageResource} onPress={() => setMenuVisible(true)} />}>
          <Menu.Item title={STR.projects.membersTitle} onPress={() => { setMenuVisible(false); router.push(`/projects/${id}/members`); }} />
          <Menu.Item title={STR.projectsExtra.statsShortcut} onPress={() => { setMenuVisible(false); router.push(`/projects/${id}/stats`); }} />
          <Menu.Item title={STR.projectsExtra.labelsShortcut} onPress={() => { setMenuVisible(false); router.push(`/projects/${id}/labels`); }} />
          {canManage ? <Menu.Item title={STR.projectsExtra.settings} onPress={() => { setMenuVisible(false); router.push(`/projects/${id}/settings`); }} /> : null}
          {project.data?.role === 'OWNER' ? <Menu.Item title={STR.projectsExtra.audit} onPress={() => { setMenuVisible(false); router.push(`/projects/${id}/audit`); }} /> : null}
        </Menu>
      ) }} />
      <ScrollView contentContainerStyle={styles.container}>
        <View style={styles.projectHeader}>
          <ProjectCover coverKey={project.data.coverKey} coverUrl={project.data.coverUrl} style={StyleSheet.absoluteFill} />
          <View style={styles.coverOverlay} />
          <View style={styles.headerContent}>
            <View style={styles.titleRow}>
              <ProjectAvatar size={48} name={project.data.name} avatarKey={project.data.avatarKey} avatarUrl={project.data.avatarUrl} />
              <View style={styles.titleBlock}>
                <Text variant="headlineSmall" style={styles.title} onPress={canManage ? () => router.push(`/projects/${id}/settings`) : undefined}>{project.data.name}</Text>
                <RoleChip role={project.data.role} />
              </View>
            </View>
            {project.data.description ? <Text style={styles.headerDescription}>{project.data.description}</Text> : null}
            <View style={styles.headerActions}>
              <Button icon="account-group-outline" textColor="#FFFFFF" onPress={() => router.push(`/projects/${id}/members`)}>{members.data?.length ?? 0} {STR.projects.membersTitle.toLowerCase()}</Button>
              {canManage ? <Button mode="contained" icon="account-plus-outline" onPress={() => setInviteVisible(true)}>{STR.projects.addMember}</Button> : null}
            </View>
          </View>
        </View>
        <View style={styles.sectionHeader}>
          <Text variant="titleMedium" style={styles.sectionTitle}>{STR.navigation.channels}</Text>
          {canManage ? <IconButton icon="plus" accessibilityLabel={STR.projects.createChannel} onPress={() => openResource({ kind: 'channel', name: '' })} /> : null}
        </View>
        {channels.data?.map((channel) => <List.Item key={channel.id} title={channel.name} titleStyle={styles.resourceTitle}
          left={(props) => <List.Icon {...props} icon="pound" />} onPress={() => router.push(`/chat/${channel.id}`)}
          right={() => canManage ? <IconButton icon="cog-outline" accessibilityLabel={`${STR.projects.manageResource} ${channel.name}`} onPress={() => openResource({ kind: 'channel', id: channel.id, name: channel.name, version: channel.version, protected: channel.defaultChannel })} /> : null} />)}
        <View style={styles.sectionHeader}>
          <Text variant="titleMedium" style={styles.sectionTitle}>{STR.navigation.boards}</Text>
          {canManage ? <IconButton icon="plus" accessibilityLabel={STR.projects.createBoard} onPress={() => openResource({ kind: 'board', name: '' })} /> : null}
        </View>
        {boards.data?.map((board) => <List.Item key={board.id} title={board.name} titleStyle={styles.resourceTitle}
          left={(props) => <List.Icon {...props} icon="view-column-outline" />} onPress={() => router.push(`/projects/${id}/kanban?boardId=${board.id}`)}
          right={() => canManage ? <IconButton icon="cog-outline" accessibilityLabel={`${STR.projects.manageResource} ${board.name}`} onPress={() => openResource({ kind: 'board', id: board.id, name: board.name, version: board.version, protected: board.defaultBoard })} /> : null} />)}
      </ScrollView>
      {inviteVisible ? <ProjectInviteDialog projectId={id} onDismiss={() => setInviteVisible(false)} /> : null}
      <Portal>
        <Dialog visible={Boolean(resource)} dismissable={!saveResource.isPending && !removeResource.isPending} onDismiss={() => setResource(null)}>
          <Dialog.Title>{resource?.kind === 'channel' ? STR.projects.channelName : STR.projects.boardName}</Dialog.Title>
          <Dialog.Content>
            <TextInput mode="outlined" label={resource?.kind === 'channel' ? STR.projects.channelName : STR.projects.boardName} value={name} onChangeText={setName} maxLength={resource?.kind === 'channel' ? 80 : 100} error={Boolean(formError)} />
            {deleteConfirm ? <Text style={{ marginTop: spacing.md }}>{STR.common.deleteConfirm}</Text> : null}
            {formError ? <Text style={{ color: theme.colors.error, marginTop: spacing.sm }}>{formError}</Text> : null}
          </Dialog.Content>
          <Dialog.Actions>
            {resource?.id && !resource.protected ? <Button textColor={theme.colors.error} loading={removeResource.isPending} disabled={saveResource.isPending} onPress={() => deleteConfirm ? removeResource.mutate() : setDeleteConfirm(true)}>{deleteConfirm ? STR.common.confirm : STR.common.delete}</Button> : null}
            <Button disabled={saveResource.isPending || removeResource.isPending} onPress={() => setResource(null)}>{STR.cancel}</Button>
            <Button loading={saveResource.isPending} disabled={!name.trim() || removeResource.isPending} onPress={submitResource}>{STR.save}</Button>
          </Dialog.Actions>
        </Dialog>
      </Portal>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 }, container: { padding: spacing.lg, paddingBottom: spacing.xxl },
  projectHeader: { borderRadius: radius.lg, minHeight: 180, overflow: 'hidden' },
  coverOverlay: { bottom: 0, left: 0, position: 'absolute', right: 0, top: 0, backgroundColor: 'rgba(0, 0, 0, 0.42)' },
  headerContent: { padding: spacing.lg, gap: spacing.md },
  titleRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  titleBlock: { flex: 1, alignItems: 'flex-start', gap: spacing.xs },
  title: { flex: 1, fontWeight: '700', color: '#FFFFFF' }, headerDescription: { color: 'rgba(255, 255, 255, 0.86)' },
  headerActions: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: spacing.sm },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', marginTop: spacing.lg },
  sectionTitle: { flex: 1, fontWeight: '700' },
  resourceTitle: { fontWeight: '500' },
});
