package com.example.remoteapp.chat.reminder;

/** Trạng thái bền vững của lịch bot.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public enum DeliveryState { PENDING, PROCESSING, RETRY, SENT, FAILED }
