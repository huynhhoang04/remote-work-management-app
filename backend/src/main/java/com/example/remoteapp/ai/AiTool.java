package com.example.remoteapp.ai;

import java.util.Map;

/**
 * Khai báo tool gửi cho model (OpenAI function calling).
 *
 * @param name        tên tool
 * @param description mô tả
 * @param parameters  JSON schema tham số
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiTool(String name, String description, Map<String, Object> parameters) {
}
