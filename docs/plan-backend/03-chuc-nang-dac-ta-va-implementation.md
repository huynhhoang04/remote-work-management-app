# Plan Backend 03 — Danh sách chức năng: Đặc tả & Cách implementation

> Bộ tài liệu `docs/plan-backend/`. Mỗi chức năng gồm **Đặc tả** (luật nghiệp vụ, validation, quyền) và **Implementation** (entity, service, thuật toán).
> API chi tiết: xem `02-danh-sach-api.md`. Kiến trúc & quy tắc module: xem `01-kien-truc-va-stack.md`.
> Phân quyền (Owner/Member/Viewer): kiểm tra qua `ProjectPermissionService.requireRole(projectId, userId, minRole)` ở **mọi** method liên quan dự án.

---

## A. Tài khoản & Xác thực

### A1. Đăng ký (A01)

**Đặc tả**
- Input: `email` (hợp lệ, unique không phân biệt hoa/thường), `password` ≥ 8 ký tự, `fullName` 1–100 ký tự.
- Email đã tồn tại → `409 USER_EMAIL_EXISTS`. Tài khoản active ngay (xác thực email để sau).

**Implementation**
- `AuthService.register`: chuẩn hoá email về lowercase → check unique → `PasswordEncoder.encode` (BCrypt cost 10) → lưu `User(status=ACTIVE)`.
- Trả DTO `{id, email, fullName}` — không trả password hash ở bất kỳ đâu.

### A2. Đăng nhập & token (A02, G04)

**Đặc tả**
- Trả `accessToken` (15 phút) + `refreshToken` (30 ngày) + thông tin user.
- Sai email/mật khẩu → `401 AUTH_INVALID_CREDENTIALS` (không tiết lộ email có tồn tại hay không).
- **Refresh token xoay vòng:** mỗi lần `POST /auth/refresh` thu hồi token cũ, cấp token mới.
- Logout / đổi mật khẩu → thu hồi toàn bộ refresh token của user.
- Rate limit login: 10 lần/phút/email.

**Implementation**
- `JwtService`: ký JWT HS256 (secret từ env `JWT_SECRET`), claim `sub=userId`, `email`; parse + validate hạn.
- `JwtAuthenticationFilter` (OncePerRequestFilter): trích token từ header → set `SecurityContext`. Endpoint public: `/auth/**`, `/ws` handshake, Swagger.
- `TokenService`: sinh refresh token ngẫu nhiên 64 bytes, **lưu hash SHA-256** vào `refresh_tokens` (kèm `device_id`, `expires_at`, `revoked`); refresh hợp lệ → revoke cũ + tạo mới (rotation).
- Rate limit: bộ đếm đơn giản in-memory theo `email` (ConcurrentHashMap + cửa sổ 1 phút) — đủ cho đồ án.

### A3. Quên / đặt lại mật khẩu (A03)

**Đặc tả**
- `POST /auth/forgot-password` **luôn trả 204** (không tiết lộ email tồn tại).
- Email tồn tại → sinh token reset (hạn 30 phút, dùng 1 lần) → gửi email chứa link reset.
- `POST /auth/reset-password` `{token, newPassword}`: token hợp lệ → đổi mật khẩu, thu hồi toàn bộ refresh token, token hết hạn/sai/dùng rồi → `400 RESET_TOKEN_INVALID`.

**Implementation**
- Bảng `password_reset_tokens` (id, user_id, **token_hash**, expires_at, used_at) — thêm vào Flyway `V1__users_auth.sql`.
- `AuthService.forgotPassword`: sinh random 32 bytes → lưu hash → `JavaMailSender` gửi link `app://reset?token=<raw>`.
- `AuthService.resetPassword`: hash token nhận được → lookup → check `used_at IS NULL` và còn hạn → đổi mật khẩu + đánh dấu used + revoke refresh tokens.

### A4. Hồ sơ & avatar (A04)

**Đặc tả**
- Sửa `fullName`, avatar (ảnh ≤ 5MB, jpg/png/webp). Đổi mật khẩu cần `oldPassword`; thành công → đăng xuất mọi thiết bị (thu hồi refresh).

**Implementation**
- `UserService.updateProfile`, `changePassword`; avatar upload qua `StorageService` → trả `avatarUrl` (endpoint `GET /files/{id}`).
- Ảnh nền hồ sơ: `users.cover_key` (V17) thuộc pool `profile-1`…`profile-4`, random khi đăng ký; `PATCH /users/me` nhận `coverKey` hợp lệ; mobile render nền ở trang cá nhân.

### A5. Device token (nền cho push)

**Đặc tả**
- Đăng ký `fcmToken` theo user (upsert), xóa khi logout hoặc khi FCM báo token không hợp lệ.

**Implementation**
- `devices` bảng: `UNIQUE(fcm_token)`; `FcmService` gửi theo danh sách device của user; response FCM `UNREGISTERED` → xóa device đó.

---

## B. Dự án & Thành viên

### B1. Dự án CRUD (B02)

**Đặc tả**
- `name` bắt buộc 1–100 ký tự, `description` ≤ 1000. Người tạo = OWNER.
- Sửa: Owner/Admin. Xóa: Owner (soft delete — ẩn với mọi thành viên, dữ liệu con giữ nguyên).
- `GET /projects` chỉ trả dự án mình là thành viên.

**Implementation**
- `ProjectService` CRUD trên `projects`; membership check qua `project_members`; audit `PROJECT_CREATED`.
- **Không gọi `chat` khi tạo dự án** (tránh circular bean). Kênh GROUP được tạo lazy ở lần truy cập đầu bởi `ChatService.ensureGroupConversation` (xem §F1).

### B2. Phân quyền RBAC (G01)

**Đặc tả**
- 4 vai trò theo dự án: `OWNER > ADMIN > MEMBER > VIEWER`, ma trận quyền theo `../04-thiet-ke-backend.md` mục 9.
- Đổi vai trò có hiệu lực **ngay** (role lấy từ DB mỗi request, không nhồi vào JWT).
- Viewer: mọi thao tác ghi → `403 PROJECT_FORBIDDEN`.

**Implementation**
- `ProjectPermissionService.requireRole(projectId, userId, minRole)`: query `project_members` → so thứ tự enum → ném `AppException(PROJECT_FORBIDDEN)` nếu không đủ.
- Gọi ở đầu mọi method của `task`, `chat`, `project`, `file`, `stats` (module khác ủy quyền qua service này — không query trực tiếp `project_members`).

### B3. Link mời thành viên (B03)

**Đặc tả**
- Owner/Admin sinh link mời: code ngẫu nhiên 12 ký tự `[A-Z0-9]`, không bắt buộc hạn dùng.
- `POST /projects/join {code}` → thêm bản thân vào dự án với vai trò **MEMBER**; đã là thành viên → idempotent (trả project).
- Thu hồi link không ảnh hưởng thành viên đã tham gia; code đã thu hồi/hết hạn → `400 INVITE_INVALID`.

**Implementation**
- `project_invites(code UNIQUE, project_id, created_by, expires_at, revoked)`; `InviteService.create/revoke/join`.
- Join chạy trong 1 transaction: validate code → check đã là member → insert `project_members` + audit `MEMBER_JOINED`.

---

## C. Quản lý Task

### C1. Task CRUD + nhãn + checklist (B04)

**Đặc tả**
- `title` bắt buộc ≤ 200; `description` ≤ 5000; `status`: `TODO/DOING/REVIEW/DONE`; `priority`: `LOW/MEDIUM/HIGH/URGENT`.
- `startDate` ≤ `deadline` khi có cả hai (`400 TASK_DEADLINE_INVALID` nếu sai). Deadline quá khứ: **vẫn cho lưu**, client tự cảnh báo.
- **Timeline (B07):** render từ `startDate` + `deadline` — không cần API riêng.
- Nhãn (`labels`) theo dự án: name + color; gán nhiều nhãn cho task.
- **Checklist/subtask:** task con qua `parent_task_id`, chỉ có `title` + `done`; **không lồng sâu** (subtask của subtask bị từ chối).
- `status = DONE` → set `completed_at`; đổi ngược → xóa `completed_at`.
- Xóa task = soft delete (kèm subtask).

**Implementation**
- Entity `Task` với `@Version` (chống sửa đồng thời lạc hậu — client nhận 409 nếu version cũ).
- `TaskService.create/update/delete`; validation service-level cho start/deadline.
- `PATCH /tasks/{id}/position {status, position}`: `position` kiểu `double`, kéo thả = set giá trị giữa 2 task kề (hoặc `max+1000`) — client gửi giá trị mới.

**Bảng công việc, cập nhật 09/12/2026**

Mỗi project có nhiều `TaskBoard`, một bảng mặc định “Công việc chung”. OWNER/ADMIN quản lý bảng, MEMBER ghi task, VIEWER đọc. Task có boardId cùng project, bảng bổ sung chỉ xóa khi không còn task active. Khi chuyển task gốc sang bảng cùng project, checklist con theo cùng bảng. Migration V7 backfill task cũ và giữ id/dữ liệu cũ.

### C2. Gán task (B05) + thông báo khi gán (E04 — bản tối giản)

**Đặc tả**
- Gán cho nhiều thành viên; assignee **phải là thành viên dự án**.
- Chỉ người **mới được thêm** nhận thông báo `TASK_ASSIGNED` + push (người bị gỡ không thông báo; không có thông báo đổi deadline).

**Implementation**
- `PATCH /tasks/{id}/assignees` nhận **danh sách đầy đủ** → diff với hiện tại → insert/delete `task_assignees` → với mỗi user mới: `NotificationService.notify(TASK_ASSIGNED)` + FCM.
- Ghi audit `TASK_ASSIGNED`.

**Cập nhật 09/12/2026 cho chuyển người thực hiện**

Các đường PATCH task và PATCH assignees dùng chung `updateTask`, khóa task trước khi kiểm receipt/version. Gỡ người hiện tại cần lý do và version, thêm người lần đầu giữ tương thích request cũ. Task thay danh sách assignee làm version tăng. Receipt V9 lưu request hash, snapshot kết quả và danh sách người cũ/mới. Audit ghi lý do hoặc số người, notification chỉ dành cho người mới. Cùng request id/body trả receipt đã commit, body khác cùng id trả 409.

### C3. Bình luận, @mention, đính kèm (B09, D07, D08)

**Đặc tả**
- Comment: content 1–2000 ký tự. **Mention:** client gửi kèm `mentionUserIds` (không parse text); người được mention phải là thành viên dự án → nhận notification `MENTION` + push.
- Sửa/xóa comment: chỉ **tác giả** (soft delete, hiển thị "đã xóa").
- Đính kèm file: ≤ 10MB; MIME cho phép: jpg, png, gif, webp, pdf, docx, xlsx, txt, zip. Gắn vào task hoặc tin nhắn.

**Implementation**
- `TaskCommentService`: lưu `TaskComment`, tạo notification cho `mentionUserIds` (trừ chính mình), audit `COMMENT_CREATED`.
- `AttachmentService` + `StorageService` (xem mục H).

---

## D. Lịch cá nhân & Thống kê

### D1. Lịch làm việc cá nhân (B01)

**Đặc tả**
- Sự kiện thuộc cá nhân: `title`, `description?`, `startTime`, `endTime` (`startTime < endTime`), `taskId?` (liên kết task để hiển thị deadline).
- Chỉ chủ sự kiện sửa/xóa; `GET /schedule/events?from=&to=` lấy theo khoảng.

**Implementation**
- `ScheduleService` CRUD trên `schedule_events`, kiểm tra chủ sở hữu (`user_id` = người gọi).

**Cập nhật 09/12/2026 cho lịch bận**

- `blocksAssignment` bật mặc định với lịch mới, V8 đặt false cho lịch cũ. Event có `version`, update/xóa kiểm version được cung cấp.
- GET một sự kiện theo id vẫn kiểm chủ sở hữu. Query list dùng `start_time < to AND end_time > from`, from phải trước to.
- `AvailabilityService` kiểm actor MEMBER+, các target thuộc cùng project qua public service project, query tối đa 50 user/93 ngày và gộp các khoảng bận giao nhau/liền nhau.
- DTO free/busy chứa user id, khoảng giờ và checkedAt. Nội dung lịch riêng chỉ chủ lịch đọc. API giao việc tiếp tục cho lưu khi có khoảng bận.

### D2. "Hôm nay" (C02)

**Đặc tả**
- Trả 4 nhóm trong 1 call: `overdueTasks` (quá hạn **trước hôm nay**, chưa DONE), `dueTodayTasks` (hạn hôm nay), `upcomingTasks` (7 ngày tới), `todayEvents`.
- Ngày tính theo timezone cấu hình (mặc định `Asia/Ho_Chi_Minh`).
- Quá hạn = `deadline < startOfToday`; `dueToday` = `[startOfToday, startOfTomorrow)`; `upcoming` = `[startOfTomorrow, startOfTomorrow + 7 ngày)` → không trùng nhóm.

**Implementation**
- `StatsService.getToday`: `StatsRepository` (JdbcTemplate) query task theo assignee + sự kiện hôm nay → gộp vào `TodayResponse`.

**Cập nhật 09/12/2026 cho lịch deadline**

- `GET /me/deadlines?from=&to=&includeDone=false` trả task mình được giao có deadline trong `[from,to)`, tối đa 93 ngày. DTO có tên dự án, boardId và boardName để hiển thị lịch qua nhiều dự án/bảng.
- Query loại checklist con, project đã soft delete và các task của project actor đã mất membership. `includeDone=true` hiển thị thêm task đã nghiệm thu.
- Các nhóm task của `/me/today` cũng kiểm project còn hoạt động và membership hiện tại. Sự kiện hôm nay dùng overlap để bao gồm lịch qua đêm.
- Mobile dùng tháng bắt đầu thứ Hai, marker theo ngày và agenda mở chi tiết task. Theme tối và sáng theo `docs/plan-cai-to/02-ui-va-dieu-huong.md`.

### D3. Thống kê (C01, C04, C05)

**Đặc tả**
- `GET /me/stats?from&to`: số task **mình** hoàn thành theo ngày/tuần/tháng + tỉ lệ đúng hạn (`completed_at ≤ deadline`).
- `GET /projects/{id}/stats`: tổng số task, số theo từng status, % hoàn thành, số quá hạn, thống kê theo từng thành viên (tổng/đã xong). Viewer vẫn xem được.

**Implementation**
- JPQL aggregate + `FUNCTION('date_trunc', ...)` (hoặc native query) trong `StatsRepository` — **query đọc tổng hợp riêng**, không đụng repository của `task` ngoài mục đích thống kê.
- `% hoàn thành` = `done / total` (total = 0 → trả 0). Không cache (dữ liệu nhỏ).

---

## E. Nhắc nhở & Thông báo

### E1. Nhắc deadline tự động (E01, E06)

**Đặc tả**
- Mốc **cố định**: `REMIND_1D` (trước 1 ngày), `REMIND_1H` (trước 1 giờ), `OVERDUE` (quá hạn, chưa DONE).
- **Không gửi trùng:** mỗi (task, user, mốc) chỉ 1 lần; riêng `OVERDUE` nhắc **1 lần/ngày** cho tới khi DONE.
- Task không có assignee → nhắc **người tạo**. Task không có deadline → bỏ qua.

**Implementation**
- `ReminderScheduler` (`@Scheduled(fixedDelay = app.reminder.interval-ms)`, mặc định 5 phút, hoãn lần đầu 60s):
  1. Query task có `deadline ∈ [now+1d, now+1d+interval)`, chưa DONE → với mỗi assignee: tạo notification `REMIND_1D` nếu chưa có.
  2. Tương tự với `REMIND_1H` với cửa sổ `[now+1h, now+1h+interval)`.
  3. Task `deadline < now`, `status != DONE` → tạo `OVERDUE` (dedupe theo ngày).
- **Chống trùng:** `notifications.dedupe_key` UNIQUE partial index. Key: `{TYPE}:{taskId}:{userId}`;
  `OVERDUE:{taskId}:{userId}:{yyyy-MM-dd}`.
- Mỗi notification tạo xong → `PushSender` (FCM hoặc no-op). Gửi FCM lỗi → notification vẫn nằm trong trung tâm thông báo.
- Query đọc task/assignee nằm ở `ReminderRepository` (JdbcTemplate) — ngoại lệ đọc tổng hợp, không sửa dữ liệu task.

### E2. Trung tâm thông báo + push (E02, E03)

**Đặc tả**
- Loại thông báo: `TASK_ASSIGNED`, `MENTION`, `REMIND_1D`, `REMIND_1H`, `OVERDUE`, `MESSAGE`.
- List (phân trang), `unread-count`, đánh dấu đã đọc 1 cái / tất cả.
- Push FCM tiếng Việt, bấm vào deep-link tới task/hội thoại (payload `refType`, `refId`).

**Implementation**
- `NotificationService.notify(userId, type, title, body, refType, refId, dedupeKey)`: insert `notifications` (bỏ qua nếu trùng `dedupeKey`) → commit transaction → WebSocket `/user/queue/notifications` và push qua `PushSender`. Giao dịch rollback sẽ không phát thông báo ra thiết bị.
- `PushSender`: `FcmPushSender` (firebase-admin, multicast, token hỏng → xoá device) khi `FCM_ENABLED=true`; ngược lại `NoopPushSender` chỉ log.

---

## F. Chat (D02, D03, D04)

### F1. Hội thoại

**Đặc tả**
- `GROUP`: nhiều kênh mỗi dự án. Kênh mặc định “chung” tạo lazy, unique default theo project. Membership lấy hiện tại từ dự án. OWNER/ADMIN tạo/đổi tên/xóa kênh bổ sung, xóa mềm và giữ lịch sử trong DB.
- `DIRECT`: đúng hai người, bắt buộc có dự án chung đang hoạt động khi tạo/gửi/reaction/upload. Cặp không còn dự án chung vẫn đọc lịch sử và tệp đã gửi, `canSend=false`. Không có nhóm chat nhỏ. Tạo dùng insert-on-conflict theo direct_key để chống cạnh tranh.
- Mỗi hội thoại có `last_read_message_id` theo từng thành viên → **unreadCount** = số tin sau mốc đó (trừ tin của mình).

**Implementation**
- `conversations(project_id, type, direct_key)` + `conversation_members(last_read_message_id)`.
- `ChatService.ensureGroupConversation(projectId)` dùng insert-on-conflict theo unique default active. Mỗi kênh có tên và version, tên active unique theo project. List hội thoại trả mọi kênh active.
- `ChatService.createDirect(actorId, targetUserId)`: `direct_key = minId + "_" + maxId`, UNIQUE — tránh tạo trùng.
- GROUP: đọc = `requireMember`, gửi = `requireRole(MEMBER)` (VIEWER không gửi được). DIRECT kiểm membership và `ProjectService.hasCommonProject`; file dùng `ConversationAccessService` và `ProjectCollaborationService` (service chính sách độc lập, tránh vòng phụ thuộc). DTO có canSend/sendBlockedReason/muted. Preference mute chỉ tắt push, vẫn lưu trung tâm thông báo.

### F2. Gửi/nhận tin nhắn (realtime)

**Đặc tả**
- Nội dung ≤ 4000 ký tự, hỗ trợ `replyToId`; `clientMessageId` (UUID client sinh) → **idempotent**: gửi lại (retry) không tạo tin trùng, trả về tin cũ.
- Không typing, không trạng thái online/offline (đã cắt).
- Thành viên khác nhận qua WebSocket khi app mở; nhận **FCM push** (loại `MESSAGE`) khi app nền/offline.

**Implementation**
- `BaseEntity.@PrePersist` gán `createdAt` ngay khi persist, trước khi dựng DTO hoặc broadcast. Các luồng tạo tin nhắn, sự kiện và bình luận trả timestamp ngay trong phản hồi đầu tiên. `updatedAt` tiếp tục do Hibernate quản lý.
- REST và STOMP cùng gọi `ChatService.send`. Mobile nhận realtime qua STOMP, gửi qua mutation HTTP để nhận ACK rõ ràng và giữ clientMessageId khi retry:
  1. Check membership (không phải thành viên → `403 CONVERSATION_FORBIDDEN`).
  2. Khóa conversation khi gửi. Nếu clientMessageId đã có, kiểm cùng sender/content/reply/attachmentIds rồi trả message cũ; khác body hoặc sender trả IDEMPOTENCY_KEY_REUSED.
  3. Lưu messages và bind file cùng transaction; broadcast chỉ sau commit. Nội dung có thể rỗng khi có 1–10 tệp. Mỗi tệp phải đúng scope/owner và chưa được gửi.
  4. `NotificationService.notify(MESSAGE)` + FCM cho mọi thành viên **trừ người gửi** (không kiểm tra online — đơn giản, có thể tối ưu sau).
- **Mention `@`:** payload REST/STOMP nhận `mentionUserIds`, `mentionTaskIds`, `mentionEveryone`. Chỉ GROUP; validate thành viên/task cùng dự án (tối đa 20 mỗi loại). Task mention lấy creator + assignee. Người được nhắc nhận `MENTION` (refType `CONVERSATION`), thành viên còn lại nhận `MESSAGE`; người gửi không nhận. DIRECT gửi mention trả `400 VALIDATION_ERROR`. Nội dung tin vẫn chứa `@Tên`/`@everyone`; ID mention là nguồn xác thực. Lưu snapshot `ChatMentionPayload` (everyone/users/tasks) vào `messages.mentions` để client tô màu và render card task.
- `WebSocketConfig` kiểm quyền SUBSCRIBE theo membership hiện tại và giới hạn SEND vào controller. Outbound frame topic kiểm lại quyền trước khi gửi để user đã bị gỡ hoặc kênh đã xóa ngừng nhận dữ liệu. Broker in-memory, endpoint `/ws` với `HandshakeInterceptor` kiểm tra JWT (query param `?token=` cho client không set được header).
- **Read receipt:** khóa quan hệ member, chỉ tiến cursor theo cặp createdAt/id, retry mốc cũ không lùi unread. History dùng before + beforeId với cùng thứ tự createdAt/id. Mobile chỉ mark-read khi chat focus, app foreground và đang ở cuối.
- Reaction allowlist thumbsup/heart/laugh/tada/eyes/check, PUT/DELETE idempotent theo unique message/user/key. Event REACTION_CHANGED gửi sau commit qua topic `.events`; message USER giữ payload tương thích cũ và thêm kind/avatar/attachments/reactions.

---

## G. Audit log (G05)

**Đặc tả**
- Ghi các hành động: `PROJECT_CREATED/UPDATED/DELETED`, `MEMBER_JOINED/REMOVED/ROLE_CHANGED`, `INVITE_CREATED/REVOKED`, `TASK_CREATED/UPDATED/DELETED/ASSIGNED/STATUS_CHANGED`, `COMMENT_CREATED`, `USER_PASSWORD_CHANGED`.
- Owner xem được log của dự án: phân trang, lọc theo `action`; vai trò khác → 403.

**Implementation**
- `AuditService.record(actorId, action, entityType, entityId, projectId, metadata)`: insert `audit_logs` **đồng bộ** trong transaction của request (bảng nhỏ, đơn giản; nếu chậm mới chuyển `@Async`).
- Gọi tại các service tương ứng. `ProjectService.listAuditLogs` kiểm quyền OWNER rồi ghép `actorName` qua `UserService.namesByIds` cho toàn trang. Module audit tiếp tục chỉ ghi/đọc audit, không thêm phụ thuộc sang user.
- Mobile hiển thị tên người thực hiện, nhãn đối tượng tiếng Việt và metadata đã diễn giải. Bản ghi thiếu tên hoặc do hệ thống có nhãn dự phòng.

---

## H. File (đính kèm)

**Đặc tả**
- Upload multipart ≤ 10MB, MIME whitelist (jpg, png, gif, webp, pdf, docx, xlsx, txt, zip) → `400 FILE_TOO_LARGE / FILE_TYPE_NOT_ALLOWED` nếu sai.
- Gắn vào task hoặc tin nhắn; tải về qua `GET /files/{id}` (stream kèm Content-Type).
- Quyền tải: kiểm scope hiện tại qua FileScopeAuthorizer của module task/chat. Upload chat chưa gửi chỉ owner được xem; đã gửi dùng quyền đọc conversation. File không scope chỉ owner được xem, riêng public_avatar cho mọi user đăng nhập.

**Implementation**
- Interface `StorageService` với 2 implementation:
  - `SupabaseStorageService` (`STORAGE_TYPE=supabase`): REST Supabase Storage, object key `{uuid}.{ext}`.
  - `LocalStorageService` (`STORAGE_TYPE=local`, mặc định): lưu `uploads/{uuid}.{ext}`, env `UPLOAD_DIR` — chỉ dev/test.
- `files` bổ sung conversation_id/public_avatar (V10), backfill file chat từ message và avatar hiện có. Bind tệp dùng khóa row, tối đa 10 tệp khác nhau; không cho xóa file đã gửi. Task upload suy project từ task, chặn scope giả.
- `FileController.download`: proxy qua backend (`InputStreamResource`) + `Content-Disposition`, kiểm quyền dự án.
- Avatar: `POST /users/me/avatar` → `FileService.storeAvatar` (chỉ ảnh ≤ 5MB) → `users.avatar_url = /api/v1/files/{id}`.

---

## I. Thứ tự triển khai gợi ý (theo plan)

| Bước | Chức năng | Ghi chú |
|---|---|---|
| 1 | Dự án Maven + Flyway `V1` + Security config + Auth (A1–A3) | Chạy được `GET /users/me` |
| 2 | User/Device (A4–A5) + Project + RBAC + Link mời (B1–B3) | Có audit cơ bản |
| 3 | Task (C1–C3) + File (H) | Lõi nghiệp vụ |
| 4 | Lịch + Hôm nay + Thống kê (D1–D3) | |
| 5 | Notification + Scheduler (E1–E2) | FCM, nhắc deadline |
| 6 | Chat WS (F1–F2) + Audit đầy đủ (G) | |

**Kiểm thử:** mỗi service viết unit test (Mockito) cho luật nghiệp vụ chính (phân quyền, validate deadline, idempotent chat, nhắc không trùng); integration test repository bằng Testcontainers PostgreSQL cho query thống kê.

> **Trạng thái:** cả 6 bước đã hoàn thành. Bàn giao chi tiết (file map, 65 route, 74 test):
> `docs/plan-backend/04-tong-ket-trien-khai-backend.md`.

### F3. Bot nhắc sự kiện theo lịch (triển khai V11, 10/12/2026)

- OWNER/ADMIN cấu hình trong GROUP. Mọi thành viên đọc danh sách rule; lịch sử chi tiết delivery dành cho ADMIN+. DIRECT không hỗ trợ bot. Mỗi rule có tiêu đề 1–200, nội dung 1–3000, link HTTPS tùy chọn tối đa 2000, timezone IANA, ngày và giờ phút, ONCE/WEEKLY, weekday ISO 1–7, số tuần 1–52, lead 0/5/15/30/60.
- ReminderCalculator dùng Clock và một thuật toán cho preview/lưu. Tuần bắt đầu thứ Hai, bỏ các ngày trước startDate ở tuần đầu, kết thúc trước thứ Hai sau weekCount tuần. Tối đa 364 occurrence. Giờ DST không tồn tại bị chặn; giờ lặp chọn offset sớm và trả ambiguousTime. Lần gửi đầu phải ở tương lai; retry create kiểm receipt trước điều kiện này.
- Create cần clientRequestId, khóa conversation để serialize hai request đầu, hash spec đã trim/sort và unique conversation/createdBy/requestId. Update/state cần version. Sửa tạo revision mới, hủy các PENDING cũ, giữ SENT/SKIPPED/CANCELLED và payload message đã gửi. CANCELLED là trạng thái kết thúc; COMPLETED có thể sửa thành lịch tương lai mới.
- Worker khóa rule bằng SKIP LOCKED rồi occurrence, kiểm lại revision/state/kênh/project. Trong một transaction tạo message BOT_EVENT (sender null), notification center dedupe occurrence/user và delivery row; sau đó cập nhật SENT. Lỗi giữa chừng rollback cả card và notification. Unique bot_occurrence_id bảo vệ một card cho mỗi occurrence.
- Grace mặc định 15 phút; lead lớn hơn 0 chỉ gửi khi giờ sự kiện chưa qua. Lead 0 cho gửi trong grace dù thời điểm sự kiện vừa qua. Quá giới hạn thành SKIPPED kèm lý do. Hết PENDING chuyển rule COMPLETED. PAUSED không phát sinh message, resume giữ ngày kết thúc ban đầu.
- Delivery worker claim bằng lease 120 giây có token; network chạy ngoài transaction. Ghi WS/push riêng, retry tối đa 3 lần với backoff 1/5 phút; lease token chặn worker cũ ghi đè retry mới. FCM lỗi tạm thời được ném ra cổng pushReliable để retry; no-op/mute/không có token thành SUPPRESSED. Bản ghi DB là nguồn sự thật; crash sau khi FCM nhận có thể khiến push được giao lại, payload có notificationId/occurrenceId cho dedupe.
- Sự kiện Spring nội bộ sau commit xóa project/channel gọi lifecycle service để hủy cả lịch PAUSED. Không dùng broker. Worker vẫn kiểm resource hiện tại trước khi append và trước external delivery. Thành viên mới ở thời điểm gửi được tính theo membership hiện tại, không mượn quyền của người tạo đã rời.
- Cấu hình CHAT_REMINDER_ENABLED, INTERVAL_MS, INITIAL_DELAY_MS, BATCH_SIZE, LATE_GRACE_MINUTES có mặc định trong application.yml. Hosting phải chạy thì scheduler mới quét; xem runbook deploy về Render free và SKIPPED.


### A4/E2 — Bổ sung hồ sơ và push (cải tổ, 10/12/2026)

- `users.about_me` tối đa 500 ký tự, `custom_status` tối đa 100, `status_expires_at` tùy chọn; GET/auth trả thêm `createdAt`. Hạn bằng hoặc trước hiện tại được ẩn trong DTO, không phải presence online.
- PATCH giữ trường bị bỏ; null/chuỗi trắng xóa about/status/avatar. Họ tên được gửi phải có 1–100 ký tự. Đổi status nhưng bỏ hạn sẽ bỏ hạn cũ; xóa status xóa luôn hạn. Hạn mới phải ở tương lai. Custom Jackson deserializer giữ presence trên DTO record, service kiểm lại giới hạn.
- Hồ sơ `/users/{id}/profile` chỉ cho chính mình, đồng đội có dự án hoạt động chung hoặc hai thành viên DIRECT đã có. DTO công khai không chứa email. `UserProfileService` là reader riêng, không inject ngược vào UserService để tránh vòng file/chat.
- `notification_preferences` unique user, thiếu row mặc định bật; PATCH dùng PostgreSQL upsert nguyên tử. `pushEnabled=false` chặn FCM của mọi loại thông báo trên mọi thiết bị, kể cả delivery bot đang retry. DB notification/unread/WS vẫn được lưu/gửi. Mute từng chat vẫn áp dụng riêng.
- Mobile kiểm quyền OS trước khi bật, từ chối thì giữ preference server và có nút mở cài đặt thiết bị. Khi resume đọc lại quyền và preference. Tự đăng ký token chỉ khi preference bật và OS đã cho phép; không tự bật lại preference khi OS đổi.


### B3 — Lời mời email theo quyết định cải tổ (V13, 10/12/2026)

Phạm vi này được mở lại theo `docs/plan-cai-to/README.md`; mã mời chung tiếp tục hoạt động.

- ADMIN+ tạo email invite với email chuẩn hóa lowercase/trim và `clientRequestId` UUID; mã 12 ký tự, hạn 7 ngày. Email gắn người nhận, join kiểm đúng email tài khoản, không tự join từ link. Mã chung có target_email=null.
- `project_invite_emails` vừa là outbox SMTP vừa là receipt: unique actor/requestId; SHA-256 gồm thao tác/project/email hoặc inviteId. Retry cùng dữ liệu trả invite hiện tại, không thêm job; dùng lại khóa với dữ liệu khác trả 409. Thu hồi/mất quyền/hết hạn không thể tạo thêm job.
- Cooldown 60 giây/người nhận/dự án (kể cả actor khác), tối đa 10 **yêu cầu gửi mới** mỗi giờ/actor qua mọi dự án. Request replay không tiêu quota. Ghi yêu cầu/quota trong DB; khóa project rồi actor qua public service user, transaction ngắn. PENDING/SENDING chặn tạo thêm job cùng người nhận. Resend dùng lại invite/code, clientRequestId mới cho thao tác mới.
- Scheduler mặc định 15s, initial 30s, batch 50; claim `FOR UPDATE SKIP LOCKED` và lease 120s commit trước SMTP. Recheck project/role ADMIN hiện tại, revoke và expiry trước claim; không còn hợp lệ chuyển CANCELLED. Thành công SENT; lỗi SMTP FAILED và trả thông báo chung, không lộ transport/credential.
- Sau crash lúc SMTP đang gửi, lease hết chuyển FAILED với kết quả chưa xác nhận. Không tự gửi lại trường hợp không chắc chắn (SMTP không có exactly-once); ADMIN chủ động resend cùng mã sau cooldown. Job PENDING còn nguyên sau restart được tiếp tục. SMTP có timeout connect/read/write 10s.
- Join khóa project trước đọc invite bằng projection projectId, cùng khóa với revoke để không đọc trạng thái revoke cũ; join lặp trả vai trò thật hiện tại (OWNER/ADMIN/MEMBER/VIEWER).
- Kiểm thử SMTP dùng mock/Mailpit local; không phát thư thử tới người thật. Link mới `remoteapp://projects/join?code=...`; alias `remoteapp://join?code=...` tiếp tục nhận. Mobile giữ mã hợp lệ trong SecureStore qua đăng nhập/khởi động, chỉ tự đi tới form xác nhận; có Bỏ qua lời mời để xóa mã chờ.

Thông báo validation DTO của profile, push preference, lời mời email và lịch bot dùng tiếng Việt, đồng nhất với lỗi nghiệp vụ service.
