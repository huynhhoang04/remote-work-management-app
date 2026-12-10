package com.example.remoteapp.project;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
/** Gửi thư ngoài transaction; chỉ scheduler gọi, không có endpoint gửi tùy ý.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@Service
public class InviteEmailWorker {
    private final InviteEmailStore store;private final JavaMailSender sender;private final String from;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public InviteEmailWorker(InviteEmailStore store,JavaMailSender sender,@Value("${app.mail.from:no-reply@remoteapp.local}") String from) {
        this.store=store;this.sender=sender;this.from=from;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public void process(UUID id) {
        var job=store.claim(id);if(job==null)return;
        var message=new SimpleMailMessage();message.setFrom(from);message.setTo(job.email());message.setSubject("Lời mời tham gia dự án");
        message.setText("Bạn được mời tham gia dự án: "+job.projectName()+"\n\nMã mời: "+job.code()+"\nMở ứng dụng: remoteapp://projects/join?code="+job.code()
            +"\nHạn dùng (UTC): "+job.expiresAt()+"\nĐăng nhập bằng đúng địa chỉ email nhận lời mời, kiểm tra mã và nhấn Tham gia. Nếu không có ứng dụng, nhập mã ở mục Tham gia dự án sau khi cài đặt.");
        boolean success;
        try { sender.send(message);success=true; }
        catch(RuntimeException ex) { success=false; }
        store.finish(job.id(),job.leaseToken(),success);
    }
}
