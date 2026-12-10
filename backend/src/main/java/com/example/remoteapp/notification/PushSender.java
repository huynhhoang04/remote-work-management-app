package com.example.remoteapp.notification;

import java.util.List;
import java.util.Map;

/**
 * Cổng gửi push notification — FCM khi có credentials, no-op khi chưa cấu hình.
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2
 */
public interface PushSender {

    /** Cổng tin cậy cho delivery worker; implementation FCM ném lỗi transient để retry.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    default boolean pushReliable(List<String> tokens, String title, String body, Map<String, String> data) {
        push(tokens, title, body, data);
        return true;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    default boolean isEnabled() { return true; }

    /**
     * Gửi push tới danh sách FCM token.
     *
     * @param tokens danh sách token thiết bị
     * @param title  tiêu đề
     * @param body   nội dung
     * @param data   dữ liệu kèm theo (refType, refId...)
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2
     */
    void push(List<String> tokens, String title, String body, Map<String, String> data);
}
