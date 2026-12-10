import { z } from 'zod';
import { STR } from '@/utils/constants';

/** Kiểm form, backend là nguồn tính recurrence/DST và quyền ghi. */
export const reminderSchema = z.object({
  title: z.string().trim().min(1).max(200), body: z.string().trim().min(1).max(3000),
  eventUrl: z.string().trim().max(2000).refine((value) => { if (!value) return true; try { const url = new URL(value); return url.protocol === 'https:' && !url.username && !url.password; } catch { return false; } }),
  timezone: z.string().trim().min(1).max(80).refine((zone) => { try { new Intl.DateTimeFormat('vi-VN', { timeZone: zone }); return true; } catch { return false; } }),
  recurrenceType: z.enum(['ONCE','WEEKLY']), startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  eventTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  weekdays: z.array(z.number().int().min(1).max(7)).max(7), weekCount: z.number().int().min(1).max(52),
  leadMinutes: z.union([z.literal(0), z.literal(5), z.literal(15), z.literal(30), z.literal(60)]),
}).refine((value) => value.recurrenceType !== 'WEEKLY' || value.weekdays.length > 0, { path: ['weekdays'], message: STR.bot.chooseWeekday });
