# Schema cơ sở dữ liệu — Remote Work Management

> Nguồn sự thật: `backend/src/main/resources/db/migration/V1`–`V6` (Flyway).
> 19 bảng, PostgreSQL 16+, khoá chính **UUID**, mọi bảng có `created_at`/`updated_at`.
> ERD render trực tiếp trên GitHub; nếu cần ảnh, copy block Mermaid sang <https://mermaid.live>.

---

## 1. Đọc nhanh trong 30 giây

| Nhóm | Bảng | Việc nó làm |
|---|---|---|
| **Tài khoản** (4) | `users`, `refresh_tokens`, `password_reset_tokens`, `devices` | đăng nhập, phiên, quên mật khẩu, token FCM |
| **Dự án & quyền** (4) | `projects`, `project_members`, `project_invites`, `audit_logs` | dự án, vai trò theo dự án, link mời, nhật ký |
| **Công việc** (5) | `tasks`, `task_assignees`, `labels`, `task_labels`, `task_comments` | task/checklist, gán người, nhãn, bình luận |
| **Lịch** (1) | `schedule_events` | sự kiện cá nhân (có thể gắn task) |
| **Chat** (3) | `conversations`, `conversation_members`, `messages` | kênh GROUP/DIRECT, read receipt, tin nhắn |
| **Thông báo & file** (2) | `notifications`, `files` | trung tâm thông báo, metadata file đính kèm |

**3 chuỗi chính**

```
USERS ──< PROJECTS ──< PROJECT_MEMBERS >── USERS          (ai thuộc dự án nào, vai trò gì)
PROJECTS ──< TASKS ──< TASK_ASSIGNEES >── USERS
                     ├──< TASK_LABELS >── LABELS
                     ├──< TASK_COMMENTS
                     └──< FILES
PROJECTS ──< CONVERSATIONS ──< MESSAGES >── USERS
                             └──< CONVERSATION_MEMBERS >── USERS
```

---

## 2. ERD đầy đủ (19 bảng)

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : "có phiên"
    USERS ||--o{ PASSWORD_RESET_TOKENS : "đặt lại mật khẩu"
    USERS ||--o{ DEVICES : "đăng ký thiết bị"

    USERS ||--o{ PROJECTS : "sở hữu"
    USERS ||--o{ PROJECT_MEMBERS : "tham gia"
    PROJECTS ||--o{ PROJECT_MEMBERS : "có thành viên"
    USERS ||--o{ PROJECT_INVITES : "tạo link"
    PROJECTS ||--o{ PROJECT_INVITES : "phát hành"
    USERS ||--o{ AUDIT_LOGS : "thực hiện"
    PROJECTS ||--o{ AUDIT_LOGS : "ghi nhận"

    PROJECTS ||--o{ TASKS : "chứa"
    TASKS ||--o{ TASKS : "subtask"
    USERS ||--o{ TASKS : "tạo"
    TASKS ||--o{ TASK_ASSIGNEES : "gán"
    USERS ||--o{ TASK_ASSIGNEES : "được gán"
    PROJECTS ||--o{ LABELS : "có nhãn"
    TASKS ||--o{ TASK_LABELS : "gắn"
    LABELS ||--o{ TASK_LABELS : "được gắn"
    TASKS ||--o{ TASK_COMMENTS : "có bình luận"
    USERS ||--o{ TASK_COMMENTS : "viết"

    USERS ||--o{ SCHEDULE_EVENTS : "tạo"
    TASKS ||--o{ SCHEDULE_EVENTS : "liên kết"

    PROJECTS ||--o{ CONVERSATIONS : "kênh GROUP"
    CONVERSATIONS ||--o{ CONVERSATION_MEMBERS : "có"
    USERS ||--o{ CONVERSATION_MEMBERS : "tham gia"
    CONVERSATIONS ||--o{ MESSAGES : "chứa"
    USERS ||--o{ MESSAGES : "gửi"

    USERS ||--o{ NOTIFICATIONS : "nhận"
    USERS ||--o{ FILES : "upload"
    PROJECTS ||--o{ FILES : "chứa"
    TASKS ||--o{ FILES : "đính kèm"
    MESSAGES ||--o{ FILES : "đính kèm"

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar avatar_url
        varchar status
        timestamptz created_at
        timestamptz updated_at
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        varchar device_id
        timestamptz expires_at
        boolean revoked
    }
    PASSWORD_RESET_TOKENS {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
    }
    DEVICES {
        uuid id PK
        uuid user_id FK
        varchar fcm_token UK
        varchar platform
        timestamptz last_active_at
    }
    PROJECTS {
        uuid id PK
        uuid owner_id FK
        varchar name
        varchar description
        timestamptz deleted_at
    }
    PROJECT_MEMBERS {
        uuid id PK
        uuid project_id FK
        uuid user_id FK
        varchar role
        timestamptz joined_at
    }
    PROJECT_INVITES {
        uuid id PK
        uuid project_id FK
        uuid created_by FK
        varchar code UK
        timestamptz expires_at
        boolean revoked
    }
    AUDIT_LOGS {
        uuid id PK
        uuid actor_id FK
        uuid project_id FK
        varchar action
        varchar entity_type
        uuid entity_id
        varchar metadata
    }
    TASKS {
        uuid id PK
        uuid project_id FK
        uuid parent_task_id FK
        uuid created_by FK
        varchar title
        varchar status
        varchar priority
        timestamptz start_date
        timestamptz deadline
        double position
        timestamptz completed_at
        bigint version
        timestamptz deleted_at
    }
    TASK_ASSIGNEES {
        uuid id PK
        uuid task_id FK
        uuid user_id FK
    }
    LABELS {
        uuid id PK
        uuid project_id FK
        varchar name
        varchar color
    }
    TASK_LABELS {
        uuid id PK
        uuid task_id FK
        uuid label_id FK
    }
    TASK_COMMENTS {
        uuid id PK
        uuid task_id FK
        uuid user_id FK
        varchar content
        timestamptz deleted_at
    }
    SCHEDULE_EVENTS {
        uuid id PK
        uuid user_id FK
        uuid task_id FK
        varchar title
        timestamptz start_time
        timestamptz end_time
    }
    CONVERSATIONS {
        uuid id PK
        uuid project_id FK
        varchar type
        varchar direct_key UK
    }
    CONVERSATION_MEMBERS {
        uuid id PK
        uuid conversation_id FK
        uuid user_id FK
        uuid last_read_message_id
    }
    MESSAGES {
        uuid id PK
        uuid conversation_id FK
        uuid sender_id FK
        varchar content
        uuid reply_to_id
        uuid client_message_id
        timestamptz deleted_at
    }
    NOTIFICATIONS {
        uuid id PK
        uuid user_id FK
        varchar type
        varchar title
        varchar body
        varchar ref_type
        uuid ref_id
        varchar dedupe_key UK
        timestamptz read_at
    }
    FILES {
        uuid id PK
        uuid owner_id FK
        uuid project_id FK
        uuid task_id FK
        uuid message_id FK
        varchar name
        varchar mime_type
        bigint size
        varchar storage_key
    }
```

---

## 3. Catalog từng bảng

Ký hiệu: `PK` khoá chính, `FK` khoá ngoại, `UK` unique, `?` nullable.

### 3.1 Tài khoản & xác thực

#### `users`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | Hibernate sinh |
| `email` | VARCHAR(255) | NOT NULL, UK | luôn lowercase |
| `password_hash` | VARCHAR(255) | NOT NULL | BCrypt cost 10 |
| `full_name` | VARCHAR(100) | NOT NULL | |
| `avatar_url` | VARCHAR(500) | ? | `/api/v1/files/{id}` |
| `status` | VARCHAR(20) | NOT NULL, default `ACTIVE` | `ACTIVE` / `LOCKED` |
| `created_at`, `updated_at` | TIMESTAMPTZ | NOT NULL | |

#### `refresh_tokens`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `user_id` | UUID | FK → `users.id` | |
| `token_hash` | VARCHAR(64) | NOT NULL, UK | SHA-256 của refresh token (không lưu raw) |
| `device_id` | VARCHAR(100) | ? | |
| `expires_at` | TIMESTAMPTZ | NOT NULL | 30 ngày |
| `revoked` | BOOLEAN | NOT NULL, default false | rotate/logout |
| timestamps | | | |

#### `password_reset_tokens`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `user_id` | UUID | FK → `users.id` | |
| `token_hash` | VARCHAR(64) | NOT NULL, UK | dùng 1 lần |
| `expires_at` | TIMESTAMPTZ | NOT NULL | 30 phút |
| `used_at` | TIMESTAMPTZ | ? | null = chưa dùng |
| timestamps | | | |

#### `devices`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `user_id` | UUID | FK → `users.id` | |
| `fcm_token` | VARCHAR(500) | NOT NULL, UK | token hỏng → xoá |
| `platform` | VARCHAR(20) | NOT NULL | `ANDROID`, `IOS`... |
| `last_active_at` | TIMESTAMPTZ | ? | |
| timestamps | | | |

### 3.2 Dự án, thành viên, quyền, audit

#### `projects`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `name` | VARCHAR(100) | NOT NULL | |
| `description` | VARCHAR(1000) | ? | |
| `owner_id` | UUID | FK → `users.id` | người tạo |
| `deleted_at` | TIMESTAMPTZ | ? | **soft delete** |
| timestamps | | | |

#### `project_members` — bảng RBAC
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `project_id` | UUID | FK → `projects.id` | |
| `user_id` | UUID | FK → `users.id` | |
| `role` | VARCHAR(20) | NOT NULL | `OWNER` / `ADMIN` / `MEMBER` / `VIEWER` |
| `joined_at` | TIMESTAMPTZ | NOT NULL, default now() | |
| timestamps | | | |
| | | **UK(project_id, user_id)** | 1 người 1 vai trò/dự án |

#### `project_invites`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `project_id` | UUID | FK → `projects.id` | |
| `code` | VARCHAR(12) | NOT NULL, UK | `[A-Z0-9]{12}` |
| `created_by` | UUID | FK → `users.id` | |
| `expires_at` | TIMESTAMPTZ | ? | null = không hết hạn |
| `revoked` | BOOLEAN | NOT NULL, default false | |
| timestamps | | | |

#### `audit_logs`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `actor_id` | UUID | FK → `users.id`, ? | null nếu hệ thống |
| `project_id` | UUID | FK → `projects.id`, ? | null nếu hành động cấp tài khoản |
| `action` | VARCHAR(50) | NOT NULL | enum `AuditAction` |
| `entity_type` | VARCHAR(50) | NOT NULL | `PROJECT`, `TASK`, `MEMBER`, `INVITE`, `COMMENT`, `USER` |
| `entity_id` | UUID | ? | **polymorphic**, không FK |
| `metadata` | VARCHAR(2000) | ? | chuỗi ngắn (`role=ADMIN`...) |
| timestamps | | | |

### 3.3 Task, checklist, nhãn, bình luận

#### `tasks`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `project_id` | UUID | FK → `projects.id` | |
| `parent_task_id` | UUID | FK → `tasks.id`, ? | subtask/checklist (1 cấp) |
| `title` | VARCHAR(200) | NOT NULL | |
| `description` | VARCHAR(5000) | ? | |
| `status` | VARCHAR(20) | NOT NULL | `TODO` / `DOING` / `REVIEW` / `DONE` |
| `priority` | VARCHAR(20) | NOT NULL | `LOW` / `MEDIUM` / `HIGH` / `URGENT` |
| `start_date` | TIMESTAMPTZ | ? | timeline |
| `deadline` | TIMESTAMPTZ | ? | nhắc deadline |
| `position` | DOUBLE PRECISION | NOT NULL, default 0 | Kanban kéo thả |
| `created_by` | UUID | FK → `users.id` | |
| `completed_at` | TIMESTAMPTZ | ? | set khi DONE |
| `version` | BIGINT | NOT NULL, default 0 | optimistic locking |
| `deleted_at` | TIMESTAMPTZ | ? | **soft delete** (kèm subtask) |
| timestamps | | | |

#### `task_assignees`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `task_id` | UUID | FK → `tasks.id` | |
| `user_id` | UUID | FK → `users.id` | |
| timestamps | | | |
| | | **UK(task_id, user_id)** | |

#### `labels`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `project_id` | UUID | FK → `projects.id` | nhãn theo dự án |
| `name` | VARCHAR(50) | NOT NULL | |
| `color` | VARCHAR(20) | NOT NULL | hex/tên màu |
| timestamps | | | |
| | | **UK(project_id, name)** | không trùng tên trong dự án |

#### `task_labels`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `task_id` | UUID | FK → `tasks.id` | |
| `label_id` | UUID | FK → `labels.id` | |
| timestamps | | | |
| | | **UK(task_id, label_id)** | |

#### `task_comments`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `task_id` | UUID | FK → `tasks.id` | |
| `user_id` | UUID | FK → `users.id` | tác giả |
| `content` | VARCHAR(2000) | NOT NULL | |
| `deleted_at` | TIMESTAMPTZ | ? | **soft delete** |
| timestamps | | | |

### 3.4 Lịch cá nhân

#### `schedule_events`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `user_id` | UUID | FK → `users.id` | chủ sự kiện |
| `title` | VARCHAR(200) | NOT NULL | |
| `description` | VARCHAR(2000) | ? | |
| `start_time` | TIMESTAMPTZ | NOT NULL | |
| `end_time` | TIMESTAMPTZ | NOT NULL | phải > start |
| `task_id` | UUID | FK → `tasks.id`, ? | hiển thị deadline |
| timestamps | | | |

### 3.5 Chat

#### `conversations`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `project_id` | UUID | FK → `projects.id`, ? | null với DIRECT |
| `type` | VARCHAR(10) | NOT NULL | `GROUP` / `DIRECT` |
| `direct_key` | VARCHAR(80) | ?, UK | `minUserId_maxUserId` cho DIRECT |
| timestamps | | | |
| | | **UNIQUE(project_id) WHERE type='GROUP'** | 1 kênh GROUP/dự án |

#### `conversation_members`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `conversation_id` | UUID | FK → `conversations.id` | |
| `user_id` | UUID | FK → `users.id` | |
| `last_read_message_id` | UUID | ? | **không FK** (tránh vòng; service validate) |
| timestamps | | | |
| | | **UK(conversation_id, user_id)** | |

> GROUP: thành viên suy ra từ `project_members`; bảng này chủ yếu lưu read receipt.
> DIRECT: bảng này là nguồn thành viên thật.

#### `messages`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `conversation_id` | UUID | FK → `conversations.id` | |
| `sender_id` | UUID | FK → `users.id` | |
| `content` | VARCHAR(4000) | NOT NULL | |
| `reply_to_id` | UUID | ? | **không FK**; service kiểm cùng hội thoại |
| `client_message_id` | UUID | ? | idempotent khi retry |
| `deleted_at` | TIMESTAMPTZ | ? | **soft delete** |
| timestamps | | | |
| | | **UK(conversation_id, client_message_id)** | nhiều NULL vẫn hợp lệ |

### 3.6 Thông báo & file

#### `notifications`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `user_id` | UUID | FK → `users.id` | người nhận |
| `type` | VARCHAR(30) | NOT NULL | `TASK_ASSIGNED`, `MENTION`, `REMIND_1D`, `REMIND_1H`, `OVERDUE`, `MESSAGE` |
| `title` | VARCHAR(200) | NOT NULL | |
| `body` | VARCHAR(1000) | NOT NULL | |
| `ref_type` | VARCHAR(30) | ? | `TASK` / `CONVERSATION` |
| `ref_id` | UUID | ? | **polymorphic**, không FK |
| `dedupe_key` | VARCHAR(200) | ? | chống trùng nhắc |
| `read_at` | TIMESTAMPTZ | ? | null = chưa đọc |
| timestamps | | | |
| | | **UNIQUE(dedupe_key) WHERE dedupe_key IS NOT NULL** | |

#### `files`
| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID | PK | |
| `owner_id` | UUID | FK → `users.id` | người upload |
| `project_id` | UUID | FK → `projects.id`, ? | null với avatar |
| `task_id` | UUID | FK → `tasks.id`, ? | attachment task |
| `message_id` | UUID | FK → `messages.id`, ? | attachment chat |
| `name` | VARCHAR(255) | NOT NULL | tên gốc |
| `mime_type` | VARCHAR(100) | NOT NULL | whitelist ở service |
| `size` | BIGINT | NOT NULL | byte |
| `storage_key` | VARCHAR(500) | NOT NULL | `{uuid}.{ext}` trên Supabase/đĩa |
| timestamps | | | |

> Một file có thể là avatar (`task_id`/`message_id` null), file dự án, file task hoặc file chat.
> Không có CHECK ràng buộc "đúng một trong hai" — service kiểm theo endpoint.

---

## 4. Index & unique (đúng như migration)

| Bảng | Index / unique |
|---|---|
| `users` | PK; UNIQUE(`email`) |
| `refresh_tokens` | PK; UNIQUE(`token_hash`); INDEX(`user_id`) |
| `password_reset_tokens` | PK; UNIQUE(`token_hash`); INDEX(`user_id`) |
| `devices` | PK; UNIQUE(`fcm_token`); INDEX(`user_id`) |
| `projects` | PK |
| `project_members` | PK; UNIQUE(`project_id`,`user_id`); INDEX(`user_id`) |
| `project_invites` | PK; UNIQUE(`code`); INDEX(`project_id`) |
| `audit_logs` | PK; INDEX(`project_id`,`created_at`) |
| `tasks` | PK; INDEX(`project_id`); INDEX(`deadline`); INDEX(`status`); INDEX(`parent_task_id`); INDEX(`project_id`,`status`,`position`) |
| `task_assignees` | PK; UNIQUE(`task_id`,`user_id`); INDEX(`user_id`) |
| `labels` | PK; UNIQUE(`project_id`,`name`) |
| `task_labels` | PK; UNIQUE(`task_id`,`label_id`); INDEX(`label_id`) |
| `task_comments` | PK; INDEX(`task_id`,`created_at`) |
| `schedule_events` | PK; INDEX(`user_id`,`start_time`) |
| `conversations` | PK; UNIQUE(`direct_key`); UNIQUE(`project_id`) WHERE `type='GROUP'`; INDEX(`project_id`) |
| `conversation_members` | PK; UNIQUE(`conversation_id`,`user_id`); INDEX(`user_id`) |
| `messages` | PK; UNIQUE(`conversation_id`,`client_message_id`); INDEX(`conversation_id`,`created_at`) |
| `notifications` | PK; UNIQUE(`dedupe_key`) WHERE NOT NULL; INDEX(`user_id`,`read_at`); INDEX(`user_id`,`created_at`) |
| `files` | PK; INDEX(`task_id`); INDEX(`message_id`); INDEX(`owner_id`) |

---

## 5. Enum & giá trị cố định

| Cột | Giá trị |
|---|---|
| `users.status` | `ACTIVE`, `LOCKED` |
| `project_members.role` | `OWNER`, `ADMIN`, `MEMBER`, `VIEWER` |
| `tasks.status` | `TODO`, `DOING`, `REVIEW`, `DONE` |
| `tasks.priority` | `LOW`, `MEDIUM`, `HIGH`, `URGENT` |
| `conversations.type` | `GROUP`, `DIRECT` |
| `notifications.type` | `TASK_ASSIGNED`, `MENTION`, `REMIND_1D`, `REMIND_1H`, `OVERDUE`, `MESSAGE` |
| `audit_logs.action` | `PROJECT_CREATED/UPDATED/DELETED`, `MEMBER_JOINED/REMOVED`, `ROLE_CHANGED`, `INVITE_CREATED/REVOKED`, `TASK_CREATED/UPDATED/DELETED`, `TASK_ASSIGNED`, `TASK_STATUS_CHANGED`, `COMMENT_CREATED`, `USER_PASSWORD_CHANGED` |

---

## 6. Quy ước & luật xoá

1. **UUID PK**: Hibernate `@PrePersist` sinh; client có thể gửi idempotency key cho chat (không phải PK).
2. **`created_at` / `updated_at`**: mọi bảng, NOT NULL. `updated_at` do Hibernate `@UpdateTimestamp`.
3. **Soft delete**: chỉ `projects`, `tasks`, `task_comments`, `messages` có `deleted_at`.
   Mọi query phải lọc `deleted_at IS NULL`; xoá project không xoá dữ liệu con.
4. **Không có `ON DELETE CASCADE`**: PostgreSQL mặc định chặn xoá cha nếu còn con.
   App không hard-delete `users/projects/tasks`; file/device/token thì xoá cứng có kiểm soát.
5. **Polymorphic refs không FK**: `audit_logs.entity_id`, `notifications.ref_id`,
   `messages.reply_to_id`, `conversation_members.last_read_message_id` — service kiểm tra.
6. **Role theo dự án**: không lưu role trong JWT; đọc `project_members` mỗi request.
7. **1 kênh GROUP/dự án**: partial unique index; tạo lazy lần đầu.
8. **Chat idempotent**: unique `(conversation_id, client_message_id)`; retry trả tin cũ.
9. **Nhắc deadline không trùng**: partial unique `dedupe_key`; `OVERDUE` có thêm ngày.

---

## 7. Query mẫu hay dùng

```sql
-- 1) Kiểm tra quyền theo dự án (RBAC)
select role from project_members where project_id = :projectId and user_id = :userId;

-- 2) Kanban: task gốc của dự án, theo cột + vị trí
select * from tasks
where project_id = :projectId and parent_task_id is null and deleted_at is null
order by status, position, created_at;

-- 3) "Hôm nay" của tôi: task được gán, chưa xong, quá hạn
select t.* from tasks t
join task_assignees ta on ta.task_id = t.id
where ta.user_id = :userId and t.deleted_at is null and t.status <> 'DONE'
  and t.deadline < :startOfToday
order by t.deadline;

-- 4) Số thông báo chưa đọc
select count(*) from notifications where user_id = :userId and read_at is null;

-- 5) Unread chat: tin của người khác sau mốc đọc cuối
select count(*) from messages m
where m.conversation_id = :conversationId
  and m.sender_id <> :userId
  and m.deleted_at is null
  and m.created_at > coalesce(
      (select created_at from messages where id = :lastReadMessageId),
      '-infinity'::timestamptz);

-- 6) Dashboard dự án
select status, count(*) from tasks
where project_id = :projectId and deleted_at is null
group by status;

-- 7) Kiểm tra kênh GROUP của dự án
select * from conversations where project_id = :projectId and type = 'GROUP';
```

---

## 8. Xem schema trực tiếp trên DB local

```bash
psql -h localhost -U remoteapp -d remoteapp

\dt                 -- danh sách bảng
\d+ tasks           -- cột, index, FK của tasks
\di                 -- tất cả index
\d+ project_members

# dump chỉ schema (không dữ liệu)
pg_dump -h localhost -U remoteapp -d remoteapp --schema-only > /tmp/schema.sql
```

Hoặc xem migration gốc: `backend/src/main/resources/db/migration/V1`–`V6` (nguồn sự thật).


## Bổ sung V7 ngày 09/12/2026

`V7__project_channels_and_task_boards.sql` tạo `task_boards` với id/project_id/name/position/is_default/version/deleted_at và timestamps. Unique `(id,project_id)` làm đích composite FK, unique default active theo project và unique `(project_id,lower(name))` active. Tất cả project có bảng mặc định “Công việc chung”.

`tasks.board_id` NOT NULL được backfill qua project, composite FK `(board_id,project_id)` trỏ `task_boards`, có index `(board_id,status,position)`. Task cha/con cũ có cùng bảng mặc định.

`conversations` bổ sung name varchar(80), is_default boolean, version bigint và deleted_at. GROUP cũ đặt name “chung” và is_default=true. Unique một GROUP/project được thay bằng unique default active và unique tên GROUP active theo project. Constraint GROUP yêu cầu project và name. DIRECT giữ direct_key và id cũ.

Integration test `ProjectChannelMigrationTest` nâng DB từ V6 với task cha/con, hội thoại/tin nhắn và read cursor trước khi kiểm tra dữ liệu sau migration.


## Bổ sung V8–V9 ngày 09/12/2026

V8 thêm `schedule_events.blocks_assignment boolean NOT NULL default false`, `version bigint NOT NULL default 0`, CHECK start_time < end_time và partial index `(user_id,start_time,end_time)` với blocks_assignment=true. Lịch mới được service mặc định bật báo bận, các hàng cũ giữ false.

V9 tạo `task_assignment_mutations` gồm UUID id/task_id/actor_id/client_request_id, request_hash varchar(64), previous_assignee_ids JSONB, target_assignee_ids JSONB, reason varchar(1000), response_snapshot JSONB và timestamps. Unique `(task_id,actor_id,client_request_id)`. Các FK trỏ tasks/users. Store JDBC thuộc module task, ghi cùng transaction với task và audit. Snapshot giữ kết quả cho retry, dữ liệu cũ/mới hỗ trợ truy nguyên thao tác giao việc.

## Migration V10 — tệp chat, reaction và preference

- conversation_members.muted BOOLEAN NOT NULL DEFAULT false.
- messages.kind VARCHAR(20) NOT NULL DEFAULT USER; cursor index conversation_id/created_at DESC/id DESC cho message chưa xóa.
- files.conversation_id UUID FK conversations, public_avatar BOOLEAN DEFAULT false NOT NULL; file cũ gắn message được backfill scope, avatar cũ được đánh dấu công khai với user đăng nhập. Index conversation_id/created_at cho media.
- message_reactions: id UUID PK, message_id FK messages, user_id FK users, emoji_key VARCHAR(20), created_at; unique(message_id,user_id,emoji_key). Tập key được kiểm ở service.

## V11 — lịch bot, occurrence và delivery

- chat_reminder_rules: BaseEntity UUID/timestamps, conversation_id FK conversations, project_id FK projects, created_by/updated_by FK users, spec JSONB, state VARCHAR(16), revision INTEGER, version BIGINT, client_request_id UUID, request_hash VARCHAR(64). Unique(conversation_id,created_by,client_request_id); index conversation/created_at.
- chat_reminder_occurrences: rule_id FK rules, conversation_id FK conversations, revision, event_at/send_at TIMESTAMPTZ, timezone VARCHAR(80), utc_offset VARCHAR(10), ambiguous_time BOOLEAN, state VARCHAR(16), message_id FK messages, sent_at, reason VARCHAR(200), BaseEntity. Unique(rule_id,revision,event_at), partial index send_at/id cho PENDING, index rule/event_at.
- messages: sender_id nullable; bot_occurrence_id UUID unique FK occurrences; bot_event JSONB. CHECK USER phải có sender và không có payload bot; BOT_EVENT phải không có sender và có occurrence/payload. Dữ liệu USER cũ giữ nguyên.
- chat_reminder_deliveries: occurrence_id/user_id/notification_id là FK; unique occurrence/user. state/ws_state/push_state VARCHAR(16), attempts INTEGER, next_attempt_at/lease_until TIMESTAMPTZ, lease_token UUID, last_error VARCHAR(200), BaseEntity. Partial index cho PENDING/RETRY/PROCESSING. Token lease bảo vệ write sau network khỏi worker cũ.

Rule/occurrence/delivery là entity trong module chat/reminder. Lưu DB dùng PostgreSQL transaction, không thêm Redis/queue. Không sửa V1–V10 đã commit.


## Flyway V12 — Hồ sơ và lựa chọn push

`users`: thêm `about_me varchar(500) NULL`, `custom_status varchar(100) NULL`, `status_expires_at timestamptz NULL`.

`notification_preferences`: `id uuid PK`, `user_id uuid NOT NULL UNIQUE FK users(id)`, `push_enabled boolean NOT NULL DEFAULT true`, `created_at/updated_at timestamptz NOT NULL DEFAULT now()`. Thiếu row được đọc là bật; upsert theo user_id, không tạo hai preference khi hai thiết bị cập nhật đồng thời. Không đổi FCM device schema.


## Flyway V13 — Email invite có người nhận và outbox

`project_invites.target_email varchar(255) NULL`: null là mã chung cũ, có giá trị là email chuẩn hóa lowercase của người nhận.

`project_invite_emails`: `id uuid PK`, `invite_id uuid NOT NULL FK project_invites`, `project_id uuid NOT NULL FK projects`, `actor_id uuid NOT NULL FK users`, `target_email varchar(255) NOT NULL`, `client_request_id uuid NOT NULL`, `request_hash varchar(64) NOT NULL`, `state varchar(16) NOT NULL DEFAULT PENDING CHECK PENDING/SENDING/SENT/FAILED/CANCELLED`, `lease_token uuid NULL`, `lease_until/sent_at timestamptz NULL`, `last_error varchar(200) NULL`, `created_at/updated_at timestamptz NOT NULL DEFAULT now()`.

Unique `(actor_id,client_request_id)`; indexes `(actor_id,created_at)` cho quota; `(project_id,target_email,created_at DESC)` cho cooldown; `(invite_id,created_at DESC,id DESC)` cho delivery mới nhất; partial `(state,created_at)` với PENDING/SENDING cho worker. Invite + email request + audit commit cùng nhau. Không sửa migration cũ.


## Flyway V14 — Avatar mặc định và ảnh nền dự án

- `users.avatar_key varchar(40) NOT NULL DEFAULT 'user-1'`; dữ liệu cũ backfill `user-N` theo `md5(id)` (pool `user-1`…`user-8`).
- `projects.avatar_key varchar(40) NOT NULL DEFAULT 'project-1'`, `projects.cover_key varchar(40) NOT NULL DEFAULT 'cover-1'`; dữ liệu cũ backfill `project-N`/`cover-N` theo `md5(id)` (pool `project-1`…`project-8`, `cover-1`…`cover-6`).
- Đăng ký tài khoản và tạo dự án chọn key ngẫu nhiên trong pool; `PATCH /projects/{id}` chỉ đổi `cover_key` khi client gửi key hợp lệ. Không sửa V1–V13.


## Flyway V15 — URL ảnh upload cho dự án

`projects.avatar_url varchar(500) NULL`, `projects.cover_url varchar(500) NULL`. Null nghĩa là dùng key pool; có URL nghĩa là dùng ảnh upload (ưu tiên hơn key). File ảnh vẫn lưu qua `files`/`StorageService`, gắn `project_id` để kiểm quyền thành viên. Không sửa V1–V14.


## Flyway V16 — snapshot mention trên message

`messages.mentions JSONB NULL`: snapshot `{everyone, users:[{id,name}], tasks:[{id,title,status}]}` tại thời điểm gửi. Null với tin cũ và tin bot. Không sửa V1–V15.


## Flyway V17 — ảnh nền hồ sơ cá nhân

`users.cover_key VARCHAR(40) NOT NULL DEFAULT 'profile-1'`; dữ liệu cũ backfill `profile-N` theo `md5(id)` (pool `profile-1`…`profile-4`). Đăng ký tài khoản chọn key ngẫu nhiên; `PATCH /users/me` chỉ nhận key hợp lệ trong pool. Không sửa V1–V16.

## Flyway V18 — trợ lý AI

`projects.ai_prompt VARCHAR(4000) NULL`: prompt riêng của dự án (OWNER/ADMIN sửa). Null = không có.

`ai_chat_jobs`: `id uuid PK`, `conversation_id uuid NOT NULL FK conversations(id)`, `project_id uuid NOT NULL FK projects(id)`, `actor_id uuid NOT NULL FK users(id)`, `user_message_id uuid NOT NULL UNIQUE FK messages(id)`, `question text NOT NULL`, `state varchar(16) NOT NULL DEFAULT 'PENDING'` (PENDING/PROCESSING/SENT/FAILED), `attempts integer NOT NULL DEFAULT 0`, `last_error varchar(500) NULL`, `next_attempt_at timestamptz NOT NULL DEFAULT now()`, `created_at/updated_at timestamptz NOT NULL DEFAULT now()`. Index `(state, next_attempt_at)`.

`messages.ai JSONB NULL`, `messages.ai_job_id UUID UNIQUE NULL FK ai_chat_jobs(id)`. Check `ck_message_sender_kind` mở thêm:

```sql
(kind='AI' AND sender_id IS NULL AND bot_occurrence_id IS NULL AND bot_event IS NULL
 AND ai IS NOT NULL AND ai_job_id IS NOT NULL)
```

Tin AI luôn có `ai_job_id` để chống tạo trùng khi worker retry. Không sửa V1–V17.
