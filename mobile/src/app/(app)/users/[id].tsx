import { Stack, useLocalSearchParams } from 'expo-router';
import React from 'react';
import { ScrollView, View } from 'react-native';
import { Avatar, Text, useTheme } from 'react-native-paper';
import { authImageSource } from '@/api/files';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { usePublicProfile } from '@/features/profile/hooks';
import { layout, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { initials } from '@/utils/format';
export default function PublicProfileScreen() {
  const { id } = useLocalSearchParams<{ id: string }>(); const theme = useTheme(); const profile = usePublicProfile(id);
  const user = profile.data; const source = authImageSource(user?.avatarUrl);
  return <View style={{ flex: 1, backgroundColor: theme.colors.background }}><Stack.Screen options={{ title: STR.account.profileTitle }} />
    {profile.isPending ? <StateView status="loading" /> : profile.isError || !user ? <StateView status="error" errorText={normalizeError(profile.error).message} onRetry={() => profile.refetch()} /> : <ScrollView contentContainerStyle={{ padding: spacing.xl, gap: spacing.lg, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' }}>
      {source ? <Avatar.Image size={80} source={source} /> : <Avatar.Text size={80} maxFontSizeMultiplier={1.2} label={initials(user.fullName)} />}
      <Text variant="headlineSmall">{user.fullName}</Text>
      {user.customStatus && (!user.statusExpiresAt || new Date(user.statusExpiresAt).getTime() > Date.now()) ? <Text>{user.customStatus}</Text> : null}
      <Text variant="titleSmall">{STR.account.about}</Text><Text>{user.aboutMe || STR.account.aboutEmpty}</Text>
      <Text variant="titleSmall">{STR.account.memberSince}</Text><Text>{user.createdAt ? new Date(user.createdAt).toLocaleDateString('vi-VN') : '—'}</Text>
    </ScrollView>}
  </View>;
}
