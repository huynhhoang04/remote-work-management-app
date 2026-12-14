package com.example.remoteapp.chat.dto;

import java.util.List;
import java.util.UUID;

/**
 * Payload có cấu trúc của tin nhắn trợ lý AI.
 *
 * @param status READY (trả lời được) hoặc FAILED (lỗi cấu hình/gọi AI)
 * @param answer câu trả lời dạng text
 * @param table  bảng tiến độ (tuỳ chọn)
 * @param links  tài liệu/liên kết liên quan (tuỳ chọn)
 * @param model  model OpenRouter đã dùng
 * @param error  thông tin lỗi rút gọn (nếu FAILED)
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiChatPayload(String status, String answer, Table table, List<Link> links,
                            String model, String error) {

    /** Bảng dữ liệu hiển thị trong card AI. */
    public record Table(String title, List<String> columns, List<List<String>> rows) {
    }

    /** Tài liệu hoặc link ngoài mà AI tìm thấy. */
    public record Link(String title, String url, UUID fileId, String mimeType) {
    }
}
