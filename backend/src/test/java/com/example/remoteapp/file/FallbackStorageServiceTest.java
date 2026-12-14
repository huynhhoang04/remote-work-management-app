package com.example.remoteapp.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.Test;

/** Fallback local khi object storage lỗi.
 * @reference docs/plan-deploy/02-dich-vu-ngoai.md §8 */
class FallbackStorageServiceTest {

    private final StorageService primary = mock(StorageService.class);
    private final StorageService fallback = mock(StorageService.class);
    private final FallbackStorageService service = new FallbackStorageService(primary, fallback);

    /** @reference docs/plan-deploy/02-dich-vu-ngoai.md §8 */
    @Test
    void storeFallsBackWhenPrimaryFails() {
        doThrow(new AppException(ErrorCode.STORAGE_ERROR, "down"))
                .when(primary).store(eq("key"), any(byte[].class), eq("image/png"));

        service.store("key", new byte[]{1}, "image/png");

        verify(fallback).store(eq("key"), any(byte[].class), eq("image/png"));
    }

    /** @reference docs/plan-deploy/02-dich-vu-ngoai.md §8 */
    @Test
    void openFallsBackWhenPrimaryFails() {
        when(primary.open("key")).thenThrow(new AppException(ErrorCode.STORAGE_ERROR, "down"));
        when(fallback.open("key")).thenReturn(new ByteArrayInputStream(new byte[]{1}));

        assertThat(service.open("key")).isNotNull();
    }
}
