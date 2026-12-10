package com.example.remoteapp.chat.reminder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Quy tắc thời gian địa phương đã chuẩn hóa, lưu bền vững trong JSONB.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ReminderSpec(String title, String body, String eventUrl, String timezone,
        String recurrenceType, LocalDate startDate, LocalTime eventTime,
        List<Integer> weekdays, Integer weekCount, Integer leadMinutes) { }
