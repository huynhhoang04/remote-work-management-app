-- Lịch bận tự đặt, dữ liệu trước V8 giữ chế độ riêng tư mặc định.
-- @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
ALTER TABLE schedule_events ADD COLUMN blocks_assignment BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE schedule_events ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE schedule_events ADD CONSTRAINT ck_schedule_event_window CHECK(start_time < end_time);
CREATE INDEX idx_schedule_events_busy ON schedule_events(user_id, start_time, end_time)
    WHERE blocks_assignment;
