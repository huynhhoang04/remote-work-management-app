package com.example.remoteapp.ai;

/**
 * Tool call model trả về.
 *
 * @param id        id do model sinh
 * @param name      tên tool
 * @param arguments chuỗi JSON tham số
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public record AiToolCall(String id, String name, String arguments) {
}
