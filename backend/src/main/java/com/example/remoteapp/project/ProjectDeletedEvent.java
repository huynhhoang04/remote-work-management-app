package com.example.remoteapp.project;
import java.util.UUID;
/** Sự kiện nội bộ cùng process, không dùng broker.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ProjectDeletedEvent(UUID projectId) { }
