import { router, Stack } from 'expo-router';
import { PushPreference } from '@/features/push/PushPreference';
import React from 'react';
import { useForm } from 'react-hook-form';
import { Alert, KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View } from 'react-native';
import { Card, Icon, SegmentedButtons, Text, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { ControlledField } from '@/components/ControlledField';
import { useSnackbar } from '@/components/SnackbarProvider';
import { StateView } from '@/components/StateView';
import { SkeletonList } from '@/components/SkeletonList';
import { useChangePassword, useLogout } from '@/features/auth/hooks';
import { changePasswordSchema, type ChangePasswordForm } from '@/schemas/auth';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { useAppearance } from '@/store/appearance';
import { zodResolver } from '@/utils/zodResolver';

/** Cài đặt giao diện, push toàn tài khoản, mật khẩu và đăng xuất. */
export default function AppSettingsScreen() {
  const theme = useTheme();
  const { scheme, setScheme } = useAppearance();
  const { show } = useSnackbar();

  const changePassword = useChangePassword();
  const logout = useLogout();

  const passwordForm = useForm<ChangePasswordForm>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { oldPassword: '', newPassword: '' },
  });

  const onChangePassword = passwordForm.handleSubmit(async (values) => {
    try {
      await changePassword.mutateAsync(values);
      show(STR.profile.passwordChanged);
      await logout.mutateAsync();
      router.replace('/login');
    } catch (error) {
      show(normalizeError(error).message);
    }
  });

  const confirmLogout = () => {
    Alert.alert(STR.profile.logout, STR.profile.logoutConfirm, [
      { text: STR.cancel, style: 'cancel' },
      {
        text: STR.profile.logout,
        style: 'destructive',
        onPress: async () => {
          await logout.mutateAsync();
          router.replace('/login');
        },
      },
    ]);
  };

  const header = <Stack.Screen options={{ title: STR.account.settings }} />;

  return (
    <View style={[styles.screen, { backgroundColor: theme.colors.background }]}>
      {header}
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={styles.flex}>
        <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled" showsVerticalScrollIndicator={false}>
          <Card mode="contained" style={styles.card}>
            <Card.Content style={{ gap: spacing.md }}>
              <Text variant="titleMedium">{STR.navigation.appearance}</Text>
              <SegmentedButtons value={scheme} onValueChange={(value) => { void setScheme(value as 'dark' | 'light').catch(() => show(STR.unknownError)); }} buttons={[
                { value: 'dark', label: STR.navigation.dark, icon: 'weather-night' },
                { value: 'light', label: STR.navigation.light, icon: 'white-balance-sunny' },
              ]} />
            </Card.Content>
          </Card>
          <PushPreference />
          <Card mode="contained" style={styles.card}>
            <Card.Content>
              <View style={styles.sectionHeader}>
                <Icon source="lock-reset" size={20} color={theme.colors.primary} />
                <Text variant="titleSmall">{STR.profile.changePassword}</Text>
              </View>
              <ControlledField
                control={passwordForm.control}
                name="oldPassword"
                label={STR.profile.oldPassword}
                error={passwordForm.formState.errors.oldPassword?.message}
                secure
                leftIcon="lock-outline"
              />
              <ControlledField
                control={passwordForm.control}
                name="newPassword"
                label={STR.profile.newPassword}
                error={passwordForm.formState.errors.newPassword?.message}
                helperText={STR.auth.passwordHint}
                secure
                leftIcon="lock-check-outline"
              />
              <AppButton
                label={STR.profile.changePasswordCta}
                icon="lock-reset"
                onPress={onChangePassword}
                loading={changePassword.isPending}
                style={styles.button}
              />
            </Card.Content>
          </Card>

          <AppButton
            label={STR.profile.logout}
            variant="danger"
            icon="logout"
            onPress={confirmLogout}
            loading={logout.isPending}
            style={styles.logout}
          />
        </ScrollView>
      </KeyboardAvoidingView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  flex: { flex: 1 },
  container: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' },
  card: { borderRadius: radius.lg },
  noPadding: { padding: 0 },
  identity: { alignItems: 'center', gap: spacing.xs, paddingVertical: spacing.lg },
  avatarLabel: { fontSize: 28, fontWeight: '700' },
  name: { fontWeight: '700', marginTop: spacing.sm },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, marginBottom: spacing.md },
  readonlyRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.md,
    marginTop: spacing.xs,
  },
  button: { marginTop: spacing.md },
  logout: { marginTop: spacing.sm },
});
