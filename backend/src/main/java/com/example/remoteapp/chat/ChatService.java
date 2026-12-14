package com.example.remoteapp.chat;

import com.example.remoteapp.chat.dto.ConversationResponse;
import com.example.remoteapp.chat.dto.ChannelRequest;
import com.example.remoteapp.audit.AuditAction;
import com.example.remoteapp.audit.AuditService;
import org.springframework.dao.DataIntegrityViolationException;
import com.example.remoteapp.chat.dto.CreateDirectRequest;
import com.example.remoteapp.chat.dto.MessageResponse;
import com.example.remoteapp.chat.dto.ReadReceiptResponse;
import com.example.remoteapp.chat.dto.AiChatPayload;
import com.example.remoteapp.chat.dto.ChatMentionPayload;
import com.example.remoteapp.chat.dto.SendMessageRequest;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.notification.NotificationService;
import com.example.remoteapp.notification.NotificationType;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.example.remoteapp.project.ProjectService;
import com.example.remoteapp.project.dto.ProjectMemberResponse;
import com.example.remoteapp.project.dto.ProjectResponse;
import com.example.remoteapp.user.UserService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ chat: hội thoại GROUP theo dự án + DIRECT 1-1, gửi tin idempotent,
 * read receipt, broadcast WebSocket và push cho người nhận (plan 03 §F1, §F2).
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1, §F2
 */
@Slf4j
@Service
public class ChatService {

    private static final String TOPIC_PREFIX = "/topic/conversations.";
    private static final String REF_TYPE = "CONVERSATION";
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int PREVIEW_LENGTH = 120;

    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository memberRepository;
    private final MessageRepository messageRepository;
    private final ProjectService projectService;
    private final ProjectPermissionService permissionService;
    private final UserService userService;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;
    private final AuditService auditService;
    private final com.example.remoteapp.file.FileService fileService;
    private final ReactionStore reactions;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final com.example.remoteapp.task.TaskService taskService;

    /**
     * Khởi tạo service (constructor injection tường minh).
     *
     * @param conversationRepository repository hội thoại
     * @param memberRepository       repository thành viên hội thoại
     * @param messageRepository      repository tin nhắn
     * @param projectService         danh sách dự án/thành viên
     * @param permissionService      kiểm tra quyền theo dự án
     * @param userService            ghép tên người gửi
     * @param notificationService    thông báo tin nhắn mới
     * @param messagingTemplate      broadcast STOMP
     * @param taskService            kiểm tra task được nhắc trong chat
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.1
     */
    public ChatService(ConversationRepository conversationRepository,
                       ConversationMemberRepository memberRepository,
                       MessageRepository messageRepository, ProjectService projectService,
                       ProjectPermissionService permissionService, UserService userService,
                       NotificationService notificationService,
                       SimpMessagingTemplate messagingTemplate, AuditService auditService, com.example.remoteapp.file.FileService fileService, ReactionStore reactions, org.springframework.context.ApplicationEventPublisher events,
                       com.example.remoteapp.task.TaskService taskService) {
        this.conversationRepository = conversationRepository;
        this.memberRepository = memberRepository;
        this.messageRepository = messageRepository;
        this.projectService = projectService;
        this.permissionService = permissionService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
        this.auditService = auditService;
        this.fileService = fileService;
        this.reactions = reactions;
        this.events = events;
        this.taskService = taskService;
    }

    /**
     * Danh sách hội thoại của người dùng (GROUP theo dự án + DIRECT), kèm unread + tin cuối.
     *
     * @param actorId người dùng
     * @return danh sách hội thoại, mới hoạt động trước
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    @Transactional
    public List<ConversationResponse> list(UUID actorId) {
        List<ConversationResponse> result = new ArrayList<>();
        for (ProjectResponse project : projectService.listForUser(actorId)) {
            result.addAll(listChannels(project.id(), actorId));
        }
        for (ConversationMember member : memberRepository.findByUserId(actorId)) {
            Conversation conversation = conversationRepository.findById(member.getConversationId())
                    .orElse(null);
            if (conversation == null || conversation.getDeletedAt() != null || conversation.getType() != ConversationType.DIRECT) {
                continue;
            }
            UUID peerId = peerId(conversation.getId(), actorId);
            String name = peerId == null
                    ? "Chat"
                    : userService.namesByIds(Set.of(peerId)).getOrDefault(peerId, "Chat");
            result.add(toConversationResponse(conversation, actorId, name, member));
        }
        result.sort(Comparator.comparing(this::activity).reversed());
        return result;
    }

    /**
     * Các kênh dự án hiện tại và kênh mặc định tạo lazy an toàn khi cạnh tranh.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    @Transactional
    public List<ConversationResponse> listChannels(UUID projectId, UUID actorId) {
        permissionService.requireMember(projectId, actorId);
        ensureGroupConversation(projectId);
        return conversationRepository.findByProjectIdAndTypeAndDeletedAtIsNullOrderByCreatedAtAsc(
                projectId, ConversationType.GROUP).stream()
                .map(conversation -> toConversationResponse(conversation, actorId, conversation.getName(),
                        memberRepository.findByConversationIdAndUserId(conversation.getId(), actorId).orElse(null)))
                .toList();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public ConversationResponse getConversation(UUID conversationId, UUID actorId) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        UUID peer = conversation.getType() == ConversationType.DIRECT ? peerId(conversationId, actorId) : null;
        String name = peer == null ? conversation.getName() : userService.namesByIds(Set.of(peer)).getOrDefault(peer, "Chat");
        return toConversationResponse(conversation, actorId, name,
                memberRepository.findByConversationIdAndUserId(conversationId, actorId).orElse(null));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional
    public ConversationResponse createChannel(UUID projectId, UUID actorId, ChannelRequest request) {
        permissionService.requireRole(projectId, actorId, ProjectRole.ADMIN);
        ensureGroupConversation(projectId);
        String name = normalizeChannelName(request.name());
        validateChannelName(projectId, name);
        Conversation conversation = new Conversation();
        conversation.setProjectId(projectId);
        conversation.setType(ConversationType.GROUP);
        conversation.setName(name);
        saveChannel(conversation);
        auditService.record(actorId, projectId, AuditAction.CHANNEL_CREATED, "CHANNEL", conversation.getId(), "name=" + name);
        return toConversationResponse(conversation, actorId, name, null);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional
    public ConversationResponse updateChannel(UUID conversationId, UUID actorId, ChannelRequest request) {
        Conversation conversation = requireChannelAdmin(conversationId, actorId, request.version());
        String name = normalizeChannelName(request.name());
        if (!name.equalsIgnoreCase(conversation.getName())) validateChannelName(conversation.getProjectId(), name);
        conversation.setName(name);
        saveChannel(conversation);
        auditService.record(actorId, conversation.getProjectId(), AuditAction.CHANNEL_UPDATED, "CHANNEL", conversationId, "name=" + name);
        return toConversationResponse(conversation, actorId, name,
                memberRepository.findByConversationIdAndUserId(conversationId, actorId).orElse(null));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional
    public void deleteChannel(UUID conversationId, UUID actorId, Long version) {
        Conversation conversation = requireChannelAdmin(conversationId, actorId, version);
        if (conversation.isDefaultChannel()) {
            throw new AppException(ErrorCode.CHANNEL_DEFAULT_PROTECTED, "Kênh mặc định được giữ cùng dự án");
        }
        conversation.setDeletedAt(Instant.now());
        saveChannel(conversation);
        events.publishEvent(new ConversationDeletedEvent(conversationId));
        auditService.record(actorId, conversation.getProjectId(), AuditAction.CHANNEL_DELETED, "CHANNEL", conversationId, "name=" + conversation.getName());
    }

    private Conversation requireChannelAdmin(UUID conversationId, UUID actorId, Long version) {
        Conversation conversation = conversationRepository.findByIdAndDeletedAtIsNull(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy kênh"));
        if (conversation.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Thao tác chỉ dành cho kênh dự án");
        }
        permissionService.requireRole(conversation.getProjectId(), actorId, ProjectRole.ADMIN);
        if (version == null || version != conversation.getVersion()) {
            throw new AppException(ErrorCode.RESOURCE_VERSION_CONFLICT, "Kênh vừa được cập nhật, vui lòng tải lại");
        }
        return conversation;
    }

    private String normalizeChannelName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 80) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tên kênh phải có từ 1 đến 80 ký tự");
        }
        return name.trim();
    }

    private void validateChannelName(UUID projectId, String name) {
        if (conversationRepository.existsByProjectIdAndNameIgnoreCaseAndDeletedAtIsNull(projectId, name)) {
            throw new AppException(ErrorCode.CHANNEL_NAME_EXISTS, "Tên kênh đã được sử dụng");
        }
    }

    private void saveChannel(Conversation conversation) {
        try {
            conversationRepository.saveAndFlush(conversation);
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.CHANNEL_NAME_EXISTS, "Tên kênh đã được sử dụng");
        }
    }

    /**
     * Tạo (hoặc lấy) hội thoại chat 1-1 — idempotent theo cặp user.
     *
     * @param actorId người yêu cầu
     * @param request người muốn chat cùng
     * @return hội thoại 1-1
     * @throws AppException USER_NOT_FOUND nếu người kia không tồn tại
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    @Transactional
    public ConversationResponse createDirect(UUID actorId, CreateDirectRequest request) {
        UUID targetId = request.userId();
        if (targetId.equals(actorId)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Không thể tạo hội thoại với chính mình");
        }
        String name = userService.namesByIds(Set.of(targetId)).get(targetId);
        if (name == null) {
            throw new AppException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng");
        }
        if (!projectService.hasCommonProject(actorId, targetId)) {
            throw new AppException(ErrorCode.DIRECT_COMMON_PROJECT_REQUIRED, "Bạn cần có dự án chung để gửi tin nhắn");
        }
        String key = directKey(actorId, targetId);
        conversationRepository.initializeDirect(UUID.randomUUID(), key);
        Conversation conversation = conversationRepository.findByDirectKey(key)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy hội thoại"));
        ensureMember(conversation.getId(), actorId);
        ensureMember(conversation.getId(), targetId);
        return toConversationResponse(conversation, actorId, name,
                memberRepository.findByConversationIdAndUserId(conversation.getId(), actorId)
                        .orElse(null));
    }

    /**
     * Lịch sử tin nhắn (phân trang ngược, trả về theo thứ tự thời gian tăng dần).
     *
     * @param conversationId hội thoại
     * @param actorId        người yêu cầu
     * @param before         mốc thời gian (null = mới nhất)
     * @param size           số tin mỗi trang (mặc định 20, tối đa 100)
     * @return danh sách tin nhắn
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional(readOnly = true)
    public List<MessageResponse> listMessages(UUID conversationId, UUID actorId, Instant before, Integer size) {
        return listMessages(conversationId, actorId, before, null, size);
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> listMessages(UUID conversationId, UUID actorId, Instant before, UUID beforeId,
                                              Integer size) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        int pageSize = size == null ? DEFAULT_PAGE_SIZE : Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(0, pageSize);
        if (beforeId != null && before == null) throw new AppException(ErrorCode.VALIDATION_ERROR, "Cursor thiếu thời gian");
        List<Message> messages = beforeId != null ? messageRepository.cursor(conversationId, before, beforeId, pageable) : before == null
                ? messageRepository.findByConversationIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                        conversationId, pageable)
                : messageRepository
                        .findByConversationIdAndDeletedAtIsNullAndCreatedAtBeforeOrderByCreatedAtDesc(
                                conversationId, before, pageable);
        List<Message> chronological = new ArrayList<>(messages);
        Collections.reverse(chronological);
        Map<UUID, String> names = userService.namesByIds(chronological.stream()
                .map(Message::getSenderId).filter(java.util.Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new)));
        return chronological.stream().map(message -> toMessage(message, names)).toList();
    }

    /**
     * Gửi tin nhắn: kiểm quyền → idempotent theo clientMessageId → lưu DB →
     * broadcast WS → thông báo cho thành viên khác.
     *
     * @param conversationId hội thoại
     * @param actorId        người gửi
     * @param request        nội dung + reply + clientMessageId
     * @return tin nhắn đã lưu
     * @throws AppException CONVERSATION_FORBIDDEN / MESSAGE_NOT_FOUND
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    @Transactional
    public MessageResponse send(UUID conversationId, UUID actorId, SendMessageRequest request) {
        Conversation conversation = conversationRepository.findByIdAndDeletedAtIsNull(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy hội thoại"));
        List<UUID> recipients = requireWritable(conversation, actorId);

        if (request.content().length() > 4000 || (request.content().isBlank() && request.attachmentIds().isEmpty())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Cần nội dung hoặc tệp đính kèm, nội dung tối đa 4000 ký tự");
        }
        if (request.clientMessageId() != null) {
            Optional<Message> existing = messageRepository
                    .findByConversationIdAndClientMessageId(conversationId, request.clientMessageId());
            if (existing.isPresent()) {
                Message saved = existing.get();
                Set<UUID> savedFiles = fileService.listByMessage(saved.getId()).stream().map(com.example.remoteapp.file.dto.FileResponse::id).collect(Collectors.toSet());
                if (!actorId.equals(saved.getSenderId()) || !request.content().equals(saved.getContent())
                        || !java.util.Objects.equals(request.replyToId(), saved.getReplyToId()) || !savedFiles.equals(new java.util.HashSet<>(request.attachmentIds()))) {
                    throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED, "Mã tin nhắn đã được dùng với nội dung khác");
                }
                return toMessage(existing.get(), userService.namesByIds(
                        Set.of(existing.get().getSenderId())));
            }
        }
        if (request.replyToId() != null) {
            Message replyTo = messageRepository.findByIdAndDeletedAtIsNull(request.replyToId())
                    .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND,
                            "Không tìm thấy tin nhắn được trả lời"));
            if (!conversationId.equals(replyTo.getConversationId())) {
                throw new AppException(ErrorCode.MESSAGE_NOT_FOUND,
                        "Tin nhắn được trả lời không thuộc hội thoại này");
            }
        }
        MentionResolution mention = resolveMentions(conversation, actorId, request);

        Message message = new Message();
        message.setConversationId(conversationId);
        message.setSenderId(actorId);
        message.setContent(request.content().trim());
        message.setReplyToId(request.replyToId());
        message.setClientMessageId(request.clientMessageId());
        message.setMentions(mention.payload());
        messageRepository.saveAndFlush(message);
        if (!request.attachmentIds().isEmpty()) fileService.bindChat(conversationId, message.getId(), actorId, request.attachmentIds());
        if (mention.payload() != null && mention.payload().ai() && !request.content().isBlank()) {
            events.publishEvent(new AiChatRequestedEvent(conversationId, conversation.getProjectId(),
                    actorId, message.getId(), stripAiMention(request.content())));
        }

        MessageResponse response = toMessage(message,
                userService.namesByIds(Set.of(actorId)));
        broadcast(conversationId, response);
        notifyOthers(conversationId, recipients, actorId, response, mention.recipients());
        notifyMentions(conversationId, response, mention.recipients());
        return response;
    }

    /**
     * Đánh dấu đã đọc tới một tin nhắn và broadcast read receipt.
     *
     * @param conversationId    hội thoại
     * @param actorId           người đọc
     * @param lastReadMessageId tin cuối đã đọc
     * @throws AppException MESSAGE_NOT_FOUND / CONVERSATION_FORBIDDEN
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    @Transactional
    public void markRead(UUID conversationId, UUID actorId, UUID lastReadMessageId) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        Message message = messageRepository.findByIdAndDeletedAtIsNull(lastReadMessageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND,
                        "Không tìm thấy tin nhắn"));
        if (!conversationId.equals(message.getConversationId())) {
            throw new AppException(ErrorCode.MESSAGE_NOT_FOUND,
                    "Tin nhắn không thuộc hội thoại này");
        }
        memberRepository.initialize(UUID.randomUUID(), conversationId, actorId);
        ConversationMember member = memberRepository.findLocked(conversationId, actorId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Không tìm thấy thành viên"));
        if (member.getLastReadMessageId() != null) {
            Message previous = messageRepository.findByIdAndDeletedAtIsNull(member.getLastReadMessageId()).orElse(null);
            if (previous != null && compareMessage(previous, message) >= 0) return;
        }
        member.setLastReadMessageId(lastReadMessageId);
        memberRepository.save(member);
        broadcast(conversationId, new ReadReceiptResponse(conversationId, actorId,
                lastReadMessageId, Instant.now()));
    }

    /**
     * Lấy (hoặc tạo) kênh GROUP của dự án.
     *
     * @param projectId dự án
     * @return hội thoại GROUP
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private Conversation ensureGroupConversation(UUID projectId) {
        conversationRepository.initializeDefault(UUID.randomUUID(), projectId);
        return conversationRepository.findByProjectIdAndType(projectId, ConversationType.GROUP)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy kênh mặc định"));
    }

    /**
     * Đảm bảo một người là thành viên hội thoại.
     *
     * @param conversationId hội thoại
     * @param userId         người dùng
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private void ensureMember(UUID conversationId, UUID userId) {
        memberRepository.initialize(UUID.randomUUID(), conversationId, userId);
    }

    /**
     * Tạo quan hệ thành viên mới.
     *
     * @param conversationId hội thoại
     * @param userId         người dùng
     * @return entity chưa lưu
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private ConversationMember newMember(UUID conversationId, UUID userId) {
        ConversationMember member = new ConversationMember();
        member.setConversationId(conversationId);
        member.setUserId(userId);
        return member;
    }

    /**
     * Kiểm tra quyền đọc hội thoại.
     *
     * @param conversation hội thoại
     * @param actorId      người yêu cầu
     * @throws AppException CONVERSATION_FORBIDDEN
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private void requireReadable(Conversation conversation, UUID actorId) {
        if (conversation.getType() == ConversationType.GROUP) {
            permissionService.requireMember(conversation.getProjectId(), actorId);
            return;
        }
        if (!memberRepository.existsByConversationIdAndUserId(conversation.getId(), actorId)) {
            throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN,
                    "Bạn không phải thành viên hội thoại này");
        }
    }

    /**
     * Kiểm tra quyền gửi tin và trả danh sách người nhận thông báo.
     *
     * @param conversation hội thoại
     * @param actorId      người gửi
     * @return danh sách thành viên nhận thông báo
     * @throws AppException CONVERSATION_FORBIDDEN (VIEWER không được gửi)
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    private List<UUID> requireWritable(Conversation conversation, UUID actorId) {
        if (conversation.getType() == ConversationType.GROUP) {
            permissionService.requireRole(conversation.getProjectId(), actorId, ProjectRole.MEMBER);
            return projectService.listMembers(conversation.getProjectId(), actorId).stream()
                    .map(ProjectMemberResponse::userId)
                    .toList();
        }
        if (!memberRepository.existsByConversationIdAndUserId(conversation.getId(), actorId)) {
            throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN,
                    "Bạn không phải thành viên hội thoại này");
        }
        UUID peer = peerId(conversation.getId(), actorId);
        if (peer == null || !projectService.hasCommonProject(actorId, peer)) {
            throw new AppException(ErrorCode.DIRECT_COMMON_PROJECT_REQUIRED, "Bạn cần có dự án chung để gửi tin nhắn");
        }
        return memberRepository.findByConversationId(conversation.getId()).stream()
                .map(ConversationMember::getUserId).toList();
    }

    /**
     * Thông báo tin nhắn mới cho người không được nhắc trực tiếp.
     *
     * @param conversationId hội thoại
     * @param recipients     người nhận thông báo
     * @param actorId        người gửi
     * @param message        tin vừa gửi
     * @param mentioned      người đã nhận notification mention
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private void notifyOthers(UUID conversationId, List<UUID> recipients, UUID actorId,
                              MessageResponse message, Set<UUID> mentioned) {
        String title = (message.senderName().isBlank() ? "Tin nhắn mới" : message.senderName())
                + " đã gửi tin nhắn";
        String body = preview(message.content());
        for (UUID userId : recipients) {
            if (!userId.equals(actorId) && !mentioned.contains(userId)) {
                notificationService.notify(userId, NotificationType.MESSAGE, title, body,
                        REF_TYPE, conversationId, null);
            }
        }
    }

    /**
     * Tạo notification mention cho thành viên được nhắc.
     *
     * @param conversationId hội thoại
     * @param message        tin vừa gửi
     * @param recipients     người được nhắc
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private void notifyMentions(UUID conversationId, MessageResponse message, Set<UUID> recipients) {
        if (recipients.isEmpty()) return;
        String title = (message.senderName().isBlank() ? "Ai đó" : message.senderName())
                + " đã nhắc đến bạn";
        String body = preview(message.content());
        for (UUID userId : recipients) {
            notificationService.notify(userId, NotificationType.MENTION, title, body,
                    REF_TYPE, conversationId, null);
        }
    }

    /**
     * Xác định người nhận mention và payload lưu trên message.
     *
     * @param conversation hội thoại GROUP
     * @param actorId      người gửi
     * @param request      payload gửi tin
     * @return payload hiển thị + tập người nhận đã loại người gửi
     * @throws AppException VALIDATION_ERROR nếu nhắc ngoài kênh nhóm hoặc sai thành viên/task
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private MentionResolution resolveMentions(Conversation conversation, UUID actorId,
                                              SendMessageRequest request) {
        boolean aiToken = request.content().toLowerCase(java.util.Locale.ROOT).contains("@trolyai");
        boolean aiRequested = request.mentionAi() || aiToken;
        boolean requested = request.mentionEveryone() || !request.mentionUserIds().isEmpty()
                || !request.mentionTaskIds().isEmpty() || aiRequested;
        if (!requested) return new MentionResolution(null, Set.of());
        if (conversation.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Chỉ nhắc đến trong kênh nhóm dự án");
        }
        if (request.mentionAi() && !aiToken) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Cần tag @TroLyAI để gọi trợ lý AI");
        }
        if (aiRequested && stripAiMention(request.content()).isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Nhập câu hỏi sau @TroLyAI");
        }
        UUID projectId = conversation.getProjectId();
        List<ProjectMemberResponse> memberList = projectService.listMembers(projectId, actorId);
        Map<UUID, String> names = memberList.stream().collect(Collectors.toMap(
                ProjectMemberResponse::userId, ProjectMemberResponse::fullName, (left, right) -> left));
        Set<UUID> targets = new LinkedHashSet<>();
        List<ChatMentionPayload.UserMention> users = new ArrayList<>();
        Set<UUID> seenUsers = new LinkedHashSet<>();
        if (request.mentionEveryone()) targets.addAll(names.keySet());
        for (UUID userId : request.mentionUserIds()) {
            if (userId == null || !names.containsKey(userId)) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Người được nhắc không thuộc dự án");
            }
            targets.add(userId);
            if (seenUsers.add(userId)) {
                users.add(new ChatMentionPayload.UserMention(userId, names.get(userId)));
            }
        }
        List<ChatMentionPayload.TaskMention> tasks = new ArrayList<>();
        Set<UUID> seenTasks = new LinkedHashSet<>();
        for (UUID taskId : request.mentionTaskIds()) {
            if (taskId == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Công việc được nhắc không hợp lệ");
            }
            com.example.remoteapp.task.TaskService.MentionTarget task =
                    taskService.mentionTarget(taskId, actorId);
            if (!projectId.equals(task.projectId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Công việc được nhắc không thuộc dự án");
            }
            if (task.createdBy() != null) targets.add(task.createdBy());
            targets.addAll(task.assigneeIds());
            if (seenTasks.add(taskId)) {
                tasks.add(new ChatMentionPayload.TaskMention(taskId, task.title(), task.status()));
            }
        }
        targets.remove(actorId);
        return new MentionResolution(new ChatMentionPayload(request.mentionEveryone(), users, tasks,
                aiRequested), targets);
    }

    private String stripAiMention(String content) {
        return content.replaceAll("(?i)@trolyai", "").trim();
    }

    private record MentionResolution(ChatMentionPayload payload, Set<UUID> recipients) { }

    /**
     * Broadcast một sự kiện tới topic của hội thoại.
     *
     * @param conversationId hội thoại
     * @param payload        DTO sự kiện (tin nhắn / read receipt)
     * @reference docs/plan-backend/02-danh-sach-api.md §12
     */
    private void broadcast(UUID conversationId, Object payload) {
        afterCommit(() -> {
            try { messagingTemplate.convertAndSend(TOPIC_PREFIX + conversationId, payload); }
            catch (RuntimeException ex) { log.debug("Không broadcast được tới hội thoại {}", conversationId); }
        });
    }

    /**
     * Tìm hội thoại hoặc ném lỗi.
     *
     * @param conversationId id hội thoại
     * @return entity hội thoại
     * @throws AppException CONVERSATION_NOT_FOUND
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private Conversation findConversation(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .filter(conversation -> conversation.getDeletedAt() == null)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND,
                        "Không tìm thấy hội thoại"));
    }

    /**
     * Tìm người chat cùng trong hội thoại 1-1.
     *
     * @param conversationId hội thoại
     * @param actorId        người dùng hiện tại
     * @return id người còn lại (null nếu không có)
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private UUID peerId(UUID conversationId, UUID actorId) {
        return memberRepository.findByConversationId(conversationId).stream()
                .map(ConversationMember::getUserId)
                .filter(userId -> !userId.equals(actorId))
                .findFirst()
                .orElse(null);
    }

    /**
     * Khoá cặp user đã sắp xếp để tạo chat 1-1 idempotent.
     *
     * @param first  user A
     * @param second user B
     * @return khoá "min_max"
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private String directKey(UUID first, UUID second) {
        String left = first.toString();
        String right = second.toString();
        return left.compareTo(right) <= 0 ? left + "_" + right : right + "_" + left;
    }

    /**
     * Dựng DTO hội thoại kèm unread + tin cuối.
     *
     * @param conversation hội thoại
     * @param actorId      người dùng hiện tại
     * @param name         tên hiển thị
     * @param member       quan hệ thành viên (có thể null)
     * @return DTO hội thoại
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private ConversationResponse toConversationResponse(Conversation conversation, UUID actorId,
                                                        String name, ConversationMember member) {
        Message last = messageRepository
                .findFirstByConversationIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(conversation.getId())
                .orElse(null);
        long unread = unreadCount(conversation.getId(), actorId, member);
        MessageResponse lastMessage = last == null ? null : toMessage(last,
                userService.namesByIds(senderIds(last)));
        UUID peer = conversation.getType() == ConversationType.DIRECT
                ? peerId(conversation.getId(), actorId) : null;
        boolean canSend = canSend(conversation, actorId);
        return new ConversationResponse(conversation.getId(), conversation.getType().name(),
                conversation.getProjectId(), name,
                member == null ? null : member.getLastReadMessageId(), unread, lastMessage,
                conversation.getCreatedAt(), conversation.getVersion(), conversation.isDefaultChannel(),
                canSend, canSend ? null :
                    (conversation.getType() == ConversationType.DIRECT ? "Bạn cần có dự án chung để gửi tin nhắn" : "Vai trò chỉ cho phép xem"),
                member != null && member.isMuted(), peer,
                peer == null ? null : userService.avatarKey(peer));
    }

    /**
     * Đếm tin chưa đọc của người dùng trong hội thoại.
     *
     * @param conversationId hội thoại
     * @param userId         người dùng
     * @param member         quan hệ thành viên (có thể null)
     * @return số tin chưa đọc
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
     */
    private long unreadCount(UUID conversationId, UUID userId, ConversationMember member) {
        if (member == null || member.getLastReadMessageId() == null) {
            return messageRepository.countByConversationIdAndSenderIdNot(conversationId, userId);
        }
        Message lastRead = messageRepository
                .findByIdAndDeletedAtIsNull(member.getLastReadMessageId())
                .orElse(null);
        if (lastRead == null) {
            return messageRepository.countByConversationIdAndSenderIdNot(conversationId, userId);
        }
        return messageRepository.countUnread(conversationId, userId, lastRead.getCreatedAt(), lastRead.getId());
    }

    /**
     * Ánh xạ tin nhắn sang DTO (tự lấy tên người gửi).
     *
     * @param message tin nhắn
     * @param names   map tên người dùng
     * @return DTO tin nhắn
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private MessageResponse toMessage(Message message, Map<UUID, String> names) {
        String senderName = "BOT_EVENT".equals(message.getKind()) ? "Trợ lý lịch"
                : "AI".equals(message.getKind()) ? "Trợ lý AI"
                : names.getOrDefault(message.getSenderId(), "");
        return new MessageResponse(message.getId(), message.getConversationId(),
                message.getSenderId(), senderName,
                message.getContent(), message.getReplyToId(), message.getClientMessageId(),
                message.getCreatedAt(), message.getKind(), userService.avatarUrl(message.getSenderId()),
                userService.avatarKey(message.getSenderId()),
                fileService.listByMessage(message.getId()), reactions.list(message.getId()), message.getBotEvent(),
                message.getMentions(), message.getAi());
    }

    private Set<UUID> senderIds(Message message) { return message.getSenderId() == null ? Set.of() : Set.of(message.getSenderId()); }

    /**
     * Tin gần nhất trong khoảng cho harness AI (mới nhất trước → đảo chronological).
     *
     * @reference docs/plan-cai-to/06-ai-tro-ly.md
     */
    @Transactional(readOnly = true)
    public List<MessageResponse> recentMessages(UUID conversationId, UUID actorId, Instant from, int limit) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        int size = Math.min(Math.max(limit, 1), 200);
        return chronological(messageRepository.range(conversationId, from, Instant.now(),
                PageRequest.of(0, size)));
    }

    /**
     * Tìm tin cũ theo khoảng + từ khoá cho tool search_chat_messages.
     *
     * @reference docs/plan-cai-to/06-ai-tro-ly.md
     */
    @Transactional(readOnly = true)
    public List<MessageResponse> searchMessages(UUID conversationId, UUID actorId, Instant from,
                                                Instant to, String query, int limit) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        int size = Math.min(Math.max(limit, 1), 50);
        Instant start = from == null ? Instant.now().minus(java.time.Duration.ofDays(30)) : from;
        Instant end = to == null ? Instant.now() : to;
        String keyword = query == null || query.isBlank() ? null : query.trim();
        List<Message> found = keyword == null
                ? messageRepository.range(conversationId, start, end, PageRequest.of(0, size))
                : messageRepository.search(conversationId, start, end, keyword, PageRequest.of(0, size));
        return chronological(found);
    }

    private List<MessageResponse> chronological(List<Message> newestFirst) {
        List<Message> chronological = new ArrayList<>(newestFirst);
        Collections.reverse(chronological);
        Map<UUID, String> names = userService.namesByIds(chronological.stream()
                .map(Message::getSenderId).filter(java.util.Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        return chronological.stream().map(message -> toMessage(message, names)).toList();
    }

    /**
     * Ghi tin trả lời của trợ lý AI (idempotent theo job).
     *
     * @param conversationId hội thoại nhóm
     * @param jobId          job AI
     * @param userMessageId  tin hỏi để reply
     * @param payload        nội dung có cấu trúc
     * @return tin AI đã lưu
     * @reference docs/plan-cai-to/06-ai-tro-ly.md
     */
    @Transactional
    public MessageResponse appendAiMessage(UUID conversationId, UUID jobId, UUID userMessageId,
                                           AiChatPayload payload) {
        Conversation channel = conversationRepository.findByIdAndDeletedAtIsNull(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND,
                        "Không tìm thấy hội thoại"));
        if (channel.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Trợ lý AI chỉ trả lời trong kênh dự án");
        }
        permissionService.requireProject(channel.getProjectId());
        Message existing = messageRepository.findByAiJobId(jobId).orElse(null);
        if (existing != null) {
            return toMessage(existing, Map.of());
        }
        Message message = new Message();
        message.setConversationId(conversationId);
        message.setKind("AI");
        message.setAiJobId(jobId);
        message.setAi(payload);
        message.setReplyToId(userMessageId);
        message.setContent(aiFallback(payload));
        messageRepository.saveAndFlush(message);
        MessageResponse response = toMessage(message, Map.of());
        broadcast(conversationId, response);
        return response;
    }

    private String aiFallback(AiChatPayload payload) {
        StringBuilder builder = new StringBuilder(payload.answer() == null || payload.answer().isBlank()
                ? "Trợ lý AI đã trả lời." : payload.answer());
        if (payload.table() != null) {
            if (payload.table().title() != null && !payload.table().title().isBlank()) {
                builder.append('\n').append(payload.table().title());
            }
            if (payload.table().columns() != null) {
                builder.append('\n').append(String.join(" | ", payload.table().columns()));
            }
            if (payload.table().rows() != null) {
                payload.table().rows().forEach(row -> builder.append('\n').append(String.join(" | ", row)));
            }
        }
        if (payload.links() != null) {
            payload.links().forEach(link -> builder.append('\n')
                    .append(link.title() == null ? "Liên kết" : link.title())
                    .append(link.url() == null ? "" : ": " + link.url()));
        }
        String text = builder.toString();
        return text.length() > 4000 ? text.substring(0, 4000) : text;
    }

    /** Append nội bộ, bot không có user giả và không nhận kind/payload từ REST/STOMP.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Transactional
    public MessageResponse appendBotEvent(UUID conversationId, com.example.remoteapp.chat.dto.BotEventPayload payload) {
        Conversation channel = conversationRepository.findByIdAndDeletedAtIsNull(conversationId)
            .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy kênh"));
        if (channel.getType() != ConversationType.GROUP) throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Bot chỉ gửi vào kênh dự án");
        permissionService.requireProject(channel.getProjectId());
        Message existing = messageRepository.findByBotOccurrenceId(payload.occurrenceId()).orElse(null);
        if (existing != null) return toMessage(existing, Map.of());
        Message message = new Message();
        message.setConversationId(conversationId); message.setKind("BOT_EVENT"); message.setBotOccurrenceId(payload.occurrenceId()); message.setBotEvent(payload);
        String fallback = payload.eventTitle() + "\n" + payload.eventBody() + "\n" + payload.eventAt().atZone(java.time.ZoneId.of(payload.timezone()))
                + (payload.eventUrl() == null ? "" : "\n" + payload.eventUrl());
        message.setContent(fallback.substring(0, Math.min(4000, fallback.length())));
        messageRepository.saveAndFlush(message);
        return toMessage(message, Map.of());
    }

    /** Snapshot cho delivery worker, không phải endpoint người dùng.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Transactional(readOnly=true)
    public MessageResponse botMessage(UUID messageId) {
        Message message = messageRepository.findByIdAndDeletedAtIsNull(messageId).filter(item -> "BOT_EVENT".equals(item.getKind()))
            .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND, "Không tìm thấy tin bot"));
        return toMessage(message, Map.of());
    }

    /** External delivery chạy sau transaction tạo message, ném lỗi để retry bền vững.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public void publishBotMessage(MessageResponse message) {
        messagingTemplate.convertAndSend(TOPIC_PREFIX + message.conversationId(), message);
    }

    private boolean canSend(Conversation conversation, UUID actorId) {
        if (conversation.getType() == ConversationType.DIRECT) {
            UUID peer = peerId(conversation.getId(), actorId);
            return peer != null && projectService.hasCommonProject(actorId, peer);
        }
        try { permissionService.requireRole(conversation.getProjectId(), actorId, ProjectRole.MEMBER); return true; }
        catch (AppException exception) { return false; }
    }

    private int compareMessage(Message first, Message second) {
        int time = first.getCreatedAt().compareTo(second.getCreatedAt());
        return time == 0 ? first.getId().toString().compareTo(second.getId().toString()) : time;
    }

    private void afterCommit(Runnable operation) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
                @Override public void afterCommit() { operation.run(); }
            });
        } else operation.run();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional
    public ConversationResponse preferences(UUID conversationId, UUID actorId, boolean muted) {
        Conversation conversation = findConversation(conversationId);
        requireReadable(conversation, actorId);
        ensureMember(conversationId, actorId);
        ConversationMember member = memberRepository.findLocked(conversationId, actorId)
            .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Không tìm thấy thành viên"));
        member.setMuted(muted);
        return getConversation(conversationId, actorId);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional
    public List<com.example.remoteapp.chat.dto.ReactionResponse> react(UUID messageId, UUID actorId, String key, boolean added) {
        Message message = messageRepository.findByIdAndDeletedAtIsNull(messageId)
            .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND, "Không tìm thấy tin nhắn"));
        Conversation conversation = conversationRepository.findByIdAndDeletedAtIsNull(message.getConversationId())
            .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy hội thoại"));
        requireWritable(conversation, actorId);
        if (!ReactionStore.EMOJI.containsKey(key)) throw new AppException(ErrorCode.REACTION_INVALID, "Biểu cảm không hợp lệ");
        reactions.set(messageId, actorId, key, added);
        List<com.example.remoteapp.chat.dto.ReactionResponse> result = reactions.list(messageId);
        Map<String, Object> event = Map.of("eventType", "REACTION_CHANGED", "conversationId", conversation.getId(), "resourceId", messageId, "payload", result, "occurredAt", Instant.now());
        afterCommit(() -> messagingTemplate.convertAndSend(TOPIC_PREFIX + conversation.getId() + ".events", event));
        return result;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public List<DirectCandidate> candidates(UUID actorId, String query) {
        Map<UUID, DirectCandidate> result = new java.util.LinkedHashMap<>();
        for (ProjectResponse project : projectService.listForUser(actorId)) {
            for (ProjectMemberResponse member : projectService.listMembers(project.id(), actorId)) {
                if (member.userId().equals(actorId)) continue;
                DirectCandidate old = result.get(member.userId());
                List<String> names = new ArrayList<>(old == null ? List.of() : old.projectNames());
                names.add(project.name());
                result.put(member.userId(), new DirectCandidate(member.userId(), member.fullName(), userService.avatarUrl(member.userId()), member.avatarKey(), names));
            }
        }
        String keyword = query == null ? "" : query.toLowerCase(java.util.Locale.ROOT).trim();
        return result.values().stream().filter(item -> (item.fullName() + " " + String.join(" ", item.projectNames())).toLowerCase(java.util.Locale.ROOT).contains(keyword)).toList();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public record DirectCandidate(UUID userId, String fullName, String avatarUrl, String avatarKey, List<String> projectNames) { }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<MessageResponse> links(UUID conversationId, UUID actorId, Pageable pageable) {
        requireReadable(findConversation(conversationId), actorId);
        return messageRepository.links(conversationId, pageable).map(message -> toMessage(message,
            userService.namesByIds(senderIds(message))));
    }

    /**
     * Mốc hoạt động gần nhất của hội thoại (dùng để sắp xếp danh sách).
     *
     * @param conversation DTO hội thoại
     * @return thời điểm tin cuối hoặc thời điểm tạo
     * @reference docs/plan-backend/02-danh-sach-api.md §8
     */
    private Instant activity(ConversationResponse conversation) {
        return conversation.lastMessage() == null
                ? conversation.createdAt()
                : conversation.lastMessage().createdAt();
    }

    /**
     * Cắt nội dung tin nhắn làm preview thông báo.
     *
     * @param content nội dung
     * @return preview ≤ 120 ký tự
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
     */
    private String preview(String content) {
        return content.length() <= PREVIEW_LENGTH
                ? content
                : content.substring(0, PREVIEW_LENGTH) + "...";
    }
}
