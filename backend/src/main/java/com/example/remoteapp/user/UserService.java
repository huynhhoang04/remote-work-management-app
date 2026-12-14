package com.example.remoteapp.user;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.file.FileService;
import com.example.remoteapp.user.dto.RegisterDeviceRequest;
import com.example.remoteapp.user.dto.UpdateProfileRequest;
import com.example.remoteapp.user.dto.UserResponse;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Nghiệp vụ hồ sơ người dùng + đăng ký thiết bị nhận push (plan 03 §A4, §A5).
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4, §A5
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final DeviceRepository deviceRepository;
    private final FileService fileService;
    private final NotificationPreferenceRepository preferences;
    private final java.time.Clock clock;

    /**
     * Khởi tạo service (constructor injection tường minh).
     *
     * @param userRepository   repository người dùng
     * @param deviceRepository repository thiết bị FCM
     * @param fileService      lưu avatar qua storage
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.1
     */
    public UserService(UserRepository userRepository, DeviceRepository deviceRepository,
                       FileService fileService, NotificationPreferenceRepository preferences, java.time.Clock clock) {
        this.userRepository = userRepository;
        this.deviceRepository = deviceRepository;
        this.fileService = fileService;
        this.preferences = preferences;
        this.clock = clock;
    }

    /**
     * Xem hồ sơ người dùng hiện tại (FR-A04).
     *
     * @param userId người dùng đang đăng nhập
     * @return hồ sơ DTO
     * @throws AppException USER_NOT_FOUND nếu không tìm thấy
     * @reference docs/plan-backend/02-danh-sach-api.md §3
     */
    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return UserResponse.from(findUser(userId), clock.instant());
    }

    /**
     * Cập nhật hồ sơ — chỉ đổi trường được gửi lên (FR-A04).
     *
     * @param userId  người dùng đang đăng nhập
     * @param request trường bỏ giữ nguyên; null xóa trường tùy chọn
     * @return hồ sơ sau khi cập nhật
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4
     */
    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        var fields = request.providedFields();
        if (fields.contains("fullName")) {
            if (request.fullName() == null || request.fullName().isBlank() || request.fullName().trim().length() > 100)
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Họ tên cần từ 1 đến 100 ký tự");
            user.setFullName(request.fullName().trim());
        }
        if (fields.contains("avatarUrl")) user.setAvatarUrl(clean(request.avatarUrl(), 500));
        if (fields.contains("coverKey")) {
            if (!com.example.remoteapp.common.AvatarPools.isValidProfileCover(request.coverKey()))
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Ảnh nền hồ sơ không hợp lệ");
            user.setCoverKey(request.coverKey());
        }
        if (fields.contains("aboutMe")) user.setAboutMe(clean(request.aboutMe(), 500));
        if (fields.contains("customStatus")) {
            user.setCustomStatus(clean(request.customStatus(), 100));
            if (!fields.contains("statusExpiresAt")) user.setStatusExpiresAt(null);
        }
        if (fields.contains("statusExpiresAt")) {
            if (request.statusExpiresAt() != null && !request.statusExpiresAt().isAfter(clock.instant()))
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Hạn trạng thái phải ở tương lai");
            user.setStatusExpiresAt(request.statusExpiresAt());
        }
        if (user.getCustomStatus() == null) user.setStatusExpiresAt(null);
        userRepository.save(user);
        return UserResponse.from(user, clock.instant());
    }

    /** Đọc lựa chọn push, dữ liệu cũ thiếu row mặc định bật.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
    @Transactional(readOnly = true)
    public boolean isPushEnabled(UUID userId) {
        return preferences.findByUserId(userId).map(NotificationPreference::isPushEnabled).orElse(true);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
    @Transactional
    public com.example.remoteapp.user.dto.NotificationPreferenceDto setPushEnabled(UUID userId, Boolean enabled) {
        findUser(userId);
        if (enabled == null) throw new AppException(ErrorCode.VALIDATION_ERROR, "Thiếu lựa chọn thông báo");
        preferences.upsert(UUID.randomUUID(), userId, enabled);
        return new com.example.remoteapp.user.dto.NotificationPreferenceDto(enabled);
    }
    /** Email nội bộ cho kiểm tra người nhận lời mời, không trả trong hồ sơ công khai.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional(readOnly = true)
    public String email(UUID userId) { return findUser(userId).getEmail(); }

    /** Khóa người gửi cho quota lời mời, caller giữ transaction ngắn, không gọi SMTP trong khóa.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §B3 */
    @Transactional
    public void lockForInvite(UUID actorId) {
        userRepository.lock(actorId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,"Không tìm thấy người dùng"));
    }

    private String clean(String value, int max) {
        if (value == null || value.isBlank()) return null;
        if (value.length() > max) throw new AppException(ErrorCode.VALIDATION_ERROR, "Nội dung vượt giới hạn ký tự");
        return value.trim();
    }

    /**
     * Đăng ký FCM token thiết bị — upsert theo token (mỗi token thuộc 1 user).
     *
     * @param userId  chủ thiết bị
     * @param request FCM token + nền tảng
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A5
     */
    @Transactional
    public void registerDevice(UUID userId, RegisterDeviceRequest request) {
        Device device = deviceRepository.findByFcmToken(request.fcmToken())
                .orElseGet(Device::new);
        device.setUserId(userId);
        device.setFcmToken(request.fcmToken());
        device.setPlatform(request.platform().trim().toUpperCase());
        device.setLastActiveAt(Instant.now());
        deviceRepository.save(device);
    }

    /**
     * Huỷ đăng ký FCM token (khi logout / token hỏng).
     *
     * @param userId   người dùng yêu cầu
     * @param fcmToken token cần huỷ
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A5
     */
    @Transactional
    public void removeDevice(UUID userId, String fcmToken) {
        deviceRepository.findByFcmToken(fcmToken)
                .filter(device -> device.getUserId().equals(userId))
                .ifPresent(deviceRepository::delete);
    }

    /**
     * Xoá token FCM không còn hiệu lực (FCM báo UNREGISTERED/INVALID_ARGUMENT).
     *
     * @param fcmToken token hỏng
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A5
     */
    @Transactional
    public void removeDeviceByToken(String fcmToken) {
        deviceRepository.findByFcmToken(fcmToken).ifPresent(deviceRepository::delete);
    }

    /**
     * Lấy danh sách FCM token đang hoạt động của người dùng (gửi push).
     *
     * @param userId người nhận
     * @return danh sách token
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2
     */
    @Transactional(readOnly = true)
    public List<String> listFcmTokens(UUID userId) {
        return deviceRepository.findByUserId(userId).stream()
                .map(Device::getFcmToken)
                .toList();
    }

    /**
     * Ghép tên hiển thị cho nhiều người dùng (dựng DTO task/chat).
     *
     * @param userIds danh sách id
     * @return map id → họ tên
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.2 (dùng public service)
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> namesByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName, (left, right) -> left));
    }

    /** Avatar công khai cho DTO chat, không lộ email.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional(readOnly = true)
    public String avatarUrl(UUID userId) {
        return userId == null ? null : userRepository.findById(userId).map(User::getAvatarUrl).orElse(null);
    }

    /** Key avatar mặc định công khai cho DTO chat.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional(readOnly = true)
    public String avatarKey(UUID userId) {
        return userId == null ? null : userRepository.findById(userId).map(User::getAvatarKey).orElse(null);
    }

    /** Key avatar theo danh sách người dùng trong một query.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional(readOnly = true)
    public Map<UUID, String> avatarKeysByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getAvatarKey, (left, right) -> left));
    }

    /**
     * Cập nhật avatar từ file upload (FR-A04).
     *
     * @param userId người dùng
     * @param file   file ảnh (≤ 5MB)
     * @return hồ sơ sau khi cập nhật
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4
     */
    @Transactional
    public UserResponse updateAvatar(UUID userId, MultipartFile file) {
        User user = findUser(userId);
        user.setAvatarUrl(fileService.storeAvatar(userId, file));
        userRepository.save(user);
        return UserResponse.from(user, clock.instant());
    }

    /**
     * Tìm user theo id hoặc ném lỗi thống nhất.
     *
     * @param userId id người dùng
     * @return entity {@link User}
     * @throws AppException USER_NOT_FOUND nếu không tồn tại
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.3
     */
    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng"));
    }
}
