# Kế hoạch cải tổ ứng dụng mobile

Ngày lập 09/12/2026. Trạng thái là kế hoạch để triển khai. Các API, bảng và màn hình được đề xuất trong bộ tài liệu này cần được triển khai theo từng giai đoạn.

## 1. Mục tiêu

Cải tổ giao diện và điều hướng của RemoteApp theo hướng ứng dụng cộng tác trên điện thoại. Dùng bảng màu nền tối của Discord, bổ sung theme sáng nền trắng, thanh chuyển dự án toàn cục và bố cục ưu tiên nội dung. Mở rộng mô hình dự án thành nhiều kênh chat và nhiều bảng công việc, bổ sung cảnh báo lịch bận khi giao việc và bot gửi thông báo sự kiện theo lịch hữu hạn.

React Native Paper tiếp tục cung cấp thành phần và khả năng truy cập. Bố cục, biểu tượng và nội dung được thiết kế cho nghiệp vụ quản lý công việc của RemoteApp. Ảnh người dùng cung cấp là tham chiếu cho hành vi và phân cấp thông tin.

## 2. Thứ tự đọc

| Tài liệu | Nội dung |
|---|---|
| [01-hien-trang-va-pham-vi.md](01-hien-trang-va-pham-vi.md) | Kết quả khảo sát code, đối chiếu yêu cầu và quyết định phạm vi |
| [02-ui-va-dieu-huong.md](02-ui-va-dieu-huong.md) | Theme tối/sáng, thanh trái, footer, đặc tả màn hình và lịch tháng |
| [03-du-an-cong-viec-va-chat.md](03-du-an-cong-viec-va-chat.md) | Kênh chat, bảng công việc, chuyển người thực hiện, chat cá nhân và quyền |
| [04-lich-ca-nhan-va-canh-bao.md](04-lich-ca-nhan-va-canh-bao.md) | Lịch tự đặt, lịch deadline tổng hợp, kiểm tra khoảng bận khi giao việc |
| [05-bot-thong-bao-theo-lich.md](05-bot-thong-bao-theo-lich.md) | Bot trong kênh chat, lịch một lần/lặp tuần, scheduler và xử lý lỗi |
| [06-du-lieu-api-va-tich-hop.md](06-du-lieu-api-va-tich-hop.md) | Schema dự kiến, API, STOMP, dependency, migration và tương thích |
| [07-lo-trinh-va-kiem-thu.md](07-lo-trinh-va-kiem-thu.md) | Gói công việc, thứ tự phụ thuộc, kiểm thử, phát hành và nghiệm thu |

## 3. Các yêu cầu đã chốt

| Mã | Yêu cầu |
|---|---|
| R01 | Màu tối theo nền Discord và có tùy chọn theme sáng nền trắng |
| R02 | Thanh trái dùng chung cho các màn sau đăng nhập, mở/đóng bằng vuốt và nút |
| R03 | Đầu thanh trái có nút mở toàn bộ chat cá nhân, dưới đó là tối đa 3 chat 1-1 gần nhất, tiếp theo là danh sách dự án và nút thêm |
| R04 | Có 1 hoặc 2 chat gần nhất thì hiện đủ số đang có. Danh sách đầy đủ truy cập từ nút chat |
| R05 | Chat 1-1 yêu cầu hai người có ít nhất một dự án chung đang hoạt động |
| R06 | Chat cá nhân gồm hội thoại 1-1. Người dùng đã xác nhận bỏ nhóm chat nhỏ |
| R07 | Chọn dự án trong thanh trái mở trang dự án với các kênh chat và kênh công việc |
| R08 | Mỗi kênh công việc chứa một bảng task, có chế độ Bảng/Danh sách và 4 trạng thái Cần làm, Đang làm, Chờ nghiệm thu, Đã nghiệm thu |
| R09 | Có bộ lọc Việc của tôi/Cả nhóm, tìm task, chuyển người thực hiện qua cửa sổ chọn thành viên và lý do |
| R10 | Tạo/sửa dự án dùng chung form. Thêm thành viên dùng một nút mở cửa sổ mã mời/email |
| R11 | Footer có Trang chủ, Lịch deadline, Thông báo, Cá nhân. Trang chủ hiển thị danh sách deadline hoặc trạng thái trống gọn |
| R12 | Trang cá nhân có sửa hồ sơ, giới thiệu, trạng thái tự đặt, ngày đăng ký, lối vào lịch cá nhân và cài đặt app |
| R13 | Trang thông báo có nút bật/tắt thông báo |
| R14 | Tin nhắn cùng căn trái, có tên/avatar người gửi, reply, reaction, nút đến cuối đoạn chat, emoji và dấu cộng chọn tệp/ảnh |
| R15 | Header chat có tên và nút cài đặt. Cài đặt kênh có đổi tên, xóa kênh và quản lý bot theo lịch |
| R16 | Lịch cá nhân tự đặt dùng để cảnh báo khoảng bận khi chọn assignee và vẫn cho phép giao việc |
| R17 | Bot đăng thông báo sự kiện vào đoạn chat, hỗ trợ một lần hoặc lặp theo thứ trong tuần với số tuần hữu hạn |
| R18 | Lịch theo mẫu bổ sung là thẻ tháng bo góc, mũi tên chuyển tháng, ngày chọn hình tròn, chấm đánh dấu dưới ngày |

## 4. Quyết định thiết kế dự kiến

Các mục dưới đây là phương án cụ thể để có thể triển khai và nghiệm thu. Người dùng có thể điều chỉnh các giá trị này trước giai đoạn tương ứng.

| Mã | Phương án dùng trong plan | Lý do |
|---|---|---|
| D01 | Mặc định theme tối, lựa chọn Tối/Sáng được lưu trên thiết bị | Phù hợp hướng màu người dùng vừa chốt |
| D02 | Khi mất mọi dự án chung, chat 1-1 cũ cho đọc lịch sử và khóa gửi mới, mở lại khi có dự án chung | Giữ lịch sử và áp dụng điều kiện liên hệ vào mỗi lần gửi |
| D03 | Lịch bận chỉ chia sẻ khoảng giờ và nhãn Bận cho đồng đội có quyền giao việc | Nội dung lịch cá nhân có thể chứa thông tin riêng |
| D04 | Lịch bot hỗ trợ tối đa 52 tuần, 1 giờ sự kiện và 1 mốc nhắc mỗi quy tắc, mốc nhắc chọn 0/5/15/30/60 phút | Giới hạn rõ để kiểm thử, đủ cho lịch họp cố định |
| D05 | Kênh chat và bảng công việc do OWNER/ADMIN quản lý, MEMBER thao tác task và gửi chat, VIEWER đọc | Kế thừa RBAC hiện có |
| D06 | Một dự án có kênh chat và bảng mặc định để tiếp nhận dữ liệu cũ, chỉ xóa kênh/bảng bổ sung khi thỏa điều kiện | Chuyển đổi được app và dữ liệu đã có |
| D07 | Chuyển người thực hiện thay toàn bộ danh sách assignee và cần lý do khi gỡ người đã được gán | Tương thích mô hình task có nhiều assignee |
| D08 | Lời mời qua email gửi mã/link mời, người nhận tự đăng nhập và tham gia | Kế thừa luồng join và yêu cầu mới trên ảnh |
| D09 | Bot được cấu hình trước trong kênh chat dự án và hiển thị như người gửi hệ thống | Yêu cầu gắn tính năng với cài đặt kênh |
| D10 | Sự kiện cá nhân cũ giữ `blocksAssignment=false`, sự kiện mới mặc định bật báo bận | Cho phép chủ lịch xem lại dữ liệu cũ trước khi chia sẻ khoảng giờ |
| D11 | Nút chuông điều khiển push cho toàn tài khoản, mute hội thoại điều khiển push của hội thoại đó | Đồng bộ trạng thái giữa trang Thông báo và Cài đặt |
| D12 | Thứ tự 3 chat gần nhất dựa trên tin nhắn gần nhất, fallback thời điểm tạo hội thoại | Cùng một thứ tự hoạt động trên nhiều thiết bị |

## 5. Phạm vi thay đổi so với plan cũ

Yêu cầu ngày 09/12/2026 mở rộng kế hoạch QA phase 3 thành đợt cải tổ có thay đổi nghiệp vụ. Các quyết định dưới đây ghi nhận thay đổi phạm vi để phục vụ triển khai.

| Quy định trước đây | Điều chỉnh có căn cứ từ yêu cầu mới |
|---|---|
| Một GROUP cho mỗi dự án | Cho phép nhiều kênh GROUP theo dự án |
| Một tập task cho mỗi dự án | Thêm bảng công việc bên trong dự án |
| Email chỉ dùng quên mật khẩu | Bổ sung gửi lời mời dự án qua email, tái sử dụng SMTP |
| Lịch cá nhân chỉ chủ sở hữu truy cập | Bổ sung API khoảng bận được giới hạn theo dự án |
| Emoji là ký tự trong nội dung | Bổ sung reaction tin nhắn |
| Hồ sơ gồm tên/avatar | Bổ sung giới thiệu, trạng thái văn bản, ngày đăng ký |
| Mốc deadline tự động cố định | Thêm lịch sự kiện bot riêng, có vòng đời và số tuần hữu hạn |

Kiến trúc triển khai tiếp tục dùng Java 21, Spring Boot 3.3.x, Maven, PostgreSQL 16, Flyway, một ứng dụng backend, Expo managed + TypeScript và REST/STOMP/FCM hiện có. Các giới hạn phạm vi khác trong [thiết kế backend](../04-thiet-ke-backend.md) tiếp tục áp dụng.

## 6. Cách sử dụng bộ plan

1. Đọc hiện trạng và các quyết định trước khi mở task triển khai.
2. Dùng mã R và mã gói công việc ở tài liệu 07 để đối chiếu ảnh và nghiệm thu.
3. Khi triển khai API/entity/schema, cập nhật đồng thời `docs/plan-backend/02`, `03`, `05` và tài liệu mobile liên quan. Bản đặc tả đã triển khai là căn cứ cho client ở thời điểm phát hành.
4. Mỗi giai đoạn bàn giao một luồng chạy được từ màn hình tới backend, kèm migration và kiểm thử tương ứng.
