package com.example.remoteapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.remoteapp.auth.dto.LoginRequest;
import com.example.remoteapp.auth.dto.RegisterRequest;
import com.example.remoteapp.chat.ChatWsController;
import com.example.remoteapp.chat.dto.WsSendMessageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.AbstractSubscribableChannel;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration test end-to-end cho các module mới trên PostgreSQL thật (Testcontainers):
 * task → gán/thông báo → stats → schedule → chat → file → RBAC → logout.
 *
 * <p>Bắt lỗi Flyway V3–V6, JPA mapping, native query và luồng phân quyền mà unit test
 * không thấy. Tự bỏ qua khi máy không có Docker.</p>
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §I
 */
@SpringBootTest(properties = "app.ai.worker-enabled=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class FeatureIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.email-invite.enabled", () -> "false");
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.storage.type", () -> "local");
        registry.add("app.upload.dir",
                () -> Path.of(System.getProperty("java.io.tmpdir"), "remoteapp-it-uploads").toString());
        // Không để scheduler chạy trong test
        registry.add("app.reminder.initial-delay-ms", () -> "3600000");
        registry.add("app.chat-reminder.enabled", () -> "false");
    }

    @MockBean
    private JavaMailSender mailSender;

    @Autowired private com.example.remoteapp.project.InviteEmailWorker inviteEmailWorker;
    @Autowired private com.example.remoteapp.project.InviteEmailStore inviteEmailStore;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ChatWsController chatWsController;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired private com.example.remoteapp.chat.reminder.ChatReminderOccurrenceWorker botOccurrenceWorker;
    @Autowired private com.example.remoteapp.chat.reminder.ChatReminderDeliveryWorker botDeliveryWorker;
    @Autowired private com.example.remoteapp.chat.reminder.ChatReminderDeliveryStore botDeliveryStore;
    @org.springframework.boot.test.mock.mockito.SpyBean private com.example.remoteapp.notification.NotificationService notificationService;
    @Autowired @Qualifier("brokerChannel") private AbstractSubscribableChannel brokerChannel;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Test
    void emailInvites_areTargetedIdempotentAndRetrySameCodeOutsideTransaction() throws Exception {
        String email="email-owner-"+UUID.randomUUID()+"@example.com", target="email-target-"+UUID.randomUUID()+"@example.com", other="email-other-"+UUID.randomUUID()+"@example.com";
        register(email,"password-123","Owner"); register(target,"password-123","Target");register(other,"password-123","Other");
        JsonNode owner=login(email,"password-123");String token=owner.get("accessToken").asText(), targetToken=login(target,"password-123").get("accessToken").asText(), otherToken=login(other,"password-123").get("accessToken").asText();
        String project=createProject(token,"Email project");String url="/api/v1/projects/"+project+"/email-invites";String request=UUID.randomUUID().toString();
        String body=objectMapper.writeValueAsString(java.util.Map.of("email",target.toUpperCase(),"clientRequestId",request));
        JsonNode saved=objectMapper.readTree(mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.targetEmail").value(target)).andExpect(jsonPath("$.emailDeliveryState").value("PENDING")).andReturn().getResponse().getContentAsString());
        mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(saved.get("id").asText()));
        mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body.replace(target.toUpperCase(),other)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body.replace(request,UUID.randomUUID().toString())))
            .andExpect(status().isTooManyRequests());
        String join=objectMapper.writeValueAsString(java.util.Map.of("code",saved.get("code").asText()));
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization","Bearer "+otherToken).contentType(MediaType.APPLICATION_JSON).content(join))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVITE_EMAIL_MISMATCH"));
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization","Bearer "+targetToken).contentType(MediaType.APPLICATION_JSON).content(join)).andExpect(status().isOk());
        mockMvc.perform(post(url).header("Authorization","Bearer "+targetToken).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        UUID invite=UUID.fromString(saved.get("id").asText());UUID delivery=jdbc.queryForObject("select id from project_invite_emails where invite_id=?",UUID.class,invite);
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("private transport info")).when(mailSender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        inviteEmailWorker.process(delivery);
        assertThat(jdbc.queryForObject("select state from project_invite_emails where id=?",String.class,delivery)).isEqualTo("FAILED");
        mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(jsonPath("$.emailDeliveryState").value("FAILED"));
        jdbc.update("update project_invite_emails set created_at=now()-interval '61 seconds' where id=?",delivery);
        String resendUrl=url+"/"+invite+"/resend", resendBody="{\"clientRequestId\":\""+UUID.randomUUID()+"\"}";
        mockMvc.perform(post(resendUrl).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(resendBody))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(saved.get("code").asText())).andExpect(jsonPath("$.emailDeliveryState").value("PENDING"));
        mockMvc.perform(post(resendUrl).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(resendBody)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from project_invite_emails where invite_id=?",Integer.class,invite)).isEqualTo(2);
        UUID retry=jdbc.queryForObject("select id from project_invite_emails where invite_id=? and state='PENDING'",UUID.class,invite);
        org.mockito.Mockito.doAnswer(invocation -> { assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return null; })
            .when(mailSender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        inviteEmailWorker.process(retry);inviteEmailWorker.process(retry);
        assertThat(jdbc.queryForObject("select state from project_invite_emails where id=?",String.class,retry)).isEqualTo("SENT");
        String common=createInvite(token,project);
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\""+common+"\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("OWNER"));
        org.mockito.Mockito.reset(mailSender);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Test
    void emailQuotaPersistsAndRevocationStopsPendingMail() throws Exception {
        String email="email-quota-"+UUID.randomUUID()+"@example.com";register(email,"password-123","Quota");String token=login(email,"password-123").get("accessToken").asText();String project=createProject(token,"Email quota");
        String url="/api/v1/projects/"+project+"/email-invites";UUID invite=null;
        for(int index=0;index<10;index++) {
            String body=objectMapper.writeValueAsString(java.util.Map.of("email","target"+index+"@example.com","clientRequestId",UUID.randomUUID()));
            JsonNode result=objectMapper.readTree(mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
            invite=UUID.fromString(result.get("id").asText());
        }
        mockMvc.perform(post(url).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of("email","one-too-many@example.com","clientRequestId",UUID.randomUUID())))).andExpect(status().isTooManyRequests());
        mockMvc.perform(delete("/api/v1/projects/"+project+"/invites/"+invite).header("Authorization","Bearer "+token)).andExpect(status().isNoContent());
        UUID delivery=jdbc.queryForObject("select id from project_invite_emails where invite_id=?",UUID.class,invite);inviteEmailWorker.process(delivery);
        assertThat(jdbc.queryForObject("select state from project_invite_emails where id=?",String.class,delivery)).isEqualTo("CANCELLED");
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4, §E2 */
    @Test
    void profilePatchAndGlobalPushPreferencesPersistWithoutLeakingEmail() throws Exception {
        String email = "profile-" + UUID.randomUUID() + "@example.com";
        String other = "profile-other-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Profile"); register(other, "password-123", "Other");
        JsonNode login = login(email,"password-123"); String token = login.get("accessToken").asText();
        String otherToken = login(other,"password-123").get("accessToken").asText();
        String url = "/api/v1/users/me";
        String expiry = Instant.now().plusSeconds(600).toString();
        mockMvc.perform(patch(url).header("Authorization","Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aboutMe\":\"About\",\"customStatus\":\"Busy\",\"statusExpiresAt\":\"" + expiry + "\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.customStatus").value("Busy")).andExpect(jsonPath("$.createdAt").isNotEmpty());
        mockMvc.perform(patch(url).header("Authorization","Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Changed\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.aboutMe").value("About")).andExpect(jsonPath("$.customStatus").value("Busy"));
        mockMvc.perform(patch(url).header("Authorization","Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{\"aboutMe\":null,\"customStatus\":null}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.aboutMe").isEmpty()).andExpect(jsonPath("$.statusExpiresAt").isEmpty());
        mockMvc.perform(patch(url).header("Authorization","Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{\"aboutMe\":123}"))
            .andExpect(status().isBadRequest());
        String prefs = url + "/notification-preferences";
        mockMvc.perform(get(prefs).header("Authorization","Bearer " + token)).andExpect(jsonPath("$.pushEnabled").value(true));
        mockMvc.perform(patch(prefs).header("Authorization","Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{\"pushEnabled\":false}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pushEnabled").value(false));
        mockMvc.perform(get(prefs).header("Authorization","Bearer " + token)).andExpect(jsonPath("$.pushEnabled").value(false));
        mockMvc.perform(get(prefs).header("Authorization","Bearer " + otherToken)).andExpect(jsonPath("$.pushEnabled").value(true));
        String publicUrl = "/api/v1/users/" + login.get("user").get("id").asText() + "/profile";
        mockMvc.perform(get(publicUrl).header("Authorization","Bearer " + otherToken)).andExpect(status().isForbidden());
        String project = createProject(token,"Profile project"); String code = createInvite(token,project);
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization","Bearer " + otherToken).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(get(publicUrl).header("Authorization","Bearer " + otherToken)).andExpect(status().isOk()).andExpect(jsonPath("$.email").doesNotExist());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2 */
    @Test
    void transfer_requiresReasonAcrossBothRoutesAndReplaysReceipt() throws Exception {
        String ownerEmail = "transfer-owner-" + UUID.randomUUID() + "@example.com";
        String memberEmail = "transfer-member-" + UUID.randomUUID() + "@example.com";
        register(ownerEmail, "password-123", "Owner");
        register(memberEmail, "password-123", "Member");
        JsonNode owner = login(ownerEmail, "password-123");
        JsonNode member = login(memberEmail, "password-123");
        String token = owner.get("accessToken").asText();
        String memberToken = member.get("accessToken").asText();
        String ownerId = owner.get("user").get("id").asText();
        String memberId = member.get("user").get("id").asText();
        String projectId = createProject(token, "Transfer project");
        String code = createInvite(token, projectId);
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization", "Bearer " + memberToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        JsonNode task = objectMapper.readTree(mockMvc.perform(post("/api/v1/tasks")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Transfer task\",\"assigneeIds\":[\"" + ownerId + "\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String taskId = task.get("id").asText();
        String target = "\"assigneeIds\":[\"" + memberId + "\"],\"version\":0";
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/assignees")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{" + target + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TASK_ASSIGNMENT_REASON_REQUIRED"));
        mockMvc.perform(patch("/api/v1/tasks/" + taskId)
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{" + target + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TASK_ASSIGNMENT_REASON_REQUIRED"));
        String requestId = UUID.randomUUID().toString();
        String body = "{" + target + ",\"reason\":\"Đổi phụ trách\",\"clientRequestId\":\"" + requestId + "\"}";
        JsonNode saved = objectMapper.readTree(mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/assignees")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignees[0].userId").value(memberId))
                .andReturn().getResponse().getContentAsString());
        assertThat(saved.get("version").asLong()).isGreaterThan(0);
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/assignees")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(saved.get("version").asLong()));
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/assignees")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body.replace("Đổi phụ trách", "Nội dung khác")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    @Test
    void availability_usesOverlapAndReturnsOnlyBusyTimes() throws Exception {
        String email = "busy-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Busy Owner");
        JsonNode session = login(email, "password-123");
        String token = session.get("accessToken").asText();
        String actorId = session.get("user").get("id").asText();
        String projectId = createProject(token, "Busy project");
        mockMvc.perform(post("/api/v1/schedule/events").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Private title\",\"description\":\"Private description\",\"startTime\":\"2026-12-09T14:00:00Z\",\"endTime\":\"2026-12-09T16:00:00Z\",\"blocksAssignment\":true}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.blocksAssignment").value(true));
        mockMvc.perform(post("/api/v1/schedule/events").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Note\",\"startTime\":\"2026-12-09T15:00:00Z\",\"endTime\":\"2026-12-09T17:00:00Z\",\"blocksAssignment\":false}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/schedule/events").header("Authorization", "Bearer " + token)
                .param("from", "2026-12-09T15:00:00Z").param("to", "2026-12-09T16:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        String prefix = "{\"userIds\":[\"" + actorId + "\"],\"from\":\"";
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/availability")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(prefix + "2026-12-09T15:00:00Z\",\"to\":\"2026-12-09T16:00:00Z\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.members[0].busyIntervals.length()").value(1))
                .andExpect(jsonPath("$.members[0].busyIntervals[0].startTime").value("2026-12-09T14:00:00Z"))
                .andExpect(jsonPath("$.members[0].busyIntervals[0].title").doesNotExist())
                .andExpect(jsonPath("$.members[0].busyIntervals[0].description").doesNotExist());
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/availability")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(prefix + "2026-12-09T16:00:00Z\",\"to\":\"2026-12-09T17:00:00Z\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.members[0].busyIntervals.length()").value(0));
    }

    /** @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §2, §3 */
    @Test
    void personalCalendarAndAvailability_includeAssignedProjectTasks() throws Exception {
        String email = "calendar-task-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Calendar Task Owner");
        JsonNode session = login(email, "password-123");
        String token = session.get("accessToken").asText();
        String userId = session.get("user").get("id").asText();
        String projectId = createProject(token, "Calendar Task project");
        mockMvc.perform(post("/api/v1/schedule/events").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Personal event\",\"startTime\":\"2026-12-21T09:00:00Z\","
                        + "\"endTime\":\"2026-12-21T10:00:00Z\",\"blocksAssignment\":true}"))
                .andExpect(status().isCreated());
        JsonNode task = objectMapper.readTree(mockMvc.perform(post("/api/v1/tasks")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Assigned calendar task\","
                        + "\"startDate\":\"2026-12-21T13:00:00Z\",\"deadline\":\"2026-12-21T15:00:00Z\","
                        + "\"assigneeIds\":[\"" + userId + "\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/schedule/events")
                .header("Authorization", "Bearer " + token)
                .param("from", "2026-12-21T00:00:00Z")
                .param("to", "2026-12-22T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.type=='TASK')].title")
                        .value(org.hamcrest.Matchers.contains("Assigned calendar task")))
                .andExpect(jsonPath("$[?(@.type=='TASK')].taskId")
                        .value(org.hamcrest.Matchers.contains(task.path("id").asText())))
                .andExpect(jsonPath("$[?(@.type=='TASK')].projectName")
                        .value(org.hamcrest.Matchers.contains("Calendar Task project")));
        String range = "{\"userIds\":[\"" + userId + "\"],\"from\":\"2026-12-21T14:00:00Z\",\"to\":\"2026-12-21T16:00:00Z\"}";
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/availability")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(range))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].busyIntervals[0].startTime")
                        .value("2026-12-21T13:00:00Z"))
                .andExpect(jsonPath("$.members[0].busyIntervals[0].endTime")
                        .value("2026-12-21T15:00:00Z"))
                .andExpect(jsonPath("$.members[0].busyIntervals[0].title").doesNotExist());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1, §F1 */
    @Test
    void projectBoardsAndChannels_keepDefaultAndSeparateTasks() throws Exception {
        String email = "boards-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Board Owner");
        String token = login(email, "password-123").get("accessToken").asText();
        String projectId = createProject(token, "Board project");
        JsonNode defaults = objectMapper.readTree(mockMvc.perform(get("/api/v1/projects/" + projectId + "/boards")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andReturn().getResponse().getContentAsString());
        JsonNode board = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/boards")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Mobile\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String boardId = board.get("id").asText();
        JsonNode task = objectMapper.readTree(mockMvc.perform(post("/api/v1/tasks")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectId\":\"" + projectId + "\",\"boardId\":\"" + boardId + "\",\"title\":\"Mobile task\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.boardId").value(boardId))
                .andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/boards/" + defaults.get(0).get("id").asText() + "/tasks")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/boards/" + boardId + "/tasks")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(delete("/api/v1/boards/" + boardId).param("version", "0")
                .header("Authorization", "Bearer " + token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOARD_NOT_EMPTY"));
        mockMvc.perform(patch("/api/v1/tasks/" + task.get("id").asText())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boardId\":\"" + defaults.get(0).get("id").asText() + "\",\"version\":" + task.get("version") + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/boards/" + boardId).param("version", "0")
                .header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        JsonNode channel = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/chat-channels")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"daily\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/chat-channels")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/chat-channels")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"DAILY\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHANNEL_NAME_EXISTS"));
        mockMvc.perform(delete("/api/v1/conversations/" + channel.get("id").asText()).param("version", "0")
                .header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/conversations/" + channel.get("id").asText() + "/messages")
                .header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D2 */
    @Test
    void personalDeadlines_respectsWindowCompletionAndProjectDeletion() throws Exception {
        String email = "calendar-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Calendar Owner");
        JsonNode session = login(email, "password-123");
        String token = session.get("accessToken").asText();
        String userId = session.get("user").get("id").asText();
        String projectId = createProject(token, "Calendar project");
        String from = "2026-12-01T00:00:00Z";
        String to = "2027-01-01T00:00:00Z";
        JsonNode task = objectMapper.readTree(mockMvc.perform(post("/api/v1/tasks")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Calendar task\","
                        + "\"deadline\":\"2026-12-15T12:00:00Z\",\"assigneeIds\":[\"" + userId + "\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", from).param("to", to))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].projectName").value("Calendar project"))
                .andExpect(jsonPath("$[0].boardId").isNotEmpty())
                .andExpect(jsonPath("$[0].boardName").value("Công việc chung"));
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", "2026-12-15T12:00:00Z").param("to", "2026-12-15T12:00:01Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", from).param("to", "2026-12-15T12:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(patch("/api/v1/tasks/" + task.get("id").asText() + "/status")
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", from).param("to", to))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", from).param("to", to).param("includeDone", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(delete("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/deadlines").header("Authorization", "Bearer " + token)
                .param("from", from).param("to", to).param("includeDone", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1, §F2 */
    @Test
    void creationTimestamps_arePresentInRestAndSerializedStompMessages() throws Exception {
        String email = "timestamp-" + UUID.randomUUID() + "@example.com";
        register(email, "password-123", "Timestamp Owner");
        JsonNode owner = login(email, "password-123");
        String token = owner.get("accessToken").asText();
        String ownerId = owner.get("user").get("id").asText();
        String projectId = createProject(token, "Timestamp regression");
        JsonNode conversations = objectMapper.readTree(mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String conversationId = conversations.get(0).get("id").asText();
        String destination = "/topic/conversations." + conversationId;
        List<Message<?>> broadcasts = new CopyOnWriteArrayList<>();
        ChannelInterceptor interceptor = new ChannelInterceptor() {
            /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                if (destination.equals(SimpMessageHeaderAccessor.getDestination(message.getHeaders()))) {
                    broadcasts.add(message);
                }
                return message;
            }
        };
        brokerChannel.addInterceptor(interceptor);
        try {
            String request = "{\"content\":\"REST timestamp\",\"clientMessageId\":\""
                    + UUID.randomUUID() + "\"}";
            JsonNode sent = objectMapper.readTree(mockMvc.perform(post("/api/v1/conversations/"
                            + conversationId + "/messages")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.createdAt").isNotEmpty())
                    .andReturn().getResponse().getContentAsString());
            mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(sent.get("id").asText()))
                    .andExpect(jsonPath("$.createdAt").isNotEmpty());

            chatWsController.send(new WsSendMessageRequest(UUID.fromString(conversationId),
                    "STOMP timestamp", null, UUID.randomUUID(), List.of()), () -> ownerId);
            assertThat(broadcasts).hasSize(2);
            for (Message<?> broadcast : broadcasts) {
                JsonNode payload = objectMapper.readTree((byte[]) broadcast.getPayload());
                assertThat(payload.get("createdAt").isTextual()).isTrue();
                assertThat(Instant.parse(payload.get("createdAt").asText())).isNotNull();
            }
            mockMvc.perform(get("/api/v1/conversations")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].lastMessage.content").value("STOMP timestamp"))
                    .andExpect(jsonPath("$[0].lastMessage.createdAt").isNotEmpty());
        } finally {
            brokerChannel.removeInterceptor(interceptor);
        }
        Instant start = Instant.now().plus(1, ChronoUnit.HOURS);
        mockMvc.perform(post("/api/v1/schedule/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Timestamp event\",\"startTime\":\"" + start
                                + "\",\"endTime\":\"" + start.plus(1, ChronoUnit.HOURS) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C–§F */
    @Test
    void fullFeatureFlow_taskStatsScheduleChatFileRbac() throws Exception {
        String ownerEmail = "owner-" + UUID.randomUUID() + "@example.com";
        String memberEmail = "member-" + UUID.randomUUID() + "@example.com";
        register(ownerEmail, "password-123", "Owner");
        register(memberEmail, "password-123", "Member");
        JsonNode owner = login(ownerEmail, "password-123");
        JsonNode member = login(memberEmail, "password-123");
        String ownerToken = owner.get("accessToken").asText();
        String memberToken = member.get("accessToken").asText();
        String memberRefresh = member.get("refreshToken").asText();
        String memberId = member.get("user").get("id").asText();

        String projectId = createProject(ownerToken, "Do an Mobile");
        String code = createInvite(ownerToken, projectId);
        mockMvc.perform(post("/api/v1/projects/join")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        // --- Nhãn + task + gán người ---
        String labelJson = mockMvc.perform(post("/api/v1/projects/" + projectId + "/labels")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bug\",\"color\":\"#ff0000\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String labelId = objectMapper.readTree(labelJson).get("id").asText();

        Instant deadline = Instant.now().plus(1, ChronoUnit.DAYS);
        String taskJson = mockMvc.perform(post("/api/v1/tasks")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Lam bao cao\","
                                + "\"description\":\"mo ta\",\"status\":\"TODO\",\"priority\":\"HIGH\","
                                + "\"deadline\":\"" + deadline + "\","
                                + "\"labelIds\":[\"" + labelId + "\"],"
                                + "\"assigneeIds\":[\"" + memberId + "\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.assignees.length()").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString();
        String taskId = objectMapper.readTree(taskJson).get("id").asText();

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/tasks")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(taskId));

        mockMvc.perform(get("/api/v1/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[0].name").value("Bug"));

        // version lạc hậu → 409
        mockMvc.perform(patch("/api/v1/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ten moi\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(patch("/api/v1/tasks/" + taskId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ten cu\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_VERSION_CONFLICT"));

        // deadline sai
        mockMvc.perform(post("/api/v1/tasks")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Sai\","
                                + "\"startDate\":\"2026-11-02T00:00:00Z\","
                                + "\"deadline\":\"2026-11-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_DEADLINE_INVALID"));

        // --- Checklist ---
        String subtaskJson = mockMvc.perform(post("/api/v1/tasks/" + taskId + "/subtasks")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Checklist 1\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String subtaskId = objectMapper.readTree(subtaskJson).get("id").asText();
        mockMvc.perform(post("/api/v1/tasks/" + subtaskId + "/subtasks")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Long cap 2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_PARENT_INVALID"));

        // --- Bình luận + mention ---
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/comments")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"@Member xem giup\",\"mentionUserIds\":[\""
                                + memberId + "\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        mockMvc.perform(get("/api/v1/tasks/" + taskId + "/comments")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("@Member xem giup"));

        // --- Thông báo của member: TASK_ASSIGNED + MENTION ---
        mockMvc.perform(get("/api/v1/notifications?page=0&size=20")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.type=='TASK_ASSIGNED')]").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.type=='MENTION')]").isNotEmpty());
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(jsonPath("$.count").value(0));

        // --- Lịch cá nhân ---
        Instant start = Instant.now().plus(2, ChronoUnit.HOURS);
        String eventJson = mockMvc.perform(post("/api/v1/schedule/events")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hop nhom\",\"startTime\":\"" + start + "\","
                                + "\"endTime\":\"" + start.plus(1, ChronoUnit.HOURS) + "\","
                                + "\"taskId\":\"" + taskId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String eventId = objectMapper.readTree(eventJson).get("id").asText();
        mockMvc.perform(get("/api/v1/schedule/events")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(eventId));

        // --- Hoàn thành task + checklist rồi xem stats ---
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/subtasks/" + subtaskId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"done\":true}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/stats")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTasks").value(2))
                .andExpect(jsonPath("$.percentDone").value(100.0))
                .andExpect(jsonPath("$.perMember.length()").value(2));
        mockMvc.perform(get("/api/v1/me/today")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayEvents").isArray());
        mockMvc.perform(get("/api/v1/me/stats")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedPerDay").isArray());

        // --- Chat ---
        String conversationsJson = mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("GROUP"))
                .andReturn().getResponse().getContentAsString();
        String conversationId = objectMapper.readTree(conversationsJson).get(0).get("id").asText();

        String messageJson = mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Chao ca nha\",\"clientMessageId\":\""
                                + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String messageId = objectMapper.readTree(messageJson).get("id").asText();

        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(messageId));

        String directOne = mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + memberId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DIRECT"))
                .andReturn().getResponse().getContentAsString();
        String directTwo = mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + memberId + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(directTwo).get("id").asText())
                .isEqualTo(objectMapper.readTree(directOne).get("id").asText());

        mockMvc.perform(patch("/api/v1/conversations/" + conversationId + "/read")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":\"" + messageId + "\"}"))
                .andExpect(status().isNoContent());

        // --- File đính kèm ---
        MockMultipartFile file = new MockMultipartFile("file", "note.txt", "text/plain",
                "hello".getBytes());
        String fileJson = mockMvc.perform(multipart("/api/v1/tasks/" + taskId + "/attachments")
                        .file(file)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.size").value(5))
                .andReturn().getResponse().getContentAsString();
        String fileId = objectMapper.readTree(fileJson).get("id").asText();

        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN));
        mockMvc.perform(get("/api/v1/files/" + fileId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/tasks/" + taskId + "/attachments/" + fileId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/files/" + fileId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());

        // --- Hồ sơ + avatar ---
        mockMvc.perform(patch("/api/v1/users/me")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Owner Moi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Owner Moi"));
        MockMultipartFile avatar = new MockMultipartFile("file", "avatar.png", "image/png",
                "png-bytes".getBytes());
        mockMvc.perform(multipart("/api/v1/users/me/avatar")
                        .file(avatar)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(org.hamcrest.Matchers
                        .startsWith("/api/v1/files/")));

        // --- VIEWER không được ghi ---
        mockMvc.perform(patch("/api/v1/projects/" + projectId + "/members/" + memberId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/tasks")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Khong duoc\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROJECT_FORBIDDEN"));
        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Viewer gui\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/stats")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());

        // --- Logout thu hồi refresh token ---
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + memberRefresh + "\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + memberRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1, §F2, §H */
    @Test
    void direct_requiresCommonProjectAndKeepsHistoryAndFilesAfterLeaving() throws Exception {
        String emailA = "direct-a-" + UUID.randomUUID() + "@example.com";
        String emailB = "direct-b-" + UUID.randomUUID() + "@example.com";
        register(emailA, "password-123", "A"); register(emailB, "password-123", "B");
        JsonNode a = login(emailA, "password-123"), b = login(emailB, "password-123");
        String tokenA = a.path("accessToken").asText(), tokenB = b.path("accessToken").asText();
        String userB = b.path("user").path("id").asText();
        String create = "{\"userId\":\"" + userB + "\"}";
        mockMvc.perform(post("/api/v1/conversations").header("Authorization", "Bearer " + tokenA)
            .contentType(MediaType.APPLICATION_JSON).content(create)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("DIRECT_COMMON_PROJECT_REQUIRED"));
        String project = createProject(tokenA, "DIRECT policy");
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization", "Bearer " + tokenB)
            .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + createInvite(tokenA, project) + "\"}"))
            .andExpect(status().isOk());
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        String conversation;
        try {
            java.util.concurrent.Callable<String> make = () -> objectMapper.readTree(mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + tokenA).contentType(MediaType.APPLICATION_JSON).content(create))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asText();
            var first = pool.submit(make); var second = pool.submit(make);
            conversation = first.get(); assertThat(second.get()).isEqualTo(conversation);
        } finally { pool.shutdownNow(); }
        MockMultipartFile file = new MockMultipartFile("file", "private.txt", "text/plain", "secret".getBytes());
        String fileId = objectMapper.readTree(mockMvc.perform(multipart("/api/v1/conversations/" + conversation + "/uploads")
            .file(file).header("Authorization", "Bearer " + tokenA)).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString()).path("id").asText();
        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + tokenB)).andExpect(status().isBadRequest());
        String clientId = UUID.randomUUID().toString();
        String body = "{\"content\":\"\",\"attachmentIds\":[\"" + fileId + "\"],\"clientMessageId\":\"" + clientId + "\"}";
        JsonNode message = objectMapper.readTree(mockMvc.perform(post("/api/v1/conversations/" + conversation + "/messages")
            .header("Authorization", "Bearer " + tokenA).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.attachments[0].id").value(fileId))
            .andReturn().getResponse().getContentAsString());
        mockMvc.perform(post("/api/v1/conversations/" + conversation + "/messages")
            .header("Authorization", "Bearer " + tokenA).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(message.path("id").asText()));
        mockMvc.perform(post("/api/v1/conversations/" + conversation + "/messages")
            .header("Authorization", "Bearer " + tokenB).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());
        String reaction = "/api/v1/messages/" + message.path("id").asText() + "/reactions/heart";
        for (int n = 0; n < 2; n++) mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(reaction)
            .header("Authorization", "Bearer " + tokenB)).andExpect(status().isOk()).andExpect(jsonPath("$[0].count").value(1));
        mockMvc.perform(delete("/api/v1/projects/" + project + "/members/" + userB)
            .header("Authorization", "Bearer " + tokenA)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/conversations/" + conversation).header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isOk()).andExpect(jsonPath("$.canSend").value(false));
        mockMvc.perform(get("/api/v1/conversations/" + conversation + "/messages").header("Authorization", "Bearer " + tokenB)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/files/" + fileId).header("Authorization", "Bearer " + tokenB)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/conversations/" + conversation + "/messages").header("Authorization", "Bearer " + tokenB)
            .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"blocked\"}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("DIRECT_COMMON_PROJECT_REQUIRED"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(reaction)
            .header("Authorization", "Bearer " + tokenB)).andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/conversations/" + conversation + "/uploads").file(file)
            .header("Authorization", "Bearer " + tokenB)).andExpect(status().isForbidden());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> chatWsController.send(
            new WsSendMessageRequest(UUID.fromString(conversation), "blocked ws", null, UUID.randomUUID(), List.of()),
            () -> userB)).isInstanceOfSatisfying(com.example.remoteapp.common.AppException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(com.example.remoteapp.common.ErrorCode.DIRECT_COMMON_PROJECT_REQUIRED));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test
    void scheduledBot_concurrentWorkersCommitOneCardAndNotifications_thenRetryDelivery() throws Exception {
        String emailA = "bot-a-" + UUID.randomUUID() + "@example.com", emailB = "bot-b-" + UUID.randomUUID() + "@example.com";
        register(emailA,"password-123","Bot owner"); register(emailB,"password-123","Bot member");
        JsonNode a=login(emailA,"password-123"), b=login(emailB,"password-123");
        String token=a.path("accessToken").asText(), memberToken=b.path("accessToken").asText();
        UUID memberId=UUID.fromString(b.path("user").path("id").asText());
        String project=createProject(token,"Bot concurrency");
        mockMvc.perform(post("/api/v1/projects/join").header("Authorization","Bearer "+memberToken)
            .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\""+createInvite(token,project)+"\"}")).andExpect(status().isOk());
        JsonNode channels=objectMapper.readTree(mockMvc.perform(get("/api/v1/projects/"+project+"/chat-channels").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String channel=channels.get(0).path("id").asText(), base="/api/v1/conversations/"+channel+"/reminders";
        String day=java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(2).toString();
        String body="{\"title\":\"Bot meeting\",\"body\":\"Update progress\",\"eventUrl\":\"https://zoom.us/j/123\",\"timezone\":\"UTC\",\"recurrenceType\":\"ONCE\",\"startDate\":\""+day+"\",\"eventTime\":\"12:00\",\"leadMinutes\":0,\"clientRequestId\":\""+UUID.randomUUID()+"\"}";
        mockMvc.perform(post(base).header("Authorization","Bearer "+memberToken).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        JsonNode rule=objectMapper.readTree(mockMvc.perform(post(base).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.pendingCount").value(1)).andReturn().getResponse().getContentAsString());
        String ruleId=rule.path("id").asText();
        mockMvc.perform(post(base).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(ruleId));
        mockMvc.perform(post(base).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body.replace("Bot meeting","Changed meeting")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        UUID occurrence=jdbc.queryForObject("select id from chat_reminder_occurrences where rule_id=?",UUID.class,UUID.fromString(ruleId));
        jdbc.update("update chat_reminder_occurrences set event_at=now()-interval '1 minute',send_at=now()-interval '1 minute' where id=?",occurrence);
        org.mockito.Mockito.doThrow(new com.example.remoteapp.common.AppException(com.example.remoteapp.common.ErrorCode.VALIDATION_ERROR))
            .when(notificationService).storeOnly(org.mockito.ArgumentMatchers.eq(memberId),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> botOccurrenceWorker.process(occurrence)).isInstanceOf(com.example.remoteapp.common.AppException.class);
            assertThat(jdbc.queryForObject("select count(*) from messages where bot_occurrence_id=?",Long.class,occurrence)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from notifications where dedupe_key like ?",Long.class,"CHAT_EVENT:"+occurrence+":%")).isZero();
            assertThat(jdbc.queryForObject("select state from chat_reminder_occurrences where id=?",String.class,occurrence)).isEqualTo("PENDING");
        } finally { org.mockito.Mockito.reset(notificationService); }
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try { var first=pool.submit(() -> botOccurrenceWorker.process(occurrence)); var second=pool.submit(() -> botOccurrenceWorker.process(occurrence)); first.get(); second.get(); }
        finally { pool.shutdownNow(); }
        botOccurrenceWorker.process(occurrence);
        assertThat(jdbc.queryForObject("select count(*) from messages where bot_occurrence_id=?",Long.class,occurrence)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from notifications where dedupe_key like ?",Long.class,"CHAT_EVENT:"+occurrence+":%")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from chat_reminder_deliveries where occurrence_id=?",Long.class,occurrence)).isEqualTo(2);
        mockMvc.perform(get("/api/v1/conversations/"+channel+"/messages").header("Authorization","Bearer "+memberToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].kind").value("BOT_EVENT")).andExpect(jsonPath("$[0].senderId").isEmpty())
            .andExpect(jsonPath("$[0].botEvent.eventTitle").value("Bot meeting"));
        mockMvc.perform(get("/api/v1/conversations/"+channel).header("Authorization","Bearer "+memberToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(1));
        UUID delivery=jdbc.queryForObject("select id from chat_reminder_deliveries where occurrence_id=? and user_id=?",UUID.class,occurrence,memberId);
        org.mockito.Mockito.doThrow(new com.example.remoteapp.common.AppException(com.example.remoteapp.common.ErrorCode.PUSH_DELIVERY_FAILED))
            .when(notificationService).deliverStoredPush(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.eq(memberId),org.mockito.ArgumentMatchers.eq(occurrence));
        try {
            botDeliveryWorker.process(delivery);
            assertThat(jdbc.queryForObject("select state from chat_reminder_deliveries where id=?",String.class,delivery)).isEqualTo("RETRY");
            assertThat(jdbc.queryForObject("select ws_state from chat_reminder_deliveries where id=?",String.class,delivery)).isEqualTo("SENT");
            org.mockito.Mockito.doCallRealMethod().when(notificationService).deliverStoredPush(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.eq(memberId),org.mockito.ArgumentMatchers.eq(occurrence));
            jdbc.update("update chat_reminder_deliveries set next_attempt_at=now()-interval '1 second' where id=?",delivery);
            botDeliveryWorker.process(delivery); botDeliveryWorker.process(delivery);
            assertThat(jdbc.queryForObject("select state from chat_reminder_deliveries where id=?",String.class,delivery)).isEqualTo("SENT");
            assertThat(jdbc.queryForObject("select push_state from chat_reminder_deliveries where id=?",String.class,delivery)).isEqualTo("SUPPRESSED");
            assertThat(jdbc.queryForObject("select attempts from chat_reminder_deliveries where id=?",Integer.class,delivery)).isEqualTo(2);
        } finally { org.mockito.Mockito.reset(notificationService); }
        UUID other=jdbc.queryForObject("select id from chat_reminder_deliveries where occurrence_id=? and user_id<>?",UUID.class,occurrence,memberId);
        var oldClaim=botDeliveryStore.claim(other);
        botDeliveryWorker.process(other);
        assertThat(jdbc.queryForObject("select attempts from chat_reminder_deliveries where id=?",Integer.class,other)).isEqualTo(1);
        jdbc.update("update chat_reminder_deliveries set lease_until=now()-interval '1 second' where id=?",other);
        botDeliveryWorker.process(other);
        botDeliveryStore.recordChannel(oldClaim,false,com.example.remoteapp.chat.reminder.DeliveryChannelState.PENDING);
        assertThat(jdbc.queryForObject("select push_state from chat_reminder_deliveries where id=?",String.class,other)).isEqualTo("SUPPRESSED");
        mockMvc.perform(get(base).header("Authorization","Bearer "+memberToken)).andExpect(status().isOk());
        long currentVersion=jdbc.queryForObject("select version from chat_reminder_rules where id=?",Long.class,UUID.fromString(ruleId));
        mockMvc.perform(patch(base+"/"+ruleId).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
            .content(body.replace("Bot meeting","Updated meeting").substring(0,body.replace("Bot meeting","Updated meeting").length()-1)+",\"version\":"+currentVersion+"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
        mockMvc.perform(get("/api/v1/conversations/"+channel+"/messages").header("Authorization","Bearer "+memberToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].botEvent.eventTitle").value("Bot meeting"));
        mockMvc.perform(delete("/api/v1/projects/"+project).header("Authorization","Bearer "+token)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select state from chat_reminder_rules where id=?",String.class,UUID.fromString(ruleId))).isEqualTo("CANCELLED");
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test
    void botRules_versionPauseGraceAndDeleteChannelCancelPending() throws Exception {
        String email="bot-admin-"+UUID.randomUUID()+"@example.com";register(email,"password-123","Owner");
        JsonNode actor=login(email,"password-123");String token=actor.path("accessToken").asText();
        String project=createProject(token,"Bot state");
        String channel=objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/"+project+"/chat-channels")
            .header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"bot-events\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asText();
        String base="/api/v1/conversations/"+channel+"/reminders";
        String day=java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(3).toString();
        String body="{\"title\":\"State meeting\",\"body\":\"Details\",\"timezone\":\"UTC\",\"recurrenceType\":\"ONCE\",\"startDate\":\""+day+"\",\"eventTime\":\"12:00\",\"leadMinutes\":0,\"clientRequestId\":\""+UUID.randomUUID()+"\"}";
        JsonNode rule=objectMapper.readTree(mockMvc.perform(post(base).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String ruleId=rule.path("id").asText();
        UUID occurrence=jdbc.queryForObject("select id from chat_reminder_occurrences where rule_id=?",UUID.class,UUID.fromString(ruleId));
        mockMvc.perform(patch(base+"/"+ruleId+"/state").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"PAUSED\",\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        jdbc.update("update chat_reminder_occurrences set event_at=now()-interval '30 minutes',send_at=now()-interval '30 minutes' where id=?",occurrence);
        botOccurrenceWorker.process(occurrence);
        assertThat(jdbc.queryForObject("select state from chat_reminder_occurrences where id=?",String.class,occurrence)).isEqualTo("PENDING");
        mockMvc.perform(patch(base+"/"+ruleId+"/state").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"ACTIVE\",\"version\":0}"))
            .andExpect(status().isConflict());
        mockMvc.perform(patch(base+"/"+ruleId+"/state").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"ACTIVE\",\"version\":1}"))
            .andExpect(status().isOk());
        botOccurrenceWorker.process(occurrence);
        assertThat(jdbc.queryForObject("select state from chat_reminder_occurrences where id=?",String.class,occurrence)).isEqualTo("SKIPPED");
        assertThat(jdbc.queryForObject("select state from chat_reminder_rules where id=?",String.class,UUID.fromString(ruleId))).isEqualTo("COMPLETED");
        JsonNode next=objectMapper.readTree(mockMvc.perform(patch(base+"/"+ruleId).header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content(body.substring(0,body.length()-1)+",\"version\":3}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2)).andReturn().getResponse().getContentAsString());
        mockMvc.perform(patch(base+"/"+ruleId+"/state").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"state\":\"PAUSED\",\"version\":"+next.path("version").asLong()+"}" )).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/conversations/"+channel+"?version=0").header("Authorization","Bearer "+token)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from chat_reminder_occurrences where rule_id=? and state='PENDING'",Long.class,UUID.fromString(ruleId))).isZero();
        assertThat(jdbc.queryForObject("select state from chat_reminder_rules where id=?",String.class,UUID.fromString(ruleId))).isEqualTo("CANCELLED");
    }

    private void register(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, password, fullName))))
                .andExpect(status().isCreated());
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private String createProject(String token, String name) throws Exception {
        String body = mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"description\":\"demo\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private String createInvite(String token, String projectId) throws Exception {
        String body = mockMvc.perform(post("/api/v1/projects/" + projectId + "/invites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("code").asText();
    }
}
