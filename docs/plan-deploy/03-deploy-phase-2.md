# Deploy phase 2 — backend đầy đủ (task/stats/chat/file)

> Phase 1 đã có: Render (Docker, free) + Neon (PostgreSQL) + GitHub Actions + Deploy Hook.
> Phase 2 thêm: Flyway `V3`–`V6` (task, lịch, chat, thông báo, file) + **Supabase Storage** (tuỳ chọn)
> + **Firebase FCM** (tuỳ chọn). Hướng dẫn dịch vụ ngoài chi tiết: `02-dich-vu-ngoai.md`.

---

## 1. Cần đăng ký gì?

| Dịch vụ | Bắt buộc? | Dùng để | Ghi chú |
|---|---|---|---|
| GitHub | ✅ đã có | CI + trigger deploy | repo hiện tại |
| Render | ✅ đã có | chạy backend Docker | service `remoteapp-backend` |
| Neon | ✅ đã có | PostgreSQL | Flyway tự chạy V3–V6 |
| **Supabase** | ⚠️ **nên có** | lưu file bền vững | Render free không có đĩa; không có Supabase thì file mất khi redeploy |
| **Firebase** | ❌ không bắt buộc | push FCM | có thể deploy với `FCM_ENABLED=false`, bật sau |
| Cloudinary/Firebase Storage/MinIO | ❌ không cần | thay Supabase | chỉ khi muốn đổi backend storage |

**Chốt:** để deploy ngay, bạn **chỉ cần Supabase** (nếu muốn upload file hoạt động đúng).
Firebase để sau khi làm mobile, vì chưa có app thì cũng chưa có FCM token thật.

---

## 2. Thứ tự deploy (không được đảo)

1. Tạo Supabase bucket + lấy key.
2. Điền env mới trên Render (chưa bật `STORAGE_TYPE=supabase` nếu key chưa sẵn).
3. Commit + push `main`.
4. CI chạy test → build Docker → gọi Render Deploy Hook.
5. Render chạy Flyway `V3`–`V6` trên Neon → healthcheck.
6. Smoke + kiểm tra upload file.
7. (Sau) bật Firebase FCM khi có app/token.

> **Quan trọng:** đừng đặt `STORAGE_TYPE=supabase` trước khi có đủ `STORAGE_BASE_URL` +
> `STORAGE_SERVICE_KEY`; app fail-fast nếu thiếu. Để trống → tự fallback local (an toàn).

---

## 3. Supabase Storage (nếu muốn file bền vững)

### 3.1 Tạo

1. <https://supabase.com> → **New project** → region **Southeast Asia (Singapore)**.
2. **Storage** → **New bucket**:
   - Name: `remoteapp-uploads`
   - Public bucket: **ON** (demo).
3. **Project Settings → API** → copy:
   - `Project URL` → `STORAGE_BASE_URL`
   - `service_role` key → `STORAGE_SERVICE_KEY` (**secret**)

### 3.2 Biến trên Render

Vào Render → service `remoteapp-backend` → **Environment** → thêm:

| Key | Value |
|---|---|
| `STORAGE_TYPE` | `supabase` |
| `STORAGE_BASE_URL` | `https://<project-ref>.supabase.co` |
| `STORAGE_SERVICE_KEY` | `<service_role-key>` (secret) |
| `STORAGE_BUCKET` | `remoteapp-uploads` |
| `STORAGE_PUBLIC_URL` | `https://<project-ref>.supabase.co/storage/v1/object/public/remoteapp-uploads` |

`render.yaml` đã khai báo các key này với `sync: false`; nếu Render không tự thêm vào service
đang chạy, thêm tay như bảng trên.

> **Kiểm tra ngay sau khi deploy:** server log có dòng
> `Supabase Storage: baseUrl=https://<ref>.supabase.co, bucket=remoteapp-uploads, keyType=...`.
> Nếu `keyType=new-api-key` (`sb_secret_...`) cũng OK — backend chỉ gửi header `apikey`.
> Nếu upload vẫn 500, log sẽ in `HTTP <status> <body>` để biết sửa biến nào
> (xem `02-dich-vu-ngoai.md` §7).

### 3.3 Vì sao không dùng đĩa local trên Render?

Render free không có persistent disk → container restart/redeploy là mất `uploads/`.
Chỉ dùng `STORAGE_TYPE=local` khi dev local.

---

## 4. Firebase FCM (tuỳ chọn, làm sau cũng được)

1. <https://console.firebase.google.com> → tạo project.
2. **Project settings → Service accounts → Generate new private key** (JSON).
3. Base64 một dòng:

   ```bash
   base64 -w0 service-account.json > service-account.b64
   # macOS: base64 -i service-account.json | tr -d '\n' > service-account.b64
   ```

4. Render env:

   | Key | Value |
   |---|---|
   | `FCM_ENABLED` | `true` |
   | `FCM_CREDENTIALS_BASE64` | nội dung file `.b64` (secret) |

5. Nếu chưa làm mobile: để `FCM_ENABLED=false`. Notification center + WebSocket vẫn chạy,
   chỉ không có push.
6. Khi làm mobile: thêm Android app vào Firebase, tải `google-services.json` cho app;
   app lấy FCM token → `POST /api/v1/devices/token`.

---

## 5. Env đầy đủ trên Render

| Key | Bắt buộc | Ghi chú |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | ✅ | Neon, đã có từ phase 1 |
| `JWT_SECRET` | ✅ | đã có |
| `DB_POOL_SIZE` | ✅ | `5` |
| `JAVA_TOOL_OPTIONS` | ✅ | `-XX:MaxRAMPercentage=70 -Duser.timezone=UTC` |
| `STORAGE_TYPE` | ⚠️ | `supabase` hoặc để trống = local |
| `STORAGE_BASE_URL` | khi supabase | |
| `STORAGE_SERVICE_KEY` | khi supabase | secret |
| `STORAGE_BUCKET` | khi supabase | `remoteapp-uploads` |
| `STORAGE_PUBLIC_URL` | khi supabase | |
| `FCM_ENABLED` | ❌ | `false` mặc định |
| `FCM_CREDENTIALS_BASE64` | khi FCM bật | secret |
| `APP_TIMEZONE` | ❌ | mặc định `Asia/Ho_Chi_Minh` |
| `REMINDER_INTERVAL_MS` | ❌ | mặc định `300000` |
| `MAIL_*` / `MAIL_FROM` | ❌ | chỉ cần nếu muốn email reset thật |

---

## 6. Commit + push để deploy

Chỉ push khi `cd backend && ./mvnw clean verify` xanh.

```bash
git status
# commit theo Conventional Commits (ví dụ)
git add backend bruno docs render.yaml README.md AGENTS.md
git commit -m "feat(backend): hoan thien task/stats/chat/file cho phase 2"
git push origin main
```

CI sẽ:
1. `./mvnw -B test` (gồm Testcontainers).
2. `docker build`.
3. POST `RENDER_DEPLOY_HOOK_URL` (GitHub secret đã có từ phase 1).
4. Render build image + khởi động + Flyway migrate V3–V6 trên Neon.

Nếu `RENDER_DEPLOY_HOOK_URL` chưa có, job deploy chỉ ghi notice và bỏ qua — thêm secret rồi push lại.

---

## 7. Verify sau deploy

```bash
BASE=https://<service>.onrender.com

# 1. Health (cold start 30–60s)
curl -s "$BASE/actuator/health"           # {"status":"UP"}

# 2. Swagger/OpenAPI public
curl -s -o /dev/null -w '%{http_code}\n' "$BASE/v3/api-docs"   # 200

# 3. Smoke read-only
cd bruno/collections/00-smoke
npx -y @usebruno/cli run --env-file ../../environments/render.yml
```

### 7.1 Flyway trên Neon

Neon → SQL editor:

```sql
select version, description, success from flyway_schema_history order by installed_rank;
-- phải thấy 1..6, tất cả success = true
```

### 7.2 Upload file thật (Supabase)

Cách nhanh nhất: chạy full bộ Bruno trên Render (ghi dữ liệu demo) — script tự đánh thức
Render và dùng email random mỗi lần:

```bash
cd bruno
./run-render.sh --bail --yes
```

Hoặc test tay: register → login → tạo project → `POST /tasks/{id}/attachments` (multipart).
Sau đó mở Supabase → Storage → bucket `remoteapp-uploads`, phải thấy object `{uuid}.txt`.

### 7.3 Notification/FCM

- `FCM_ENABLED=false`: gán task cho user → `GET /notifications` có bản ghi `TASK_ASSIGNED`;
  log Render ghi `[FCM disabled] Bỏ qua push`.
- `FCM_ENABLED=true`: cần device token thật; xem log `FcmPushSender` + Firebase Console.

---

## 8. Rollback

| Tình huống | Cách làm |
|---|---|
| Deploy mới lỗi | Render → Deploys → chọn bản trước → **Redeploy** (hoặc revert commit rồi push) |
| Lỗi do env Supabase | Xoá/đặt `STORAGE_TYPE` trống → Render restart về local |
| Lỗi do FCM | `FCM_ENABLED=false` → restart |
| Migration V3–V6 lỗi | Xem Render logs; V3–V6 chỉ `CREATE TABLE/INDEX`, sửa bằng migration mới `V7`, **không sửa file cũ** |
| Dữ liệu demo rác | Neon → `DROP SCHEMA public CASCADE; CREATE SCHEMA public;` → redeploy (mất toàn bộ dữ liệu) |

---

## 9. Troubleshooting nhanh

| Lỗi | Nguyên nhân | Xử lý |
|---|---|---|
| Render healthcheck fail | thiếu `DB_*`/`JWT_SECRET`, `STORAGE_TYPE=supabase` thiếu key | xem Render logs; điền đủ env hoặc để `STORAGE_TYPE` trống |
| App chết với `Thiếu STORAGE_BASE_URL...` | bật supabase nhưng thiếu key | điền key hoặc tắt supabase |
| Upload 500 `STORAGE_ERROR` | sai bucket/key/URL | chạy cURL verify trong `02-dich-vu-ngoai.md` §2.3 |
| Upload 413 | file > 10MB | giảm file; avatar ≤ 5MB |
| Push không tới | `FCM_ENABLED=false` / thiếu credentials / token cũ | xem log `FcmPushSender` |
| Cold start | Render free ngủ 15 phút | client timeout ≥ 60s; UptimeRobot ping health |
| Neon chậm | autosuspend | giữ `DB_POOL_SIZE=5`, xem plan 01 |
| CI fail ở Testcontainers | Docker runner | GitHub-hosted runner có Docker; xem log `mvnw test` |

---

## 10. Checklist Definition of Done

- [ ] `cd backend && ./mvnw clean verify` xanh.
- [ ] Supabase bucket `remoteapp-uploads` public + 5 env `STORAGE_*` trên Render.
- [ ] (Tuỳ chọn) Firebase service account + `FCM_ENABLED`/`FCM_CREDENTIALS_BASE64`.
- [ ] Push `main` → CI xanh → Render deploy thành công.
- [ ] `/actuator/health` = `UP`.
- [ ] `flyway_schema_history` có version 6.
- [ ] Bruno `00-smoke` xanh trên `render.yml`.
- [ ] Upload file qua API → object xuất hiện trên Supabase → download lại được.
- [ ] Gán task → notification center có bản ghi.
- [ ] Không có secret trong repo (`git grep` không thấy key).

## Bot lịch sự kiện — V11

Deploy sau CI tự chạy migration V11; app cũ vẫn đọc được text fallback. Biến mặc định: CHAT_REMINDER_ENABLED=true, CHAT_REMINDER_INTERVAL_MS=30000, CHAT_REMINDER_INITIAL_DELAY_MS=60000, CHAT_REMINDER_BATCH_SIZE=50, CHAT_REMINDER_LATE_GRACE_MINUTES=15. FCM_ENABLED=false vẫn tạo card/notification center, delivery push SUPPRESSED. Không cần service ngoài mới.

Kiểm deploy: OpenAPI có /conversations/{id}/reminders; tạo lịch một lần trên kênh QA với giờ ít nhất 1–2 phút tới, kiểm card BOT_EVENT và lịch sử SENT, center không trùng khi refresh/retry. Thử pause/resume, finite weekly preview, xóa kênh QA; dùng fixture riêng và dọn dự án sau test. Integration PostgreSQL kiểm cạnh tranh/rollback/grace/lease/retry.

Render free có thể ngủ khi không có truy cập; scheduler chỉ chạy khi process thức. Sau restart các lần quá grace thành SKIPPED, không gửi dồn thông báo cũ. Nếu cần đúng giờ cả lúc vắng truy cập, chạy cùng ứng dụng trên hosting luôn hoạt động; việc thay gói/chi phí là quyết định vận hành riêng. Không tự thêm cron bên ngoài để giữ server thức. Rollback app mobile được, DB migration không đảo ngược và không sửa migration đã chạy; backend rollback phải còn đọc được schema mở rộng và không phát sinh BOT_EVENT sai constraint.


### V12/V13 — Profile/push và email invite (10/12/2026)

CI chạy Flyway V1–V13 + Hibernate validate trên PostgreSQL 16. Deploy additive V12 trước V13 được thực thi tự động khi app khởi động. Giữ các cột/bảng mới khi rollback image; không sửa/xóa migration đã chạy. App cũ vẫn đọc được User/Invite DTO có trường bổ sung và dùng mã chung.

Email dùng `MAIL_HOST/PORT/USERNAME/PASSWORD/SMTP_AUTH/SMTP_STARTTLS/FROM` hiện có. `EMAIL_INVITE_ENABLED=true`, `EMAIL_INVITE_INTERVAL_MS=15000`, `EMAIL_INVITE_INITIAL_DELAY_MS=30000` mặc định. Tắt flag dừng gửi, giữ PENDING trong DB. SMTP connect/read/write timeout 10s. Kiểm thử thực hiện bằng Mailpit hoặc mock, không nhập email thật vào fixture. Nếu production chưa cấu hình SMTP thì job FAILED hiển thị trong app; cần cấu hình SMTP hợp lệ để thư ra ngoài.

SENT chỉ xác nhận SMTP chấp nhận. Crash lúc SENDING/lease quá 120s dẫn tới FAILED chưa xác nhận, ADMIN có thể resend cùng mã. Không tự phát lại email có kết quả chưa rõ. `pushEnabled=false` không xóa notification center; FCM vẫn no-op nếu chưa cấu hình/FCM_ENABLED=false. Thiết bị thiếu Firebase native config vẫn đọc center/WS, không coi đó là bằng chứng FCM thực tế đã chạy.


### Android Firebase client config sau cải tổ (10/12/2026)

Backend dùng service account base64 qua `FCM_CREDENTIALS_BASE64` và `FCM_ENABLED=true`. Khóa chứa `private_key` chỉ ở môi trường backend, không đưa vào mobile/APK/Git. Android cần **file khác**: Project settings → Your apps → Android package `com.example.remoteapp` → tải `google-services.json` và đặt tại `mobile/google-services.json` (đã gitignore).

`mobile/app.config.js` tự bật googleServicesFile khi file client có mặt. Thiếu file vẫn prebuild/typecheck/test được theo chế độ center/WS; không coi đó là push Android thực tế. Khi thêm/đổi client config, chạy `npx expo prebuild --platform android --no-install` rồi build/cài lại APK; thay file không có tác dụng qua Metro reload. Nếu prebuild xóa native output, cấu hình lại Android SDK local.properties ở máy build.

Project Firebase cung cấp trong đợt QA đã được đăng ký app Android đúng package và lấy client config; không lưu nội dung khóa vào tài liệu. Trạng thái push thực tế cần được xác minh bằng bot gửi vào dự án QA riêng trong khi app ở background, OS granted, account pushEnabled=true và backend đã bật FCM. Android force-stop từ Settings chặn nhận push tới khi người dùng mở lại app; kiểm thử background dùng Home, không force-stop.


Nếu Gradle báo `OutOfMemoryError: Metaspace` khi build native release, dừng đúng daemon của project bị lỗi rồi chạy lại với giới hạn workers và bộ nhớ phù hợp máy build, ví dụ:

```bash
./gradlew assembleRelease -PreactNativeArchitectures=arm64-v8a '-Dorg.gradle.jvmargs=-Xmx3072m -XX:MaxMetaspaceSize=1024m' --max-workers=2
```

Giữ credential file ngoài Git; `git check-ignore mobile/google-services.json` phải khớp trước khi stage code. Bản APK dùng để QA ký bằng debug keystore theo cấu hình Expo local hiện có, chưa phải signing key phát hành Play Store.
