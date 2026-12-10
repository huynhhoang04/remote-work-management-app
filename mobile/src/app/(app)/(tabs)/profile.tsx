import { router, useFocusEffect } from 'expo-router';
import React, { useCallback, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { Avatar, List, Surface, Text, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { authImageSource } from '@/api/files';
import { AppButton } from '@/components/AppButton';
import { StateView } from '@/components/StateView';
import { SkeletonList } from '@/components/SkeletonList';
import { TabHeader } from '@/components/TabHeader';
import { useMe } from '@/features/profile/hooks';
import { layout, radius, spacing } from '@/theme/tokens';
import { colorFromString, initials } from '@/utils/format';
import { STR } from '@/utils/constants';

/** Hồ sơ xem nhanh; sửa hồ sơ, trạng thái và cài đặt là các luồng riêng. */
export default function ProfileScreen() {
  const theme = useTheme();
  const me = useMe();
  const [now, setNow] = useState(Date.now());
  useFocusEffect(useCallback(() => {
    setNow(Date.now());
    const timer = setInterval(() => setNow(Date.now()), 30_000);
    return () => clearInterval(timer);
  }, []));
  const header = <TabHeader title={STR.navigation.personal} actions={[{ icon: 'cog-outline', onPress: () => router.push('/settings'), accessibilityLabel: STR.account.settings }]} />;
  if (me.isPending) return <View style={styles.flex}>{header}<SkeletonList count={2} /></View>;
  if (me.isError || !me.data) return <View style={styles.flex}>{header}<StateView status="error" errorText={normalizeError(me.error).message} onRetry={() => me.refetch()} /></View>;
  const user = me.data;
  const source = authImageSource(user.avatarUrl);
  const status = !user.statusExpiresAt || new Date(user.statusExpiresAt).getTime() > now ? user.customStatus : null;
  return <View style={[styles.flex, { backgroundColor: theme.colors.background }]}>{header}
    <ScrollView contentContainerStyle={styles.container}>
      <Surface elevation={0} style={[styles.card, { backgroundColor: theme.colors.surface }]}>
        <View style={[styles.banner, { backgroundColor: theme.colors.primaryContainer }]} />
        <View style={styles.identity}>
          {source ? <Avatar.Image size={80} source={source} /> : <Avatar.Text size={80} maxFontSizeMultiplier={1.2} label={initials(user.fullName)} style={{ backgroundColor: colorFromString(user.fullName) }} />}
          <Text variant="headlineSmall" style={styles.name}>{user.fullName}</Text>
          <Text style={{ color: theme.colors.onSurfaceVariant }}>{user.email}</Text>
          {status ? <Text style={{ color: theme.colors.onSurface }}>{status}</Text> : null}
          <View style={styles.actions}>
            <AppButton label={STR.account.editStatus} icon="message-outline" variant="outline" onPress={() => router.push('/profile/status')} style={styles.action} />
            <AppButton label={STR.account.editProfile} icon="account-edit-outline" onPress={() => router.push('/profile/edit')} style={styles.action} />
          </View>
        </View>
      </Surface>
      <Surface elevation={0} style={[styles.details, { backgroundColor: theme.colors.surface }]}>
        <Text variant="titleSmall">{STR.account.about}</Text>
        <Text style={{ color: theme.colors.onSurfaceVariant }}>{user.aboutMe || STR.account.aboutEmpty}</Text>
        <Text variant="titleSmall" style={{ marginTop: spacing.md }}>{STR.account.memberSince}</Text>
        <Text style={{ color: theme.colors.onSurfaceVariant }}>{user.createdAt ? new Date(user.createdAt).toLocaleDateString('vi-VN') : '—'}</Text>
      </Surface>
      <Surface elevation={0} style={[styles.card, { backgroundColor: theme.colors.surface }]}>
        <List.Item title={STR.profileExtra.mySchedule} titleNumberOfLines={3} left={(p) => <List.Icon {...p} icon="calendar-month-outline" />} right={(p) => <List.Icon {...p} icon="chevron-right" />} onPress={() => router.push('/schedule')} />
        <List.Item title={STR.profileExtra.myStats} titleNumberOfLines={3} left={(p) => <List.Icon {...p} icon="chart-bar" />} right={(p) => <List.Icon {...p} icon="chevron-right" />} onPress={() => router.push('/stats')} />
      </Surface>
    </ScrollView>
  </View>;
}
const styles = StyleSheet.create({
  flex: { flex: 1 }, container: { padding: spacing.lg, gap: spacing.lg, paddingBottom: spacing.xxl, width: '100%', maxWidth: layout.contentMaxWidth, alignSelf: 'center' },
  card: { borderRadius: radius.lg, overflow: 'hidden' }, banner: { height: 88 }, identity: { padding: spacing.lg, gap: spacing.sm, marginTop: -spacing.xxl },
  name: { fontWeight: '700', marginTop: spacing.sm }, actions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, marginTop: spacing.md }, action: { flexGrow: 1, flexBasis: 180 },
  details: { padding: spacing.lg, borderRadius: radius.lg, gap: spacing.sm },
});
