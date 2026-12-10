import { router, Stack, useLocalSearchParams } from 'expo-router';
import React, { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTheme } from 'react-native-paper';
import { chatRemindersApi } from '@/api/chatReminders';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { useSnackbar } from '@/components/SnackbarProvider';
import { ReminderForm } from '@/features/chat/ReminderForm';
import { useConversation } from '@/features/chat/hooks';
import { useProject } from '@/features/projects/hooks';
import { spacing } from '@/theme/tokens';
import type { ReminderPayload } from '@/types/api';
import { STR } from '@/utils/constants';

/** Tạo/sửa cùng form, conflict tải version mới và giữ nội dung người dùng đang nhập. */
export default function ReminderEditorScreen() {
  const {id,ruleId}=useLocalSearchParams<{id:string;ruleId?:string}>();
  const theme=useTheme();const {show}=useSnackbar();const cache=useQueryClient();
  const channel=useConversation(id);const project=useProject(channel.data?.projectId??'');
  const rules=useQuery({queryKey:['chat-reminders',id],queryFn:()=>chatRemindersApi.list(id),enabled:Boolean(ruleId)});
  const initial=rules.data?.find((rule)=>rule.id===ruleId);
  const [editVersion,setEditVersion]=useState<number|undefined>();
  useEffect(()=>{if(editVersion===undefined&&initial)setEditVersion(initial.version);},[editVersion,initial]);
  const canManage=project.data?.role==='OWNER'||project.data?.role==='ADMIN';
  const save=useMutation({mutationFn:(payload:ReminderPayload)=>ruleId?chatRemindersApi.update(id,ruleId,payload):chatRemindersApi.create(id,payload)});
  async function submit(payload:ReminderPayload) {
    try {await save.mutateAsync(payload);await cache.invalidateQueries({queryKey:['chat-reminders',id]});show(STR.common.saved);router.back();}
    catch(error){const parsed=normalizeError(error);show(parsed.code==='RESOURCE_VERSION_CONFLICT'?STR.bot.versionConflict:parsed.message);if(parsed.code==='RESOURCE_VERSION_CONFLICT'){const latest=await rules.refetch();setEditVersion(latest.data?.find((rule)=>rule.id===ruleId)?.version);}}
  }
  if(channel.data&&channel.data.type!=='GROUP')return <StateView status="error" errorText={STR.common.permissionDenied}/>;
  if(channel.isPending||project.isPending||(ruleId&&rules.isPending))return <StateView status="loading"/>;
  if(channel.isError||project.isError||(ruleId&&rules.isError))return <StateView status="error" errorText={normalizeError(channel.error??project.error??rules.error).message} onRetry={()=>{void channel.refetch();void project.refetch();if(ruleId)void rules.refetch();}}/>;
  if(!canManage||channel.data?.type!=='GROUP')return <StateView status="error" errorText={STR.common.permissionDenied}/>;
  if(ruleId&&!initial)return <StateView status="error" errorText={STR.bot.ruleMissing} onRetry={()=>rules.refetch()}/>;
  return <View style={[styles.screen,{backgroundColor:theme.colors.background}]}><Stack.Screen options={{title:ruleId?STR.bot.editRule:STR.bot.newRule}}/><ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled"><ReminderForm key={ruleId??'new'} channelId={id} initial={initial} version={editVersion} submitting={save.isPending} onSubmit={submit}/></ScrollView></View>;
}
const styles=StyleSheet.create({screen:{flex:1},content:{padding:spacing.lg,paddingBottom:spacing.xxl}});
