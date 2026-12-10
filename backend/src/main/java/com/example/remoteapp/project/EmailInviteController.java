package com.example.remoteapp.project;
import com.example.remoteapp.common.SecurityUtils;
import com.example.remoteapp.project.dto.*;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
@RestController @RequestMapping("/api/v1/projects/{projectId}/email-invites")
public class EmailInviteController {
    private final EmailInviteService service;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    public EmailInviteController(EmailInviteService service) { this.service=service; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public InviteResponse create(@PathVariable UUID projectId,@Valid @RequestBody EmailInviteRequest request) { return service.create(SecurityUtils.currentUserId(),projectId,request); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @PostMapping("/{inviteId}/resend")
    public InviteResponse resend(@PathVariable UUID projectId,@PathVariable UUID inviteId,@Valid @RequestBody ResendInviteRequest request) { return service.resend(SecurityUtils.currentUserId(),projectId,inviteId,request); }
}
