import DateTimePicker from '@react-native-community/datetimepicker';
import dayjs from 'dayjs';
import React, { useMemo, useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { useMutation } from '@tanstack/react-query';
import { Button, Chip, HelperText, SegmentedButtons, Text, TextInput, TouchableRipple, useTheme } from 'react-native-paper';
import { chatRemindersApi } from '@/api/chatReminders';
import { normalizeError } from '@/api/errors';
import { useSnackbar } from '@/components/SnackbarProvider';
import { reminderSchema } from '@/schemas/chatReminder';
import { layout, radius, spacing } from '@/theme/tokens';
import type { ReminderDto, ReminderPayload, ReminderPreviewDto, ReminderSpecDto } from '@/types/api';
import { STR } from '@/utils/constants';
import { createClientMessageId } from '@/utils/id';
import { formatZonedTime } from '@/utils/format';

interface Props { channelId: string; initial?: ReminderDto; version?: number; submitting: boolean; onSubmit: (payload: ReminderPayload) => Promise<void> }

/** Form giữ nội dung khi conflict/timeout; preview từ server phải khớp body hiện tại. */
export function ReminderForm({ channelId, initial, version, submitting, onSubmit }: Props) {
  const theme = useTheme(); const { show } = useSnackbar();
  const [title,setTitle]=useState(initial?.spec.title ?? '');
  const [body,setBody]=useState(initial?.spec.body ?? '');
  const [url,setUrl]=useState(initial?.spec.eventUrl ?? '');
  const [timezone,setTimezone]=useState(initial?.spec.timezone ?? 'Asia/Ho_Chi_Minh');
  const [type,setType]=useState<'ONCE'|'WEEKLY'>(initial?.spec.recurrenceType ?? 'ONCE');
  const [date,setDate]=useState(initial?.spec.startDate ?? dayjs().add(1,'day').format('YYYY-MM-DD'));
  const [time,setTime]=useState(initial?.spec.eventTime.slice(0,5) ?? '20:00');
  const [weekdays,setWeekdays]=useState<number[]>(initial?.spec.weekdays ?? [1]);
  const [weeks,setWeeks]=useState(String(initial?.spec.weekCount ?? 6));
  const [lead,setLead]=useState(initial?.spec.leadMinutes ?? 15);
  const [desiredState,setDesiredState]=useState<'ACTIVE'|'PAUSED'>(initial?.state === 'PAUSED' ? 'PAUSED' : 'ACTIVE');
  const [picker,setPicker]=useState<'date'|'time'|null>(null);
  const [errors,setErrors]=useState<Record<string,string>>({});
  const [snapshot,setSnapshot]=useState<{ fingerprint: string; data: ReminderPreviewDto } | null>(null);
  const receipt=useRef<{ fingerprint: string; id: string } | null>(null);
  const spec=useMemo(() => ({ title:title.trim(), body:body.trim(), eventUrl:url.trim(), timezone:timezone.trim(), recurrenceType:type,
    startDate:date, eventTime:time, weekdays:type==='WEEKLY' ? [...weekdays].sort((a,b)=>a-b) : [], weekCount:type==='WEEKLY' ? Number(weeks) : 1, leadMinutes:lead }),[title,body,url,timezone,type,date,time,weekdays,weeks,lead]);
  const fingerprint=JSON.stringify(spec);
  const preview=useMutation({
    mutationFn:(payload:ReminderSpecDto)=>chatRemindersApi.preview(channelId,payload),
    onSuccess:(data,payload)=>setSnapshot({fingerprint:JSON.stringify(payload),data}),
    onError:(error)=>show(normalizeError(error).message),
  });
  function validated(): ReminderSpecDto | null {
    const result=reminderSchema.safeParse(spec);
    if (!result.success) { const next:Record<string,string>={}; for(const issue of result.error.issues) next[String(issue.path[0])]=STR.bot.invalidField; setErrors(next); return null; }
    setErrors({}); return result.data;
  }
  async function save() {
    const payload=validated(); if(!payload || snapshot?.fingerprint!==fingerprint) return;
    const receiptFingerprint=JSON.stringify({...payload,state:desiredState,version});
    if(receipt.current?.fingerprint!==receiptFingerprint) receipt.current={fingerprint:receiptFingerprint,id:createClientMessageId()};
    await onSubmit({...payload,state:desiredState,version,clientRequestId:receipt.current.id});
  }
  const validPreview=snapshot?.fingerprint===fingerprint ? snapshot.data : null;
  return <View style={styles.form}>
    <TextInput mode="outlined" label={STR.bot.titleLabel} value={title} onChangeText={setTitle} maxLength={200} error={Boolean(errors.title)} disabled={submitting} />
    {errors.title ? <HelperText type="error">{errors.title}</HelperText> : null}
    <TextInput mode="outlined" label={STR.bot.bodyLabel} value={body} onChangeText={setBody} maxLength={3000} multiline error={Boolean(errors.body)} disabled={submitting} />
    {errors.body ? <HelperText type="error">{errors.body}</HelperText> : null}
    <TextInput mode="outlined" label={STR.bot.urlLabel} value={url} onChangeText={setUrl} autoCapitalize="none" keyboardType="url" maxLength={2000} error={Boolean(errors.eventUrl)} disabled={submitting} />
    {errors.eventUrl ? <HelperText type="error">{STR.bot.httpsOnly}</HelperText> : null}
    <SegmentedButtons value={type} onValueChange={(value)=>setType(value as 'ONCE'|'WEEKLY')} buttons={[{value:'ONCE',label:STR.bot.once,disabled:submitting},{value:'WEEKLY',label:STR.bot.weekly,disabled:submitting}]} />
    <View style={styles.row}>
      <TouchableRipple disabled={submitting} accessibilityRole="button" onPress={()=>setPicker('date')} style={[styles.dateChoice,{borderColor:theme.colors.outlineVariant}]}><View><Text variant="labelMedium">{STR.bot.startDate}</Text><Text variant="titleMedium">{dayjs(date).format('DD/MM/YYYY')}</Text></View></TouchableRipple>
      <TouchableRipple disabled={submitting} accessibilityRole="button" onPress={()=>setPicker('time')} style={[styles.dateChoice,{borderColor:theme.colors.outlineVariant}]}><View><Text variant="labelMedium">{STR.bot.eventTime}</Text><Text variant="titleMedium">{time}</Text></View></TouchableRipple>
    </View>
    {picker ? <DateTimePicker value={dayjs(`${date}T${time}:00`).toDate()} mode={picker} is24Hour onChange={(_event,value)=>{ const mode=picker;setPicker(null);if(value){if(mode==='date')setDate(dayjs(value).format('YYYY-MM-DD'));else setTime(dayjs(value).format('HH:mm'));} }} /> : null}
    <TextInput mode="outlined" label={STR.bot.timezone} value={timezone} onChangeText={setTimezone} autoCapitalize="none" error={Boolean(errors.timezone)} disabled={submitting} />
    <Text variant="bodySmall" style={{color:theme.colors.onSurfaceVariant}}>{STR.bot.timezoneHint}</Text>
    {errors.timezone ? <HelperText type="error">{STR.bot.invalidTimezone}</HelperText> : null}
    {type==='WEEKLY' ? <>
      <Text variant="titleSmall">{STR.bot.weekdays}</Text><View style={styles.row}>{STR.schedule.weekdays.map((label,index)=>{const day=index+1;return <Chip hitSlop={{ top: spacing.sm, bottom: spacing.sm }} key={day} selected={weekdays.includes(day)} style={[styles.choice, {backgroundColor:weekdays.includes(day)?theme.colors.secondaryContainer:theme.colors.surfaceVariant}]} showSelectedCheck={false} disabled={submitting} onPress={()=>setWeekdays((current)=>current.includes(day)?current.filter((value)=>value!==day):[...current,day])}>{label}</Chip>;})}</View>
      {errors.weekdays ? <HelperText type="error">{STR.bot.chooseWeekday}</HelperText> : null}
      <TextInput mode="outlined" label={STR.bot.weekCount} value={weeks} onChangeText={setWeeks} keyboardType="number-pad" maxLength={2} error={Boolean(errors.weekCount)} disabled={submitting} />
      {errors.weekCount ? <HelperText type="error">{STR.bot.invalidWeeks}</HelperText> : null}
      <Text variant="bodySmall" style={{color:theme.colors.onSurfaceVariant}}>{STR.bot.finiteHint}</Text>
    </> : null}
    <Text variant="titleSmall">{STR.bot.leadMinutes}</Text><View style={styles.row}>{[0,5,15,30,60].map((value)=><Chip hitSlop={{ top: spacing.sm, bottom: spacing.sm }} key={value} selected={lead===value} style={[styles.choice, {backgroundColor:lead===value?theme.colors.secondaryContainer:theme.colors.surfaceVariant}]} showSelectedCheck={false} disabled={submitting} onPress={()=>setLead(value)}>{value ? `${value} ${STR.bot.minutes}` : STR.bot.atEvent}</Chip>)}</View>
    <SegmentedButtons value={desiredState} onValueChange={(value)=>setDesiredState(value as 'ACTIVE'|'PAUSED')} buttons={[{value:'ACTIVE',label:STR.bot.states.ACTIVE,disabled:submitting},{value:'PAUSED',label:STR.bot.states.PAUSED,disabled:submitting}]} />
    <Button icon="calendar-clock-outline" mode="outlined" disabled={preview.isPending || submitting} loading={preview.isPending} onPress={()=>{const payload=validated();if(payload)preview.mutate(payload);}}>{STR.bot.preview}</Button>
    {validPreview ? <View style={[styles.preview,{backgroundColor:theme.colors.surfaceVariant}]}>
      <Text variant="titleMedium">{STR.bot.total}: {validPreview.total}</Text><Text>{validPreview.spec.timezone}</Text>
      {validPreview.occurrences.slice(0,4).map((slot)=><View key={slot.eventAt} style={styles.slot}><Text>{STR.bot.eventAt}: {formatZonedTime(slot.eventAt,validPreview.spec.timezone)}</Text><Text style={{color:theme.colors.onSurfaceVariant}}>{STR.bot.sendAt}: {formatZonedTime(slot.sendAt,validPreview.spec.timezone)} ({slot.offset})</Text>{slot.ambiguousTime ? <Text>{STR.bot.earlierOffset}</Text> : null}</View>)}
      <Text>{STR.bot.lastOccurrence}: {formatZonedTime(validPreview.occurrences[validPreview.occurrences.length-1].eventAt,validPreview.spec.timezone)}</Text>
    </View> : <Text style={{color:theme.colors.onSurfaceVariant}}>{STR.bot.changedPreview}</Text>}
    <Button mode="contained" loading={submitting} disabled={submitting || !validPreview || preview.isPending} onPress={()=>void save()}>{initial ? STR.save : STR.bot.newRule}</Button>
  </View>;
}
const styles=StyleSheet.create({dateChoice:{flexBasis:200,flexGrow:1,flexShrink:1,padding:spacing.md,borderWidth:1,borderRadius:radius.md,minHeight:layout.touchTarget},choice:{minHeight:layout.touchTarget,justifyContent:'center'},form:{gap:spacing.md,width:'100%',maxWidth:layout.contentMaxWidth,alignSelf:'center'},row:{flexDirection:'row',flexWrap:'wrap',gap:spacing.sm},preview:{padding:spacing.lg,borderRadius:radius.lg,gap:spacing.sm},slot:{gap:spacing.xs,paddingVertical:spacing.sm}});
