# Bot thông báo sự kiện theo lịch

## 1. Hành vi sản phẩm

Trong Cài đặt kênh chat dự án, OWNER/ADMIN mở Lịch thông báo để đặt một thông báo sự kiện. Đến giờ gửi, bot đăng một card vào kênh với tiêu đề, nội dung, giờ sự kiện và liên kết họp nếu có. Tin được lưu trong lịch sử và người dùng nhận thông báo theo preference push.

Ví dụ quy tắc “Họp tiến độ”, sự kiện 20h thứ Hai và thứ Năm, nhắc trước 15 phút, kéo dài 6 tuần. Backend sinh 12 lần sự kiện và mỗi lần có một thời điểm gửi lúc 19h45. Người dùng dán link Zoom/Meet đã có vào form. Tính năng dùng nội dung cấu hình và lịch đã lưu.

## 2. Form tạo/sửa lịch

| Trường | Validation dự kiến |
|---|---|
| Tiêu đề | 1–200 ký tự sau trim |
| Nội dung thông báo | 1–3000 ký tự, dạng text |
| Link sự kiện | Tùy chọn, URL `https`, tối đa 2000 ký tự |
| Ngày bắt đầu | Ngày địa phương theo múi giờ của lịch |
| Giờ sự kiện | `HH:mm`, bắt buộc |
| Múi giờ | IANA zone, mặc định `Asia/Ho_Chi_Minh`, hiển thị rõ trên preview |
| Hình thức | Một lần hoặc Hàng tuần |
| Thứ trong tuần | Khi hàng tuần, chọn ít nhất 1 thứ, từ thứ Hai tới Chủ nhật |
| Số tuần | Khi hàng tuần, số nguyên 1–52, bắt buộc |
| Nhắc trước | Một lựa chọn 0, 5, 15, 30 hoặc 60 phút cho mỗi lịch |
| Trạng thái | Hoạt động hoặc Tạm dừng |

Preview liệt kê tổng số lần gửi, vài lần kế tiếp và ngày cuối, phân biệt giờ sự kiện với giờ bot gửi. Nút tạo có `clientRequestId` để xử lý retry. Mốc gửi đầu phải ở tương lai, nếu nhắc trước làm mốc gửi rơi vào quá khứ thì form yêu cầu chọn lại thời gian.

## 3. Quy tắc lặp theo tuần

Tuần bắt đầu thứ Hai theo timezone của lịch. Gọi `startDate` là ngày bắt đầu có hiệu lực, `anchorMonday` là thứ Hai của tuần chứa startDate, và `weekCount` là số tuần lịch cần bao phủ. Khoảng sinh lịch là từ startDate tới trước `anchorMonday + weekCount tuần`.

Trong mỗi tuần, lấy các weekday đã chọn và cùng một local event time. Các ngày trước startDate trong tuần đầu được bỏ qua. Preview hiển thị số lần thực tế vì tuần đầu có thể thiếu một số ngày đã chọn.

Ví dụ startDate là thứ Tư 09/12/2026, chọn thứ Hai/thứ Năm và 2 tuần. Khoảng hiệu lực kết thúc trước thứ Hai 21/12. Các sự kiện được sinh vào 10/12, 14/12 và 17/12. Preview hiển thị 3 lần. Với startDate thứ Hai 07/12 và 6 tuần, thứ Hai/thứ Năm tạo đủ 12 lần.

Mỗi occurrence lưu `eventAt` và `sendAt` là Instant UTC. Tính `eventAt` từ ngày/giờ địa phương qua ZoneId, rồi trừ lead time. Khi timezone có DST, giờ không tồn tại được báo lỗi để chọn giờ khác, giờ bị lặp chọn offset sớm hơn và ghi rõ offset trong preview. Các test dùng Clock và timezone cố định.

Một lần sinh tối đa 364 occurrence với 7 ngày × 52 tuần. Khi người dùng chọn một lần, rule chỉ sinh đúng một occurrence. Khi tất cả occurrence đã SENT/SKIPPED/CANCELLED, rule chuyển COMPLETED.

## 4. Vòng đời và phân quyền

| Hành động | Hành vi |
|---|---|
| Tạo | Kiểm quyền ADMIN+, sinh toàn bộ occurrence trong một transaction |
| Sửa | Có version, cập nhật nội dung và tái sinh các occurrence chưa gửi theo revision mới |
| Tạm dừng | Worker bỏ qua rule, nội dung đã gửi vẫn trong chat |
| Tiếp tục | Xử lý các occurrence trễ theo chính sách mục 6, giữ ngày kết thúc ban đầu |
| Hủy | Hủy occurrence chưa gửi và chuyển rule CANCELLED |
| Xóa kênh/dự án | Khóa quyền truy cập, hủy gửi tương lai trước lần worker tiếp theo |
| Người tạo rời dự án/hạ quyền | OWNER/ADMIN hiện tại tiếp tục quản lý rule thuộc kênh |

Lịch được sở hữu bởi kênh dự án. `createdBy` và `updatedBy` phục vụ audit. Worker kiểm project/kênh còn hoạt động và rule/revision trước khi phát sinh tin. Gửi bot là thao tác nội bộ, chỉ scheduler gọi service đã định nghĩa cho hệ thống.

Sửa và gửi cạnh tranh cần khóa cùng rule theo thứ tự rule rồi occurrence. Thao tác đã giữ khóa và commit trước quyết định nội dung của lần gửi. Preview cảnh báo rằng các tin đã gửi vẫn hiển thị bản nội dung tại thời điểm gửi. Lịch mới bắt đầu từ mốc gửi tương lai, lịch cũ giữ lịch sử SENT.

## 5. Card bot trong chat

DTO message có `kind=BOT_EVENT`, `senderId=null`, `senderName=Trợ lý lịch`, icon app riêng và payload `eventTitle`, `eventBody`, `eventAt`, `timezone`, `eventUrl`, `ruleId`, `occurrenceId`. Tin text có nội dung fallback để client cũ đọc được.

Card hiển thị tiêu đề, nội dung, ngày/giờ sự kiện, tên múi giờ khi cần và nút Mở liên kết. Client kiểm scheme trước khi mở browser. Tin bot được căn trái cùng luồng chat, có badge Hệ thống bằng nhãn rõ nghĩa, có thể reply/reaction theo quyền kênh.

Bot được dựng từ loại message hệ thống. Thay đổi `sender_id` nullable đi kèm check constraint loại message và các nhánh mapping/read-count phù hợp. User gửi tin thường không được truyền kind, sender hoặc payload bot qua REST/STOMP.

## 6. Scheduler và độ tin cậy

### 6.1 Luồng xử lý

1. Scheduler trong cùng Spring Boot quét mỗi 30 giây bằng cấu hình riêng `CHAT_REMINDER_INTERVAL_MS`, lấy occurrence PENDING đã tới `sendAt` theo batch.
2. Mỗi occurrence được xử lý trong transaction ngắn riêng. Khóa rule trước, rồi khóa occurrence và kiểm lại state/revision/time sau khi có khóa. Nhiều worker dùng `SKIP LOCKED` hoặc `try lock` để nhường hàng đang xử lý.
3. Nếu project/kênh đã xóa hoặc rule bị hủy, đánh dấu CANCELLED. Nếu rule PAUSED, bỏ qua lần quét. Nếu occurrence quá trễ theo mục 6.2 thì SKIPPED.
4. Tạo message bot với unique `bot_occurrence_id`, xác định người nhận hiện tại theo membership và tạo notification có dedupe theo occurrence/user.
5. Cập nhật occurrence SENT kèm messageId và sentAt, commit cùng message và notification. Xung đột unique dùng upsert và đọc lại, giữ transaction hợp lệ.
6. Sau commit phát WS và thử gửi FCM. Thất bại external được ghi nhận để cơ chế delivery retry xử lý. REST lịch sử là nguồn khôi phục khi app reconnect.

Một occurrence tạo đúng một message đã commit. Worker chết trước commit có thể xử lý lại toàn bộ. Worker chết sau commit đọc được SENT và bỏ qua tạo tin. Không giữ transaction/khóa DB trong lúc gọi SMTP/FCM.

### 6.2 Mốc gửi trễ

Đề xuất `CHAT_REMINDER_LATE_GRACE_MINUTES=15`. Khi app backend khởi động lại, occurrence tới hạn trong 15 phút và sự kiện chưa qua được gửi ngay, card có thời gian sự kiện thật. Với lead time 0, cho gửi trong cửa sổ grace dù giờ sự kiện vừa qua. Các occurrence trễ hơn grace chuyển SKIPPED, có lý do xem được trong màn lịch bot.

Tạm dừng và tiếp tục dùng cùng quy tắc. UI xem được số đã gửi, đã bỏ lỡ, đã hủy và lần tiếp theo. Cần cho phép chủ lịch tạo một thông báo một lần mới nếu muốn nhắc lại sự kiện đã bỏ lỡ.

Render free có thể ngủ khi thiếu truy cập. Scheduler chỉ chạy lúc process hoạt động, vì vậy mức nghiệm thu đúng giờ được đo với backend đang chạy. Nếu yêu cầu vận hành cần gửi đúng giờ cả lúc vắng truy cập, dùng cùng ứng dụng trên cấu hình hosting luôn chạy và ghi quyết định chi phí trong runbook deploy.

### 6.3 Delivery sau commit

Notification và message được lưu nguyên tử với occurrence. Bảng `chat_reminder_deliveries` ghi trạng thái WS/push của từng người nhận để retry sau restart, unique `(occurrence_id, user_id)`. Preference tắt push đánh dấu push SUPPRESSED, user vẫn thấy card và notification center.

Delivery worker lấy lô chưa gửi, kiểm membership hiện tại, thử push rồi lưu trạng thái. Retry backoff có giới hạn, ví dụ 1/5/15 phút và tối đa 3 lần, các lần thất bại sau cùng được xem trong lịch sử quản trị lịch. Notification payload chứa `notificationId`/`occurrenceId` để client hợp nhất.

FCM có cửa sổ crash sau khi dịch vụ ngoài đã nhận nhưng DB chưa ghi kết quả. Mức bảo đảm là một card và một notification center cho mỗi occurrence/người nhận, còn push có thể được giao lại. Client dùng notification id để hạn chế thông báo lặp khi nhận được cùng payload.

## 7. Backend và cấu hình

Đặt rule, occurrence, delivery và worker trong `chat/reminder`. `ChatReminderService` gọi public operation nội bộ của `ChatService` để append bot message. `ChatService` không phụ thuộc reminder service. Kiểm quyền hội thoại dùng chung `ConversationAccessService` nhỏ, tránh lặp validation.

`NotificationService` cần có đường lưu thông báo trong transaction và đường gửi sau commit cho luồng bot. Dedupe dùng unique index ở DB và insert-on-conflict. Các đường gửi hiện tại được kiểm thử lại khi chia trách nhiệm này.

Các cấu hình mới gồm bật worker, chu kỳ quét, batch size và grace. Bí mật SMTP/FCM tiếp tục qua env hiện có. Mốc nhắc deadline task hiện tại chạy với cấu hình reminder riêng.

## 8. Tiêu chí nghiệm thu

- Lịch một lần tạo một tin bot ở kênh đã chọn, hiển thị giờ sự kiện và link đúng.
- Lịch thứ Hai/thứ Năm đủ 6 tuần tạo 12 occurrence khi bắt đầu từ thứ Hai, dừng sau tuần cuối.
- Lịch bắt đầu giữa tuần có preview và occurrence đúng quy tắc tuần lịch.
- Hai worker xử lý cùng occurrence, retry request tạo và restart sát commit vẫn tạo một card.
- Sửa/tạm dừng/hủy cạnh tranh với worker cho kết quả theo khóa và revision.
- Xóa kênh/dự án, thay membership, tắt push và FCM no-op được xử lý đúng.
- Backend ngủ quá grace thể hiện SKIPPED và giữ lịch sử lý do. Demo kiểm tra cả đường hoạt động liên tục và đường khởi động lại.
