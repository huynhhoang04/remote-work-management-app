import { Stack, useLocalSearchParams } from 'expo-router';
import React from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { useInfiniteQuery } from '@tanstack/react-query';
import { Button, Text, useTheme } from 'react-native-paper';
import { chatRemindersApi } from '@/api/chatReminders';
import { normalizeError } from '@/api/errors';
import { StateView } from '@/components/StateView';
import { layout, radius, spacing } from '@/theme/tokens';
import { STR } from '@/utils/constants';
import { formatZonedTime } from '@/utils/format';

/** Lịch sử gửi/bỏ lỡ, có revision và kết quả giao để quản trị kiểm tra. */
export default function ReminderHistoryScreen() {
  const {id,ruleId}=useLocalSearchParams<{id:string;ruleId:string}>();const theme=useTheme();
  const history=useInfiniteQuery({queryKey:['chat-reminder-history',id,ruleId],queryFn:({pageParam})=>chatRemindersApi.history(id,ruleId,pageParam),initialPageParam:0,getNextPageParam:(page)=>page.number+1<page.totalPages?page.number+1:undefined,enabled:Boolean(ruleId)});
  if(history.isPending)return <StateView status="loading"/>;
  if(history.isError)return <StateView status="error" errorText={normalizeError(history.error).message} onRetry={()=>history.refetch()}/>;
  const items=history.data.pages.flatMap((page)=>page.content);
  const labels={PENDING:STR.bot.pending,SENT:STR.bot.sent,SKIPPED:STR.bot.skipped,CANCELLED:STR.bot.cancelled};
  return <View style={[styles.screen,{backgroundColor:theme.colors.background}]}><Stack.Screen options={{title:STR.bot.viewHistory}}/><ScrollView contentContainerStyle={styles.content}>
    {!items.length?<StateView status="empty" emptyText={STR.bot.noHistory}/>:items.map((item)=><View key={item.id} style={[styles.card,{backgroundColor:theme.colors.surfaceVariant}]}>
      <Text variant="titleMedium">{labels[item.state]}</Text><Text>{STR.bot.eventAt}: {formatZonedTime(item.eventAt,item.timezone)}</Text><Text>{STR.bot.sendAt}: {formatZonedTime(item.sendAt,item.timezone)}</Text><Text>{item.timezone} ({item.offset}) · {STR.bot.revision} {item.revision}</Text>
      {item.reason?<Text style={{color:theme.colors.onSurfaceVariant}}>{item.reason}</Text>:null}
      {item.deliveries.some((delivery)=>delivery.state==='FAILED'||delivery.state==='RETRY')?<>
        <Text style={{color:theme.colors.error}}>{STR.bot.deliveryFailure}</Text>
        {[...new Set(item.deliveries.map((delivery)=>delivery.lastError).filter((error): error is string => Boolean(error)))].map((error)=><Text key={error} variant="bodySmall" style={{color:theme.colors.onSurfaceVariant}}>{error}</Text>)}
      </>:null}
    </View>)}
    {history.hasNextPage?<Button loading={history.isFetchingNextPage} onPress={()=>void history.fetchNextPage()}>{STR.chat.loadMore}</Button>:null}
  </ScrollView></View>;
}
const styles=StyleSheet.create({screen:{flex:1},content:{padding:spacing.lg,gap:spacing.md,paddingBottom:spacing.xxl,width:'100%',maxWidth:layout.contentMaxWidth,alignSelf:'center'},card:{padding:spacing.lg,gap:spacing.sm,borderRadius:radius.lg}});
