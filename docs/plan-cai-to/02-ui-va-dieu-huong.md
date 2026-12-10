# Thiết kế UI và điều hướng mobile

## 1. Hướng giao diện

Theme tối dùng các lớp nền xám của Discord và màu nhấn blurple. Theme sáng dùng nền trắng, mặt phụ xám nhạt và cùng hệ màu nhấn. Không gian thao tác tập trung vào dự án, kênh và task của RemoteApp. Avatar dự án, nội dung và cách bố trí màn hình phản ánh nghiệp vụ của ứng dụng.

Các màn dữ liệu dùng `StateView` với loading, empty, error/retry. Tất cả nhãn tiếng Việt nằm trong `src/utils/constants.ts`. Paper M3 được ánh xạ từ token chung, bao gồm Dialog, Portal, Menu, TextInput và Snackbar.

## 2. Hệ token dự kiến

### 2.1 Màu tối và sáng

| Token semantic | Tối | Sáng | Sử dụng |
|---|---|---|---|
| `background` | `#313338` | `#FFFFFF` | Nội dung chính |
| `rail` | `#1E1F22` | `#E3E5E8` | Thanh chuyển dự án |
| `navigationSurface` | `#2B2D31` | `#F2F3F5` | Drawer, footer và khung lịch |
| `surface` | `#313338` | `#FFFFFF` | Bề mặt nội dung |
| `surfaceRaised` | `#383A40` | `#F2F3F5` | Card, input, dialog |
| `surfaceSelected` | `#404249` | `#E8EAFD` | Hàng được chọn |
| `primary` | `#5865F2` | `#5865F2` | Nút chính, ngày được chọn |
| `onPrimary` | `#FFFFFF` | `#FFFFFF` | Chữ trên nút primary |
| `onSurface` | `#F2F3F5` | `#1E1F22` | Nội dung chính |
| `onSurfaceVariant` | `#B5BAC1` | `#4E5058` | Nội dung phụ |
| `outline` | `#6D6F78` | `#80848E` | Biên/focus có ý nghĩa thao tác |
| `divider` | `#3F4147` | `#E3E5E8` | Phân cách trang trí |
| `link` | `#9BA5FF` | `#4752C4` | Link trong nội dung |
| `error` | `#FF8A8A` | `#B42332` | Lỗi và quá hạn |
| `warning` | `#F3C969` | `#845900` | Cảnh báo lịch bận |
| `success` | `#69D6A0` | `#167348` | Hoàn tất |

`primary` dùng cho nền nút và lựa chọn. Chữ/link nhỏ trên nền nội dung dùng token `link`. Khi triển khai phải đo tương phản các cặp foreground/background thực tế sau opacity và overlay, đạt 4.5 với chữ thường và 3 với thành phần điều khiển. Mỗi màu trạng thái có label hoặc icon đi kèm.

Theme mặc định là Tối. Cài đặt cho chọn Tối/Sáng, áp dụng ngay và khôi phục sau mở app. Lựa chọn lưu cục bộ bằng SecureStore hiện có, tách khóa khỏi token đăng nhập. Khi đăng xuất, bộ xử lý xóa phiên vẫn giữ preference giao diện trên thiết bị.

### 2.2 Kích thước và chữ

| Nhóm | Quy ước |
|---|---|
| Spacing | 4, 8, 12, 16, 24, 32 dp, lấy từ token hiện có |
| Font | Font hệ thống Android hỗ trợ tiếng Việt, map đầy đủ Paper variants |
| Chữ nội dung | 16sp, line height 22–24sp, metadata 12–13sp |
| Tiêu đề | Trang 22sp/700, kênh 18sp/600, section 14sp/600 |
| Touch target | Tối thiểu 48×48dp cho nút/icon, khoảng cách thao tác tối thiểu 8dp khi phù hợp |
| Bo góc | Input/hàng chọn 8–12dp, card 12–16dp, lịch tháng 24dp, ngày chọn hình tròn |
| Rail | Rộng khoảng 72dp, avatar 44–48dp, vùng bấm 56dp |
| Footer | 4 mục, chiều cao nội dung khoảng 64dp cộng safe-area bottom |
| Motion | Drawer 180–240ms, ưu tiên translate/opacity, hỗ trợ giảm chuyển động |

Màu nền tạo phân cấp bề mặt, bóng chỉ dùng ở overlay cần tách lớp. Ảnh bìa dự án/hồ sơ có thể dùng màu nền và chữ viết tắt ở giai đoạn đầu. Việc upload ảnh bìa cần được tách thành task riêng nếu chọn triển khai sau.

## 3. App shell sau đăng nhập

```text
AppShell trong nhóm (app), có route guard
├─ Vùng nội dung theo Expo Router
│  ├─ Trang chủ
│  ├─ Lịch deadline
│  ├─ Thông báo
│  ├─ Cá nhân và cài đặt
│  ├─ Dự án → danh sách kênh
│  ├─ Bảng công việc → task → chỉnh sửa
│  ├─ Danh sách chat cá nhân → đoạn chat
│  └─ Lịch cá nhân → form sự kiện
├─ Footer dùng chung
└─ Drawer dùng chung qua Portal
   ├─ Rail gồm chat, DIRECT gần đây, dự án và dấu cộng
   └─ Danh sách dự án/chat hoặc kênh theo ngữ cảnh
```

Expo Router là nguồn điều hướng. Drawer chỉ giữ trạng thái trình bày mở/đóng. `activeProjectId`, `boardId`, `conversationId` được suy ra từ route và dữ liệu resource. Có thể nhớ dự án vừa mở cho phím tắt, nhưng deep-link luôn thiết lập lại ngữ cảnh đúng từ server.

### 3.1 Drawer và thanh trái

1. Nút đầu mở danh sách toàn bộ DIRECT, có tổng unread.
2. Hiện tối đa 3 DIRECT đã có hoạt động gần nhất. Sắp theo tin cuối, fallback `createdAt`, dùng id để ổn định khi bằng thời gian. Có ít hơn 3 thì render đúng số hiện có.
3. Dải phân cách rồi danh sách toàn bộ dự án user đang tham gia. Dự án đang chọn có dấu chỉ thị hình học và accessibility state.
4. Nút cộng mở sheet Tạo dự án/Tham gia bằng mã. Email là kênh nhận lời mời của người được mời, họ tham gia từ mã/link nhận được.
5. Nội dung drawer bên cạnh rail hiển thị các kênh của dự án đang chọn hoặc danh sách DIRECT khi chọn nút chat.

Trên điện thoại, drawer phủ nội dung khi mở và dành một vùng scrim đủ bấm để đóng. Khi đóng, nội dung nhận toàn bộ chiều rộng. Nút menu trên header luôn truy cập được. Trên tablet có đủ chiều rộng có thể giữ drawer ghim mở bằng cùng cấu trúc component sau khi QA layout.

Vuốt mở từ vùng mép trong khoảng 24dp, có ngưỡng để phân biệt với cuộn. Đóng bằng vuốt ngược, chạm scrim, Back hoặc nút đóng. Cử chỉ Kanban bắt đầu trong nội dung và thao tác chọn ngày trong lịch được ưu tiên đúng vùng. Khi bàn phím mở hoặc một dialog đang có focus, thao tác vuốt drawer tạm nhường cho modal hiện tại.

### 3.2 Footer và nút Back

| Mục | Điểm đến | Nhãn |
|---|---|---|
| Nhà | Danh sách deadline gần nhất | Trang chủ |
| Lịch | Deadline của mình qua mọi dự án | Lịch deadline |
| Chuông | Trung tâm thông báo | Thông báo |
| Avatar | Hồ sơ và các lựa chọn | Cá nhân |

Footer dùng chung trên các màn sau đăng nhập, bao gồm trang dự án, bảng và chat. Khi bàn phím mở, footer thu lại để composer/form nằm trên bàn phím. Modal toàn màn hình có nút đóng và quay lại màn gọi. Nếu đang ở màn project/chat/task thì footer vẫn có thể dẫn về 4 điểm đến toàn cục, dự án được mở qua thanh trái.

Back lần lượt đóng dialog, drawer, rồi pop route. Từ deep-link lúc app chưa chạy, Back về trang dự án hoặc Trang chủ có ngữ cảnh rõ. Hết phiên chuyển đến login bằng replace và xóa cache dữ liệu user.

## 4. Trang chủ và dự án

### 4.1 Trang chủ

Header Trang chủ với menu mở drawer. Hiển thị các nhóm Quá hạn, Hôm nay, Sắp tới 7 ngày bằng danh sách gọn. Mỗi hàng gồm tên task, tên dự án/bảng, thời hạn và trạng thái, nhấn mở task.

Khi cả ba nhóm trống, dùng một khung thông báo ngắn “Bạn chưa có công việc đến hạn gần đây”. Khi có task, danh sách sử dụng vùng nội dung. Thống kê cá nhân truy cập từ menu Cá nhân, thống kê dự án từ menu dự án.

### 4.2 Trang dự án

Header gồm tên dự án, mô tả rút gọn và số thành viên, dùng ảnh/màu đại diện riêng của app. Nhấn tên/mũi tên mở thông tin và cài đặt dự án theo quyền. Một nút Thêm thành viên mở sheet có tab Mã mời/Email cho OWNER/ADMIN. Thành viên còn lại xem danh sách thành viên qua số lượng ở header.

Nội dung chính gồm nhóm Kênh chat và Bảng công việc, mỗi nhóm có nút thêm cho OWNER/ADMIN. Chọn kênh mở chat, chọn bảng mở task board. Menu dự án vẫn truy cập được nhãn, thống kê và nhật ký theo quyền.

Form Tạo dự án và Sửa dự án dùng chung component, có dữ liệu ban đầu và nhãn hành động tương ứng. Luồng xóa dự án có xác nhận tên dự án.

## 5. Bảng công việc

- Header có tên dự án và tên bảng, bấm dự án để về danh sách kênh. Trên điện thoại dùng breadcrumb rút gọn, tên đầy đủ có trong accessibility label.
- Bộ chọn Việc của tôi/Cả nhóm và tìm kiếm theo tiêu đề/mô tả. Bảng/Danh sách là hai lựa chọn có nhãn hoặc tooltip trợ năng.
- 4 chip trạng thái Cần làm, Đang làm, Chờ nghiệm thu, Đã nghiệm thu có số lượng và lọc danh sách. Số đếm tính từ tập task trong bảng sau bộ lọc người/tìm kiếm, trước lọc trạng thái.
- Kanban cuộn ngang theo cột, card có tiêu đề, deadline, avatar assignee và nút Chuyển. Chế độ danh sách nhóm theo trạng thái với cùng card.
- Các task chưa gán người vẫn hiển thị trong trạng thái đang có, kèm nhãn Chưa có người thực hiện.
- Nút Chuyển mở member picker nhiều lựa chọn, hiển thị lịch bận theo khoảng task, trường lý do và nút Xác nhận. Chi tiết ở tài liệu 03 và 04.
- Nút tạo task nằm trong vùng an toàn phía trên footer. Việc đổi trạng thái dùng được qua menu để phục vụ người khó thao tác kéo thả.

## 6. Lịch tháng theo mẫu bổ sung

Dùng chung `MonthCalendar` cho màn Lịch deadline và Lịch cá nhân. Component nhận tháng, ngày chọn, các marker theo ngày và callback. Việc lấy dữ liệu nằm ở hooks của màn hình.

| Thành phần | Thiết kế |
|---|---|
| Khung | Card bo góc 24dp, nền `navigationSurface`, padding 16dp, co theo chiều rộng màn |
| Header | Mũi tên trái, “Tháng 12 năm 2026”, mũi tên phải. Mỗi nút có vùng bấm 48dp |
| Thứ | T2, T3, T4, T5, T6, T7, CN, tuần bắt đầu thứ Hai |
| Ngày | Lưới 7 cột, 5–6 hàng tùy tháng, ô vuông đủ vùng chạm, ngày ngoài tháng dùng text phụ |
| Ngày chọn | Vòng tròn nền `primary`, chữ `onPrimary` |
| Hôm nay | Viền tròn hoặc chấm nhỏ có nhãn trợ năng, phân biệt được với ngày đang chọn |
| Marker | Tối đa 3 chấm dưới ngày, nhiều hơn hiện dấu cộng nhỏ, kèm tổng số trong nhãn trợ năng |
| Lịch deadline | Chấm theo nhóm quá hạn/đến hạn/hoàn thành, legend khi có nhiều loại |
| Lịch cá nhân | Chấm bận và sự kiện chỉ ghi chú, nhãn chi tiết nằm trong agenda |
| Theme sáng | Khung xám nhạt, nền trang trắng, chữ tối, ngày chọn vẫn theo token primary |

Mẫu ảnh được mở rộng thành lưới đủ vùng bấm trên màn 320dp. Chiều cao card tăng theo số tuần, text lớn vẫn đọc được. Lịch tháng cuộn trong trang, agenda ngày được chọn đặt ngay dưới, có nút Hôm nay để quay nhanh. Đổi tháng giữ hoặc chọn lại ngày hợp lệ trong tháng đang xem.

Mỗi marker được tính theo ngày địa phương. Sự kiện qua đêm hiện ở mọi ngày bị giao nhau. Deadline được đánh dấu vào ngày đến hạn. Người dùng nhìn rõ tiêu đề Lịch deadline hoặc Lịch cá nhân để biết nội dung đang xem.

## 7. Chat, thông báo và cá nhân

### 7.1 Đoạn chat

Header có tên kênh hoặc tên người chat và một nút cài đặt. Tin nhắn xếp theo hàng căn trái, avatar đầu cụm, tên và thời gian phía trên. Tin liên tiếp của cùng tác giả có thể gộp khoảng cách, tin của mình được phân biệt bằng nhãn/bề mặt nhẹ.

Long-press mở reply, chọn reaction và sao chép. Reaction có emoji, số người và trạng thái mình đã chọn. Composer gồm emoji, dấu cộng chọn Ảnh/Tệp, input và Gửi. Preview tệp có tiến trình và nút gỡ. Nút về cuối hiện khi người dùng đang đọc tin cũ, có số tin mới.

Cài đặt kênh dự án hiển thị thành viên theo dự án, nội dung Media/Liên kết/Tệp, mute cá nhân, đổi tên và xóa theo quyền. Mục Lịch thông báo của bot mở danh sách lịch. Cài đặt DIRECT có thông tin người kia, mute và media/link/file. Tên DIRECT lấy từ hồ sơ người kia.

### 7.2 Thông báo

Header Thông báo có nút chuông bật/tắt push. Nhấn đổi preference và hiện phản hồi rõ. Thao tác Đọc tất cả nằm trong thanh hành động danh sách. Trạng thái trống dùng icon nguyên bản và một câu tiếng Việt ngắn, màu theo theme.

### 7.3 Cá nhân và cài đặt

Trang Cá nhân có avatar/tên, trạng thái tự đặt, nút Sửa trạng thái, Sửa hồ sơ, Giới thiệu, Tham gia từ ngày, hàng Lịch cá nhân và Thống kê cá nhân. Trạng thái có hạn tự xóa tùy chọn, hiển thị theo thời hạn từ server.

Nút bánh răng mở Cài đặt ứng dụng, gồm Tối/Sáng, thông báo push, đổi mật khẩu và đăng xuất. Preference push dùng chung với nút chuông ở màn Thông báo. Nội dung nhập như giới thiệu và trạng thái được giới hạn độ dài và hiển thị an toàn dạng text.

## 8. Kiểm tra UI khi triển khai

Test ít nhất ở 320dp, 360–412dp và tablet, trên cả theme tối/sáng. Kiểm tra font scale tới 200%, TalkBack, focus modal, bàn phím tiếng Việt, Android Back và safe-area/system bar. Footer, composer và nút tạo cần có khoảng đệm từ kích thước đo thực tế.

Drawer và danh sách chat có thể dùng Gesture Handler/Reanimated hiện có. Chỉ bổ sung dependency drawer khi đối chiếu được với Expo đang khóa trong `package-lock.json`. Luồng loading/cold start dùng lại `ServerWakeBanner`, tránh làm mất dữ liệu form khi retry.

## 9. Bổ sung triển khai ngày 10/12/2026

Theo phản hồi mới, bộ biểu tượng điều hướng/hành động chuyển sang Ionicons outline nét bo tròn, dùng renderer chung của Paper, không thêm dependency. Dấu # tiếp tục là ký hiệu văn bản của kênh. Icon trang trí ẩn khỏi cây trợ năng; nút giữ nhãn tiếng Việt.

Drawer trượt 220ms khi mở, 180ms khi đóng, kéo ngược theo ngón tay; Reanimated tôn trọng Reduce Motion hệ thống. Đổi dự án ở rail giữ panel mở để chọn kênh/bảng. Từ 960dp, cùng panel được ghim bên trái rộng 312dp và có thể thu lại bằng nút đóng, mở lại qua menu. Phone có scrim và Back đóng drawer. Footer thu khi bàn phím mở.

Cho phép xoay màn hình qua orientation=default. Bộ lọc bảng giới hạn tối đa 55% chiều cao nội dung và cuộn độc lập để chữ lớn/màn thấp vẫn còn vùng task. Bốn trạng thái có số đếm trước lọc trạng thái; Bảng/Danh sách có nhãn. Task card phẳng, giảm bóng. Home trống là khung thông báo gọn, danh sách được giới hạn chiều rộng đọc.

Màu chữ trạng thái/ưu tiên tách khỏi màu chấm. Đã đo tương phản trên nền chip thực tế ở cả theme, tối thiểu 4.54:1 trong các cặp đã kiểm. Paper primary trên theme tối dùng link sáng để input/nút chữ đọc được; brandPrimary giữ #5865F2 cho nút chính, rail và ngày chọn.
