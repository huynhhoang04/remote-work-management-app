import { router, Stack, useLocalSearchParams } from 'expo-router';
import React from 'react';
import { Alert, RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, Chip, Surface, Text, useTheme } from 'react-native-paper';
import { chatRemindersApi } from '@/api/chatReminders';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { useConversation, useReminderEvents } from '@/features/chat/hooks';
import { useProject } from '@/features/projects/hooks';
import { layout, radius, spacing } from '@/theme/tokens';
import type { ReminderDto } from '@/types/api';
import { STR } from '@/utils/constants';
import { formatZonedTime } from '@/utils/format';

/** Danh sách lịch của kênh; MEMBER/VIEWER đọc, ADMIN+ quản lý. */
export default function RemindersScreen() {
  const {id}=useLocalSearchParams<{id:string}>();
  useReminderEvents(id);
  const theme=useTheme();const {show}=useSnackbar();const cache=useQueryClient();
  const channel=useConversation(id);const project=useProject(channel.data?.projectId??'');
  const canManage=project.data?.role==='OWNER'||project.data?.role==='ADMIN';
  const rules=useQuery({queryKey:['chat-reminders',id],queryFn:()=>chatRemindersApi.list(id),enabled:channel.data?.type==='GROUP'});
  const state=useMutation({
    mutationFn:({rule,next}:{rule:ReminderDto;next:ReminderDto['state']})=>chatRemindersApi.state(id,rule.id,next,rule.version),
    onSuccess:()=>cache.invalidateQueries({queryKey:['chat-reminders',id]}),
    onError:(error)=>{show(normalizeError(error).message);void rules.refetch();},
  });
  function cancel(rule:ReminderDto) { Alert.alert(STR.bot.cancel,STR.bot.cancelConfirm,[{text:STR.cancel,style:'cancel'},{text:STR.bot.cancel,style:'destructive',onPress:()=>state.mutate({rule,next:'CANCELLED'})}]); }
  if(channel.data&&channel.data.type!=='GROUP')return <StateView status="error" errorText={STR.common.permissionDenied}/>;
  if(channel.isPending||project.isPending||rules.isPending) return <StateView status="loading"/>;
  if(channel.isError||project.isError||rules.isError) return <StateView status="error" errorText={normalizeError(channel.error??project.error??rules.error).message} onRetry={()=>{void channel.refetch();void project.refetch();void rules.refetch();}}/>;
  return <View style={[styles.screen,{backgroundColor:theme.colors.background}]}>
    <Stack.Screen options={{title:STR.bot.title}}/>
    <ScrollView contentContainerStyle={styles.content} refreshControl={<RefreshControl refreshing={rules.isRefetching} onRefresh={()=>void rules.refetch()}/>}>
      <Text style={{color:theme.colors.onSurfaceVariant}}>{STR.bot.intro}</Text>
      {canManage?<Button mode="contained" icon="plus" onPress={()=>router.push(`/chat/${id}/reminder`)}>{STR.bot.newRule}</Button>:null}
      {!rules.data?.length?<StateView status="empty" icon="calendar-clock-outline" emptyText={STR.bot.empty}/>:rules.data.map((rule)=><Surface key={rule.id} elevation={0} style={[styles.card,{backgroundColor:theme.colors.surfaceVariant}]}>
        <View style={styles.heading}><Text variant="titleMedium" style={styles.flex}>{rule.spec.title}</Text><Chip compact>{STR.bot.states[rule.state]}</Chip></View>
        <Text>{rule.spec.recurrenceType==='WEEKLY'?`${STR.bot.weekly} · ${rule.spec.weekdays.map((day)=>STR.schedule.weekdays[day-1]).join(', ')} · ${rule.spec.weekCount} ${STR.bot.weeks}`:STR.bot.once}</Text>
        <Text style={{color:theme.colors.onSurfaceVariant}}>{rule.spec.timezone}</Text>
        {rule.nextSendAt?<Text>{STR.bot.next}: {formatZonedTime(rule.nextSendAt,rule.spec.timezone)}</Text>:null}
        <Text>{STR.bot.sent}: {rule.sentCount} · {STR.bot.skipped}: {rule.skippedCount} · {STR.bot.cancelled}: {rule.cancelledCount} · {STR.bot.pending}: {rule.pendingCount}</Text>
        {canManage?<View style={styles.actions}>
          {rule.state!=='CANCELLED'?<Button disabled={state.isPending} icon="pencil-outline" onPress={()=>router.push(`/chat/${id}/reminder?ruleId=${rule.id}`)}>{STR.common.edit}</Button>:null}
          {rule.state==='ACTIVE'||rule.state==='PAUSED'?<Button disabled={state.isPending} loading={state.isPending&&state.variables?.rule.id===rule.id} onPress={()=>state.mutate({rule,next:rule.state==='ACTIVE'?'PAUSED':'ACTIVE'})}>{rule.state==='ACTIVE'?STR.bot.paused:STR.bot.resume}</Button>:null}
          {rule.state==='ACTIVE'||rule.state==='PAUSED'?<Button disabled={state.isPending} textColor={theme.colors.error} onPress={()=>cancel(rule)}>{STR.bot.cancel}</Button>:null}
          <Button onPress={()=>router.push(`/chat/${id}/reminder-history?ruleId=${rule.id}`)}>{STR.bot.viewHistory}</Button>
        </View>:null}
      </Surface>)}
    </ScrollView>
  </View>;
}
const styles=StyleSheet.create({screen:{flex:1},content:{padding:spacing.lg,gap:spacing.md,width:'100%',maxWidth:layout.contentMaxWidth,alignSelf:'center',paddingBottom:spacing.xxl},card:{padding:spacing.lg,borderRadius:radius.lg,gap:spacing.sm},heading:{flexDirection:'row',alignItems:'center',gap:spacing.sm,flexWrap:'wrap'},flex:{flexGrow:1,flexShrink:1},actions:{flexDirection:'row',flexWrap:'wrap'}});
