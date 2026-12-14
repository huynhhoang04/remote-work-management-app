package com.example.remoteapp.chat.dto;

import java.util.List;
import java.util.UUID;

/**
 * Snapshot mention lưu trên message để client render màu chữ và card task.
 *
 * @param everyone có tag mọi người không
 * @param users    thành viên được tag
 * @param tasks    công việc được tag
 * @param ai       có tag trợ lý AI không
 * @reference docs/plan-backend/02-danh-sach-api.md §8
 */
public record ChatMentionPayload(boolean everyone, List<UserMention> users, List<TaskMention> tasks,
                                 boolean ai) {

    /** Giữ tương thích cho caller cũ (chưa có AI). */
    public ChatMentionPayload(boolean everyone, List<UserMention> users, List<TaskMention> tasks) {
        this(everyone, users, tasks, false);
    }

    /**
     * Thành viên được tag.
     *
     * @param id   id người dùng
     * @param name tên hiển thị
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    public record UserMention(UUID id, String name) {
    }

    /**
     * Công việc được tag.
     *
     * @param id     id task
     * @param title  tiêu đề
     * @param status trạng thái task
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    public record TaskMention(UUID id, String title, String status) {
    }
}
