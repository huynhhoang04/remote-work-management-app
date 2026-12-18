# Phase 3 — Trợ lý AI trên mobile

> Triển khai cùng backend phase 3. Nguồn cấu hình/harness: `docs/plan-cai-to/06-ai-tro-ly.md`.

## 1. Chat nhóm dự án

- Chỉ kênh GROUP của dự án; không có chat AI cá nhân/DIRECT.
- Gõ `@` → panel mention có thêm **Trợ lý AI** (icon `sparkles`, màu tím `#B45FD1`).
- Chọn AI → chèn `@TroLyAI `; gửi câu hỏi.
- Trong lúc chờ, hiện dòng “Trợ lý AI đang trả lời…”; tự tắt khi nhận message kind `AI`.
- Card AI:
  - header `TRỢ LÝ AI` + badge `AI`;
  - nội dung `answer`;
  - bảng tiến độ (nếu có): card AI không bọc `TouchableRipple`, `ScrollView` ngang,
    chỉ báo cuộn, hint + nút mũi tên trái/phải; vuốt hoặc bấm nút đều xem hết bảng;
  - danh sách link: file đính kèm tải/chia sẻ, link ngoài mở bằng trình duyệt;
  - trạng thái `FAILED` hiện màu lỗi + thông báo thân thiện.
- Token `@TroLyAI` trong tin user được tô màu giống màu AI.

## 2. Sinh việc con

- Trong chi tiết công việc, card **Việc con**:
  - chỉ hiện nút khi `canWrite`, task cha, có mô tả;
  - nút “AI gợi ý việc con” (outlined, icon sparkles);
  - loading trong lúc gọi; thành công snackbar “Đã tạo N việc con bằng AI”;
  - lỗi hiện message từ backend.
- Task không có mô tả hoặc là task con: không hiện nút.

## 3. Project prompt

- Form tạo/sửa dự án có trường **Prompt cho trợ lý AI** (multiline, tối đa 4000).
- Cài đặt dự án (OWNER/ADMIN) lưu prompt; gửi chuỗi rỗng để xoá.
- Hint: nội dung được gửi tới nhà cung cấp AI khi dùng trợ lý.

## 4. Kiểu dữ liệu

- `MessageDto.kind` thêm `AI`; `MessageDto.ai` (`AiChatDto`).
- `ChatMentionDto.ai`; `SendMessagePayload.mentionAi`.
- `ProjectDto.aiPrompt`.
- `AiChatDto` gồm `status`, `answer`, `table`, `links`, `model`, `error`.

## 5. Kiểm thử

- `MessageBubble` render card AI, bảng, link file/link ngoài.
- `projectSchema` nhận/từ chối `aiPrompt`.
- Backend `FileServiceTest` đọc XLSX/PPTX; QA thật với PDF/DOCX/PPTX/XLSX.
- QA tablet: xem `docs/plan-app/qa-review/qa-14-12-2026/README-ai-tro-ly.md`.
