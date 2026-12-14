# QA lịch cá nhân và bot thông báo — 14/12/2026

Thiết bị: Samsung SM-X110 (`R83Y203JV4Y`), Android 14, 800×1340 @213dpi. APK release `1.0.0`, commit kiểm thử `c7a0577`. Backend: `https://remoteapp-backend.onrender.com`, health `UP`.

Mọi ảnh dưới đây được chụp từ app thật trên tablet. Dữ liệu QA được tạo và dọn trong phiên kiểm thử, không dùng dữ liệu mocks trong ảnh.

## 1. Lịch deadline

![Lịch deadline](01-deadline-calendar.png)

- Footer mở đúng Lịch deadline.
- MonthCalendar có 7 cột, thứ Hai đến Chủ nhật, ngày hôm nay 14/12 được chọn.
- Hiện chip `Tất cả dự án`, dự án `Ptit`, công tắc Đã nghiệm thu.
- Agenda ngày 14/12 hiển thị trạng thái trống tiếng Việt rõ ràng.
- API deploy đã trả DTO deadline gồm `boardId` và `boardName` (xác nhận bằng OpenAPI).

## 2. Lịch cá nhân và cảnh báo bận

![Lịch cá nhân](02-personal-calendar.png)

![Form sự kiện](03-personal-event-form.png)

- Lịch cá nhân mở từ Cá nhân → Lịch của tôi.
- Form có Tiêu đề, Mô tả, Báo bận bật mặc định, Ngày/Giờ bắt đầu và kết thúc.
- Tạo lần lượt `QA 1` (13:27–14:00) và `QA 2` (13:29–14:00) trong cùng ngày.

![Cảnh báo trùng giờ](04-overlap-conflict.png)

- Cả hai sự kiện đều hiện `Trùng thời gian với sự kiện khác`.
- Marker ngày 14/12 xuất hiện đúng.
- Sau kiểm thử, hai sự kiện đã được xóa; agenda trở lại `0 sự kiện`.

![Form công việc](05-task-assignee-form.png)

![Picker bận](06-busy-assignee-picker.png)

![Chọn người đang bận](07-busy-member-selected.png)

- Form tạo công việc bật Bắt đầu và Hạn hoàn thành để gửi query availability.
- Picker hiển thị `Kiểm tra lúc 14/12 13:32`, người thực hiện và khoảng bận giao nhau `14/12 13:27–14/12 14:00`.
- Tick người đang bận vẫn hoạt động và nút `Xong` vẫn khả dụng.
- Backend availability integration test đã có kiểm overlap, giới hạn 93 ngày, 50 thành viên và chỉ trả free/busy.

## 3. Bot thông báo theo lịch

![Danh sách lịch bot](08-reminder-list.png)

- Cài đặt kênh GROUP → Lịch thông báo.
- Rule `QA live weekly` hiển thị `Đang hoạt động`, T2/T5, 6 tuần, `Asia/Ho_Chi_Minh`.
- Hiển thị lần nhắc tiếp theo, đã gửi, bỏ lỡ, đã hủy và chưa gửi.

![Form tạo lịch bot](09-reminder-create-form.png)

![Preview và trạng thái](10-reminder-preview-state.png)

- Form có một lần/hàng tuần, ngày, giờ, múi giờ, mốc nhắc và trạng thái `Đang hoạt động/Tạm dừng`.
- Preview trả `Tổng số lần: 1`, tách rõ `Giờ sự kiện` và `Bot gửi lúc`, có offset `+07:00`.
- Nút Tạo bị khóa cho tới khi preview server khớp body hiện tại.

![Lịch sử gửi](11-reminder-history.png)

- Lịch sử phân trang hiển thị state, `Giờ sự kiện`, `Bot gửi lúc`, timezone/offset và revision.
- API occurrence có delivery states để kiểm WS/push.

![Notification center](12-notification-center.png)

- Notification center mở đúng từ footer, hiển thị badge và danh sách.
- Push tắt hoặc FCM no-op không chặn notification center/WS.

![Tạm dừng](13-reminder-paused.png)

![Hoạt động lại](14-reminder-resumed.png)

- Tạm dừng đổi state sang `Tạm dừng` và action sang `Tiếp tục`.
- Tiếp tục đưa state về `Đang hoạt động`; số pending được giữ nguyên.
- Sau kiểm thử rule QA đã được trả về trạng thái hoạt động.

## 4. Kiểm thử tự động

| Lớp kiểm thử | Kết quả |
|---|---|
| Backend `./mvnw test` | 144/144, 0 skip; Testcontainers PostgreSQL 16 |
| Mobile `npx tsc --noEmit` | Pass |
| Mobile Jest | 82/82, 21 suite |
| Backend CI `f201472` | Pass |
| Mobile CI `c7a0577` | Pass |
| Render health | HTTP 200, `UP` |
| OpenAPI deliver | Deadline có `boardId/boardName`; ReminderRequest có `state` |

## 5. Giới hạn còn lại

- Ảnh trong lượt này là tablet thật; FCM foreground/background thật vẫn phụ thuộc Firebase credentials và device token.
- Chưa chụp card `BOT_EVENT` đã gửi vì rule QA hiện chưa có occurrence `SENT`; mapper/card đã được kiểm bằng component test và integration test backend.
- Kiểm thử đồng thời nhiều worker, retry delivery và restart sau commit được xác nhận bằng integration test, không thể tái hiện đáng tin cậy chỉ bằng thao tác UI.
- Với Render free, scheduler chỉ chạy khi process thức; occurrence trễ quá grace chuyển `SKIPPED`, được kiểm bằng integration test.
