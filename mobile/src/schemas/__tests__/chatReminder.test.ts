import { reminderSchema } from '../chatReminder';
import { formatZonedTime } from '@/utils/format';
const valid={title:'Họp tiến độ',body:'Cập nhật công việc',eventUrl:'https://zoom.us/j/123',timezone:'Asia/Ho_Chi_Minh',recurrenceType:'WEEKLY',startDate:'2027-01-04',eventTime:'20:00',weekdays:[1,4],weekCount:6,leadMinutes:15};
describe('lịch bot',()=>{
  test('chấp nhận lịch hữu hạn, chặn quá 52 tuần và không chọn thứ',()=>{
    expect(reminderSchema.safeParse(valid).success).toBe(true);
    expect(reminderSchema.safeParse({...valid,weekCount:53}).success).toBe(false);
    expect(reminderSchema.safeParse({...valid,weekdays:[]}).success).toBe(false);
    expect(reminderSchema.safeParse({...valid,weekCount:1.5}).success).toBe(false);
  });
  test('một lần không cần thứ, nhưng không cho lead tùy ý',()=>{
    expect(reminderSchema.safeParse({...valid,recurrenceType:'ONCE',weekdays:[]}).success).toBe(true);
    expect(reminderSchema.safeParse({...valid,leadMinutes:7}).success).toBe(false);
  });
  test('chặn scheme lạ, timezone sai và nội dung vượt giới hạn',()=>{
    expect(reminderSchema.safeParse({...valid,eventUrl:'javascript:alert(1)'}).success).toBe(false);
    expect(reminderSchema.safeParse({...valid,eventUrl:'https://user:password@example.com'}).success).toBe(false);
    expect(reminderSchema.safeParse({...valid,timezone:'Invalid/Zone'}).success).toBe(false);
    expect(reminderSchema.safeParse({...valid,body:'x'.repeat(3001)}).success).toBe(false);
  });
  test('giờ preview theo timezone lịch, không theo thiết bị',()=>{
    const instant='2027-01-04T13:00:00Z';
    expect(formatZonedTime(instant,'Asia/Ho_Chi_Minh')).toContain('20:00');
    expect(formatZonedTime(instant,'UTC')).toContain('13:00');
  });
});
