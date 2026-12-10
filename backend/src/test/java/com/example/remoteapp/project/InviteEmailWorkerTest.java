package com.example.remoteapp.project;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
class InviteEmailWorkerTest {
    @Test void mailFailureRecordedAndUnclaimedJobDoesNotSend() {
        var store=mock(InviteEmailStore.class);var sender=mock(JavaMailSender.class);var worker=new InviteEmailWorker(store,sender,"qa@local.invalid");
        UUID id=UUID.randomUUID();worker.process(id);verifyNoInteractions(sender);
        var job=new InviteEmailStore.Job(id,UUID.randomUUID(),"recipient@example.com","ABCDEFGHIJKL","Project",Instant.now());
        when(store.claim(id)).thenReturn(job);
        doThrow(new MailSendException("private SMTP details")).when(sender).send(any(SimpleMailMessage.class));
        worker.process(id);verify(store).finish(id,job.leaseToken(),false);
    }
    @Test void sendsSameCodeAndExplicitConfirmationLink() {
        var store=mock(InviteEmailStore.class);var sender=mock(JavaMailSender.class);var worker=new InviteEmailWorker(store,sender,"qa@local.invalid");
        UUID id=UUID.randomUUID();var job=new InviteEmailStore.Job(id,UUID.randomUUID(),"recipient@example.com","ABCDEFGHIJKL","Project",Instant.now());when(store.claim(id)).thenReturn(job);
        worker.process(id);
        var captor=org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);verify(sender).send(captor.capture());
        assertThat(captor.getValue().getTo()).containsExactly(job.email());assertThat(captor.getValue().getText()).contains("remoteapp://projects/join?code=ABCDEFGHIJKL");
        verify(store).finish(id,job.leaseToken(),true);
    }
}
