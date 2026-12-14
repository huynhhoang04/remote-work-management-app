package com.example.remoteapp.file.dto;

import java.util.UUID;

/**
 * Nội dung tài liệu đã trích xuất cho trợ lý AI.
 *
 * @param id        id file
 * @param name      tên file
 * @param mimeType  MIME type
 * @param size      kích thước (byte)
 * @param url       đường dẫn tải qua API
 * @param text      nội dung text (null nếu không hỗ trợ trích xuất)
 * @param truncated đã cắt bớt do vượt giới hạn chưa
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record DocumentContent(UUID id, String name, String mimeType, long size, String url,
                              String text, boolean truncated) {
}
