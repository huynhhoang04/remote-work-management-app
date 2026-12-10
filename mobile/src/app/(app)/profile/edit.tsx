import * as ImagePicker from 'expo-image-picker';
import { router, Stack } from 'expo-router';
import React, { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { KeyboardAvoidingView, Platform, ScrollView, View } from 'react-native';
import { useTheme } from 'react-native-paper';
import { z } from 'zod';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { ControlledField } from '@/components/ControlledField';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useMe, useUpdateMe, useUploadAvatar } from '@/features/profile/hooks';
import { layout, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { zodResolver } from '@/utils/zodResolver';
const schema = z.object({ fullName: z.string().trim().min(1, STR.account.nameRequired).max(100, STR.account.nameRequired), aboutMe: z.string().max(500, STR.account.aboutLimit) });
export default function EditProfileScreen() {
  const theme = useTheme(); const { show } = useSnackbar();
  const me = useMe(); const save = useUpdateMe(); const avatar = useUploadAvatar();
  const form = useForm<z.infer<typeof schema>>({ defaultValues: { fullName: '', aboutMe: '' }, resolver: zodResolver(schema) });
  useEffect(() => { if (me.data && !form.formState.isDirty) form.reset({ fullName: me.data.fullName, aboutMe: me.data.aboutMe || '' }); }, [me.data, form]);
  const submit = form.handleSubmit(async (values) => {
    try { await save.mutateAsync({ ...values, aboutMe: values.aboutMe.trim() || null }); show(STR.profile.saved); router.back(); }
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
        <ControlledField control={form.control} name="fullName" label={STR.profile.fullName} maxLength={100} error={form.formState.errors.fullName?.message} />
        <ControlledField control={form.control} name="aboutMe" label={STR.account.about} maxLength={500} multiline error={form.formState.errors.aboutMe?.message} />
        <AppButton label={STR.save} onPress={submit} loading={save.isPending} />
      </ScrollView></KeyboardAvoidingView>}
  </View>;
}
