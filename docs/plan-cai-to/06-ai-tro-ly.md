# 06 — Trợ lý AI trong chat dự án + sinh việc con

> Trạng thái: đã triển khai (phase 3). Tài liệu này là nguồn chính cho harness/prompt/env của AI.

## 1. Phạm vi

AI chỉ phục vụ **chat nhóm của dự án** và **sinh việc con từ mô tả công việc**.
Không có chat AI cá nhân, không dùng trong DIRECT, không tự trả lời mọi tin nhắn.

- Trong chat nhóm: user tag `@TroLyAI` rồi hỏi.
  - Trả lời tiến độ và trả về **bảng tiến độ** có cấu trúc.
  - Tìm tài liệu/link/ảnh/video trong chat; hỏi sâu về một tài liệu thì mới đọc nội dung.
  - Tạo nhắc lịch trong chat qua đúng `ChatReminderService` (chỉ ADMIN/OWNER).
- Trong chi tiết công việc: task có mô tả → nút **AI gợi ý việc con** → tạo 3–8 việc con.

## 2. Biến môi trường

| Biến | Bắt buộc | Mặc định | Ý nghĩa |
|---|---|---|---|
| `OPENROUTER_API_KEY` | Có | — | API key OpenRouter, chỉ set trên server. |
| `OPENROUTER_MODEL` | Có | — | Slug model có tool calling. Ví dụ: `google/gemini-3-flash-preview`. |
| `OPENROUTER_BASE_URL` | Không | `https://openrouter.ai/api/v1` | Base URL. |
| `OPENROUTER_APP_URL` | Không | URL Render | Header `HTTP-Referer`. |
| `OPENROUTER_APP_NAME` | Không | `RemoteApp` | Header `X-OpenRouter-Title`. |
| `AI_ENABLED` | Không | `true` | Tắt AI tạm thời. |
| `AI_TIMEOUT_SECONDS` | Không | `45` | Timeout gọi model. |
| `AI_MAX_TOKENS` | Không | `1500` | Giới hạn token trả lời. |
| `AI_TEMPERATURE` | Không | `0.2` | Độ sáng tạo. |
| `AI_HISTORY_DAYS` | Không | `7` | Cửa sổ chat mặc định. |
| `AI_HISTORY_LIMIT` | Không | `120` | Số tin tối đa bơm vào context. |
| `AI_DOC_LIMIT` | Không | `50` | Số tài liệu metadata tối đa. |
| `AI_DOC_CHARS` | Không | `8000` | Số ký tự trích xuất tài liệu. |
| `AI_MAX_TOOL_ROUNDS` | Không | `4` | Số vòng tool call tối đa. |
| `AI_WORKER_INTERVAL_MS` | Không | `5000` | Chu kỳ quét job chat AI. |
| `AI_WORKER_INITIAL_DELAY_MS` | Không | `15000` | Hoãn lần quét đầu. |
| `AI_MAX_ATTEMPTS` | Không | `2` | Số lần thử khi OpenRouter lỗi. |

Chỉ cần set `OPENROUTER_API_KEY` + `OPENROUTER_MODEL` là đủ. Nếu thiếu, chat AI trả tin
“Trợ lý AI chưa được cấu hình”; nút việc con trả `503 AI_UNAVAILABLE`.

## 3. OpenRouter API

- OpenRouter không có SDK Java chính thức; dùng REST OpenAI-compatible:
  `POST {OPENROUTER_BASE_URL}/chat/completions`.
- Header: `Authorization: Bearer <key>`, `Content-Type: application/json`,
  `HTTP-Referer`, `X-OpenRouter-Title`.
- Tool calling đúng chuẩn OpenAI: `tools[].function`, model trả `tool_calls`,
  gửi lại `role: "tool"` + `tool_call_id`.
- Tài liệu: <https://openrouter.ai/docs/quickstart>,
  <https://openrouter.ai/docs/guides/features/tool-calling>.
- Model phải hỗ trợ tool calling để đọc tài liệu/tìm lịch sử cũ/tạo nhắc lịch.
  Nếu không, AI vẫn trả lời từ context nhưng không gọi được tool.

## 4. Kiến trúc backend

Module `com.example.remoteapp.ai`:

- `AiProperties`, `AiConfig` — cấu hình + `RestClient`.
- `AiClient` / `OpenRouterClient` — gọi model, parse `tool_calls`.
- `AiHarness` — system prompt + project prompt + context + vòng tool call + parse JSON.
- `AiContextBuilder` — gom task/doc/chat/user/project.
- `AiToolExecutor` — 3 tool: `search_chat_messages`, `get_chat_document`, `create_chat_reminder`.
- `AiChatJob*` — bảng job + listener + scheduler + worker.
- `AiSubtaskService` + `AiController` — endpoint sinh việc con.
- `chat/dto/AiChatPayload` — payload có cấu trúc lưu ở `messages.ai`.

Quy tắc phụ thuộc: `ai → chat/project/task/file/user`; `chat` không import `ai`.
`ChatService` publish `AiChatRequestedEvent`; `AiChatJobListener` lắng nghe sau commit.

## 5. Database (V18)

- `projects.ai_prompt VARCHAR(4000)`.
- `ai_chat_jobs`: job bền vững (conversation/project/actor/user_message_id unique/question/state/
  attempts/last_error/next_attempt_at).
- `messages.ai JSONB`, `messages.ai_job_id UUID UNIQUE REFERENCES ai_chat_jobs(id)`.
- `ck_message_sender_kind` mở thêm kind `AI` (sender null, ai + ai_job_id not null).

## 6. Luồng chat AI

1. Client gửi tin có `mentionAi=true` và nội dung chứa `@TroLyAI`.
2. `ChatService.send`:
   - chỉ GROUP; DIRECT → `400 VALIDATION_ERROR`;
   - lưu `ChatMentionPayload.ai=true`;
   - publish `AiChatRequestedEvent`.
3. `AiChatJobListener` sau commit ghi job PENDING (unique message).
4. `AiChatJobScheduler` quét ~5s, claim job, gọi worker.
5. Worker dựng context, gọi OpenRouter (HTTP ngoài transaction DB), chạy tool nếu có.
6. `ChatService.appendAiMessage` ghi message kind `AI`, reply vào câu hỏi, broadcast WS.
7. Client render card AI; hiện “Trợ lý AI đang trả lời…” từ lúc gửi đến khi nhận message AI.

Lỗi OpenRouter: retry tối đa `AI_MAX_ATTEMPTS`; hết lượt thì ghi message AI lỗi thân thiện.
Không giữ transaction DB trong lúc gọi HTTP.

## 7. Harness — bơm gì cho AI

Hai system message:
1. `AiPrompts.SYSTEM` (hardcode): vai trò, phạm vi, quy tắc, JSON schema, không bịa.
2. `project.aiPrompt` (nếu có): quy tắc riêng của dự án.

User message chứa:
- Thời điểm hiện tại + timezone.
- Tên/mô tả dự án; tên + vai trò người hỏi.
- Danh sách công việc (root + subtask; trạng thái, ưu tiên, người, hạn, mô tả ngắn).
- Danh sách tài liệu trong chat (fileId, tên, mime, size, messageId) — **chỉ metadata**.
- Lịch sử chat **7 ngày gần nhất** (tối đa 120 tin).
- Câu hỏi đã bỏ token tag.

Giới hạn: task 8.000 ký tự, tài liệu 4.000, chat 12.000; mỗi tin ≤800 ký tự.
Dữ liệu cũ hơn 7 ngày: AI gọi tool `search_chat_messages`.
Nội dung tài liệu: AI gọi tool `get_chat_document`.

## 8. Tool

| Tool | Việc làm |
|---|---|
| `search_chat_messages(from?, to?, query?, limit?)` | Tìm tin trong đúng conversation; tối đa 50, mỗi tin ≤1.000 ký tự. |
| `get_chat_document(fileId)` | Trích text tài liệu thuộc conversation; text/PDF/DOCX; ảnh/video chỉ metadata + link. |
| `create_chat_reminder(...)` | Gọi `ChatReminderService.create`; chỉ ADMIN/OWNER; lỗi quyền trả về cho AI giải thích. |

Tool executor chỉ gọi public service, không truy cập repository module khác.

## 9. Hợp đồng trả lời

AI trả một JSON object:

```json
{
  "answer": "câu trả lời tiếng Việt",
  "table": { "title": "Tiến độ", "columns": ["Việc", "Trạng thái"], "rows": [["A", "TODO"]] },
  "links": [{ "title": "Tài liệu.pdf", "fileId": "...", "mimeType": "application/pdf" }]
}
```

- `table` ≤8 cột × 40 hàng; cell ≤200 ký tự.
- `links` ≤8; `fileId` phải thuộc danh sách tài liệu của conversation; URL ngoài phải `https`.
- Parse lỗi → dùng raw content làm `answer`, không làm sập chat.
- Lưu `messages.ai`; `messages.content` là text fallback ≤4000.

## 10. Sinh việc con

`POST /api/v1/tasks/{id}/ai-subtasks` (endpoint ở `AiController`):

- Chỉ task cha, có mô tả, actor MEMBER+.
- Prompt: title + description + subtask hiện có + project prompt.
- AI trả `{"subtasks":["..."]}`; backend lọc 3–8, ≤200 ký tự, bỏ trùng.
- `TaskService.addSubtasks` tạo một transaction, audit một lần, trả `TaskResponse`.
- Mobile: nút “AI gợi ý việc con” trong card Việc con; loading; snackbar số việc đã tạo.

## 11. Project prompt

- `PATCH /api/v1/projects/{id}` nhận `aiPrompt` (≤4000); `ProjectResponse.aiPrompt`.
- Chỉ OWNER/ADMIN; gửi chuỗi rỗng để xoá.
- UI: trường “Prompt cho trợ lý AI” trong form dự án/cài đặt dự án; có hint dữ liệu được gửi tới nhà cung cấp AI.

## 12. Bảo mật / giới hạn

- Dữ liệu gửi OpenRouter: chat 7 ngày, task, metadata tài liệu, nội dung tài liệu khi được hỏi,
  project prompt. Chỉ thành viên dự án trigger được; API key ở server.
- AI có thể bịa; prompt cấm + tool dữ liệu thật + backend validate link/fileId.
- Trích xuất text: `text/*`, JSON/XML/CSV, PDF, DOCX, XLSX/XLS, PPTX/PPSX;
  ảnh/video chỉ metadata/link (AI không đọc nội dung ảnh).
- Lịch sử mặc định 7 ngày; cũ hơn phải qua tool.
- Tạo việc con trực tiếp, user xoá nếu sai.
- Chưa có quota cứng; có thể thêm rate limit/user sau.

## 13. Kiểm thử

- Backend: `AiHarnessTest`, `AiSubtaskServiceTest`, `ChatServiceTest` (AI mention),
  `MigrationUpgradeTest` (V18, 12 migration).
- Mobile: `MessageBubble` card AI + link, `projectSchema.aiPrompt`.
- QA tablet: hỏi tiến độ (bảng), tìm tài liệu/link/ảnh, tạo nhắc lịch, hỏi tuần trước,
  tạo việc con, project prompt, thiếu key.
