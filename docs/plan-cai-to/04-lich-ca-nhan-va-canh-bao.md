# Lịch cá nhân, lịch deadline và cảnh báo khi giao việc

## 1. Hai điểm vào lịch

| Màn hình | Điểm vào | Dữ liệu | Thao tác |
|---|---|---|---|
| Lịch deadline | Footer | Task mình được giao trong các dự án đang tham gia, đánh dấu theo deadline | Chọn ngày, xem task, mở task, lọc project |
| Lịch cá nhân | Trang Cá nhân | Sự kiện do chính mình tạo, gồm thuộc tính báo bận | Tạo/sửa/xóa khoảng thời gian và ghi chú riêng |

Hai màn dùng cùng component tháng theo tài liệu 02. Agenda ở mỗi màn thể hiện loại dữ liệu của màn đó. Lịch cá nhân đã có CRUD trong backend, đợt này mở rộng thành dữ liệu phục vụ cảnh báo giao việc.

## 2. Sự kiện cá nhân

### 2.1 Dữ liệu và form

| Trường | Luật |
|---|---|
| Tiêu đề | Bắt buộc, trim, 1–200 ký tự |
| Mô tả | Tùy chọn, tối đa 2000 ký tự, chỉ chủ sở hữu xem |
| Bắt đầu/kết thúc | ISO-8601 có offset, lưu TIMESTAMPTZ, bắt đầu trước kết thúc |
| Báo bận khi giao việc | Boolean `blocksAssignment`, mặc định bật cho sự kiện mới |
| Task liên kết | Tùy chọn, tiếp tục kiểm actor được đọc task |
| Version | Trả trong DTO và bắt buộc khi sửa/xóa từ client mới |

Sự kiện cũ được backfill `blocksAssignment=false`. Người dùng có thể bật từng sự kiện cũ sau khi xem lại. Quyết định này tránh tự động chia sẻ khoảng thời gian của các ghi chú cá nhân đã tạo trước đợt cải tổ.

Một user có thể tạo các lịch bận giao nhau. UI đánh dấu giao nhau để chủ lịch biết, backend vẫn lưu khi thời gian hợp lệ. Khi chia sẻ free/busy, những khoảng giao hoặc liền nhau được gộp thành khoảng bận tối giản.

Mốc hiển thị mặc định theo `APP_TIMEZONE=Asia/Ho_Chi_Minh`. Form hiển thị múi giờ nghiệp vụ gần bộ chọn thời gian. Bản đầu nhập từng sự kiện cá nhân, lịch lặp tuần được triển khai trong phạm vi bot theo tài liệu 05.

### 2.2 Truy vấn khoảng thời gian

Tất cả query lịch dùng khoảng nửa mở `[from, to)` và công thức overlap sau.

```sql
start_time < :to AND end_time > :from
```

Ví dụ lịch bận 09/12 từ 13h đến 15h giao với task 14h–16h. Task bắt đầu đúng 15h tiếp giáp lịch đó và có thể được xem là rảnh ở mốc 15h. Sự kiện bắt đầu hôm trước và kết thúc sáng hôm sau được tìm thấy khi xem lịch ngày hôm sau.

Backend kiểm `from < to`, giới hạn một lần kiểm tra tối đa 93 ngày và 50 thành viên. Các giới hạn này là thông số đề xuất cho quy mô nhóm nhỏ, phải dùng chung ở DTO/schema và hiển thị lỗi tiếng Việt.

## 3. Cảnh báo bận trong member picker

### 3.1 Khoảng task dùng để kiểm tra

| Dữ liệu task | Khoảng kiểm tra | Nhãn UI |
|---|---|---|
| Có `startDate < deadline` | `[startDate, deadline)` | Kiểm tra theo khoảng thực hiện dự kiến |
| Chỉ có deadline | Cả ngày địa phương chứa deadline | Kiểm tra trong ngày đến hạn |
| Chỉ có startDate | Cả ngày địa phương chứa startDate | Kiểm tra trong ngày bắt đầu |
| Hai mốc bằng nhau | Cả ngày địa phương chứa mốc đó | Kiểm tra trong ngày đã chọn |
| Thiếu cả hai | Chưa gửi query availability | Chọn thời gian công việc để xem lịch bận |
| Khoảng trên 93 ngày | Chia thành các cửa sổ tối đa 93 ngày khi tải chi tiết từng người | Có thông báo đang tải từng khoảng, giữ khả năng giao việc |

Khoảng thực hiện task có thể kéo dài nhiều ngày. UI trình bày rõ đây là thông tin giao nhau trong khoảng dự kiến để người giao việc tự cân nhắc. Các ngày chưa xác định đủ thời gian vẫn có nhãn giới hạn của phép kiểm tra.

### 3.2 Luồng thao tác

1. Mở form tạo/sửa task hoặc bấm Chuyển trên card. Lấy member list của project.
2. Tính khoảng kiểm tra từ các trường thời gian đang có trong form, dùng TanStack Query theo project/range/user ids.
3. Với mỗi thành viên, hiển thị Rảnh trong khoảng kiểm tra, Có lịch bận hoặc Đang kiểm tra. Nhấn một người xem các khoảng bận đã được gộp.
4. Tick một người đang bận vẫn cập nhật lựa chọn bình thường. Hiển thị inline “Thành viên này có lịch cá nhân từ 14h đến 16h ngày 09/12” và giữ nút Xác nhận hoạt động.
5. Khi đổi ngày/giờ task, invalidate phép kiểm tra cho draft mới và bỏ kết quả của draft cũ khỏi nhãn hiện tại.
6. Trước khi lưu, thực hiện một lần refetch availability với timeout giới hạn. Nếu lỗi, hiện “Chưa kiểm tra được lịch bận” cùng Retry và Tiếp tục giao việc.
7. Lưu task/gán người qua API task như thường. Quyền, version, assignee và reason vẫn được backend kiểm tra độc lập.

Query key dự kiến là `['availability', projectId, from, to, sortedUserIds]`, `staleTime` tối đa 15 giây, cache xóa khi logout. UI hiện thời điểm kiểm tra gần nhất. Cảnh báo là ảnh chụp dữ liệu tại thời điểm kiểm tra, user vẫn có thể cập nhật lịch sau đó.

## 4. Phân quyền và mức dữ liệu chia sẻ

Chủ sự kiện được đọc toàn bộ và sửa/xóa lịch của mình. Đồng đội có role MEMBER trở lên trong project chỉ được yêu cầu free/busy của các user đang là thành viên cùng project. API kiểm cả actor và từng user id qua public service project.

DTO free/busy chỉ trả `userId`, các `busyIntervals` và `checkedAt`. Nội dung title, description, taskId, event id và thông tin dự án khác được giữ trong DTO lịch cá nhân của chủ sở hữu. Kết quả gộp mọi lịch báo bận của người được kiểm tra vì đó là lịch cá nhân xuyên dự án.

Nếu một target không còn là thành viên, API trả lỗi assignee không hợp lệ để client tải lại danh sách. Người ngoài project bị từ chối trước khi query lịch. Các lần gọi có phạm vi thời gian quá rộng hoặc danh sách user quá lớn trả validation error.

## 5. Thiết kế service và dependency

Đặt `AvailabilityService` trong module schedule, chỉ đọc repository schedule của chính module và gọi public service project để kiểm quyền. Luồng availability nằm ở endpoint riêng. API ghi task tiếp tục do `TaskService` xử lý và client hiển thị cảnh báo dựa trên query riêng.

`ScheduleService` hiện gọi `TaskService` để kiểm task liên kết. Cách tách availability khỏi thao tác ghi task cho phép giữ dependency một chiều đang có, đồng thời áp dụng được cảnh báo cho form tạo và chuyển người thực hiện.

Query overlap được dùng chung cho lịch cá nhân, markers và free/busy, kèm điều kiện `blocks_assignment=true` ở free/busy. `StatsRepository` xem sự kiện hôm nay cũng cần sửa sang overlap để số liệu khớp lịch qua đêm.

## 6. Lịch deadline qua mọi dự án

Bổ sung `GET /me/deadlines?from=&to=` trả các task actor đang được giao, có deadline trong `[from,to)`, project còn hoạt động và actor vẫn là thành viên. Task con checklist được loại khỏi danh sách lịch chính.

DTO có task id/title/status/priority/deadline, project id/name và board id/name. Tháng hiển thị trọn các ngày đầu/cuối tuần ngoài tháng, vì vậy query phải bao phủ toàn bộ lưới đang nhìn. Đổi tháng tải dữ liệu tháng đó bằng query key theo range.

Mặc định lịch hiển thị task chưa DONE, có bộ chọn Hiện công việc đã nghiệm thu. Bộ lọc project thực hiện phía client từ kết quả trong khoảng. Task vừa đổi deadline, trạng thái, assignee hoặc board sẽ invalidate cả lịch deadline và Trang chủ.

## 7. Kiểm thử nghiệp vụ và UI

| Trường hợp | Kết quả cần đạt |
|---|---|
| Sự kiện nằm hoàn toàn trong khoảng task | Trả khoảng bận |
| Sự kiện bao trùm toàn bộ task | Trả khoảng bận |
| Sự kiện bắt đầu trước ngày xem và kết thúc trong ngày | Hiện trên tháng/agenda/free-busy |
| Sự kiện kết thúc đúng lúc task bắt đầu | Kết quả rảnh theo khoảng nửa mở |
| Nhiều lịch giao nhau | Gộp khoảng bận, giữ toàn bộ sự kiện trong lịch chủ sở hữu |
| `blocksAssignment=false` | Hiện lịch riêng và bỏ khỏi free/busy |
| User bị gỡ khỏi project | Actor mất quyền query hoặc target bị loại do membership |
| Target có lịch trong project khác | Chỉ chia sẻ khoảng giờ, DTO giữ dữ liệu tối giản |
| API availability timeout | UI cho retry hoặc tiếp tục gán |
| Tick người đang bận | Chọn được, lưu được khi các luật task hợp lệ |
| Task chỉ có deadline | Cảnh báo có nhãn kiểm tra theo ngày |
| Sửa lịch trên thiết bị thứ hai | Refetch trước lưu lấy dữ liệu mới, timestamp kiểm tra đổi |
| Sự kiện cũ sau migrate | `blocksAssignment=false`, dữ liệu gốc còn đủ |
| Theme tối/sáng và chọn ngày | Chấm, ngày chọn và agenda đọc được ở cả hai theme |


## 8. Làm rõ mô hình lịch cá nhân (14/12/2026)

`GET /schedule/events` là **một lịch cá nhân duy nhất** của người dùng, tổng hợp theo truy vấn từ hai nguồn: sự kiện do chính người dùng đặt (`PERSONAL_EVENT`) và các task chưa xong đang được giao cho người đó (`TASK`). Task không được sao chép sang `schedule_events`; sửa ngày, trạng thái hoặc assignee của task phản ánh vào lịch ngay.

Khoảng thời gian của task giữ quy tắc nửa mở `[startTime,endTime)`. Task có cả bắt đầu và hạn dùng khoảng thực hiện. Task chỉ có một mốc dùng cả ngày địa phương chứa mốc đó. Checklist con không xuất hiện như một mục lịch riêng.

Availability dùng cùng dữ liệu tổng hợp này. Với mỗi target, khoảng bận gồm sự kiện cá nhân có `blocksAssignment=true` và task đang được giao đúng cho target; các task của người khác không bị gắn nhầm. Kết quả gộp các khoảng giao hoặc liền nhau và chỉ trả `userId/startTime/endTime`. Đây là gợi ý; task mới vẫn được tạo nếu các quy tắc giao việc khác hợp lệ.

`GET /me/deadlines` tiếp tục là màn riêng, chỉ tổng hợp deadline của task được giao trong dự án. Màn này không thay thế lịch cá nhân.
