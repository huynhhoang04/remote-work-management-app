# Dự án, bảng công việc và chat

## 1. Mô hình nghiệp vụ

```text
Dự án
├─ Thành viên và 4 vai trò dự án
├─ Nhiều kênh chat, mỗi kênh là một conversation GROUP
└─ Nhiều bảng công việc, mỗi bảng chứa các task của dự án

Người dùng
└─ Nhiều hội thoại DIRECT, mỗi hội thoại gồm đúng hai người
```

Kênh chat dự án nhận membership từ dự án. Mỗi task thuộc đúng một bảng và một dự án. Chat DIRECT được nhận diện bởi cặp user đã sắp thứ tự, độc lập với một project cụ thể, điều kiện gửi được kiểm tra theo các dự án chung hiện tại.

## 2. Quyền thao tác

| Thao tác | OWNER | ADMIN | MEMBER | VIEWER |
|---|---|---|---|---|
| Xem dự án, bảng, task, kênh chat | Có | Có | Có | Có |
| Tạo/sửa tên kênh chat và bảng công việc | Có | Có | — | — |
| Xóa kênh bổ sung | Có | Có | — | — |
| Xóa bảng bổ sung đã rỗng | Có | Có | — | — |
| Tạo/sửa task, gán/chuyển người, comment/file | Có | Có | Có | — |
| Gửi/reply/reaction trong kênh dự án | Có | Có | Có | — |
| Cấu hình bot theo lịch trong kênh dự án | Có | Có | — | — |
| Gửi mã mời/email | Có | Có | — | — |
| Sửa dự án | Có | Có | — | — |
| Xóa dự án, xem nhật ký | Có | — | — | — |

`ProjectPermissionService.requireMember/requireRole` là cổng kiểm quyền cho resource thuộc dự án. Role đọc từ DB mỗi request. DIRECT kiểm membership hội thoại và dự án chung bằng public service của module project. VIEWER vẫn có thể dùng DIRECT với người có dự án chung vì vai trò VIEWER điều chỉnh thao tác trong dự án.

## 3. Kênh chat dự án

### 3.1 Vòng đời

- Dự án có kênh mặc định “chung”, nhận conversation GROUP đang tồn tại sau migration. Dự án chưa từng có chat được tạo kênh mặc định lazy khi truy cập qua chat service.
- OWNER/ADMIN tạo thêm kênh với tên 1–80 ký tự sau trim, unique không phân biệt hoa/thường trong các kênh còn hoạt động của dự án. Tên được hiển thị như văn bản tiếng Việt.
- Đổi tên giữ nguyên conversation id, lịch sử, file, read receipt và lịch bot.
- Xóa kênh bổ sung là soft delete, có xác nhận. Kênh bị ẩn, khóa đọc/gửi/tải file và các lịch bot tương lai bị hủy. Tin cũ được giữ phục vụ tính toàn vẹn DB.
- Kênh mặc định tiếp tục tồn tại cùng dự án. Nếu cần xóa toàn bộ dữ liệu nhóm, dùng vòng đời xóa dự án hiện có.

### 3.2 Membership và nội dung liên quan

Thêm user vào dự án làm user có quyền truy cập các kênh theo role. Bảng `conversation_members` của GROUP chỉ lưu read cursor và mute preference. Mỗi lần đọc/gửi/list media đều kiểm quyền dự án hiện tại.

Thành viên mới thấy lịch sử kênh dự án. Thành viên bị gỡ mất quyền từ thời điểm thay đổi được commit, kể cả subscription STOMP đang mở. Phần thu hồi realtime được triển khai cùng thay đổi nhiều kênh.

Cài đặt kênh có các tab Thành viên, Ảnh, Liên kết và Tệp. Thành viên lấy từ API dự án. Media/file được phân trang theo message attachment. Liên kết trích từ nội dung tin để hiển thị bằng parser URL giới hạn `http/https`, kiểm quyền hội thoại trước khi trả kết quả.

## 4. Bảng công việc

### 4.1 Bảng và task

- Thêm entity `TaskBoard` trong module task, gồm project, tên, thứ tự, cờ mặc định và soft delete.
- Tạo bảng “Công việc chung” cho mỗi dự án đang có trong migration. Mọi task cũ, gồm checklist con, được backfill vào bảng đó.
- Dự án tạo sau migration có bảng mặc định lazy qua task service. Unique index chặn tạo trùng khi hai request đầu tới đồng thời.
- Tên bảng 1–100 ký tự, unique không phân biệt hoa/thường trong một project đang hoạt động. OWNER/ADMIN tạo và đổi tên.
- Xóa bảng bổ sung cần bảng rỗng task chưa soft delete, có xác nhận. Người dùng chuyển task sang bảng khác trước khi xóa.
- Chuyển task giữa bảng chỉ được thực hiện trong cùng project, mang theo assignee, nhãn, checklist, comment và file. Checklist con theo cùng bảng của task cha.

### 4.2 Trạng thái và bộ lọc

| Giá trị backend | Nhãn UI | Ý nghĩa |
|---|---|---|
| `TODO` | Cần làm | Chờ bắt đầu |
| `DOING` | Đang làm | Đang thực hiện |
| `REVIEW` | Chờ nghiệm thu | Đã gửi để kiểm tra |
| `DONE` | Đã nghiệm thu | Hoàn tất, có `completedAt` |

Task có thể có danh sách assignee rỗng. Việc gán người và trạng thái là hai thuộc tính độc lập. Bộ lọc Việc của tôi chọn các task có actor trong `assigneeIds`. Cả nhóm lấy toàn bộ task trong board mà actor được đọc.

Tìm kiếm, lọc priority/nhãn/người và thứ tự tiếp tục xử lý phía client với dữ liệu theo board. API dự án cũ vẫn trả được các task qua mọi bảng để các client cũ, thống kê và luồng chọn task liên kết hoạt động.

### 4.3 Tạo và chuyển assignee

Tạo task dùng member picker nhiều lựa chọn, mọi người được gán phải là thành viên của project. Khi sửa/chuyển, client gửi danh sách đầy đủ và version hiện tại. Nút Chuyển trên card mở cùng component picker với các assignee đang được chọn sẵn.

Lý do bắt buộc 1–1000 ký tự sau trim khi thao tác gỡ ít nhất một assignee hiện tại, gồm thay A bằng B và bỏ gán hết. Thêm người lần đầu hoặc chỉ thêm đồng thực hiện dùng lý do tùy chọn. Mẫu nhãn UI là “Lý do chuyển người thực hiện”.

Toàn bộ entry point tạo/sửa/gán dùng một hàm nghiệp vụ trong `TaskService` để diff assignee. `PATCH /tasks/{id}`, `PATCH /tasks/{id}/assignees` và endpoint chuyển trên UI áp dụng cùng validation. Backend bắt buộc reason với điều kiện trên, kể cả client cũ gọi API.

Trong một transaction, service kiểm role, version, membership, lý do, cập nhật danh sách, tăng version task và ghi audit metadata với người cũ/người mới/lý do. Chỉ người mới được thêm nhận `TASK_ASSIGNED`, dedupe theo lần thay đổi assignee. Retry request có cùng mutation id trả lại kết quả lần trước. Gói dữ liệu idempotency được mô tả ở tài liệu 06.

Nếu xảy ra `TASK_VERSION_CONFLICT`, giữ lại lựa chọn và lý do trên form, tải dữ liệu task mới và yêu cầu người dùng xem lại thay đổi trước khi gửi. Lịch bận là thông tin được kiểm tra theo tài liệu 04.

## 5. Chat DIRECT và 3 lối tắt

### 5.1 Điều kiện dự án chung

Backend bổ sung public method trong module project để kiểm hai user có cùng membership của ít nhất một project chưa soft delete. Chat service gọi method này khi tạo DIRECT và gửi tin/reaction/attachment mới qua REST hoặc STOMP.

`direct_key` vẫn là cặp UUID đã sắp xếp và unique. Nếu đã có hội thoại, API trả đúng conversation đó sau kiểm tra điều kiện. Hai request đồng thời dùng insert-on-conflict hoặc transaction mới sau unique conflict để đọc lại kết quả đã commit.

### 5.2 Khi mất dự án chung

Phương án dự kiến D02 cho phép hai người đọc lịch sử DIRECT đã có khi không còn dự án chung, gồm tệp đã gửi. Composer chuyển sang trạng thái khóa với thông báo “Bạn cần có dự án chung để gửi tin nhắn”. Các thao tác tạo nội dung mới bị chặn ở server.

DTO hội thoại có `canSend` và `sendBlockedReason`. Khi có dự án chung trở lại, quyền gửi được khôi phục qua kiểm tra backend. Các DIRECT cũ giữ id và lịch sử. User ngoài cặp user bị từ chối toàn bộ thao tác đọc.

### 5.3 Khởi tạo và sắp xếp

Danh sách ứng viên lấy từ đồng đội trong các dự án chung, gộp theo user id. Có thể tìm theo tên và tên project. Client gửi target user id, server tự kiểm lại quan hệ.

Thanh trái lọc `type=DIRECT`, sắp giảm dần theo `lastMessage.createdAt`, fallback `createdAt`, lấy tối đa 3. Việc mở một chat cũ có thể ghi `lastOpenedAt` cục bộ để khôi phục màn đang đọc, còn thứ tự gần nhất dùng hoạt động tin nhắn nhằm ổn định giữa thiết bị.

Nút chat đầu thanh mở toàn bộ DIRECT, gồm cả các hội thoại bị khóa gửi. Việc mở màn danh sách cần trả quyền và unread chính xác. Mỗi lần thay membership hoặc nhận tin mới, query hội thoại và phím tắt được invalidate.

## 6. Reaction, reply và attachment

### 6.1 Tin nhắn và reaction

`MessageResponse` bổ sung `kind`, `senderAvatarUrl`, `attachments`, `reactions` và dữ liệu bot tùy loại. Tin text cũ được backfill/default `kind=USER`. Reply kiểm tin nguồn thuộc cùng conversation.

Reaction ban đầu dùng tập emoji cố định, ví dụ 👍, ❤️, 😂, 🎉, 👀, ✅, có nhãn tiếng Việt cho trợ năng. Unique theo message/user/emoji. `PUT` thêm reaction và `DELETE` gỡ reaction đều idempotent. Client thể hiện optimistic update, rollback khi lỗi và hợp nhất lại từ server khi reconnect.

### 6.2 Gửi tệp và ảnh

1. User chọn tệp/ảnh từ dấu cộng. Client kiểm dung lượng và hiển thị preview.
2. Upload theo conversation qua API có kiểm quyền gửi. File tạm thuộc người upload và conversation, chưa nằm trong tin nhắn.
3. Gửi message với `attachmentIds` và `clientMessageId`. Server kiểm tất cả file đã upload thuộc actor, cùng conversation và chưa gắn tin khác.
4. Lưu tin và gắn các file vào message trong một transaction. Retry cùng clientMessageId trả tin cũ và file đã gắn.
5. Broadcast sau commit. Nếu gửi lỗi, draft giữ attachment để gửi lại. File tạm quá hạn được dọn bằng tác vụ nội bộ với điều kiện chưa được gắn.

Giới hạn dự kiến tối đa 5 file/tin, 10MB/file, MIME kế thừa whitelist hiện có. Message chấp nhận text hoặc ít nhất một attachment. Link tải đi qua backend và kiểm quyền conversation ở mọi đường tải, gồm `GET /files/{id}`. Avatar tiếp tục dùng chính sách avatar hiện tại.

File cũ có `project_id` dùng quyền project. File DIRECT đã từng được gửi bằng URL thuần cần kiểm kê trước khi backfill scope. Chỉ gắn tự động khi xác định được đúng message/conversation, các trường hợp mơ hồ được đưa vào báo cáo migration để xử lý.

## 7. Mute, lời mời và hồ sơ

Mute kênh/DIRECT là preference theo user trong hội thoại, tác động push của hội thoại đó. Tin nhắn và unread vẫn được ghi. Bật/tắt push toàn app dùng preference user, được áp dụng cùng mute ở lúc gửi.

Lời mời email do OWNER/ADMIN tạo từ sheet Thêm thành viên. Backend dùng SMTP hiện có gửi mã/link. Người nhận đăng nhập, xem tên dự án và xác nhận join. Email mời ràng buộc email tài khoản nhận, có hạn, có thu hồi và có giới hạn gửi lại. Link mời chung hiện có vẫn hoạt động theo contract cũ.

Hồ sơ bổ sung `aboutMe` tối đa 500 ký tự, `customStatus` tối đa 100 ký tự, `statusExpiresAt` tùy chọn và `createdAt` chỉ đọc. `UserStatus.ACTIVE` tiếp tục phục vụ trạng thái tài khoản. Trạng thái văn bản tự đặt hết hạn được xem là rỗng khi đọc từ server.

## 8. Tiêu chí nghiệm thu

- Tạo hai kênh chat và hai bảng trong cùng dự án, dữ liệu hiển thị đúng resource, role được thực thi qua backend.
- Task cũ, checklist và GROUP cũ giữ id, nội dung và mối liên kết sau migrate.
- Chuyển A sang B bắt buộc lý do, có version, audit và thông báo đúng người mới. PATCH task áp dụng cùng luật.
- DIRECT tạo lại trả cùng id, user khác cặp bị chặn, hai người mất dự án chung bị khóa gửi theo D02.
- 4 DIRECT chỉ tạo 3 lối tắt, 1–2 DIRECT hiện đúng số đang có, danh sách đầy đủ vẫn truy cập được.
- REST/STOMP có cùng quyền gửi, user bị gỡ dự án ngừng nhận dữ liệu kênh trên socket đang mở.
- Attachment upload được gửi lại an toàn, người ngoài conversation tải file bị từ chối. Reaction không đếm trùng sau retry.
