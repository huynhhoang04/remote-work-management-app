import * as ImagePicker from 'expo-image-picker';
import { router, Stack } from 'expo-router';
import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View } from 'react-native';
import { Icon, Text, TouchableRipple, useTheme } from 'react-native-paper';
import { z } from 'zod';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { ControlledField } from '@/components/ControlledField';
import { ProfileCover } from '@/components/ProfileCover';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useMe, useUpdateMe, useUploadAvatar } from '@/features/profile/hooks';
import { PROFILE_COVERS } from '@/theme/avatarPools';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { zodResolver } from '@/utils/zodResolver';
const schema = z.object({ fullName: z.string().trim().min(1, STR.account.nameRequired).max(100, STR.account.nameRequired), aboutMe: z.string().max(500, STR.account.aboutLimit) });
export default function EditProfileScreen() {
  const theme = useTheme(); const { show } = useSnackbar();
  const me = useMe(); const save = useUpdateMe(); const avatar = useUploadAvatar();
  const [coverKey, setCoverKey] = useState('profile-1');
  const form = useForm<z.infer<typeof schema>>({ defaultValues: { fullName: '', aboutMe: '' }, resolver: zodResolver(schema) });
  useEffect(() => { if (me.data && !form.formState.isDirty) form.reset({ fullName: me.data.fullName, aboutMe: me.data.aboutMe || '' }); }, [me.data, form]);
  useEffect(() => { if (me.data) setCoverKey(me.data.coverKey ?? 'profile-1'); }, [me.data]);
  const submit = form.handleSubmit(async (values) => {
    try { await save.mutateAsync({ ...values, aboutMe: values.aboutMe.trim() || null, coverKey }); show(STR.profile.saved); router.back(); }
    catch (error) { show(normalizeError(error).message); }
  });
  const pickAvatar = async () => {
    try {
      if (!(await ImagePicker.requestMediaLibraryPermissionsAsync()).granted) { show(STR.profileExtra.avatarFailed); return; }
      const result = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], allowsEditing: true, aspect: [1, 1], quality: 0.7 });
      if (result.canceled || !result.assets[0]) return;
      const asset = result.assets[0];
      await avatar.mutateAsync({ uri: asset.uri, name: asset.fileName || `avatar-${Date.now()}.jpg`, mimeType: asset.mimeType || 'image/jpeg' });
      show(STR.profileExtra.avatarChanged);
    } catch (error) { show(normalizeError(error).message); }
  };
  return <View style={{ flex: 1, backgroundColor: theme.colors.background }}><Stack.Screen options={{ title: STR.account.editProfile }} />
    {me.isPending ? <StateView status="loading" /> : me.isError ? <StateView status="error" errorText={normalizeError(me.error).message} onRetry={() => me.refetch()} /> :
      <KeyboardAvoidingView style={{ flex: 1 }} behavior={Platform.OS === 'ios' ? 'padding' : undefined}><ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ padding: spacing.lg, gap: spacing.md, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' }}>
        <AppButton label={STR.account.avatar} icon="camera-outline" variant="outline" loading={avatar.isPending} onPress={pickAvatar} />
        <Text variant="titleSmall">{STR.profileExtra.coverTitle}</Text>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>{STR.profileExtra.coverHint}</Text>
        <View style={styles.coverGrid}>
          {PROFILE_COVERS.map((cover) => (
            <TouchableRipple key={cover.key} onPress={() => setCoverKey(cover.key)} style={[styles.coverOption, { borderColor: coverKey === cover.key ? theme.colors.primary : theme.colors.outlineVariant }]}>
              <View>
                <ProfileCover coverKey={cover.key} iconSize={44} style={styles.coverPreview} />
                {coverKey === cover.key ? <View style={styles.coverCheck}><Icon source="check-circle" size={20} color={theme.colors.primary} /></View> : null}
                <Text variant="labelSmall" style={styles.coverLabel}>{cover.label}</Text>
              </View>
            </TouchableRipple>
          ))}
        </View>
        <ControlledField control={form.control} name="fullName" label={STR.profile.fullName} maxLength={100} error={form.formState.errors.fullName?.message} />
        <ControlledField control={form.control} name="aboutMe" label={STR.account.about} maxLength={500} multiline error={form.formState.errors.aboutMe?.message} />
        <AppButton label={STR.save} onPress={submit} loading={save.isPending} />
      </ScrollView></KeyboardAvoidingView>}
  </View>;
}

const styles = StyleSheet.create({
  coverGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  coverOption: { borderRadius: radius.md, borderWidth: 2, overflow: 'hidden', width: 150 },
  coverPreview: { height: 64, width: '100%' },
  coverCheck: { backgroundColor: '#FFFFFF', borderRadius: 12, position: 'absolute', right: 4, top: 4 },
  coverLabel: { padding: spacing.xs },
});
