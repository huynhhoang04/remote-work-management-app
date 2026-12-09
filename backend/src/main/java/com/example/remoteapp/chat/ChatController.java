package com.example.remoteapp.chat;

import com.example.remoteapp.chat.dto.ConversationResponse;
import com.example.remoteapp.chat.dto.ChannelRequest;
import com.example.remoteapp.file.FileService;
import org.springframework.web.bind.annotation.DeleteMapping;
import com.example.remoteapp.chat.dto.CreateDirectRequest;
import com.example.remoteapp.chat.dto.MessageResponse;
import com.example.remoteapp.chat.dto.ReadRequest;
import com.example.remoteapp.chat.dto.SendMessageRequest;
import com.example.remoteapp.common.SecurityUtils;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller chat (fallback khi WebSocket lỗi + tải lịch sử) — plan 02 §8.
 *
 * @reference docs/plan-backend/02-danh-sach-api.md §8
 */
@RestController
@RequestMapping("/api/v1")
public class ChatController {

    private final ChatService chatService;
    private final FileService files;

    /**
     * Khởi tạo controller (constructor injection tường minh).
     *
     * @param chatService nghiệp vụ chat
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.1
     */
    public ChatController(ChatService chatService, FileService files) {
        this.chatService = chatService;
        this.files = files;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @GetMapping("/conversations/direct-candidates")
    public List<ChatService.DirectCandidate> candidates(@RequestParam(required = false) String q) {
        return chatService.candidates(SecurityUtils.currentUserId(), q);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @PatchMapping("/conversations/{id}/preferences")
    public ConversationResponse preferences(@PathVariable UUID id, @Valid @RequestBody PreferenceRequest request) {
        return chatService.preferences(id, SecurityUtils.currentUserId(), request.muted());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public record PreferenceRequest(@jakarta.validation.constraints.NotNull Boolean muted) { }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @PostMapping(value = "/conversations/{id}/uploads", consumes = "multipart/form-data")
    public ResponseEntity<com.example.remoteapp.file.dto.FileResponse> upload(@PathVariable UUID id,
            @org.springframework.web.bind.annotation.RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
        return ResponseEntity.status(201).body(files.uploadChat(id, SecurityUtils.currentUserId(), file));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @DeleteMapping("/conversations/{id}/uploads/{fileId}")
    public ResponseEntity<Void> deleteUpload(@PathVariable UUID id, @PathVariable UUID fileId) {
        files.deleteChatUpload(id, fileId, SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @org.springframework.web.bind.annotation.PutMapping("/messages/{id}/reactions/{emojiKey}")
    public List<com.example.remoteapp.chat.dto.ReactionResponse> react(@PathVariable UUID id, @PathVariable String emojiKey) {
        return chatService.react(id, SecurityUtils.currentUserId(), emojiKey, true);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @DeleteMapping("/messages/{id}/reactions/{emojiKey}")
    public List<com.example.remoteapp.chat.dto.ReactionResponse> unreact(@PathVariable UUID id, @PathVariable String emojiKey) {
        return chatService.react(id, SecurityUtils.currentUserId(), emojiKey, false);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2, §H */
    @GetMapping("/conversations/{id}/media")
    public Object media(@PathVariable UUID id, @RequestParam String kind,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || !List.of("IMAGE", "FILE", "LINK").contains(kind)) {
            throw new com.example.remoteapp.common.AppException(com.example.remoteapp.common.ErrorCode.VALIDATION_ERROR, "Phân trang hoặc loại nội dung không hợp lệ");
        }
        var pageable = org.springframework.data.domain.PageRequest.of(page, size);
        return kind.equals("LINK") ? chatService.links(id, SecurityUtils.currentUserId(), pageable)
                : files.chatMedia(id, SecurityUtils.currentUserId(), kind.equals("IMAGE"), pageable);
    }

    /**
     * Danh sách hội thoại của người dùng.
     *
     * @return danh sách hội thoại
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @GetMapping("/conversations")
    public ResponseEntity<List<ConversationResponse>> list() {
        return ResponseEntity.ok(chatService.list(SecurityUtils.currentUserId()));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @GetMapping("/conversations/{id}")
    public ConversationResponse conversation(@PathVariable UUID id) {
        return chatService.getConversation(id, SecurityUtils.currentUserId());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @GetMapping("/projects/{projectId}/chat-channels")
    public List<ConversationResponse> channels(@PathVariable UUID projectId) {
        return chatService.listChannels(projectId, SecurityUtils.currentUserId());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @PostMapping("/projects/{projectId}/chat-channels")
    public ResponseEntity<ConversationResponse> createChannel(@PathVariable UUID projectId,
            @Valid @RequestBody ChannelRequest request) {
        return ResponseEntity.status(201).body(chatService.createChannel(projectId, SecurityUtils.currentUserId(), request));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @PatchMapping("/conversations/{id}")
    public ConversationResponse updateChannel(@PathVariable UUID id, @Valid @RequestBody ChannelRequest request) {
        return chatService.updateChannel(id, SecurityUtils.currentUserId(), request);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> deleteChannel(@PathVariable UUID id, @RequestParam Long version) {
        chatService.deleteChannel(id, SecurityUtils.currentUserId(), version);
        return ResponseEntity.noContent().build();
    }

    /**
     * Tạo (hoặc lấy) hội thoại chat 1-1.
     *
     * @param request người muốn chat cùng
     * @return hội thoại 1-1
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @PostMapping("/conversations")
    public ResponseEntity<ConversationResponse> createDirect(
            @Valid @RequestBody CreateDirectRequest request) {
        return ResponseEntity.ok(chatService.createDirect(SecurityUtils.currentUserId(), request));
    }

    /**
     * Lịch sử tin nhắn (phân trang ngược).
     *
     * @param id     hội thoại
     * @param before mốc thời gian (ISO-8601, tuỳ chọn)
     * @param size   số tin mỗi trang
     * @return danh sách tin nhắn (tăng dần theo thời gian)
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<List<MessageResponse>> messages(
            @PathVariable UUID id,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant before,
            @RequestParam(required = false) UUID beforeId,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(chatService.listMessages(id, SecurityUtils.currentUserId(),
                before, beforeId, size));
    }

    /**
     * Gửi tin nhắn qua REST (fallback khi WebSocket lỗi).
     *
     * @param id      hội thoại
     * @param request nội dung + reply + clientMessageId
     * @return 201 + tin nhắn
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<MessageResponse> send(@PathVariable UUID id,
                                                @Valid @RequestBody SendMessageRequest request) {
        MessageResponse response = chatService.send(id, SecurityUtils.currentUserId(), request);
        return ResponseEntity.created(URI.create("/api/v1/conversations/" + id + "/messages/"
                + response.id())).body(response);
    }

    /**
     * Đánh dấu đã đọc tới một tin nhắn.
     *
     * @param id      hội thoại
     * @param request tin cuối đã đọc
     * @return 204
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @PatchMapping("/conversations/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable UUID id,
                                         @Valid @RequestBody ReadRequest request) {
        chatService.markRead(id, SecurityUtils.currentUserId(), request.lastReadMessageId());
        return ResponseEntity.noContent().build();
    }
}
