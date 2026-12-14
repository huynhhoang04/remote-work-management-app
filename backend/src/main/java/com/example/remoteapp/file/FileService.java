package com.example.remoteapp.file;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.file.dto.DocumentContent;
import com.example.remoteapp.file.dto.FileResponse;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTableRow;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Nghiệp vụ upload/download/xoá file đính kèm và avatar (plan 03 §H).
 *
 * <p>File gắn dự án/task/chat thì kiểm quyền qua {@link ProjectPermissionService};
 * file không gắn dự án (avatar) chỉ cần đã đăng nhập.</p>
 *
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
 */
@Service
public class FileService {

    private static final long MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024;
    private static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024;

    private static final Set<String> ALLOWED_MIME = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp",
            "video/mp4", "video/quicktime", "video/webm",
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
            "text/plain",
            "application/zip");

    private static final Set<String> IMAGE_MIME = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp");

    private final FileRepository fileRepository;
    private final StorageService storageService;
    private final ProjectPermissionService permissionService;
    private final List<FileScopeAuthorizer> authorizers;

    /**
     * Khởi tạo service (constructor injection tường minh).
     *
     * @param fileRepository      repository metadata file
     * @param storageService      cổng lưu trữ thật (local/Supabase)
     * @param permissionService   kiểm tra quyền theo dự án
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.1
     */
    public FileService(FileRepository fileRepository, StorageService storageService,
                       ProjectPermissionService permissionService, List<FileScopeAuthorizer> authorizers) {
        this.fileRepository = fileRepository;
        this.storageService = storageService;
        this.permissionService = permissionService;
        this.authorizers = authorizers;
    }

    /**
     * Upload file đính kèm (task/chat hoặc file tự do trong dự án).
     *
     * @param actorId   người upload
     * @param file      file multipart
     * @param projectId dự án liên quan (null nếu không gắn dự án)
     * @param taskId    task đính kèm (null nếu không)
     * @param messageId tin nhắn đính kèm (null nếu không)
     * @return metadata file
     * @throws AppException FILE_TYPE_NOT_ALLOWED / FILE_TOO_LARGE / PROJECT_FORBIDDEN
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    @Transactional
    public FileResponse storeAttachment(UUID actorId, MultipartFile file, UUID projectId,
                                        UUID taskId, UUID messageId) {
        if (messageId != null) throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Tải tệp qua hội thoại trước khi gửi tin");
        if (taskId != null) {
            UUID actual = authorizer("TASK").requireWrite(taskId, actorId);
            if (projectId != null && !projectId.equals(actual)) throw new AppException(ErrorCode.TASK_NOT_FOUND, "Công việc không thuộc dự án");
            projectId = actual;
        }
        if (projectId != null) {
            permissionService.requireRole(projectId, actorId, ProjectRole.MEMBER);
        }
        validate(file, ALLOWED_MIME, MAX_ATTACHMENT_BYTES);
        FileMeta meta = persist(actorId, file, projectId, taskId, messageId);
        return FileResponse.from(meta);
    }

    /**
     * Upload avatar (chỉ ảnh, ≤ 5MB) — trả URL tương đối để lưu vào hồ sơ.
     *
     * @param actorId người dùng
     * @param file    file ảnh
     * @return URL tải avatar qua API
     * @throws AppException FILE_TYPE_NOT_ALLOWED / FILE_TOO_LARGE
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4
     */
    @Transactional
    public String storeAvatar(UUID actorId, MultipartFile file) {
        validate(file, IMAGE_MIME, MAX_AVATAR_BYTES);
        FileMeta meta = persist(actorId, file, null, null, null);
        meta.setPublicAvatar(true);
        return "/api/v1/files/" + meta.getId();
    }

    /**
     * Upload ảnh avatar/nền dự án (chỉ ảnh, ≤ 5MB) — ADMIN+ của dự án.
     *
     * @param projectId dự án
     * @param actorId   người upload
     * @param file      file ảnh
     * @return URL file để lưu vào dự án
     * @throws AppException FILE_TYPE_NOT_ALLOWED / FILE_TOO_LARGE / PROJECT_FORBIDDEN
     * @reference docs/plan-backend/02-danh-sach-api.md §4
     */
    @Transactional
    public String storeProjectImage(UUID projectId, UUID actorId, MultipartFile file) {
        permissionService.requireRole(projectId, actorId, ProjectRole.ADMIN);
        validate(file, IMAGE_MIME, MAX_AVATAR_BYTES);
        FileMeta meta = persist(actorId, file, projectId, null, null);
        return "/api/v1/files/" + meta.getId();
    }

    /**
     * Mở file để tải về (kiểm quyền theo dự án nếu file gắn dự án).
     *
     * @param actorId người tải
     * @param fileId  id file
     * @return metadata + luồng nội dung
     * @throws AppException FILE_NOT_FOUND / PROJECT_FORBIDDEN
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    @Transactional(readOnly = true)
    public FileDownload open(UUID actorId, UUID fileId) {
        FileMeta meta = findFile(fileId);
        requireReadable(meta, actorId);
        return new FileDownload(meta.getName(), meta.getMimeType(), meta.getSize(),
                storageService.open(meta.getStorageKey()));
    }

    /**
     * Xoá file — người upload hoặc OWNER/ADMIN dự án.
     *
     * @param actorId người yêu cầu
     * @param fileId  id file
     * @throws AppException FILE_NOT_FOUND / PROJECT_FORBIDDEN
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    @Transactional
    public void delete(UUID actorId, UUID fileId) {
        FileMeta meta = findFile(fileId);
        requireReadable(meta, actorId);
        if (meta.getMessageId() != null) throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Không thể xóa tệp đã gửi trong tin nhắn");
        if (meta.getConversationId() != null && !meta.getOwnerId().equals(actorId)) {
            throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Chỉ người tải lên được xóa tệp tạm");
        }
        if (!meta.getOwnerId().equals(actorId)) {
            if (meta.getProjectId() == null) {
                throw new AppException(ErrorCode.PROJECT_FORBIDDEN,
                        "Bạn không có quyền xoá file này");
            }
            permissionService.requireRole(meta.getProjectId(), actorId, ProjectRole.ADMIN);
        }
        storageService.delete(meta.getStorageKey());
        fileRepository.delete(meta);
    }

    /**
     * Xoá file đính kèm của một task (kiểm tra file đúng task).
     *
     * @param actorId người yêu cầu
     * @param taskId  task chứa file
     * @param fileId  id file
     * @throws AppException FILE_NOT_FOUND nếu file không thuộc task
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    @Transactional
    public void deleteAttachment(UUID actorId, UUID taskId, UUID fileId) {
        FileMeta meta = findFile(fileId);
        if (!taskId.equals(meta.getTaskId())) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND, "Không tìm thấy file đính kèm");
        }
        delete(actorId, fileId);
    }

    /**
     * Liệt kê file đính kèm của task (dùng khi dựng TaskResponse).
     *
     * @param taskId id task
     * @return danh sách metadata file
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    @Transactional(readOnly = true)
    public List<FileResponse> listByTask(UUID taskId) {
        return fileRepository.findByTaskIdOrderByCreatedAtAsc(taskId).stream()
                .map(FileResponse::from)
                .toList();
    }

    /** Upload tạm có scope và owner, chưa chia sẻ cho người khác trước khi gửi tin.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @Transactional
    public FileResponse uploadChat(UUID conversationId, UUID actorId, MultipartFile file) {
        UUID projectId = authorizer("CONVERSATION").requireWrite(conversationId, actorId);
        validate(file, ALLOWED_MIME, MAX_ATTACHMENT_BYTES);
        FileMeta meta = persist(actorId, file, projectId, null, null);
        meta.setConversationId(conversationId);
        return FileResponse.from(meta);
    }

    /** Gắn atomically tối đa 10 file riêng của actor vào tin cùng scope.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @Transactional
    public void bindChat(UUID conversationId, UUID messageId, UUID actorId, List<UUID> ids) {
        if (ids.size() > 10 || ids.stream().anyMatch(java.util.Objects::isNull) || Set.copyOf(ids).size() != ids.size()) {
            throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Chỉ được gửi tối đa 10 tệp khác nhau");
        }
        for (UUID id : ids.stream().sorted().toList()) {
            FileMeta meta = fileRepository.findForUpdate(id).orElseThrow(() ->
                    new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Không tìm thấy tệp đính kèm"));
            if (!actorId.equals(meta.getOwnerId()) || !conversationId.equals(meta.getConversationId())
                    || meta.getMessageId() != null || meta.getTaskId() != null) {
                throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Tệp không thuộc bạn, sai hội thoại hoặc đã gửi");
            }
            meta.setMessageId(messageId);
        }
        fileRepository.flush();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @Transactional(readOnly = true)
    public List<FileResponse> listByMessage(UUID messageId) {
        return fileRepository.findByMessageIdOrderByCreatedAtAsc(messageId).stream().map(FileResponse::from).toList();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<FileResponse> chatMedia(UUID conversationId, UUID actorId,
            boolean images, org.springframework.data.domain.Pageable pageable) {
        authorizer("CONVERSATION").requireRead(conversationId, actorId);
        return fileRepository.media(conversationId, images, pageable).map(FileResponse::from);
    }

    /**
     * Danh sách tài liệu đã gửi trong hội thoại (metadata cho harness AI).
     *
     * @param conversationId hội thoại
     * @param actorId        người yêu cầu
     * @param limit          số tài liệu tối đa
     * @return metadata tài liệu, mới nhất trước
     * @reference docs/plan-cai-to/06-ai-tro-ly.md
     */
    @Transactional(readOnly = true)
    public List<FileResponse> listChatDocuments(UUID conversationId, UUID actorId, int limit) {
        authorizer("CONVERSATION").requireRead(conversationId, actorId);
        int size = Math.min(Math.max(limit, 1), 100);
        return fileRepository.findByConversationIdAndMessageIdIsNotNullOrderByCreatedAtDesc(
                conversationId, PageRequest.of(0, size)).stream().map(FileResponse::from).toList();
    }

    /**
     * Trích xuất text của tài liệu thuộc hội thoại để bơm cho AI khi được hỏi.
     *
     * @param conversationId hội thoại chứa file
     * @param fileId         id file
     * @param actorId        người yêu cầu
     * @param maxChars       số ký tự tối đa
     * @return metadata + nội dung (text null nếu không hỗ trợ)
     * @reference docs/plan-cai-to/06-ai-tro-ly.md
     */
    @Transactional(readOnly = true)
    public DocumentContent extractText(UUID conversationId, UUID fileId, UUID actorId, int maxChars) {
        FileMeta meta = findFile(fileId);
        if (!conversationId.equals(meta.getConversationId())) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND, "Không tìm thấy tài liệu trong hội thoại");
        }
        requireReadable(meta, actorId);
        String mime = meta.getMimeType() == null ? "" : meta.getMimeType().toLowerCase(Locale.ROOT);
        String text = null;
        try (InputStream stream = storageService.open(meta.getStorageKey())) {
            if (mime.startsWith("text/") || mime.equals("application/json")
                    || mime.equals("application/xml") || mime.equals("text/csv")) {
                text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } else if (mime.equals("application/pdf")) {
                try (PDDocument document = PDDocument.load(stream)) {
                    text = new PDFTextStripper().getText(document);
                }
            } else if (mime.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) {
                try (XWPFDocument document = new XWPFDocument(stream)) {
                    StringBuilder builder = new StringBuilder();
                    document.getParagraphs().forEach(paragraph -> builder.append(paragraph.getText()).append('\n'));
                    document.getTables().forEach(table -> table.getRows().forEach(row -> {
                        row.getTableCells().forEach(cell -> builder.append(cell.getText()).append(" | "));
                        builder.append('\n');
                    }));
                    text = builder.toString();
                }
            } else if (mime.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    || mime.equals("application/vnd.ms-excel")) {
                try (Workbook workbook = WorkbookFactory.create(stream)) {
                    DataFormatter formatter = new DataFormatter();
                    StringBuilder builder = new StringBuilder();
                    for (Sheet sheet : workbook) {
                        builder.append("Sheet: ").append(sheet.getSheetName()).append('\n');
                        int rowCount = 0;
                        for (Row row : sheet) {
                            if (rowCount++ >= 200) break;
                            int cellCount = 0;
                            for (Cell cell : row) {
                                if (cellCount++ >= 30) break;
                                builder.append(formatter.formatCellValue(cell)).append(" | ");
                            }
                            builder.append('\n');
                        }
                    }
                    text = builder.toString();
                }
            } else if (mime.equals("application/vnd.openxmlformats-officedocument.presentationml.presentation")
                    || mime.equals("application/vnd.openxmlformats-officedocument.presentationml.slideshow")) {
                try (XMLSlideShow slideShow = new XMLSlideShow(stream)) {
                    StringBuilder builder = new StringBuilder();
                    int slideNumber = 0;
                    for (XSLFSlide slide : slideShow.getSlides()) {
                        builder.append("Slide ").append(++slideNumber).append('\n');
                        for (XSLFShape shape : slide.getShapes()) {
                            if (shape instanceof XSLFTextShape textShape) {
                                String value = textShape.getText();
                                if (value != null && !value.isBlank()) builder.append(value).append('\n');
                            } else if (shape instanceof XSLFTable table) {
                                for (XSLFTableRow row : table.getRows()) {
                                    for (XSLFTableCell cell : row.getCells()) {
                                        builder.append(cell.getText()).append(" | ");
                                    }
                                    builder.append('\n');
                                }
                            }
                        }
                    }
                    text = builder.toString();
                }
            }
        } catch (Exception ex) {
            throw new AppException(ErrorCode.STORAGE_ERROR, "Không đọc được nội dung tài liệu: "
                    + ex.getMessage());
        }
        boolean truncated = text != null && text.length() > maxChars;
        if (truncated) {
            text = text.substring(0, maxChars);
        }
        return new DocumentContent(meta.getId(), meta.getName(), meta.getMimeType(), meta.getSize(),
                "/api/v1/files/" + meta.getId(), text, truncated);
    }

    /** Xóa upload chưa gửi, URL phải khớp scope.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    @Transactional
    public void deleteChatUpload(UUID conversationId, UUID fileId, UUID actorId) {
        FileMeta meta = findFile(fileId);
        if (!conversationId.equals(meta.getConversationId()) || !actorId.equals(meta.getOwnerId()) || meta.getMessageId() != null) {
            throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Không thể xóa tệp tạm này");
        }
        delete(actorId, fileId);
    }

    private FileScopeAuthorizer authorizer(String scope) {
        return authorizers.stream().filter(item -> item.scope().equals(scope)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.VALIDATION_ERROR, "Không tìm thấy phạm vi tệp"));
    }

    private void requireReadable(FileMeta meta, UUID actorId) {
        if (meta.getConversationId() != null) {
            authorizer("CONVERSATION").requireRead(meta.getConversationId(), actorId);
            if (meta.getMessageId() == null && !actorId.equals(meta.getOwnerId())) {
                throw new AppException(ErrorCode.MESSAGE_ATTACHMENT_INVALID, "Tệp chưa được gửi");
            }
        } else if (meta.getTaskId() != null) {
            authorizer("TASK").requireRead(meta.getTaskId(), actorId);
        } else if (meta.getProjectId() != null) {
            permissionService.requireMember(meta.getProjectId(), actorId);
        } else if (!meta.isPublicAvatar() && !actorId.equals(meta.getOwnerId())) {
            throw new AppException(ErrorCode.PROJECT_FORBIDDEN, "Bạn không có quyền xem tệp này");
        }
    }

    /**
     * Kiểm tra MIME + kích thước file.
     *
     * @param file    file multipart
     * @param allowed tập MIME được phép
     * @param maxSize kích thước tối đa (byte)
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    private void validate(MultipartFile file, Set<String> allowed, long maxSize) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "File rỗng");
        }
        if (file.getSize() > maxSize) {
            throw new AppException(ErrorCode.FILE_TOO_LARGE,
                    "File vượt quá giới hạn " + (maxSize / (1024 * 1024)) + "MB");
        }
        String mime = file.getContentType() == null
                ? "application/octet-stream"
                : file.getContentType().toLowerCase(Locale.ROOT);
        if (!allowed.contains(mime)) {
            throw new AppException(ErrorCode.FILE_TYPE_NOT_ALLOWED,
                    "Loại file không được phép: " + mime);
        }
    }

    /**
     * Lưu nội dung vào storage + metadata vào DB (xoá object nếu DB lỗi).
     *
     * @param actorId   người upload
     * @param file      file multipart
     * @param projectId dự án (có thể null)
     * @param taskId    task (có thể null)
     * @param messageId tin nhắn (có thể null)
     * @return metadata đã lưu
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    private FileMeta persist(UUID actorId, MultipartFile file, UUID projectId,
                             UUID taskId, UUID messageId) {
        String storageKey = UUID.randomUUID() + extensionOf(file);
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new AppException(ErrorCode.STORAGE_ERROR, "Không đọc được file");
        }
        storageService.store(storageKey, content, file.getContentType());

        FileMeta meta = new FileMeta();
        meta.setOwnerId(actorId);
        meta.setProjectId(projectId);
        meta.setTaskId(taskId);
        meta.setMessageId(messageId);
        meta.setName(originalName(file));
        meta.setMimeType(file.getContentType());
        meta.setSize(file.getSize());
        meta.setStorageKey(storageKey);
        try {
            return fileRepository.save(meta);
        } catch (RuntimeException ex) {
            storageService.delete(storageKey);
            throw ex;
        }
    }

    /**
     * Tìm metadata file hoặc ném lỗi thống nhất.
     *
     * @param fileId id file
     * @return metadata
     * @throws AppException FILE_NOT_FOUND
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    private FileMeta findFile(UUID fileId) {
        return fileRepository.findById(fileId)
                .orElseThrow(() -> new AppException(ErrorCode.FILE_NOT_FOUND, "Không tìm thấy file"));
    }

    /**
     * Lấy tên file gốc đã làm sạch (bỏ đường dẫn, giới hạn 255 ký tự).
     *
     * @param file file multipart
     * @return tên file an toàn
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    private String originalName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "file";
        }
        String cleaned = name.replace('\\', '/');
        cleaned = cleaned.substring(cleaned.lastIndexOf('/') + 1).trim();
        return cleaned.length() > 255 ? cleaned.substring(cleaned.length() - 255) : cleaned;
    }

    /**
     * Sinh phần mở rộng file từ tên gốc (fallback theo MIME).
     *
     * @param file file multipart
     * @return chuỗi bắt đầu bằng "." hoặc rỗng
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H
     */
    private String extensionOf(MultipartFile file) {
        String name = originalName(file);
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (ext.matches("[a-z0-9]{1,10}")) {
                return "." + ext;
            }
        }
        String mime = file.getContentType();
        if (mime == null) {
            return "";
        }
        return switch (mime.toLowerCase(Locale.ROOT)) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            case "application/pdf" -> ".pdf";
            case "text/plain" -> ".txt";
            case "application/zip" -> ".zip";
            default -> "";
        };
    }

    /**
     * Kết quả tải file (metadata + luồng nội dung).
     *
     * @param name      tên file
     * @param mimeType  MIME type
     * @param size      kích thước
     * @param stream    luồng nội dung
     * @reference docs/plan-backend/02-danh-sach-api.md §11
     */
    public record FileDownload(String name, String mimeType, long size, InputStream stream) {
    }
}
