package com.example.remoteapp.ai;

/**
 * Lỗi gọi nhà cung cấp AI (để worker quyết định retry).
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
public class AiException extends RuntimeException {

    public AiException(String message) {
        super(message);
    }

    public AiException(String message, Throwable cause) {
        super(message, cause);
    }
}
