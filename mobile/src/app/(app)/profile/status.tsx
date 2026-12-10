import { router, Stack } from 'expo-router';
import React, { useEffect, useState } from 'react';
import { ScrollView, View } from 'react-native';
import { Chip, Text, TextInput, useTheme } from 'react-native-paper';
import { normalizeError } from '@/api/errors';
import { AppButton } from '@/components/AppButton';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useMe, useUpdateMe } from '@/features/profile/hooks';
import { layout, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
export default function EditStatusScreen() {
  const theme = useTheme(); const { show } = useSnackbar(); const me = useMe(); const update = useUpdateMe();
  const [text, setText] = useState(''); const [expiry, setExpiry] = useState('none'); const [dirty, setDirty] = useState(false);
  useEffect(() => { if (me.data && !dirty) { setText(me.data.customStatus || ''); setExpiry(me.data.statusExpiresAt ? 'keep' : 'none'); } }, [me.data, dirty]);
  const save = async (clear = false) => {
    if (text.length > 100) { show(STR.account.statusLimit); return; }
    const end = new Date(); end.setHours(23, 59, 59, 999);
    const at = expiry === '1' || expiry === '4' ? new Date(Date.now() + Number(expiry) * 3_600_000).toISOString() : expiry === 'today' ? end.toISOString() : expiry === 'keep' ? me.data?.statusExpiresAt || null : null;
    try { await update.mutateAsync({ customStatus: clear ? null : text.trim() || null, statusExpiresAt: clear || !text.trim() ? null : at }); show(STR.account.statusSaved); router.back(); }
    catch (error) { show(normalizeError(error).message); }
  };
  return <View style={{ flex: 1, backgroundColor: theme.colors.background }}><Stack.Screen options={{ title: STR.account.editStatus }} />
    {me.isPending ? <StateView status="loading" /> : me.isError ? <StateView status="error" errorText={normalizeError(me.error).message} onRetry={() => me.refetch()} /> : <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ padding: spacing.lg, gap: spacing.lg, maxWidth: layout.contentMaxWidth, width: '100%', alignSelf: 'center' }}>
      <TextInput mode="outlined" label={STR.account.status} placeholder={STR.account.noStatus} value={text} onChangeText={(v) => { setText(v); setDirty(true); }} maxLength={100} multiline />
      <Text>{STR.account.expiry}</Text><View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}>
        {[...(me.data?.statusExpiresAt ? [['keep', STR.account.keepExpiry]] : []), ['1', STR.account.hour], ['4', STR.account.fourHours], ['today', STR.account.today], ['none', STR.account.never]].map(([key, label]) => <Chip hitSlop={{ top: spacing.sm, bottom: spacing.sm }} key={key} selected={expiry === key} onPress={() => { setExpiry(key); setDirty(true); }} style={{ minHeight: layout.touchTarget, justifyContent: 'center' }}>{label}</Chip>)}
      </View><AppButton label={STR.save} loading={update.isPending} onPress={() => void save()} />
      <AppButton label={STR.account.clearStatus} variant="text" disabled={update.isPending} onPress={() => void save(true)} />
    </ScrollView>}
  </View>;
}
