package com.example.remoteapp.project;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@lombok.extern.slf4j.Slf4j
@Component @ConditionalOnProperty(name="app.email-invite.enabled",havingValue="true",matchIfMissing=true)
public class InviteEmailScheduler {
    private final InviteEmailRepository emails; private final InviteEmailWorker worker; private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public InviteEmailScheduler(InviteEmailRepository emails,InviteEmailWorker worker,Clock clock) { this.emails=emails;this.worker=worker;this.clock=clock; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Scheduled(initialDelayString="${app.email-invite.initial-delay-ms:30000}",fixedDelayString="${app.email-invite.interval-ms:15000}")
    public void tick() {
        for(var id:emails.pending(clock.instant())) {
            try { worker.process(id); } catch(RuntimeException ex) { log.warn("Không xử lý được email invite delivery {}",id); }
        }
    }
}
