# Lộ trình triển khai và kiểm thử

## 1. Cách chia giai đoạn

Đây là kế hoạch công việc mới nối tiếp mobile phase 1–2 và QA tháng 11. Mỗi giai đoạn hoàn tất backend, app, migration, test và tài liệu cần thiết cho các luồng của giai đoạn đó. Bảng dưới giữ phạm vi task ban đầu; tiến độ hiện hành và bằng chứng kiểm thử ghi ở các mục nhật ký cuối tài liệu. G0–G6 đã có code; G7 đang nghiệm thu thiết bị/APK.

Ước lượng là ngày công tập trung của một người đã quen codebase, có môi trường build và dữ liệu kiểm thử. Chưa gán ngày lịch vì nhóm chưa cung cấp năng lực và hạn bàn giao. Tổng dự kiến 32–47 ngày công, gồm phần tích hợp và QA, cần cập nhật sau G1.

| Giai đoạn | Ước lượng | Kết quả bàn giao | Phụ thuộc |
|---|---|---|---|
| G0 xác lập baseline | 1–2 ngày | Kiểm kê luồng hiện có, fixture V6, đo UI và chốt contract | — |
| G1 theme và app shell | 4–6 ngày | Tối/Sáng, drawer toàn cục, footer, Trang chủ, lịch tháng dùng chung | G0 |
| G2 nhiều kênh và bảng | 6–8 ngày | Dự án, GROUP nhiều kênh, board, task chuyển người có lý do | G1 |
| G3 lịch cá nhân và cảnh báo | 4–6 ngày | Lịch cá nhân, lịch deadline, availability trong member picker | G2 |
| G4 chat hoàn thiện | 5–7 ngày | DIRECT có dự án chung, 3 lối tắt, attachment/reaction/media, bảo vệ realtime | G2, dùng cảnh báo G3 khi liên quan task |
| G5 bot theo lịch | 5–8 ngày | Rule, preview, occurrence, scheduler, delivery và card bot | G4 |
| G6 hồ sơ, email và push preference | 3–4 ngày | Trang Cá nhân, cài đặt, mute/push, lời mời email | G1, G2, nối preference vào G5 |
| G7 tích hợp và nghiệm thu | 4–6 ngày | APK kiểm thử, migration được diễn tập, checklist đầy đủ | G3–G6 |

G6 có thể được kéo lên trước G5 để push preference sẵn cho luồng bot. Backend cần chặn push theo preference trước khi phát hành tính năng bot ra người dùng.

## 2. Danh sách task triển khai

### G0 và G1

| Mã task | Công việc | File/khu vực dự kiến | Hoàn tất khi |
|---|---|---|---|
| P00 | Kiểm baseline test và seed dữ liệu V6 | backend tests, mobile tests, fixture test | Có kết quả test và kịch bản migrate lặp lại được |
| P01 | Thay theme và tạo preference Tối/Sáng | theme/tokens.ts, paperTheme.ts, app/_layout.tsx, store | Theme áp dụng cả Portal/dialog, lưu qua restart |
| P02 | AppShell, footer và drawer | app/(app)/_layout.tsx, (tabs)/_layout.tsx, components/navigation | Mọi màn app mở drawer được, Back/deep-link giữ ngữ cảnh |
| P03 | Home theo danh sách deadline | (tabs)/today.tsx, TaskBriefCard, StateView | Trống gọn, có task hiện các nhóm và mở đúng task |
| P04 | MonthCalendar theo mẫu | components/MonthCalendar, theme, constants | Ngày chọn/chấm/qua tháng/font scale đúng hai theme |

### G2

| Mã task | Công việc | File/khu vực dự kiến | Hoàn tất khi |
|---|---|---|---|
| P05 | Migrate default channel/board và API | chat, task, db/migration | V6 upgrade và DB trống đều validate, dữ liệu giữ đúng |
| P06 | Project screen và form dự án chung | projects/[id]/index.tsx, new/settings, features/projects | Mở được kênh/bảng và tạo/sửa dự án cùng form |
| P07 | Board CRUD theo quyền | task/TaskBoard*, api/tasks, features/tasks | ADMIN+ tạo/đổi tên/xóa board rỗng |
| P08 | Bảng/Danh sách, bộ lọc, card | projects/[id]/kanban.tsx, KanbanBoard, TaskCard | BoardId chính xác, bộ lọc và 4 trạng thái khớp |
| P09 | Chuyển assignee có lý do/version/receipt | TaskService, DTO, TaskForm, member picker | PATCH task và assignee cùng luật, retry/concurrent an toàn |

### G3

| Mã task | Công việc | File/khu vực dự kiến | Hoàn tất khi |
|---|---|---|---|
| P10 | Lịch cá nhân báo bận và overlap | schedule service/repository/DTO, schemas/schedule | CRUD ownership, dữ liệu cũ giữ default false, qua đêm đúng |
| P11 | Availability API và picker | schedule/AvailabilityService, project public services, hooks | Khoảng bận tối giản, tick người bận vẫn giao được |
| P12 | API lịch deadline và giao diện | stats, api/stats, màn calendar | Hiển thị deadline mọi project actor còn tham gia |

### G4 và G5

| Mã task | Công việc | File/khu vực dự kiến | Hoàn tất khi |
|---|---|---|---|
| P13 | DIRECT eligibility và candidates | project services, ChatService, chat/new | Kiểm dự án chung server, khóa gửi hội thoại cũ theo D02 |
| P14 | 3 lối tắt và phòng chat căn trái | drawer, ConversationRow, MessageBubble, chat/[id] | 0–4 hội thoại hiển thị đúng, giữ vị trí cuộn/reply |
| P15 | Token reconnect và quyền STOMP | api/ws.ts, WebSocketConfig, chat access | Hết hạn token nối lại được, user mất quyền ngừng nhận frame |
| P16 | Reaction và attachment có scope | chat, file authorizer, API files/chat, composer | Retry một tin, reaction đúng, file ngoài quyền bị chặn |
| P17 | Cài đặt kênh, media/link/file, mute | chat settings routes/hooks, ChatService | Quản lý theo role, thông tin theo đúng conversation |
| P18 | Rule/preview/occurrence | chat/reminder, migrations, schema/form mobile | Tuần bắt đầu giữa tuần và số tuần cho preview đúng |
| P19 | Scheduler nguyên tử và delivery | chat/reminder worker, NotificationService | Concurrent/restart không trùng card, có retry và trạng thái |
| P20 | Card bot và màn quản lý lịch | MessageBubble hoặc MessageRow, BotEventCard, reminders screens | Tạo/sửa/pause/resume/cancel xem được kết quả |

### G6 và G7

| Mã task | Công việc | File/khu vực dự kiến | Hoàn tất khi |
|---|---|---|---|
| P21 | Profile và custom status | user DTO/service, profile screen, constants | About me/status/ngày tham gia đúng, hết hạn status được áp dụng |
| P22 | Push preference toàn app | notification, profile/settings, notifications tab, push helper | Chuông và cài đặt đồng bộ, OS permission được xử lý |
| P23 | Email invite | InviteService, DTO/migration, SMTP, invite sheet | Gửi/retry/revoke/join đúng email và rate limit |
| P24 | Cập nhật contract và Bruno | docs/plan-backend/02,03,05, docs/plan-app, bruno | Request mới có assertions cả happy path/forbidden |
| P25 | QA thiết bị và APK | mobile build, checklist QA | Toàn bộ R01–R18 có bằng chứng nghiệm thu |
| P26 | Diễn tập phát hành và khôi phục | docs/plan-deploy/03, staging DB | Migrate V6, smoke, restart và recovery chạy được |

## 3. Các điểm cần kiểm chứng sớm

| Điểm | Cách giải quyết trong giai đoạn |
|---|---|
| Drawer xung đột gesture Kanban và Android Back | P02 dựng prototype shell trên màn Kanban hiện có trước khi đổi mọi route |
| Dữ liệu nhiều GROUP ảnh hưởng repository cũ | P05 đổi truy vấn chọn default, test nhiều kênh trước khi mở nút tạo kênh |
| File DIRECT cần quyền riêng | P16 kiểm cả route generic file và media API bằng tài khoản thứ ba |
| Scheduler trên hosting ngủ | P19 đo đường restart/grace, ghi yêu cầu hosting luôn chạy nếu cần đúng giờ |
| Scope mời email đã từng cắt | P23 dùng quyết định phạm vi đã ghi ở README, cập nhật spec hiện hành cùng implementation |
| DB schema với array weekday và nullable sender | P18 test PostgreSQL 16 + Hibernate validate trước tích hợp UI |

## 4. Ma trận test backend

| Nhóm | Unit test bằng Mockito/Clock | Integration bằng Testcontainers PostgreSQL |
|---|---|---|
| Channel/board | Role 4 cấp, tên trùng, default, board còn task, task khác project | Unique active/default, backfill V6, composite FK |
| Assignee | Diff nhiều user, reason khi gỡ, version, request id/body, notify người mới | Hai request cạnh tranh, receipt nguyên tử, audit/notification rollback |
| DIRECT | Tạo/gửi có dự án chung, mất membership, lịch sử cũ, VIEWER | Idempotent cặp user và create concurrent |
| Availability | Ownership, role, target membership, range, phép gộp | Overlap query đủ các trường hợp biên/qua đêm |
| Lịch deadline | Membership/project soft delete, ngày địa phương, includeDone | Query theo range, loại checklist, board metadata |
| Chat | Reply sai conversation, attachment scope/owner, allowlist reaction | Unique message/client id, attach transaction, cursor bằng timestamp |
| File | Authorizer theo scope, temp owner, xóa tệp tạm | Quyền tải generic/direct/project và dữ liệu cũ |
| Bot | Tuần hữu hạn, start giữa tuần, timezone/DST, lead, state, role | Atomic occurrence/message/notification, 2 worker, edit/send race |
| Delivery | Mute/global preference, retry giới hạn, no-op, revoked membership | Dedupe occurrence/user, retry sau restart, rollback trước commit |
| Profile/invite | Độ dài, xóa status, email mismatch, hết hạn, cooldown | Unique request, SMTP mocked after commit, role thật khi join lại |
| STOMP | Destination validation, send/read cùng service rule | User ngoài quyền SUBSCRIBE/SEND, mất quyền khi socket còn mở |

Tất cả public method có Javadoc tiếng Việt và `@reference` tới đặc tả đã cập nhật. Các test dùng clock cố định khi liên quan thời gian để tránh phụ thuộc ngày chạy CI.

## 5. Test mobile và QA thủ công

### 5.1 Các regression test cần thêm theo tính năng

- Theme preference và ánh xạ token, bao gồm Dialog/Portal và cả hai lựa chọn màu.
- Drawer/Back/deep-link, chuyển project khi đang xem task/chat và logout xóa dữ liệu user.
- Recent DIRECT với 0, 1, 2, 3 và 4 cuộc chat, sắp xếp ổn định khi bằng timestamp.
- MonthCalendar với tháng 28/29/30/31 ngày, tuần bắt đầu thứ Hai, 6 hàng, selected/today/marker, font lớn.
- Zod form task/reason, calendar/timezone/range, bot weekCount/weekday/lead, profile/email.
- Member picker thể hiện bận, đổi thời gian bỏ kết quả cũ và availability lỗi vẫn cho tiếp tục gán.
- Message row căn trái, reply/attachment, bot nullable sender, reaction update, lịch sử cùng createdAt/id.
- Cache nhận trùng WS/REST, optimistic message dùng lại clientMessageId và giữ attachment khi gửi lại.
- Badge/read cursor chỉ tiến, chat đang đọc tin cũ giữ unread, reconnect dùng access token mới.
- Chuông toàn app, mute conversation, OS chặn quyền và deep-link notification khi app cold start.

### 5.2 Kịch bản nghiệm thu nhiều tài khoản

Dùng fixture A là OWNER, B là MEMBER, C là VIEWER và D ở ngoài project. Sau đó cho B một project khác với A để kiểm trường hợp có nhiều project chung.

1. A tạo project, tạo hai kênh chat và hai bảng. A gửi lời mời mã/email, B tham gia từ điện thoại thứ hai.
2. A tạo task trong board X, gán B. B đặt lịch riêng trùng giờ và bật báo bận. A đổi thời gian task, mở Chuyển, thấy khoảng bận và vẫn lưu được sau nhập lý do.
3. B tự xem title/description lịch. A chỉ xem được khoảng giờ qua picker. D thử query availability bằng REST bị từ chối.
4. A và B mở DIRECT, gửi text/reply/reaction/ảnh/tệp. D thử tải tệp và subscribe topic bị từ chối. Đổi membership để kiểm chat bị khóa gửi sau khi mất mọi project chung.
5. C đọc kênh và board, thử gửi tin/tạo task qua API được chặn. C vẫn dùng DIRECT hợp lệ theo quyền liên hệ cá nhân.
6. A tạo lịch bot một lần sát hiện tại ở môi trường test. Kiểm một card, một notification center và push theo cấu hình. B tắt chuông, A đặt thêm lịch, B vẫn xem được nội dung đã lưu.
7. A tạo lịch lặp nhiều thứ với số tuần hữu hạn, xem preview, pause/resume/sửa/hủy. Dùng test clock ở backend để kiểm hết toàn bộ chu kỳ.
8. Restart backend trước và sau commit occurrence, kiểm card không trùng. Khởi động sau grace để xem SKIPPED.
9. Kiểm Home khi trống/có deadline, lịch deadline nhiều project, lịch cá nhân qua đêm, theme trắng và tối theo cùng dữ liệu.

### 5.3 Thiết bị và trạng thái hệ thống

| Trục QA | Tối thiểu |
|---|---|
| Kích thước | 320dp, phone 360–412dp, tablet |
| Theme | Tối và sáng, đổi khi app đang mở dialog/chat |
| Chữ và trợ năng | Font scale 100/150/200%, TalkBack, nút thay thế gesture |
| Android | Back hệ thống, safe area, thanh điều hướng/taskbar tablet |
| Bàn phím | Composer nhiều dòng, form chọn ngày/giờ, tên tiếng Việt dài |
| Mạng | Mất mạng trước upload, sau upload, sau send trước ACK, reconnect |
| Backend | Cold start, timeout, scheduler restart, FCM no-op và FCM thật |
| Session | Access hết hạn, refresh thất bại, logout/login tài khoản khác |

Portrait của phone theo cấu hình hiện tại. Việc bật xoay ngang tablet là quyết định triển khai cần được đo trong P02, nếu bật thì thêm QA landscape cho cùng các luồng.

## 6. Lệnh kiểm tra và tài liệu cần cập nhật

```bash
cd backend
./mvnw test
```

```bash
cd mobile
npx tsc --noEmit
npm test -- --runInBand
```

```bash
cd bruno
./run.sh --bail
```

Bruno chạy với backend local và dữ liệu test sau khi contract mới được triển khai. Khi sửa Bruno áp dụng skill `bruno-api-testing` của repo. Các kiểm tra service được bổ sung theo business rule, test UI tập trung vào hồi quy và luồng thao tác có rủi ro.

| Tài liệu | Khi cập nhật |
|---|---|
| `docs/plan-backend/01-kien-truc-va-stack.md` | Dependency/public service mới, file authorizer, scheduler |
| `docs/plan-backend/02-danh-sach-api.md` | Mỗi API/DTO/error code được triển khai |
| `docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md` | Luật board/channel/reason/availability/bot/email/profile |
| `docs/plan-backend/05-schema-co-so-du-lieu.md` | Mỗi migration/entity/index mới |
| `docs/plan-app/` | Route mới, theme, luồng dữ liệu và handover |
| `docs/plan-deploy/03-deploy-phase-2.md` | Env scheduler, yêu cầu uptime, migrate/verify/recovery |

## 7. Điều kiện hoàn thành đợt cải tổ

- [ ] R01–R18 trong README có màn hình và luồng nghiệm thu tương ứng.
- [ ] Backend test, mobile TypeScript và Jest xanh. CI đã chạy đúng bộ kiểm tra cho code thay đổi.
- [ ] Có integration test migrate từ V6 với task/checklist/message/file/read receipt cũ.
- [ ] Role, ownership và dự án chung được kiểm ở REST, SEND và SUBSCRIBE.
- [ ] Cảnh báo lịch bận hỗ trợ tiếp tục giao việc, dữ liệu riêng của lịch được giữ theo DTO đã định.
- [ ] Lịch bot hữu hạn, thao tác đồng thời/restart không trùng card, có trạng thái bỏ lỡ và retry delivery.
- [ ] Theme tối/sáng, drawer, footer, calendar và bàn phím được QA trên thiết bị.
- [ ] Profile/push/email hoạt động với dữ liệu thật trong môi trường test, secrets nằm trong env.
- [ ] API/schema/spec/Bruno được cập nhật cùng phần code tương ứng, APK có thể cài và chạy luồng demo.

## 8. Đối chiếu yêu cầu và task

| Yêu cầu | Task triển khai | Bằng chứng nghiệm thu |
|---|---|---|
| R01 màu tối/sáng | P01, P22, P25 | Đổi theme và mở lại app, cả màn/modal đọc được |
| R02 drawer toàn cục | P02, P15, P25 | Mở/đóng ở mọi route, vuốt/Back hoạt động |
| R03–R04 chat gần đây | P13, P14 | Fixture 0–4 DIRECT, danh sách đầy đủ truy cập được |
| R05 dự án chung | P13, P15 | REST/STOMP từ cặp thiếu dự án chung bị chặn gửi |
| R06 chỉ chat 1-1 ngoài dự án | P13, P14 | Luồng tạo DIRECT chọn đúng một người khác |
| R07 dự án nhiều kênh | P05, P06, P17 | Mở từng kênh đúng resource và role |
| R08 bảng và 4 trạng thái | P05, P07, P08 | Hai board có tập task riêng, bộ lọc và status đúng |
| R09 chuyển người có lý do | P09, P11 | Chuyển A sang B, lý do/version/audit đúng |
| R10 form dự án và mời | P06, P23 | Tạo/sửa chung form, join mã/email đúng |
| R11 footer và Home | P02, P03, P12 | 4 điểm đến hoạt động, Home rỗng/có deadline |
| R12 Cá nhân | P10, P21, P22 | Hồ sơ/status/ngày đăng ký và lịch cá nhân |
| R13 chuông thông báo | P22 | Preference/OS permission/center theo contract |
| R14 chat và công cụ nhắn tin | P14, P15, P16 | Hai thiết bị gửi/reply/reaction/ảnh/file |
| R15 cài đặt kênh | P05, P17, P20 | Đổi tên/xóa theo role và mở quản lý lịch bot |
| R16 lịch bận | P10, P11 | Chọn người bận, thấy giờ và vẫn lưu được |
| R17 bot sự kiện | P18, P19, P20 | Một lần/lặp tuần, finite/restart/concurrent đúng |
| R18 lịch theo mẫu | P04, P10, P12 | Tháng/ngày/chấm/agenda đúng hai theme |

## 9. Kết quả baseline khi lập plan

Ngày 09/12/2026 đã chạy `./mvnw test` thành công với 86 test, 0 lỗi và 0 skip. Docker khả dụng, các integration test PostgreSQL Testcontainers đã chạy. Mobile `npx tsc --noEmit` thành công và Jest có 11 suite, 56 test đều pass.

Các kết quả này xác nhận baseline source hiện tại. Bộ plan là thay đổi tài liệu. Tính năng mới được nghiệm thu theo từng giai đoạn sau khi code được triển khai.


## 10. Tiến độ triển khai ngày 09/12/2026

- P01–P04 đã có bản chạy trên tablet Samsung SM-X110. Đã kiểm tra theme tối/sáng, drawer, footer và lịch tháng. API deadline được xác nhận xuất hiện trên backend deploy, tablet lấy marker từ server.
- Đã sửa lỗi CI của commit cũ bằng khôi phục `save` phù hợp lifecycle timestamp hiện có. Backend CI và deploy hook của bản deadline đã thành công.
- P05–P08 đã có backend và UI bản đầu cho nhiều kênh/bảng, quản lý tên/xóa theo vai trò và boardId theo task. Đã bổ sung kiểm quyền SUBSCRIBE/SEND và kiểm quyền outbound theo membership hiện tại.
- Đợt kênh/bảng đã qua 103 test backend, gồm PostgreSQL, nâng dữ liệu V6 sang V7 và các kiểm tra quyền. Mobile hiện qua TypeScript và 61 test. Kiểm thử thao tác trên server/tablet tiếp tục sau khi bản kênh/bảng deploy.
- P05–P08 đã deploy thành công. Smoke test trên server bằng hai tài khoản QA riêng kiểm được tách bảng, chuyển bảng, chặn xóa bảng chưa rỗng và chặn đọc kênh đã xóa. Tablet hiển thị danh sách kênh/bảng mới.
- P09–P11 có API lịch theo khoảng giao nhau, cờ báo bận, version lịch, DTO free/busy chỉ có khoảng giờ; picker cảnh báo nhưng vẫn cho giao việc. Chuyển assignee bắt buộc lý do khi gỡ người hiện tại, dùng khóa task và receipt để retry không lặp thông báo. Đã qua 110 test backend (không skip), TypeScript và 64 test mobile. QA end-to-end trên server sẽ chạy sau deploy.
- Các phần chat nâng cao, bot, profile/push/email và QA cuối tiếp tục theo các giai đoạn phía trên.
- P09–P11 đã smoke test thành công trên backend deploy: DTO không lộ tiêu đề lịch, chuyển cần lý do, retry cùng id trả lại version cũ, người đang bận vẫn nhận được task.
- P13–P17 đã có DIRECT kiểm dự án chung, tạo đồng thời không trùng, tệp chat có scope/owner, reply/reaction, mute và media phân trang. Backend qua 116 test; mobile qua TypeScript và 65 test. Đã kiểm kết nối STOMP trên server; app bổ sung refresh trước reconnect. Collection Bruno 03 gồm 15 request thủ công trên local, đã kiểm YAML và cú pháp script. Chưa tuyên bố QA cuối hoàn tất.

## 11. Tiếp tục ngày 10/12/2026

- Theo phản hồi về icon/responsive: đã chuyển Paper sang renderer Ionicons outline thống nhất, thêm drawer trượt/drag-close, giữ panel khi chọn dự án và dùng cùng panel ghim/thu trên tablet từ 960dp.
- APK debug cho phép xoay đã build thành công và cài cập nhật trên SM-X110, giữ phiên đăng nhập. Đã xác nhận tablet ngang có sidebar bên trái và nội dung bên phải; màn hẹp 360/320dp vẫn truy cập footer. Kiểm tra chữ 200% phát hiện footer/header cần nới theo nội dung, đã sửa và tiếp tục kiểm lại.
- Bảng có 4 bộ lọc trạng thái/số lượng, Bảng/Danh sách có nhãn, breadcrumb dự án/bảng; phần điều khiển cuộn độc lập trên màn thấp. Task card phẳng; Home trống dùng khung ngắn. Đã đo màu chữ chip trên nền thật, các cặp được kiểm đều từ 4.54:1 trở lên.
- Mobile sau các thay đổi này qua TypeScript và 65 test. Bot lịch hữu hạn đang triển khai, chưa nghiệm thu bot/profile/email/push toàn app và QA cuối.

### Bot và kiểm tra chữ lớn tiếp theo

- Đã kiểm lịch trên viewport 320dp với font 200%: sửa ngày hai chữ số không xuống dòng, footer/header nới theo nội dung; nhãn footer lịch rút gọn khi chữ lớn. Đã trả độ phân giải, font và xoay của tablet về cấu hình ban đầu.
- P18–P20 đã có rule/occurrence/delivery bền vững, preview hữu hạn/DST, version/revision, pause/resume/cancel và card BOT_EVENT. Có màn cấu hình, preview, lịch sử và liên kết từ cài đặt GROUP. Đã kiểm rollback giữa message/notification, cạnh tranh worker, một card, retry delivery/lease, grace, xóa channel/project và giữ snapshot tin đã gửi.
- Backend hiện qua 124 test PostgreSQL/unit, mobile qua TypeScript và 70 test. Collection Bruno 03 có 21 request và 45 script đã kiểm cú pháp. Bản bot cần deploy và smoke test trên server/tablet trước nghiệm thu cuối.


### G6 — Hồ sơ/push, 10/12/2026

Đã triển khai V12, hồ sơ about/status/expiry/memberSince, hồ sơ tối giản theo quan hệ đồng đội/DIRECT và preference push toàn tài khoản. Mobile tách trang settings/editor, chuông thông báo dùng chung preference, đọc lại quyền OS khi resume. Test business rule/persistence đang được chốt; lời mời email và QA cuối G6/G7 đang tiếp tục.


### G5 live và G6 tích hợp (10/12/2026)

- `a7d82b9`: Backend CI 48470016005 và Mobile CI 48470016099 xanh, API reminders đã có trên Render. Smoke tài khoản/dự án QA riêng (1 thành viên) tạo ONCE + retry cùng key: 1 occurrence SENT lúc 04:25:19 UTC ngày 10/12, 1 BOT_EVENT sender null, 1 notification; delivery WS SENT, push SUPPRESSED (không có device QA). Không gửi sang project thật.
- G6: V12/V13, about/status/expiry, public profile theo quan hệ, preference push toàn tài khoản/OS riêng, targeted email invite/outbox/cooldown/quota/receipt và deep-link giữ mã qua login. Shared ProjectForm và invite dialog mã/email hoàn tất.
- Backend full test trước bước bổ sung lease test: 141 bài xanh, không skip Docker; mobile typecheck + 75 bài/18 suites xanh. Các kiểm tra cuối được chạy lại sau thay đổi lease/reentrancy.
- SMTP chỉ kiểm bằng mock trong Testcontainers, bao gồm lỗi/thử lại, SMTP ngoài transaction, mismatch, rate limit, revoke và role thật khi join. Không phát email thử ra ngoài.
- G7: đang kiểm trên SM-X110; máy đang Doze/màn khóa nên đã nhờ mở màn hình, công việc build/test tiếp tục.

G6 chốt trước push: `./mvnw test` **143/143**, Docker không skip; `npx tsc --noEmit && npm test` **75/75, 18 suites**. YAML 27 request QA parse thành công.


### G7 — Kết quả QA đang chốt, 10/12/2026

- `MigrationUpgradeTest`: PostgreSQL 16 được migrate đến V6, nạp users/projects/task cha-con/assignee/chat/read cursor/file/avatar/lịch/mã mời rồi nâng đến V13 và migrate/validate lần nữa. Dữ liệu và quan hệ cũ giữ nguyên, default board/channel backfill đúng, lịch cũ blocksAssignment=false. Backend **144/144 xanh, không skip**.
- Mobile **79/79, 19 suites xanh** cùng typecheck. Test mới bắt lệch cột calendar và mất context của invite Portal. QA release phát hiện và sửa thêm status bar đổi theme, StateView overflow/FAB chồng ở 320dp chữ 200%.
- G6 `2685775`: Backend CI 48473192090 và Mobile CI 48473192048 xanh. OpenAPI Render có profile/push/email routes; smoke tài khoản QA riêng đã kiểm PATCH giữ/xóa profile, createdAt và preference push lưu/khôi phục.
- Release arm64 đã build/cài giữ phiên trên SM-X110; khởi chạy không có adb reverse/Metro. Bản cài cuối đang cập nhật các sửa lỗi QA trên. Không upload APK tới dịch vụ kiểm tra bên ngoài.
- Native Firebase Android: workspace chưa có `google-services.json` và app.json chưa trỏ file. Đã hỏi đường dẫn để kiểm push thật khi app đóng; center/WS và preference vẫn kiểm được. SMTP chỉ dùng mock/Mailpit cho test, không gửi thư tới người thật.


### Cập nhật Firebase và drawer sau QA

Người dùng đã cung cấp service account base64. Đã xác định đây là khóa backend, đăng ký Android app `com.example.remoteapp` trong cùng Firebase project và tải client config riêng vào file gitignore. `app.config.js` bật cấu hình khi có file, giữ chế độ không có config cho clone/CI. Native Gradle đã chạy processReleaseGoogleServices, có google_app_id/gcm_defaultSenderId/google_api_key; không ghi giá trị khóa vào tài liệu/Git.

Drawer phone đã sửa để chọn rail giữ panel, đóng panel mới điều hướng project/DM; chọn kênh/bảng thì ưu tiên resource cụ thể. Footer trang con giữ mục cha. Mô tả push không cắt ở font lớn, switch nằm cạnh nhãn. Typecheck + **79 mobile tests/19 suites** và **144 backend tests** tiếp tục xanh.

Đang build/cài APK Firebase và kiểm push background; trạng thái FCM_ENABLED/credential trên Render đã được hỏi để xác nhận (Blueprint mặc định false). Build native đầu chạm Metaspace; retry dùng heap 3 GiB, metaspace 1 GiB và 2 workers, không đổi cấu hình hạ tầng.


### Hoàn thiện lịch và bot (13/12/2026)

- Deadline DTO trả thêm `boardId/boardName`; lịch deadline có bộ lọc dự án và card hiển thị cả dự án lẫn bảng.
- Lịch cá nhân đánh dấu mọi sự kiện giao nhau theo khoảng nửa mở; picker hiển thị thời điểm kiểm tra và tiếp tục giao việc khi refetch availability lỗi.
- Màn quản lý lịch bot hiển thị số lần hủy; lịch sử hiển thị lỗi giao. Tài liệu API deadline và cấu hình scheduler trên Render đã được đồng bộ.
- Kiểm tra: backend `./mvnw test` đạt **144/144**, không skip Docker; mobile TypeScript xanh và Jest **80/80**, 20 suite.
