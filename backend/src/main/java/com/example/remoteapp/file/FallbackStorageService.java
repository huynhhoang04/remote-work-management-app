package com.example.remoteapp.file;

import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Thử object storage trước, tự động fallback đĩa local khi upstream lỗi.
 *
 * <p>Dùng cho môi trường demo khi Supabase chưa cấu hình đúng: upload vẫn thành công
 * và file được phục vụ bởi cùng instance. File local sẽ mất khi redeploy/restart.</p>
 *
 * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8 (fallback matrix)
 */
public class FallbackStorageService implements StorageService {

    private static final Logger LOG = LoggerFactory.getLogger(FallbackStorageService.class);

    private final StorageService primary;
    private final StorageService fallback;

    /**
     * Khởi tạo storage có fallback.
     *
     * @param primary  storage ưu tiên (object storage)
     * @param fallback storage dự phòng (đĩa local)
     * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8
     */
    public FallbackStorageService(StorageService primary, StorageService fallback) {
        this.primary = primary;
        this.fallback = fallback;
    }

    /**
     * Lưu file: thử primary, lỗi thì ghi local.
     *
     * @param key         khoá lưu trữ
     * @param content     nội dung file
     * @param contentType MIME type
     * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8
     */
    @Override
    public void store(String key, byte[] content, String contentType) {
        try {
            primary.store(key, content, contentType);
        } catch (RuntimeException error) {
            LOG.warn("Storage chính lỗi, chuyển sang local cho {}: {}", key, error.getMessage());
            fallback.store(key, content, contentType);
        }
    }

    /**
     * Đọc file: thử primary, lỗi/không thấy thì đọc local.
     *
     * @param key khoá lưu trữ
     * @return luồng nội dung file
     * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8
     */
    @Override
    public InputStream open(String key) {
        try {
            return primary.open(key);
        } catch (RuntimeException error) {
            return fallback.open(key);
        }
    }

    /**
     * Xoá file ở cả hai nơi, bỏ qua lỗi từng nơi.
     *
     * @param key khoá lưu trữ
     * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8
     */
    @Override
    public void delete(String key) {
        try {
            primary.delete(key);
        } catch (RuntimeException error) {
            LOG.debug("Không xoá được object {} ở storage chính: {}", key, error.getMessage());
        }
        try {
            fallback.delete(key);
        } catch (RuntimeException error) {
            LOG.debug("Không xoá được object {} ở local: {}", key, error.getMessage());
        }
    }
}
