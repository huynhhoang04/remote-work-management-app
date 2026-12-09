# Khảo sát hiện trạng và phạm vi cải tổ

Khảo sát ngày 09/12/2026 trên repository local. Kết luận bên dưới dựa trên source code và tài liệu trong repo. Ảnh QA tháng 11 là bằng chứng về bố cục ở thời điểm chụp. Hành vi trên bản deploy cần được kiểm chứng khi triển khai từng giai đoạn.

## 1. Nền tảng đã có

| Khu vực | Hiện trạng từ source | Điểm dùng lại |
|---|---|---|
| Mobile | Expo Router, TypeScript strict, Paper M3, TanStack Query, axios có refresh, SecureStore | Giữ tầng phiên, HTTP và server state |
| Điều hướng | 5 tab Hôm nay/Dự án/Chat/Thông báo/Hồ sơ. Màn chi tiết nằm trong Stack ngoài Tabs | Tổ chức lại app shell để footer và drawer hiện xuyên suốt |
| Theme | Hai palette light/dark theo logo navy/xanh/cam, spacing/radius tập trung | Thay palette, bổ sung token bề mặt và ánh xạ Paper |
| Dự án | CRUD, 4 vai trò, mã mời 12 ký tự, danh sách thành viên | Dùng lại dịch vụ quyền và join bằng mã |
| Task | 4 trạng thái, nhiều assignee, optimistic version, nhãn, checklist, bình luận, file | Giữ mô hình task và bổ sung `boardId`, luồng chuyển assignee |
| Bảng task | Kanban kéo thả bằng Gesture Handler + Reanimated và danh sách theo trạng thái | Bổ sung ngữ cảnh bảng, bộ lọc của tôi/cả nhóm, cải tổ card |
| Lịch cá nhân | `schedule_events` gồm tiêu đề, mô tả, khoảng thời gian, task liên kết tùy chọn | Mở rộng với thuộc tính báo bận và API kiểm tra overlap |
| Trang Hôm nay | `/me/today` trả quá hạn, đến hạn hôm nay, 7 ngày tới và sự kiện hôm nay | Tái dùng nhóm deadline cho Home, thêm truy vấn theo khoảng cho lịch deadline |
| Chat dự án | GROUP tạo lazy, unique index ép một GROUP mỗi project | Migrate thành kênh mặc định, bổ sung kênh khác |
| Chat cá nhân | DIRECT idempotent theo cặp user. UI chọn người từ dự án | Bổ sung kiểm tra dự án chung ở backend |
| Tin nhắn | Text, reply, clientMessageId, read receipt, lịch sử phân trang, REST fallback | Mở rộng DTO cho bot, reaction và attachment |
| Thông báo | Trung tâm, đếm chưa đọc, đọc một/tất cả, STOMP + FCM/no-op | Bổ sung preference bật/tắt push và loại thông báo lịch bot |
| File | `StorageService`, Supabase/local, metadata có `message_id` | Hoàn thiện ràng buộc file chat và quyền theo hội thoại |

## 2. Các khoảng trống cần xử lý

### 2.1 UI và điều hướng

`(app)/(tabs)/today.tsx` đang ưu tiên 4 ô thống kê rồi mới đến danh sách. `projects/[id]/index.tsx` có thẻ giới thiệu lớn, grid lối tắt và mã mời. Bố cục này cần chuyển sang danh sách công việc và kênh theo yêu cầu mới.

`MessageBubble.tsx` căn tin của mình sang phải và dùng nền primary. Yêu cầu mới cần mọi tin căn trái, avatar/tên làm điểm phân biệt tác giả, nội dung có khoảng thở và reaction ngay dưới tin.

`(app)/_layout.tsx` đặt chi tiết ngoài nhóm Tabs nên footer hiện tại chỉ có trên màn tab. Drawer và footer dùng xuyên suốt đòi hỏi thay cấu trúc layout, xử lý Back, deep-link, bàn phím và cử chỉ Kanban đồng thời.

`tokens.ts` có token tập trung, nhưng vẫn còn màu và chuỗi rải trong một số component. Đợt cải tổ cần chuyển những phần được sửa sang token và `STR`, đồng thời dùng semantic color theo từng theme.

### 2.2 Nghiệp vụ backend

| Khoảng trống | Bằng chứng source | Hệ quả với plan |
|---|---|---|
| DIRECT chưa bắt buộc dự án chung | `ChatService.createDirect` kiểm user tồn tại và khóa cặp user | Kiểm tra lúc tạo và gửi, bao gồm REST/STOMP |
| Một GROUP mỗi project | V5 có `uq_conversations_project_group`, repository lấy một GROUP | Thay index, tên kênh và API liệt kê nhiều kênh |
| Chưa có bảng công việc | Task chỉ có `project_id` | Thêm bảng và backfill task cũ |
| Gán người chưa có lý do | `AssigneesRequest` chỉ có `assigneeIds` | Mở rộng validation/audit, bao phủ cả PATCH task |
| Query lịch đang lọc giờ bắt đầu | `findByUserIdAndStartTimeBetweenOrderByStartTimeAsc` | Sự kiện bắt đầu trước khoảng truy vấn có thể bị bỏ sót. Dùng overlap nửa mở |
| Chưa có preference thông báo | `NotificationService` lưu rồi gửi WS/push trực tiếp | Tách quyết định gửi push khỏi việc ghi trung tâm thông báo |
| Upload file chat còn rời rạc | File có `message_id` nhưng API gửi tin chỉ có content/reply/clientMessageId | Cần upload theo hội thoại, gắn file nguyên tử và download có quyền |
| File chưa gắn dự án tải được bởi user đã đăng nhập | `FileService.open` chỉ kiểm project khi `project_id != null` | File DIRECT cần scope hội thoại riêng |
| Chưa thấy kiểm quyền SUBSCRIBE trong cấu hình broker | `WebSocketConfig` mới có xác thực handshake | Bổ sung kiểm tra destination và thu hồi quyền cho subscription đang mở |
| Reconnect giữ URL token ở `start()` | `api/ws.ts` tạo `url` một lần và closure dùng lại | Gắn sửa reconnect token vào giai đoạn chat |
| Chưa có profile mở rộng | `UserResponse` chỉ trả id/email/fullName/avatarUrl | Thêm trường với DTO tương thích dữ liệu cũ |

### 2.3 Quy mô chuyển đổi

Thay màu là một phần của giai đoạn đầu. Nhiều kênh, board, reaction, profile, lời mời email, cảnh báo bận và bot đều có phần backend. Schema mới phải được thêm bằng migration sau V6. Mọi migration V1–V6 đã commit cần được giữ nguyên nội dung khi triển khai.

## 3. Đối chiếu các chú thích trên ảnh

| Tham chiếu | Cách đưa vào kế hoạch | Tiêu chí nghiệm thu |
|---|---|---|
| Thanh avatar bên trái có thể vuốt | Drawer toàn cục chứa chat gần đây và project rail | Mở từ Home, lịch, thông báo, hồ sơ, task và chat |
| Nút chat đầu rail | Mở hộp thư DIRECT đầy đủ | Có unread và sắp xếp hoạt động gần nhất |
| 3 chat gần nhất | Tối đa 3 DIRECT, bỏ qua GROUP | 0/1/2/3/4 hội thoại cho kết quả đúng |
| Header dự án và nút thêm thành viên | Tên dự án mở cài đặt, một nút Thành viên mở mã/email | Áp dụng OWNER/ADMIN cho thao tác mời |
| CHAT/PLANNING | Hai danh sách Kênh chat/Bảng công việc | Mỗi item mở đúng loại nội dung và đúng dự án |
| Nút cộng cuối rail | Cửa sổ Tạo dự án/Tham gia bằng mã | Form validate, join idempotent |
| Home gọn khi trống | Một StateView ngắn, khi có task hiện danh sách deadline | Task card dẫn đến đúng board/project |
| Bảng task tham chiếu | Bộ lọc của tôi/cả nhóm, Bảng/Danh sách và 4 trạng thái hiện có | Task chưa gán vẫn nằm trong trạng thái của task |
| Nút Chuyển trên task | Mở member picker, khoảng bận và lý do | Lưu nguyên tử, optimistic version, retry an toàn |
| Trang thông báo | Header có nút bật/tắt push | Thiết bị thiếu quyền hiển thị cách mở cài đặt hệ thống |
| Trang Cá nhân | Hồ sơ, giới thiệu, trạng thái, ngày tham gia, lịch cá nhân, cài đặt | Ngày đăng ký từ server, lịch chỉ chủ sở hữu sửa |
| Trang cài đặt chat | Thành viên, media/link/file, mute, đổi tên/xóa và lịch bot | Thành viên kênh dự án lấy từ membership của dự án |
| Chat căn trái | Tin dạng hàng, tên/avatar, reply/reaction, emoji/attachment, đến cuối | Giữ vị trí khi tải thêm tin cũ |
| Card thông báo từ bot | Tin hệ thống với tiêu đề, nội dung, giờ sự kiện và link họp | Lịch hữu hạn, một occurrence tạo một card |
| Mẫu lịch tháng bổ sung | Thẻ tháng bo góc, ngày tròn, chấm dưới ngày | Áp dụng cả theme tối và sáng theo lựa chọn mới nhất |

### 3.1 Các chi tiết tinh gọn theo chú thích

| Thành phần trong ảnh | Công việc áp dụng |
|---|---|
| Bộ chọn Sprint trên bảng task | Gỡ khỏi bố cục bảng, dùng tên bảng và bộ lọc Việc của tôi/Cả nhóm |
| Hai ô Chưa giao và Làm lại | Gỡ hai ô trạng thái đó, dùng đúng TODO/DOING/REVIEW/DONE hiện có |
| Nhóm Voice channel | Gỡ khỏi danh sách kênh trong thiết kế mới |
| Search và icon thêm người ở header dự án | Thay cụm đó bằng một nút Thêm thành viên mở mã/email |
| Cụm nút tìm kiếm/gọi video/thêm người trên header chat | Thay bằng nút Cài đặt kênh |
| Search, Pins và Apps trong thông tin chat | Gỡ khỏi bố cục cài đặt chat, giữ các mục được mô tả ở tài liệu 02 |
| Add Members trong thông tin kênh dự án | Đưa thao tác mời về trang dự án, danh sách trong kênh hiển thị membership dự án |
| Thanh công cụ soạn tin nhiều icon | Thu gọn còn emoji, dấu cộng chọn ảnh/tệp, nhập nội dung và Gửi |
| Your Friends trong hồ sơ tham chiếu | Thay bằng hàng Lịch cá nhân |
| Khung trạng thái trống ở Home | Chỉ hiển thị khi danh sách deadline rỗng, có dữ liệu thì hiện danh sách |

## 4. Tài liệu và file khảo sát chính

- [Đặc tả backend](../plan-backend/03-chuc-nang-dac-ta-va-implementation.md), [API hiện tại](../plan-backend/02-danh-sach-api.md), [quy tắc kiến trúc](../plan-backend/01-kien-truc-va-stack.md), [schema](../plan-backend/05-schema-co-so-du-lieu.md).
- [Mobile phase 1](../plan-app/01-phase-1.md), [mobile phase 2](../plan-app/02-phase-2.md), [QA tháng 11](../plan-app/qa-review/24-11-2026-review.md).
- Mobile gồm `src/app/(app)/_layout.tsx`, `(tabs)/_layout.tsx`, `(tabs)/today.tsx`, `projects/[id]/kanban.tsx`, `chat/new.tsx`, `chat/[id].tsx`, `components/MessageBubble.tsx`, `components/KanbanBoard.tsx`, `theme/tokens.ts`, `api/ws.ts`.
- Backend gồm `ChatService`, `WebSocketConfig`, `TaskService`, DTO task, `ScheduleService`, `ScheduleEventRepository`, `StatsRepository`, `InviteService`, `NotificationService`, `FileService` và Flyway V3–V6.
