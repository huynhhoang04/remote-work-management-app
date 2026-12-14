package com.example.remoteapp.common;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

/**
 * Pool key avatar mặc định cho người dùng và dự án, cùng pool ảnh nền dự án.
 *
 * @reference docs/plan-cai-to/05-bot-thong-bao-theo-lich.md
 * @reference docs/plan-app/02-phase-2.md
 */
public final class AvatarPools {

    public static final int USER_AVATAR_COUNT = 8;
    public static final int PROJECT_AVATAR_COUNT = 8;
    public static final int PROJECT_COVER_COUNT = 6;
    public static final int PROFILE_COVER_COUNT = 4;

    public static final List<String> USER_AVATARS = keys("user", USER_AVATAR_COUNT);
    public static final List<String> PROJECT_AVATARS = keys("project", PROJECT_AVATAR_COUNT);
    public static final List<String> PROJECT_COVERS = keys("cover", PROJECT_COVER_COUNT);
    public static final List<String> PROFILE_COVERS = keys("profile", PROFILE_COVER_COUNT);

    private AvatarPools() {
    }

    /**
     * Chọn ngẫu nhiên một avatar người dùng.
     *
     * @return key avatar người dùng
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A1
     */
    public static String randomUserAvatar() {
        return pick(USER_AVATARS);
    }

    /**
     * Chọn ngẫu nhiên một avatar dự án.
     *
     * @return key avatar dự án
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B1
     */
    public static String randomProjectAvatar() {
        return pick(PROJECT_AVATARS);
    }

    /**
     * Chọn ngẫu nhiên một ảnh nền dự án.
     *
     * @return key ảnh nền dự án
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B1
     */
    public static String randomProjectCover() {
        return pick(PROJECT_COVERS);
    }

    /**
     * Kiểm tra key ảnh nền có thuộc pool hay không.
     *
     * @param key key ảnh nền
     * @return true nếu hợp lệ
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B1
     */
    public static boolean isValidCover(String key) {
        return key != null && PROJECT_COVERS.contains(key);
    }

    /**
     * Chọn ngẫu nhiên một ảnh nền hồ sơ cá nhân.
     *
     * @return key ảnh nền hồ sơ
     * @reference docs/plan-backend/02-danh-sach-api.md §3
     */
    public static String randomProfileCover() {
        return pick(PROFILE_COVERS);
    }

    /**
     * Kiểm tra key ảnh nền hồ sơ có thuộc pool hay không.
     *
     * @param key key ảnh nền hồ sơ
     * @return true nếu hợp lệ
     * @reference docs/plan-backend/02-danh-sach-api.md §3
     */
    public static boolean isValidProfileCover(String key) {
        return key != null && PROFILE_COVERS.contains(key);
    }

    private static String pick(List<String> values) {
        return values.get(ThreadLocalRandom.current().nextInt(values.size()));
    }

    private static List<String> keys(String prefix, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(index -> prefix + "-" + index).toList();
    }
}
