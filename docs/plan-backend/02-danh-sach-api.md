# Plan Backend 02 — Danh sách API

> Bộ tài liệu `docs/plan-backend/`. Xem kiến trúc & quy ước tại `01-kien-truc-va-stack.md`.
> Base path: `/api/v1` · Xác thực: `Authorization: Bearer <accessToken>`.
> **Không** sort/filter phía server cho task (client tự xử lý) — xem `../04-thiet-ke-backend.md` mục 1.3.

---

## 1. Quy ước chung

### 1.1 Format lỗi (mọi endpoint)

```json
{ "timestamp": "2026-01-01T10:00:00Z", "status": 400,
  "code": "TASK_DEADLINE_INVALID", "message": "Deadline không hợp lệ",
  "path": "/api/v1/tasks" }
```

Đường dẫn không tồn tại trả `404 RESOURCE_NOT_FOUND` theo format trên. Các route yêu cầu đăng nhập vẫn kiểm tra token trước khi xác định đường dẫn.

Các trường `createdAt` trong DTO tạo mới có giá trị ISO-8601 ngay ở phản hồi REST và broadcast STOMP đầu tiên.

### 1.2 Phân trang

Dùng cho danh sách dài (tin nhắn, thông báo, audit log): `?page=0&size=20` → trả `content`, `totalElements`, `totalPages`.

### 1.3 Vai trò trong header/token

JWT chứa `userId`, `email`. Vai trò theo dự án lấy từ bảng `project_members` (không nhồi vào token — đổi vai trò có hiệu lực ngay).

---

## 2. Auth

| Method & Path | Auth | Request (chính) | Response (chính) |
|---|---|---|---|
| `POST /auth/register` | Public | `{email, password, fullName}` | `{id, email, fullName}` |
| `POST /auth/login` | Public | `{email, password}` | `{accessToken, refreshToken, expiresAt, user}` |
| `POST /auth/refresh` | Public | `{refreshToken}` | `{accessToken, refreshToken}` (cấp mới) |
| `POST /auth/logout` | Bearer | `{refreshToken}` | `204` (thu hồi refresh token) |
| `POST /auth/forgot-password` | Public | `{email}` | `204` (luôn 204, không tiết lộ email tồn tại) |
| `POST /auth/reset-password` | Public | `{token, newPassword}` | `204` |

## 3. User & Device

| Method & Path | Auth | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /users/me` | Bearer | — | `{id, email, fullName, avatarUrl}` |
| `PATCH /users/me` | Bearer | `{fullName?, avatarUrl?}` | user DTO |
| `POST /users/me/password` | Bearer | `{oldPassword, newPassword}` | `204` |
| `POST /users/me/avatar` | Bearer | multipart `file` | `{avatarUrl}` |
| `POST /devices/token` | Bearer | `{fcmToken, platform}` | `204` |
| `DELETE /devices/token` | Bearer | `{fcmToken}` | `204` |

## 4. Dự án, thành viên, link mời

| Method & Path | Quyền | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /projects` | Bearer | — | danh sách dự án mình tham gia (kèm vai trò) |
| `POST /projects` | Bearer | `{name, description?}` | project DTO (người tạo = OWNER) |
| `GET /projects/{id}` | Member+ | — | project DTO |
| `PATCH /projects/{id}` | Owner/Admin | `{name?, description?}` | project DTO |
| `DELETE /projects/{id}` | Owner | — | `204` (soft delete) |
| `GET /projects/{id}/members` | Member+ | — | `[{userId, fullName, email, role}]` |
| `PATCH /projects/{id}/members/{userId}` | Owner/Admin | `{role}` | member DTO |
| `DELETE /projects/{id}/members/{userId}` | Owner/Admin | — | `204` |
| `POST /projects/{id}/invites` | Owner/Admin | `{expiresAt?}` | `{code, inviteUrl}` |
| `GET /projects/{id}/invites` | Owner/Admin | — | danh sách link mời còn hiệu lực |
| `DELETE /projects/{id}/invites/{inviteId}` | Owner/Admin | — | `204` (thu hồi link) |
| `POST /projects/join` | Bearer | `{code}` | project DTO (vai trò MEMBER) |

## 5. Task, nhãn, checklist, bình luận, đính kèm

Khi gỡ ít nhất một assignee hiện tại, `reason` và `version` bắt buộc. `PATCH /tasks/{id}` dùng tên trường `assignmentReason` với cùng luật. Lý do 1–1000 ký tự sau trim. `clientRequestId` nhận UUID từ client mới, retry cùng id/body trả snapshot đã lưu trước khi kiểm version cũ. Cùng id/body khác trả `IDEMPOTENCY_KEY_REUSED`. Mỗi thao tác khóa task cha, cập nhật version, lưu receipt/audit/notification trong cùng transaction.


| Method & Path | Quyền | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /projects/{id}/tasks` | Member+ | — | toàn bộ task của dự án (client sort/filter) |
| `POST /tasks` | Member+ | `{projectId, title, description?, status?, priority?, startDate?, deadline?, labelIds?, assigneeIds?, parentTaskId?, position?, version?}` | task DTO |
| `GET /tasks/{id}` | Member+ | — | task DTO (kèm assignees, labels, subtasks, attachments, commentCount) |
| `PATCH /tasks/{id}` | Member+ | các trường cần sửa + `version?` | task DTO (version lệch → `409 TASK_VERSION_CONFLICT`) |
| `DELETE /tasks/{id}` | Member+ | — | `204` (soft delete) |
| `PATCH /tasks/{id}/status` | Member+ | `{status}` | task DTO |
| `PATCH /tasks/{id}/position` | Member+ | `{status, position}` | `204` (Kanban kéo thả) |
| `PATCH /tasks/{id}/assignees` | Member+ | `{assigneeIds: [],version?,reason?,clientRequestId?}` | task DTO (gán mới → push) |
| `GET /projects/{id}/labels` · `POST /projects/{id}/labels` · `DELETE /labels/{id}` | Member+ | `{name, color}` | label DTO |
| `POST /tasks/{id}/subtasks` | Member+ | `{title}` | task DTO (subtask) |
| `PATCH/DELETE /tasks/{id}/subtasks/{sid}` | Member+ | `{title?, done?}` | `204` |
| `GET /tasks/{id}/comments` | Member+ | — | danh sách comment |
| `POST /tasks/{id}/comments` | Member+ | `{content, mentionUserIds?}` | comment DTO (mention → push) |
| `PATCH/DELETE /tasks/{id}/comments/{cid}` | Tác giả | `{content}` | `204` |
| `POST /tasks/{id}/attachments` | Member+ | multipart `file` | file DTO |
| `DELETE /tasks/{id}/attachments/{fid}` | Member+/Uploader | — | `204` |

### Bảng công việc và kênh dự án, bổ sung 09/12/2026

| Method và path | Input | Quyền và response |
|---|---|---|
| `GET/POST /projects/{id}/boards` | POST `{name}` | GET mọi thành viên, POST ADMIN+, board DTO |
| `GET/PATCH/DELETE /boards/{id}` | PATCH `{name,version}`, DELETE `?version=` | GET thành viên, ghi ADMIN+, board DTO hoặc 204 |
| `GET /boards/{id}/tasks` | — | Thành viên, task DTO[] của bảng |
| `GET/POST /projects/{id}/chat-channels` | POST `{name}` | GET mọi thành viên, POST ADMIN+, conversation DTO |
| `GET/PATCH/DELETE /conversations/{id}` | PATCH `{name,version}`, DELETE `?version=` | GET quyền đọc, ghi GROUP ADMIN+, DTO hoặc 204 |

Task request/response có thêm `boardId`. Tạo task thiếu boardId vào bảng mặc định, task con theo bảng cha. PATCH task chuyển board trong cùng project, checklist con theo cùng. Task list cũ theo project tiếp tục lấy qua mọi board.

Board DTO gồm `{id,projectId,name,defaultBoard,position,version}`. Conversation DTO bổ sung `version` và `defaultChannel`. Tên board 1–100, channel 1–80 ký tự, trim và unique không phân biệt hoa/thường trong project còn hoạt động. Xóa mặc định trả 409, board còn task trả 409 `BOARD_NOT_EMPTY`, version cũ trả 409 `RESOURCE_VERSION_CONFLICT`.


## 6. Lịch cá nhân

Cập nhật 09/12/2026 với `blocksAssignment` và `version` trong event DTO. Tạo mới mặc định báo bận, dữ liệu trước V8 mặc định false. Sửa/xóa nhận version tùy chọn để giữ tương thích client cũ, client mới luôn gửi version khi đã có. GET list dùng overlap `[from,to)`, bao gồm sự kiện qua đêm.

| Method và path bổ sung | Input | Response/quyền |
|---|---|---|
| `GET /schedule/events/{id}` | — | Event DTO của chủ sở hữu |
| `POST /projects/{id}/availability` | `{userIds,from,to}` | MEMBER+, tối đa 50 user và 93 ngày. `{checkedAt,members:[{userId,busyIntervals:[{startTime,endTime}]}]}` |

Free/busy gồm sự kiện `blocksAssignment=true` và task đang được giao cho target, sau đó gộp khoảng giao nhau. Chỉ trả khoảng giờ cho các target còn trong cùng project. Title, description, task id và event id chỉ chủ lịch được xem. Kết quả bận vẫn cho phép giao việc qua API task.


| Method & Path | Auth | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /schedule/events?from=&to=` | Bearer | — | lịch cá nhân trong khoảng, gồm sự kiện tự đặt và task được giao (`type=PERSONAL_EVENT/TASK`) |
| `POST /schedule/events` | Bearer | `{title, description?, startTime, endTime, taskId?}` | event DTO |
| `PATCH /schedule/events/{id}` | Chủ sự kiện | các trường cần sửa | event DTO |
| `DELETE /schedule/events/{id}` | Chủ sự kiện | — | `204` |

## 7. Thống kê ("Hôm nay", dashboard)

| Method & Path | Quyền | Response (chính) |
|---|---|---|
| `GET /me/deadlines?from=&to=&includeDone=false` | Bearer | `[{id,projectId,projectName,boardId,boardName,title,status,priority,deadline}]`, khoảng nửa mở tối đa 93 ngày, chỉ task của mình trong dự án còn tham gia |
| `GET /me/today` | Bearer | `{overdueTasks, dueTodayTasks, upcomingTasks (7 ngày), todayEvents}` |
| `GET /me/stats?from=&to=` | Bearer | `{completedPerDay: [], completedPerWeek: [], completedPerMonth: [], onTimeRate}` |
| `GET /projects/{id}/stats` | Member+ | `{totalTasks, perStatus: {}, percentDone, overdueCount, perMember: [{userId, total, done}]}` |

## 8. Chat

| Method & Path | Quyền | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /conversations` | Bearer | — | hội thoại của mình (GROUP theo dự án + DIRECT), kèm `unreadCount`, tin cuối |
| `POST /conversations` | Bearer | `{userId}` | conversation DTO DIRECT (idempotent theo cặp user) |
| `GET /conversations/{id}/messages?before=&beforeId=&size=` | Thành viên | `before` = Instant ISO-8601 | lịch sử tin (phân trang ngược, trả tăng dần) |
| `POST /conversations/{id}/messages` | Member+ (GROUP) / thành viên (DIRECT) | `{content?, attachmentIds?, replyToId?, clientMessageId?, mentionUserIds?, mentionTaskIds?, mentionEveryone?}` | message DTO (fallback khi WS lỗi; idempotent theo `clientMessageId`) |
| `PATCH /conversations/{id}/read` | Thành viên | `{lastReadMessageId}` | `204` (broadcast read receipt qua WS) |

> GROUP: thành viên = thành viên dự án (kênh tạo lazy lần đầu); VIEWER không gửi được tin.
> DIRECT: thành viên lưu trong `conversation_members`.
>
> Mention (`@`): chỉ dùng trong GROUP. `mentionUserIds` phải là thành viên dự án, `mentionTaskIds` phải thuộc dự án, tối đa 20 mỗi loại; `mentionEveryone=true` nhắc toàn bộ thành viên trừ người gửi. Người được nhắc nhận notification `MENTION` (refType `CONVERSATION`), thành viên còn lại nhận `MESSAGE` như cũ; task mention thông báo cho người tạo + assignee của task. Gửi mention trong DIRECT trả 400 `VALIDATION_ERROR`.

## 9. Thông báo & thiết bị

| Method & Path | Auth | Request (chính) | Response (chính) |
|---|---|---|---|
| `GET /notifications?page=&size=` | Bearer | — | danh sách thông báo |
| `GET /notifications/unread-count` | Bearer | — | `{count}` |
| `PATCH /notifications/{id}/read` | Bearer | — | `204` |
| `PATCH /notifications/read-all` | Bearer | — | `204` |

> Nhắc deadline chống trùng bằng `notifications.dedupe_key` UNIQUE: `{TYPE}:{taskId}:{userId}`,
> `OVERDUE` thêm ngày (`...:{yyyy-MM-dd}`) → nhắc lại mỗi ngày cho task quá hạn.
> `FCM_ENABLED=false` → push no-op; trung tâm thông báo vẫn ghi đủ.

## 10. Audit log

| Method & Path | Quyền | Response (chính) |
|---|---|---|
| `GET /projects/{id}/audit-logs?page=&size=&action=` | Owner | nhật ký hoạt động của dự án |

Mỗi phần tử có `{id, actorId, actorName, action, entityType, entityId, metadata, createdAt}`.
`actorName` là tên hồ sơ hiện tại, được ghép theo lô cho trang kết quả, kể cả người đã rời dự án.
`actorId` có thể null với hoạt động hệ thống. `actorName` null nếu là hệ thống hoặc không còn hồ sơ.
Client hiển thị nhãn tiếng Việt cho loại đối tượng, dùng `title=`/`name=` trong metadata khi có,
và diễn giải `status=`, `role=`, `assignees=`. Bản ghi cũ thiếu tên dùng nhãn dự phòng.

## 11. File

| Method & Path | Quyền | Request (chính) | Response (chính) |
|---|---|---|---|
| `POST /files` | Bearer (+ Member+ nếu có `projectId`) | multipart `file`, query `projectId?` | file DTO `{id, name, size, mimeType, url}` |
| `GET /files/{id}` | Member+ của dự án / Bearer nếu file không gắn dự án (avatar) | — | stream nội dung + Content-Disposition |
| `DELETE /files/{id}` | Uploader / Owner / Admin dự án | — | `204` |

> Upload đính kèm task dùng `POST /tasks/{id}/attachments` (gắn `taskId` tự động).
> File chat hiện upload qua `POST /files` rồi gửi URL trong nội dung tin (chưa có endpoint
> gắn `messageId` riêng).

---

## 12. WebSocket (STOMP)

| Hướng | Destination | Payload | Ghi chú |
|---|---|---|---|
| Handshake | `/ws` | JWT qua header `Authorization` hoặc query `?token=` | HandshakeInterceptor kiểm tra |
| Client → Server | `/app/chat.send` | `{conversationId, content?, attachmentIds?, replyToId?, clientMessageId}` | tương đương REST nhưng realtime |
| Client → Server | `/app/conversations.read` | `{conversationId, lastReadMessageId}` | read receipt |
| Server → Client | `/topic/conversations.{id}` | `MessageDto` / `ReadReceiptDto` | thành viên đang mở hội thoại |
| Server → Client | `/user/queue/notifications` | `NotificationDto` | thông báo cá nhân khi app mở |
| Server → Client | `/user/queue/errors` | `{code, message}` | lỗi nghiệp vụ khi gửi STOMP |

---

## 13. Mã lỗi chính

| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_INVALID_CREDENTIALS` | 401 | Sai email/mật khẩu |
| `AUTH_TOKEN_EXPIRED` | 401 | Access token hết hạn |
| `AUTH_REFRESH_INVALID` | 401 | Refresh token sai/đã thu hồi |
| `AUTH_UNAUTHORIZED` | 401 | Thiếu/sai Bearer token |
| `USER_EMAIL_EXISTS` | 409 | Email đã đăng ký |
| `RESET_TOKEN_INVALID` | 400 | Token đặt lại mật khẩu sai/hết hạn |
| `PROJECT_NOT_FOUND` | 404 | Không thấy dự án |
| `PROJECT_FORBIDDEN` | 403 | Không đủ vai trò |
| `INVITE_INVALID` | 400 | Link mời sai/thu hồi/hết hạn |
| `MEMBER_NOT_FOUND` | 404 | Không thấy thành viên dự án |
| `TASK_NOT_FOUND` | 404 | Không thấy task |
| `TASK_DEADLINE_INVALID` | 400 | `start_date` sau `deadline` |
| `TASK_PARENT_INVALID` | 400 | Task cha khác dự án / lồng subtask cấp 2 |
| `TASK_ASSIGNEE_INVALID` | 400 | Assignee/mention không phải thành viên dự án |
| `TASK_VERSION_CONFLICT` | 409 | Version client cũ (optimistic locking) |
| `LABEL_NOT_FOUND` | 404 | Nhãn không thuộc dự án |
| `LABEL_DUPLICATE` | 409 | Trùng tên nhãn trong dự án |
| `COMMENT_NOT_FOUND` | 404 | Không thấy bình luận |
| `COMMENT_FORBIDDEN` | 403 | Không phải tác giả bình luận |
| `SCHEDULE_EVENT_NOT_FOUND` | 404 | Không thấy sự kiện / không phải chủ sở hữu |
| `SCHEDULE_TIME_INVALID` | 400 | `startTime >= endTime` hoặc khoảng sai |
| `STATS_RANGE_INVALID` | 400 | `from` sau `to` |
| `FILE_NOT_FOUND` | 404 | Không thấy file |
| `FILE_TOO_LARGE` | 400 | Quá 10MB (attachment) / 5MB (avatar) |
| `FILE_TYPE_NOT_ALLOWED` | 400 | MIME không thuộc whitelist |
| `STORAGE_ERROR` | 500 | Lỗi storage (Supabase/đĩa) |
| `CONVERSATION_NOT_FOUND` | 404 | Không thấy hội thoại |
| `CONVERSATION_FORBIDDEN` | 403 | Không phải thành viên hội thoại |
| `MESSAGE_NOT_FOUND` | 404 | Không thấy tin nhắn / reply sai hội thoại |
| `NOTIFICATION_NOT_FOUND` | 404 | Không thấy thông báo của chính mình |
| `RESOURCE_NOT_FOUND` | 404 | Đường dẫn không tồn tại sau khi qua xác thực |
| `VALIDATION_ERROR` | 400 | Lỗi validate DTO/tham số |
| `INTERNAL_ERROR` | 500 | Lỗi không xác định |

### Mở rộng chat 09/12/2026 (V10)

| Method/path | Input | Kết quả |
|---|---|---|
| GET /conversations/direct-candidates?q= | Tên/project tùy chọn | userId/fullName/avatarUrl/projectNames của đồng đội, không email |
| PATCH /conversations/{id}/preferences | {muted:boolean} | Conversation DTO của actor |
| POST /conversations/{id}/uploads | multipart file | 201 File DTO tạm, quyền gửi |
| DELETE /conversations/{id}/uploads/{fileId} | — | 204 chỉ owner và chưa gửi |
| PUT/DELETE /messages/{id}/reactions/{emojiKey} | thumbsup/heart/laugh/tada/eyes/check | Tổng hợp emojiKey/emoji/count/userIds |
| GET /conversations/{id}/media?kind=&page=&size= | IMAGE/FILE/LINK, size 1–100 | Page<File DTO> với IMAGE/FILE, Page<Message DTO> với LINK |

Conversation bổ sung canSend/sendBlockedReason/muted; Message bổ sung kind (USER), senderAvatarUrl, attachments và reactions. Nội dung 0–4000 ký tự, bắt buộc text hoặc 1–10 tệp. DIRECT tạo/gửi cần dự án chung hiện tại, kể cả STOMP. Thiếu quan hệ trả DIRECT_COMMON_PROJECT_REQUIRED (403). Lịch sử vẫn đọc được theo membership DIRECT. Idempotency key sai body/sender trả IDEMPOTENCY_KEY_REUSED (409); tệp sai scope/owner/đã dùng trả MESSAGE_ATTACHMENT_INVALID (400); emoji sai trả REACTION_INVALID (400). Read cursor tiến đơn điệu; app mới gửi cả before và beforeId. Event reaction có envelope eventType/conversationId/resourceId/payload/occurredAt trên topic conversations.{id}.events.

### Bot lịch sự kiện trong kênh GROUP — V11

| Method/path | Quyền | Input/kết quả |
|---|---|---|
| GET /conversations/{id}/reminders | Member mọi role | Reminder DTO[] có spec/state/revision/version, pending/sent/skipped/cancelled count, nextSendAt |
| POST /conversations/{id}/reminders/preview | ADMIN+ | Spec → spec chuẩn hóa, total, occurrences[{eventAt,sendAt,offset,ambiguousTime}] |
| POST /conversations/{id}/reminders | ADMIN+ | Spec + state (ACTIVE/PAUSED, mặc định ACTIVE) + clientRequestId → 201 Reminder DTO, retry cùng body/state/id trả cùng rule |
| PATCH /conversations/{id}/reminders/{ruleId} | ADMIN+ | Spec đầy đủ + state tùy chọn + version → revision mới, hủy pending cũ |
| PATCH /conversations/{id}/reminders/{ruleId}/state | ADMIN+ | {state:ACTIVE/PAUSED/CANCELLED,version} |
| GET /conversations/{id}/reminders/{ruleId}/occurrences?page=&size= | ADMIN+ | Page occurrence, timezone/offset bất biến theo revision và delivery states |

Spec gồm title/body/eventUrl?/timezone/recurrenceType (ONCE,WEEKLY)/startDate (YYYY-MM-DD)/eventTime (HH:mm)/weekdays (ISO 1–7)/weekCount (1–52)/leadMinutes (0,5,15,30,60). Quy tắc một lần chuẩn hóa weekdays=[] và weekCount=1. Timestamp response là UTC Instant, ngày/giờ input theo timezone. Preview không ghi dữ liệu. Hỗ trợ năm 1–9999; mốc nhắc đầu ở tương lai.

Message DTO bổ sung botEvent={eventTitle,eventBody,eventUrl,eventAt,timezone,ruleId,occurrenceId}, kind=BOT_EVENT, senderId=null, senderName=Trợ lý lịch. Chỉ worker nội bộ tạo loại này; user không thể truyền kind/sender/botEvent trong send request. Notification type mới CHAT_EVENT_REMINDER, refType=CONVERSATION. Lỗi CHAT_REMINDER_INVALID (400), CHAT_REMINDER_NOT_FOUND (404), RESOURCE_VERSION_CONFLICT (409), IDEMPOTENCY_KEY_REUSED (409); quyền project vẫn dùng PROJECT_FORBIDDEN (403).

Các mutation rule phát envelope REMINDER_CHANGED sau commit qua /topic/conversations.{id}.events. App chỉ đăng ký ở màn có focus, refetch danh sách/lịch sử; editor giữ snapshot version đến khi xử lý conflict rõ ràng. History tin nhắn và lastMessage đều tie-break bằng id khi createdAt bằng nhau.


## Bổ sung hồ sơ/push — V12 (10/12/2026)

| Method | Path | Body/kết quả |
|---|---|---|
| GET | `/users/me` | DTO thêm `aboutMe`, `customStatus`, `statusExpiresAt`, `createdAt`, `coverKey` |
| PATCH | `/users/me` | `{fullName?,avatarUrl?,coverKey?,aboutMe?,customStatus?,statusExpiresAt?}`; trường bỏ giữ nguyên, null xóa trừ fullName; `coverKey` thuộc pool `profile-1..4` |
| GET | `/users/{id}/profile` | `{id,fullName,avatarUrl,avatarKey,coverKey,aboutMe,customStatus,statusExpiresAt,createdAt}`; 403 `USER_PROFILE_FORBIDDEN` nếu không có quan hệ cho phép |
| GET | `/users/me/notification-preferences` | `{pushEnabled:boolean}`; mặc định true |
| PATCH | `/users/me/notification-preferences` | `{pushEnabled:boolean}` bắt buộc, trả lựa chọn mới |

Timestamp ISO-8601 UTC; hạn đã hết bị ẩn. PATCH tên trống, kiểu JSON sai, nội dung vượt giới hạn hoặc hạn quá khứ trả 400. Conversation DTO thêm `peerId` cho DIRECT để mở hồ sơ; GROUP trả null. Các response token/auth dùng cùng UserResponse mở rộng.


## Bổ sung lời mời email — V13 (10/12/2026)

| Method | Path | Body/kết quả |
|---|---|---|
| POST | `/projects/{id}/email-invites` | `{email,clientRequestId}`; ADMIN+, 201 Invite DTO |
| POST | `/projects/{id}/email-invites/{inviteId}/resend` | `{clientRequestId}` mới; ADMIN+, 200 Invite DTO cùng code |
| GET | `/projects/{id}/invites` | DTO[] mã chung/email chưa thu hồi, chỉ ADMIN+ |
| DELETE | `/projects/{id}/invites/{inviteId}` | Thu hồi cả mã/email, 204 |
| POST | `/projects/join` | `{code}`; email invite kiểm đúng email actor, trả role thật khi đã tham gia |

Invite DTO thêm `targetEmail`, `emailDeliveryState` (PENDING/SENDING/SENT/FAILED/CANCELLED), `sentAt`, `nextResendAt`, `lastError`; các trường email null với mã chung. `emailDeliveryState` là trạng thái job mới nhất, SENT nghĩa SMTP đã chấp nhận, không phải xác nhận hộp thư đã đọc. List có thể chứa invite hết hạn để UI hiển thị; không được resend/join invite hết hạn.

Lỗi: `INVITE_EMAIL_MISMATCH` 403, `INVITE_EMAIL_RATE_LIMIT` 429 (60s/người nhận/dự án hoặc 10 yêu cầu mới/giờ/actor), `IDEMPOTENCY_KEY_REUSED` 409; `INVITE_INVALID` 400 cho sai/hết hạn/thu hồi. Quyền/quota/receipt kiểm server; retry cùng request key không tiêu quota/gửi lại. Xem B3 để biết xử lý SMTP chưa xác nhận sau restart.


## Bổ sung avatar mặc định và ảnh nền dự án — V14 (14/12/2026)

| DTO | Trường mới |
|---|---|
| `UserResponse`, `PublicProfile` | `avatarKey` (`user-1`…`user-8`), random khi đăng ký |
| `ProjectMemberResponse`, `DirectCandidate` | `avatarKey` của thành viên |
| `ProjectResponse` | `avatarKey` (`project-1`…`project-8`) và `coverKey` (`cover-1`…`cover-6`), random khi tạo dự án |
| `MessageResponse` | `senderAvatarKey` |
| `ConversationResponse` | `peerAvatarKey` cho DIRECT |
| `TaskResponse.AssigneeResponse`, `CommentResponse`, `ProjectStatsResponse.MemberStat` | `avatarKey` |

`PATCH /projects/{id}` nhận thêm `coverKey` tùy chọn (ADMIN+); key ngoài pool trả 400 `VALIDATION_ERROR`. `avatarUrl` upload vẫn được ưu tiên; khi null client render icon người/cặp hồ sơ theo `avatarKey`. Ảnh nền dự án là các chủ đề công việc trong app (máy tính, lịch, tiến độ, hồ sơ, thời hạn, đội nhóm), không gọi ảnh mạng.


## Bổ sung upload ảnh dự án — V15 (14/12/2026)

| Method | Path | Body/kết quả |
|---|---|---|
| POST | `/projects/{id}/avatar` | multipart `file` (ảnh ≤ 5MB), ADMIN+, trả `ProjectResponse` |
| POST | `/projects/{id}/cover` | multipart `file` (ảnh ≤ 5MB), ADMIN+, trả `ProjectResponse` |
| DELETE | `/projects/{id}/avatar` | ADMIN+, xoá avatar upload, quay lại `avatarKey` pool |
| DELETE | `/projects/{id}/cover` | ADMIN+, xoá nền upload, quay lại `coverKey` pool |

`ProjectResponse` thêm `avatarUrl`, `coverUrl`; ảnh upload được ưu tiên hơn key pool. `PATCH /projects/{id}` với `coverKey` xoá `coverUrl` để quay về nền pool. Ảnh dùng module file hiện có (chỉ MIME ảnh, tối đa 5MB); file gắn dự án nên chỉ thành viên dự án đọc được.


## Bổ sung snapshot mention trên message — V16 (14/12/2026)

`MessageResponse` thêm `mentions`:

```json
{
  "everyone": true,
  "users": [{ "id": "...", "name": "QA Người thực hiện" }],
  "tasks": [{ "id": "...", "title": "Họp chuẩn bị báo cáo", "status": "DOING" }]
}
```

Backend lưu snapshot này trong `messages.mentions` JSONB khi gửi tin để client tô màu `@everyone`/`@Tên` và render card task; card task bấm mở `/tasks/{id}`. Nhiều task mention tạo nhiều card. Tin cũ hoặc bot có `mentions=null` và hiển thị text thường.

## Bổ sung trợ lý AI — V18 (14/12/2026)

| Method | Path | Body/kết quả |
|---|---|---|
| POST | `/tasks/{id}/ai-subtasks` | Không body; tạo 3–8 việc con từ mô tả; trả `TaskResponse`; 400 nếu task con/không mô tả; 503 `AI_UNAVAILABLE`; 502 `AI_FAILED` |

Chat:
- `SendMessageRequest`/`WsSendMessageRequest` thêm `mentionAi: boolean`; chỉ GROUP, nội dung phải chứa `@TroLyAI`.
- `ChatMentionPayload` thêm `ai`; `MessageResponse` thêm `ai`.
- Tin trả lời của AI có `kind="AI"`, `senderId=null`, `senderName="Trợ lý AI"`, `replyToId` = tin hỏi.
- `AiChatPayload`:

```json
{
  "status": "READY",
  "answer": "Có 2 việc đang làm",
  "table": { "title": "Tiến độ", "columns": ["Việc", "Trạng thái"], "rows": [["A", "TODO"]] },
  "links": [{ "title": "Tài liệu.pdf", "url": "/api/v1/files/...", "fileId": "...", "mimeType": "application/pdf" }],
  "model": "google/gemini-3-flash-preview",
  "error": null
}
```

Project:
- `ProjectRequest`/`ProjectResponse` thêm `aiPrompt` (≤4000); `PATCH /projects/{id}` lưu/xoá prompt (ADMIN+).

Lỗi mới: `AI_UNAVAILABLE` (503), `AI_FAILED` (502). Cấu hình/harness chi tiết:
`docs/plan-cai-to/06-ai-tro-ly.md`.
