import * as ImagePicker from 'expo-image-picker';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Alert, ScrollView, StyleSheet, View } from 'react-native';
import { Button, Card, Icon, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import type { UploadableFile } from '@/api/files';
import { AppButton } from '@/components/AppButton';
import { ProjectAvatar } from '@/components/EntityAvatar';
import { ProjectCover } from '@/components/ProjectCover';
import { ProjectForm as ProjectFields } from '@/features/projects/ProjectForm';
import { useSnackbar } from '@/components/SnackbarProvider';
import { SkeletonList } from '@/components/SkeletonList';
import { StateView } from '@/components/StateView';
import {
  useClearProjectAvatar,
  useClearProjectCover,
  useDeleteProject,
  useProject,
  useUpdateProject,
  useUploadProjectAvatar,
  useUploadProjectCover,
} from '@/features/projects/hooks';
import { projectSchema, type ProjectForm } from '@/schemas/project';
import { PROJECT_COVERS } from '@/theme/avatarPools';
import { radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { zodResolver } from '@/utils/zodResolver';

/**
 * Cài đặt dự án: sửa thông tin, xoá (Owner).
 * @reference docs/plan-app/02-phase-2.md §5.3
 */
export default function ProjectSettingsScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const theme = useTheme();
  const { show } = useSnackbar();
  const project = useProject(id);
  const updateProject = useUpdateProject(id);
  const deleteProject = useDeleteProject();
  const uploadAvatar = useUploadProjectAvatar(id);
  const uploadCover = useUploadProjectCover(id);
  const clearAvatar = useClearProjectAvatar(id);
  const clearCover = useClearProjectCover(id);
  const [coverKey, setCoverKey] = useState('cover-1');
  const [coverDirty, setCoverDirty] = useState(false);

  const form = useForm<ProjectForm>({
    resolver: zodResolver(projectSchema),
    defaultValues: { name: '', description: '', aiPrompt: '' },
  });

  useEffect(() => {
    if (project.data) {
      form.reset({ name: project.data.name, description: project.data.description ?? '', aiPrompt: project.data.aiPrompt ?? '' });
      setCoverKey(project.data.coverKey ?? 'cover-1');
      setCoverDirty(false);
    }
  }, [project.data, form]);

  function assetToFile(asset: ImagePicker.ImagePickerAsset, fallbackName: string): UploadableFile {
    return {
      uri: asset.uri,
      name: asset.fileName ?? fallbackName,
      mimeType: asset.mimeType ?? 'image/jpeg',
      size: asset.fileSize ?? null,
    };
  }

  async function pickProjectImage(crop: boolean, fallbackName: string, aspect?: [number, number]): Promise<UploadableFile | null> {
    const permission = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!permission.granted) {
      show(STR.projectsExtra.imagePickFailed);
      return null;
    }
    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ['images'],
      allowsEditing: crop,
      ...(crop && aspect ? { aspect } : {}),
      quality: 0.8,
    });
    const asset = result.canceled ? undefined : result.assets[0];
    return asset ? assetToFile(asset, fallbackName) : null;
  }

  async function onPickAvatar() {
    const file = await pickProjectImage(true, 'project-avatar.jpg', [1, 1]);
    if (!file) return;
    try {
      await uploadAvatar.mutateAsync(file);
      show(STR.common.saved);
    } catch (error) {
      show(normalizeError(error).message);
    }
  }

  async function onPickCover() {
    const file = await pickProjectImage(false, 'project-cover.jpg');
    if (!file) return;
    try {
      await uploadCover.mutateAsync(file);
      setCoverDirty(false);
      show(STR.common.saved);
    } catch (error) {
      show(normalizeError(error).message);
    }
  }

  async function onClearAvatar() {
    try {
      await clearAvatar.mutateAsync();
      show(STR.common.saved);
    } catch (error) {
      show(normalizeError(error).message);
    }
  }

  async function onClearCover() {
    try {
      await clearCover.mutateAsync();
      setCoverDirty(false);
      show(STR.common.saved);
    } catch (error) {
      show(normalizeError(error).message);
    }
  }

  const onSave = form.handleSubmit(async (values) => {
    try {
      await updateProject.mutateAsync({
        name: values.name.trim(),
        description: values.description?.trim() || undefined,
        aiPrompt: values.aiPrompt?.trim() ?? '',
        coverKey: coverDirty ? coverKey : undefined,
      });
      show(STR.common.saved);
    } catch (error) {
      show(normalizeError(error).message);
    }
  });

  const onDelete = () => {
    Alert.alert(STR.projectsExtra.deleteProject, STR.projectsExtra.deleteConfirm, [
      { text: STR.cancel, style: 'cancel' },
      {
        text: STR.common.delete,
        style: 'destructive',
        onPress: async () => {
          try {
            await deleteProject.mutateAsync(id);
            show(STR.common.deleted);
            router.replace('/projects');
          } catch (error) {
            show(normalizeError(error).message);
          }
        },
      },
    ]);
  };

  const canManage = project.data?.role === 'OWNER' || project.data?.role === 'ADMIN';

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      <Stack.Screen options={{ title: STR.projectsExtra.settings }} />
      {project.isPending ? (
        <SkeletonList count={2} />
      ) : !project.data ? (
        <StateView status="error" errorText={normalizeError(project.error).message} onRetry={() => project.refetch()} />
      ) : !canManage ? (
        <StateView status="empty" icon="lock-outline" emptyText={STR.common.permissionDenied} />
      ) : (
        <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
          <Card mode="elevated" style={styles.card}>
            <Card.Content>
              <Text variant="titleSmall" style={styles.cardTitle}>{STR.projectsExtra.avatarTitle}</Text>
              <View style={styles.avatarRow}>
                <ProjectAvatar size={64} name={project.data.name} avatarKey={project.data.avatarKey} avatarUrl={project.data.avatarUrl} />
                <View style={styles.avatarActions}>
                  <Button mode="outlined" icon="upload" loading={uploadAvatar.isPending} disabled={clearAvatar.isPending || uploadCover.isPending} onPress={() => void onPickAvatar()}>{STR.projectsExtra.uploadImage}</Button>
                  {project.data.avatarUrl ? <Button mode="text" icon="restore" disabled={clearAvatar.isPending} onPress={() => void onClearAvatar()}>{STR.projectsExtra.useDefault}</Button> : null}
                </View>
              </View>
              <Text variant="titleSmall" style={styles.cardTitle}>
                {STR.projectsExtra.editTitle}
              </Text>
              <ProjectFields form={form} />
              <Text variant="titleSmall" style={styles.cardTitle}>{STR.projectsExtra.coverTitle}</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>{STR.projectsExtra.coverHint}</Text>
              <View style={styles.coverActions}>
                <Button mode="outlined" icon="upload" loading={uploadCover.isPending} disabled={clearCover.isPending || uploadAvatar.isPending} onPress={() => void onPickCover()}>{STR.projectsExtra.uploadCover}</Button>
                {project.data.coverUrl ? <Button mode="text" icon="restore" disabled={clearCover.isPending} onPress={() => void onClearCover()}>{STR.projectsExtra.useDefault}</Button> : null}
              </View>
              {project.data.coverUrl ? <ProjectCover coverKey={coverKey} coverUrl={project.data.coverUrl} iconSize={56} style={styles.currentCover} /> : null}
              <View style={styles.coverGrid}>
                {PROJECT_COVERS.map((cover) => {
                  const selected = (coverDirty || !project.data.coverUrl) && coverKey === cover.key;
                  return (
                    <TouchableRipple key={cover.key} onPress={() => { setCoverKey(cover.key); setCoverDirty(true); }} style={[styles.coverOption, { borderColor: selected ? theme.colors.primary : theme.colors.outlineVariant }]}>
                      <View>
                        <ProjectCover coverKey={cover.key} iconSize={56} style={styles.coverPreview} />
                        {selected ? <View style={styles.coverCheck}><Icon source="check-circle" size={20} color={theme.colors.primary} /></View> : null}
                        <Text variant="labelSmall" style={styles.coverLabel}>{cover.label}</Text>
                      </View>
                    </TouchableRipple>
                  );
                })}
              </View>
              <AppButton
                label={STR.save}
                icon="content-save-outline"
                onPress={onSave}
                loading={updateProject.isPending}
                style={styles.button}
              />
            </Card.Content>
          </Card>

          {project.data.role === 'OWNER' ? (
            <Card mode="elevated" style={[styles.card, { borderColor: theme.colors.error, borderWidth: StyleSheet.hairlineWidth }]}>
              <Card.Content>
                <Text variant="titleSmall" style={[styles.cardTitle, { color: theme.colors.error }]}>
                  {STR.projectsExtra.deleteProject}
                </Text>
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {STR.projectsExtra.deleteConfirm}
                </Text>
                <AppButton
                  label={STR.projectsExtra.deleteProject}
                  variant="danger"
                  icon="trash-can-outline"
                  onPress={onDelete}
                  loading={deleteProject.isPending}
                  style={styles.button}
                />
              </Card.Content>
            </Card>
          ) : null}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  container: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl },
  card: { borderRadius: radius.lg },
  cardTitle: { fontWeight: '700', marginBottom: spacing.sm, marginTop: spacing.lg },
  button: { marginTop: spacing.md },
  coverGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, marginTop: spacing.sm, marginBottom: spacing.md },
  coverOption: { borderRadius: radius.md, borderWidth: 2, overflow: 'hidden', width: 140 },
  coverPreview: { height: 72, width: '100%' },
  coverCheck: { backgroundColor: '#FFFFFF', borderRadius: 12, position: 'absolute', right: 4, top: 4 },
  coverLabel: { padding: spacing.xs },
  avatarRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.lg, marginBottom: spacing.md },
  avatarActions: { flex: 1, alignItems: 'flex-start', gap: spacing.sm },
  coverActions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, marginTop: spacing.sm },
  currentCover: { borderRadius: radius.md, height: 120, marginTop: spacing.sm, width: '100%' },
});
