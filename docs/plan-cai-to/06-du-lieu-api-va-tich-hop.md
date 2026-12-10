# Dữ liệu, API và tích hợp

Tài liệu này ghi contract thiết kế ban đầu. G0–G6 đã có implementation; API/schema thực tế được cập nhật ở `docs/plan-backend/02` và `05` (Flyway V7–V13). Bot lưu spec JSONB chuẩn hóa thay vì integer array weekday; delivery có lease token. Các khác biệt này đã được kiểm thử PostgreSQL và ghi rõ trong đặc tả backend. Base path tiếp tục là `/api/v1`. DTO thành công trả trực tiếp, lỗi theo `timestamp/status/code/message/path`. Timestamp lưu UTC và truyền ISO-8601 có offset. Controller đọc actor từ `SecurityUtils` và truyền tường minh vào service.

## 1. Schema dự kiến

### 1.1 Bảng công việc và assignee

| Bảng | Bổ sung | Ràng buộc/index |
|---|---|---|
| `task_boards` mới | UUID id, project_id, name varchar(100), position double, is_default boolean, version bigint, deleted_at và timestamps | FK project, unique tên chuẩn hóa trong project còn hoạt động, unique một default đang hoạt động mỗi project, index project/position |
| `tasks` | board_id UUID | FK board, NOT NULL sau backfill, index board/status/position |
| `task_assignment_mutations` mới | UUID id, task_id, actor_id, client_request_id, request_hash, result_version, response_snapshot JSONB và timestamps | Unique task/actor/client_request_id, FK task/user |

DB cần bảo đảm board/project khớp bằng composite FK `tasks(board_id, project_id)` tham chiếu `task_boards(id, project_id)` với unique tương ứng. Service kiểm bảng hoạt động và cùng project trước khi sửa task. Task cha/con được giữ cùng bảng khi tạo hoặc di chuyển.

`task_assignment_mutations` chỉ phục vụ retry thao tác thay assignee. Request hash gồm method, route và toàn bộ body đã chuẩn hóa, bao gồm version, danh sách assignee, reason và các trường task khác nếu gọi PATCH task. Cùng request id nhưng body khác trả `IDEMPOTENCY_KEY_REUSED`. Cùng request id/body trả response snapshot đã lưu, sau khi kiểm lại actor vẫn có quyền. Bảng receipt và task/audit/notification được ghi cùng transaction.

Khi nhiều request khác id cạnh tranh, khóa hoặc optimistic lock task cha quyết định version hợp lệ. Mọi thay assignee cần làm task parent tăng version, kể cả khi ORM chỉ thay hàng trong `task_assignees`. Request retry được kiểm receipt trước bước kiểm version cũ sau khi đã xác thực quyền.

### 1.2 Hội thoại, tin nhắn và file

| Bảng | Bổ sung | Ràng buộc/index |
|---|---|---|
| `conversations` | name varchar(80), is_default boolean, version bigint, deleted_at | GROUP phải có project/name, DIRECT có direct_key, unique tên GROUP active trong project, unique default GROUP active mỗi project |
| `conversation_members` | muted boolean NOT NULL default false | Giữ unique conversation/user và read cursor |
| `messages` | kind varchar(20) default USER, bot_occurrence_id UUID nullable, bot_payload JSONB nullable, sender_id chuyển nullable | USER có sender, BOT_EVENT có occurrence và sender null, unique bot_occurrence_id khi khác null |
| `message_reactions` mới | UUID id, message_id, user_id, emoji varchar(32), timestamps | Unique message/user/emoji, FK message/user, index message |
| `files` | conversation_id UUID nullable, scope varchar(20), upload_expires_at nullable | Scope AVATAR/PROJECT/CONVERSATION/LEGACY_AUTH, index conversation/message, index tệp tạm theo expiry |

Gỡ `uq_conversations_project_group` bằng migration mới khi code đã đọc được nhiều GROUP. Giữ `GROUP` và `DIRECT` để hợp đồng loại hội thoại tiếp tục dùng được. Kênh GROUP cũ được đặt `name=chung`, `is_default=true`, DIRECT giữ `name=null` và lấy tên theo hồ sơ người kia.

File mới của chat có scope CONVERSATION và conversation_id ngay khi upload. Trước khi gắn message, quyền đọc file tạm chỉ dành cho chủ upload. File đã gắn message được kiểm quyền đọc hội thoại. Chỉ file CONVERSATION mới được nhận trong `attachmentIds`.

`FileService.open` xử lý scope trước khi trả stream. Cả route file chung và route danh sách media dùng cùng chính sách. File PROJECT tiếp tục theo quyền project, AVATAR cho user đã đăng nhập, LEGACY_AUTH giữ hành vi của tệp tự do cũ trong giai đoạn tương thích và cần được kiểm kê riêng.

Để tránh `FileService → ChatService → FileService`, đặt interface `FileScopeAuthorizer` ở module file. Component `ConversationFileAuthorizer` trong module chat triển khai interface đó bằng `ConversationAccessService`, repository chat và public service project. Interface chỉ nhận scope ids/actor và kiểm quyền. File module phụ thuộc interface do chính nó sở hữu, còn chat module triển khai adapter và gọi file service. Các bean cụ thể tạo dependency có hướng, authorizer chỉ đọc và không gọi `ChatService` hay `FileService`.

Khi migrate file cũ, metadata có message_id được ghép với conversation của message. Tệp avatar được nhận diện từ liên kết users.avatar_url. File project giữ project scope. Tệp URL thuần có nhiều khả năng liên kết cần báo cáo trước khi quyết định chuyển scope.

### 1.3 Lịch cá nhân

| Bảng | Bổ sung | Ràng buộc/index |
|---|---|---|
| `schedule_events` | blocks_assignment boolean NOT NULL default false cho dữ liệu cũ, version bigint NOT NULL default 0 | CHECK start_time < end_time, index user/start, bổ sung index user/end khi EXPLAIN cần |

Request tạo mới mặc định blocksAssignment=true ở service. Request cũ thiếu trường cũng dùng mặc định tạo mới. PATCH thiếu trường giữ giá trị hiện tại. Bảng hiện xóa vật lý, luồng xóa tiếp tục theo ownership và version.

Free/busy dùng query theo danh sách user ids và overlap, nhóm/gộp ở service. Chọn index B-tree hiện có trước, dùng `EXPLAIN ANALYZE` trên fixture đủ lớn để đánh giá nhu cầu index bổ sung.

### 1.4 Bot và delivery

| Bảng mới | Trường nghiệp vụ chính | Ràng buộc/index |
|---|---|---|
| `chat_reminder_rules` | conversation_id, created_by, updated_by, title, body, event_url, timezone, recurrence_type, start_date, event_time, weekdays, week_count, lead_minutes, state, revision, version, client_request_id, request_hash và timestamps | FK conversation/user, unique creator/client_request_id, CHECK hình thức lặp và giới hạn tuần, index conversation/state |
| `chat_reminder_occurrences` | rule_id, revision, event_at, send_at, state, sent_at, message_id, skipped_reason và timestamps | Unique rule/revision/event_at, FK rule/message, partial index send_at với state PENDING |
| `chat_reminder_deliveries` | occurrence_id, user_id, notification_id, ws_state, push_state, attempts, next_attempt_at, last_error, delivered_at và timestamps | Unique occurrence/user, FK occurrence/user/notification, index next_attempt_at cho delivery chưa xong |

`weekdays` lưu bằng integer array hoặc bảng collection trong PostgreSQL, lựa chọn mapping cần được xác nhận bằng integration test trước migration. Phương án ưu tiên integer array `1..7` cho ISO weekday, chuẩn hóa unique và sort trong service. Rule một lần có weekdays/week_count null.

Occurrence có state PENDING/SENT/SKIPPED/CANCELLED. Rule có ACTIVE/PAUSED/COMPLETED/CANCELLED. `revision` xác định bộ occurrence sau lần sửa, `version` chống ghi đè rule đồng thời.

Sau khi tạo bảng occurrence, thêm FK `messages.bot_occurrence_id`. Occurrence được tạo trước, message tham chiếu occurrence, sau đó occurrence.message_id được cập nhật trong transaction gửi. Các constraint kiểm loại message cần kiểm thử với dữ liệu USER cũ.

Thông báo thêm type `CHAT_EVENT_REMINDER`, `refType=CONVERSATION`, refId là conversation id. Dedupe key dạng `CHAT_EVENT_REMINDER:{occurrenceId}:{userId}`, trong giới hạn cột 200 ký tự hiện có.

### 1.5 Hồ sơ, push và lời mời

| Bảng | Bổ sung | Ràng buộc/index |
|---|---|---|
| `users` | about_me varchar(500), custom_status varchar(100), status_expires_at nullable | `created_at` đã có, trả thêm trong DTO |
| `notification_preferences` mới | id, user_id, push_enabled boolean default true và timestamps | Unique user_id, thiếu row xử lý như push_enabled=true |
| `project_invites` | target_email nullable, email_delivery_state, sent_at nullable, last_error nullable, created request key tùy chọn | Email thường hóa lowercase, index project/created, unique request key theo creator |

Mã mời hiện có giữ target_email=null và tiếp tục là mã chung. Mã mời qua email gắn target_email, hết hạn mặc định 7 ngày, join kiểm email actor khớp. Khi user đã có membership, join trả role thực tế trong DB.

Gửi lại email có cooldown dự kiến 60 giây/người nhận/dự án và tối đa 10 email/giờ/người tạo. Lưu attempt ở DB để giới hạn vẫn có hiệu lực sau restart. SMTP được gọi sau commit, trạng thái FAILED cho phép thử lại với cùng invite id, không tự tạo mã mới sau mỗi lỗi mạng.

## 2. API dự kiến cho dự án và board

| Method và path | Input chính | Response/quyền |
|---|---|---|
| `GET /projects/{id}/chat-channels` | — | Danh sách GROUP active, mọi thành viên |
| `POST /projects/{id}/chat-channels` | `{name}` | Conversation DTO, ADMIN+ |
| `PATCH /conversations/{id}` | `{name, version}` | GROUP DTO, ADMIN+ trong project |
| `DELETE /conversations/{id}?version=` | Version | 204, ADMIN+, kênh bổ sung |
| `GET /projects/{id}/boards` | — | Board DTO[], mọi thành viên |
| `GET /boards/{id}` | — | Board DTO kèm projectId để mở route/deep-link, mọi thành viên |
| `POST /projects/{id}/boards` | `{name}` | Board DTO, ADMIN+ |
| `PATCH /boards/{id}` | `{name, version}` | Board DTO, ADMIN+ |
| `DELETE /boards/{id}?version=` | Version | 204, ADMIN+, board bổ sung đã rỗng |
| `GET /boards/{id}/tasks` | — | Task DTO[], mọi thành viên project |
| `POST /tasks` mở rộng | `{projectId, boardId?, ...}` | Thiếu boardId dùng board mặc định cho client cũ |
| `PATCH /tasks/{id}` mở rộng | `{boardId?, assigneeIds?, assignmentReason?, clientRequestId?, version?, ...}` | Cùng luật task, board và assignee |
| `PATCH /tasks/{id}/assignees` mở rộng | `{assigneeIds, reason?, version?, clientRequestId?}` | Task DTO, MEMBER+, receipt khi có request id |
| `POST /projects/{id}/email-invites` | `{email, clientRequestId}` | Invite DTO và delivery state, ADMIN+ |
| `POST /projects/{id}/email-invites/{inviteId}/resend` | — | Delivery state, ADMIN+ và cooldown |

`GET /projects/{id}/tasks` tiếp tục trả task của toàn project và bổ sung boardId trong DTO. Khi client gửi boardId, backend suy project từ board và kiểm khớp projectId. Assignee request có version được khuyến khích cho thao tác thêm, bắt buộc cho thao tác gỡ người sau khi đổi contract theo giai đoạn phát hành.

Receipt bắt buộc từ client mới cho thay assignee. Client cũ thiếu clientRequestId vẫn được server bảo vệ bằng version và validation, request lặp có thể nhận 409 và cần refetch. Lý do bắt buộc khi gỡ assignee là thay đổi contract có chủ đích và được thông báo cùng bản app mới.

## 3. API lịch

| Method và path | Input | Response |
|---|---|---|
| `GET /schedule/events?from=&to=` | Khoảng nửa mở | ScheduleEvent DTO[] của actor, query overlap |
| `POST /schedule/events` | Thêm `blocksAssignment?` vào body cũ | DTO có blocksAssignment/version |
| `PATCH /schedule/events/{id}` | Dữ liệu form đầy đủ hiện có, thêm blocksAssignment/version | DTO, kiểm chủ sở hữu và version |
| `DELETE /schedule/events/{id}?version=` | Version khi có | 204, kiểm chủ sở hữu |
| `POST /projects/{id}/availability` | `{userIds, from, to}` | `{checkedAt, members:[{userId,busyIntervals:[{startTime,endTime}]}]}` |
| `GET /me/deadlines?from=&to=&includeDone=` | Tối đa 93 ngày mỗi lần | Deadline DTO[] của actor theo các project còn membership |

Availability yêu cầu MEMBER+ của project. Bất kỳ target ngoài project trả `TASK_ASSIGNEE_INVALID`, từ chối toàn request. DTO chỉ chứa khoảng giờ được chia sẻ. GET lịch cá nhân vẫn yêu cầu actor là chủ sở hữu dữ liệu.

Ví dụ response availability với một thành viên.

```json
{
  "checkedAt": "2026-12-09T06:55:00Z",
  "members": [
    {
      "userId": "6fcf5fe2-ddb9-4d1f-b503-2724f2c0fabe",
      "busyIntervals": [
        {
          "startTime": "2026-12-09T07:00:00Z",
          "endTime": "2026-12-09T09:00:00Z"
        }
      ]
    }
  ]
}
```

Mobile chuyển các mốc trên thành 14h–16h theo timezone nghiệp vụ. Endpoint task tiếp tục cho lưu khi availability có kết quả bận.

## 4. API chat và bot

| Method và path | Input chính | Response/quyền |
|---|---|---|
| `GET /conversations` mở rộng | — | Toàn bộ GROUP active và DIRECT, có `canSend`, `sendBlockedReason`, muted |
| `GET /conversations/{id}` mới | — | DTO để mở deep-link, kiểm quyền đọc |
| `GET /conversations/direct-candidates` | `q?` | Đồng đội có dự án chung, loại actor và gộp theo userId |
| `POST /conversations` | `{userId}` như cũ | DIRECT, bắt buộc dự án chung |
| `PATCH /conversations/{id}/preferences` | `{muted}` | Preference actor, quyền đọc |
| `GET /conversations/{id}/messages` | `before?, beforeId?, size?` | Message DTO[], sắp tăng dần theo createdAt/id |
| `POST /conversations/{id}/uploads` | Multipart file | File DTO tạm trong conversation, quyền gửi |
| `DELETE /conversations/{id}/uploads/{fileId}` | — | 204, chủ upload và tệp chưa gắn message |
| `POST /conversations/{id}/messages` mở rộng | `{content?, attachmentIds?, replyToId?, clientMessageId}` | Message DTO, text hoặc attachment, cùng quyền gửi |
| `PUT /messages/{id}/reactions/{emojiKey}` | Key emoji từ allowlist | Reaction summary, quyền gửi |
| `DELETE /messages/{id}/reactions/{emojiKey}` | Key emoji | Reaction summary, gỡ reaction của actor |
| `GET /conversations/{id}/media` | `kind=IMAGE/FILE/LINK`, `page`, `size` | Page nội dung đã gửi, quyền đọc |
| `GET /conversations/{id}/reminders` | — | Rule DTO[], mọi thành viên đọc |
| `POST /conversations/{id}/reminders/preview` | Nội dung quy tắc | Preview occurrence, ADMIN+ |
| `POST /conversations/{id}/reminders` | Quy tắc và clientRequestId | Rule DTO + tổng occurrence, ADMIN+ |
| `PATCH /conversations/{id}/reminders/{ruleId}` | Dữ liệu quy tắc đầy đủ, version | Rule DTO revision mới, ADMIN+ |
| `PATCH /conversations/{id}/reminders/{ruleId}/state` | `{state: ACTIVE/PAUSED/CANCELLED, version}` | Rule DTO, ADMIN+ |
| `GET /conversations/{id}/reminders/{ruleId}/occurrences` | `page`, `size` | Page occurrence và kết quả gửi |

Các endpoint reminders chỉ áp dụng GROUP thuộc project active. Mọi request ruleId cần kiểm khớp conversationId trong URL. Preview và lưu dùng chung thuật toán sinh occurrence ở backend. Client truyền lại ngày/thứ/tuần, server tự tính danh sách cuối cùng.

Message pagination bổ sung `beforeId` để phân biệt các tin có cùng createdAt, dùng điều kiện `(created_at,id) < (:before,:beforeId)` và cùng thứ tự ở query/read cursor. Client cũ chỉ có before tiếp tục dùng semantics cũ, app mới dùng cả cặp mốc.

Ví dụ body tạo lịch bot lặp trong 6 tuần bắt đầu từ thứ Hai.

```json
{
  "title": "Họp tiến độ",
  "body": "Mọi người chuẩn bị phần cập nhật công việc trước giờ họp.",
  "eventUrl": "https://zoom.us/j/1234567890",
  "timezone": "Asia/Ho_Chi_Minh",
  "recurrenceType": "WEEKLY",
  "startDate": "2026-12-14",
  "eventTime": "20:00",
  "weekdays": [1, 4],
  "weekCount": 6,
  "leadMinutes": 15,
  "clientRequestId": "c39f257a-08b8-4a09-90d1-1221d6c8be55"
}
```

## 5. API hồ sơ và thông báo

| Method và path | Thay đổi |
|---|---|
| `GET /users/me` | Thêm aboutMe, customStatus, statusExpiresAt, createdAt |
| `PATCH /users/me` | Thêm aboutMe/customStatus/statusExpiresAt, phân biệt trường bị bỏ và null để xóa |
| `GET /users/{id}/profile` | Profile tối giản cho người có dự án chung hoặc thành viên DIRECT hiện có, giữ email riêng |
| `GET /users/me/notification-preferences` | `{pushEnabled}` |
| `PATCH /users/me/notification-preferences` | `{pushEnabled}`, trả preference mới |

Preference tắt push áp dụng toàn bộ device của user. Quyền OS của mỗi thiết bị được kiểm tại mobile. Tắt preference vẫn ghi notification center/unread và gửi WS cập nhật dữ liệu. Mute hội thoại chỉ tác động push MESSAGE/CHAT_EVENT_REMINDER của hội thoại đó.

App kiểm quyền OS trước khi bật push. Nếu OS đang chặn, lưu lựa chọn phù hợp với trạng thái có thể thực thi và hiện nút Mở cài đặt thiết bị. Khi app resume, đọc lại quyền OS và preference server để hiển thị trạng thái đúng. Device token tiếp tục upsert qua API hiện có và được xóa khi logout.

## 6. STOMP và cache

Giữ topic message `/topic/conversations.{id}` và queue notification `/user/queue/notifications`. Message USER/BOT_EVENT giữ trường top-level của DTO hiện tại, bổ sung trường có default.

Thêm topic `/topic/conversations.{id}.events` cho `REACTION_CHANGED`, `CONVERSATION_UPDATED` và cập nhật lịch bot. Các sự kiện mới có envelope `{eventType, conversationId, resourceId, payload, occurredAt}`. Cách chia topic tránh để parser message cũ nhận nhầm reaction thành message.

Queue mới `/user/queue/access-events` gửi thay đổi quyền/membership. Backend kiểm Principal cho mọi SUBSCRIBE và SEND, chỉ cho destination đúng pattern. Gắn outbound authorization với session/subscription conversation để chặn phát frame sau khi mất quyền, đồng thời hủy subscription hoặc đóng session liên quan sau khi giao dịch membership commit. Mọi đường đọc REST vẫn kiểm lại quyền.

STOMP gửi attachmentIds dùng cùng request validation và `ChatService.send` với REST. Bổ sung Jakarta validation ở đường STOMP, chuyển lỗi theo format queue errors. Handshake xác thực JWT và mỗi lần reconnect mobile đọc token mới nhất, phối hợp refresh single-flight với HTTP trước khi kết nối lại.

| Sự kiện/mutation | Query cần cập nhật |
|---|---|
| Thêm/sửa/xóa project, membership | projects, project detail/members, boards, channels, DIRECT candidates/permissions, availability, today, deadlines |
| Tạo/sửa task, deadline/status/assignee/board | board tasks, project tasks, task detail, today, deadlines, personal/project stats |
| Sửa lịch cá nhân | schedule range đang xem, today events, availability liên quan |
| Gửi tin/bot | messages theo conversation, conversations và phím tắt gần đây |
| Reaction | Message tương ứng, giữ phần content/attachment hiện có |
| Preference | User preference hoặc conversation preference, đồng bộ các nút ở màn khác |
| Reconnect | Refetch messages mới và conversations, đồng bộ unread từ server, khôi phục subscription được phép |

Unread chỉ tự mark-read khi route chat có focus, app foreground và user đang ở vùng tin mới nhất. Khi đang đọc tin cũ, tin mới tăng badge nút Đến cuối. Bot sender null vẫn được tính vào unread bằng điều kiện `sender_id IS NULL OR sender_id <> actorId`.

Đếm badge từ server hoặc hợp nhất theo notificationId/messageId để WS trùng/reconnect không tăng nhiều lần. Read cursor tiến đơn điệu theo createdAt/id, retry mốc cũ không làm tăng unread lại.

## 7. Mã lỗi bổ sung dự kiến

| Code | HTTP | Trường hợp |
|---|---|---|
| `DIRECT_COMMON_PROJECT_REQUIRED` | 403 | Tạo/gửi DIRECT khi thiếu dự án chung |
| `CHANNEL_NAME_EXISTS` | 409 | Trùng tên kênh active |
| `CHANNEL_DEFAULT_PROTECTED` | 409 | Xóa kênh mặc định |
| `BOARD_NOT_FOUND` | 404 | Board thiếu/đã xóa/khác project |
| `BOARD_NAME_EXISTS` | 409 | Trùng tên board active |
| `BOARD_NOT_EMPTY` | 409 | Xóa board còn task |
| `BOARD_DEFAULT_PROTECTED` | 409 | Xóa board mặc định |
| `RESOURCE_VERSION_CONFLICT` | 409 | Version board/channel/rule/profile resource cũ |
| `TASK_ASSIGNMENT_REASON_REQUIRED` | 400 | Gỡ assignee đang có và thiếu lý do |
| `IDEMPOTENCY_KEY_REUSED` | 409 | Cùng request id với body khác |
| `SCHEDULE_VERSION_CONFLICT` | 409 | Version sự kiện cá nhân cũ |
| `AVAILABILITY_RANGE_INVALID` | 400 | Khoảng availability rỗng/quá rộng |
| `MESSAGE_ATTACHMENT_INVALID` | 400 | File sai owner/scope/đã dùng |
| `REACTION_INVALID` | 400 | Emoji ngoài allowlist |
| `CHAT_REMINDER_INVALID` | 400 | Tuần/thứ/giờ/mốc gửi không hợp lệ |
| `INVITE_EMAIL_MISMATCH` | 403 | Tài khoản nhận khác target_email |
| `INVITE_SEND_RATE_LIMITED` | 429 | Quá giới hạn gửi lại email |

Các code sẵn có cho forbidden/not found tiếp tục dùng theo resource. API và mobile error mapping cập nhật cùng giai đoạn, thông báo tiếng Việt đủ để người dùng sửa hoặc tải lại.

## 8. Thứ tự migration và phát hành

Tên file dưới đây là gợi ý. Số V phải lấy số tiếp theo còn trống tại thời điểm triển khai và giữ thứ tự phụ thuộc thực tế.

| Nhóm migration | Nội dung và kiểm tra |
|---|---|
| V7 dự kiến | Tạo task_boards, backfill board mặc định và board_id, thêm channel name/default/deleted/version, thay unique index GROUP |
| V8 dự kiến | schedule blocks_assignment/version và receipt assignee, check thời gian và indexes |
| V9 dự kiến | Reaction, scope file/conversation, kiểm kê file cũ và backfill xác định được |
| V10 dự kiến | Rule/occurrence/delivery, kind/payload/nullable sender của message, constraint và dedupe |
| V11 dự kiến | Profile, preference push và target email/delivery lời mời |

Trước thay index GROUP, deploy code đọc được nhiều kênh và luôn chọn rõ default cho hành vi legacy. Khi migration và code mới được phát hành cùng artifact, phải bảo đảm instance cũ đã dừng ghi trước khi instance mới nhận traffic. Kiểm thử cả DB trống và DB seed ở V6.

Sau migrate, kiểm đếm task/message/file/member, tất cả board_id hợp lệ, direct_key giữ nguyên, các GROUP cũ là default và Flyway validate thành công. `ddl-auto=validate` kiểm entity/schema. Lưu dump DB trước đợt phát hành có migration.

Rollback ứng dụng chỉ về bản backend đã tương thích schema mở rộng. Sau khi đã phát sinh nhiều kênh, binary chỉ hỗ trợ một GROUP không còn phù hợp để rollback. Sửa tiến bằng migration tiếp theo khi có lỗi dữ liệu, dùng backup restore theo runbook khi thật sự cần phục hồi toàn bộ.
