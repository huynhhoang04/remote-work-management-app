package com.example.remoteapp.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Clock thay được trong kiểm thử lịch, Instant lưu UTC.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
@Configuration
public class ClockConfig {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Bean @ConditionalOnMissingBean(Clock.class)
    public Clock applicationClock() { return Clock.systemUTC(); }
}
