package com.example.remoteapp.ai;

import java.util.List;
import java.util.Map;

/**
 * Khai báo 3 tool cho chat AI.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public final class AiTools {

    private AiTools() {
    }

    public static List<AiTool> chatTools() {
        return List.of(searchMessages(), getDocument(), createReminder());
    }

    private static AiTool searchMessages() {
        return new AiTool("search_chat_messages",
                "Tìm tin nhắn cũ trong đúng đoạn chat này. Dùng khi người dùng hỏi về tuần trước, tháng trước hoặc dữ liệu cũ hơn 7 ngày.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "from", Map.of("type", "string", "description", "ISO-8601 hoặc yyyy-MM-dd, mốc bắt đầu"),
                                "to", Map.of("type", "string", "description", "ISO-8601 hoặc yyyy-MM-dd, mốc kết thúc"),
                                "query", Map.of("type", "string", "description", "Từ khoá lọc nội dung (tuỳ chọn)"),
                                "limit", Map.of("type", "integer", "description", "Số tin tối đa, 1-50")),
                        "required", List.of()));
    }

    private static AiTool getDocument() {
        return new AiTool("get_chat_document",
                "Đọc nội dung một tài liệu đã gửi trong đoạn chat. Chỉ gọi khi người dùng hỏi về nội dung tài liệu cụ thể.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "fileId", Map.of("type", "string", "description", "fileId trong danh sách tài liệu")),
                        "required", List.of("fileId")));
    }

    private static AiTool createReminder() {
        return new AiTool("create_chat_reminder",
                "Tạo lịch nhắc tự động trong đoạn chat. Chỉ ADMIN/OWNER dự án mới tạo được; nếu không có quyền, tool sẽ trả lỗi.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "title", Map.of("type", "string", "description", "Tên sự kiện, tối đa 200 ký tự"),
                                "body", Map.of("type", "string", "description", "Nội dung thông báo, tối đa 3000 ký tự"),
                                "eventUrl", Map.of("type", "string", "description", "Link họp HTTPS (tuỳ chọn)"),
                                "timezone", Map.of("type", "string", "description", "Múi giờ IANA, mặc định Asia/Ho_Chi_Minh"),
                                "recurrenceType", Map.of("type", "string", "enum", List.of("ONCE", "WEEKLY")),
                                "startDate", Map.of("type", "string", "description", "Ngày bắt đầu yyyy-MM-dd"),
                                "eventTime", Map.of("type", "string", "description", "Giờ sự kiện HH:mm"),
                                "weekdays", Map.of("type", "array", "items", Map.of("type", "integer"),
                                        "description", "Thứ trong tuần 1-7 (1=Thứ Hai), dùng cho WEEKLY"),
                                "weekCount", Map.of("type", "integer", "description", "Số tuần 1-52"),
                                "leadMinutes", Map.of("type", "integer", "description", "Nhắc trước bao nhiêu phút")),
                        "required", List.of("title", "recurrenceType", "startDate", "eventTime")));
    }
}
