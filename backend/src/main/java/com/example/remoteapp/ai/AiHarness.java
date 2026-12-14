package com.example.remoteapp.ai;

import com.example.remoteapp.chat.dto.AiChatPayload;
import com.example.remoteapp.file.dto.FileResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Harness: system prompt + project prompt + context + vòng tool call + parse JSON.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Component
public class AiHarness {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final AiClient aiClient;
    private final AiProperties properties;
    private final AiToolExecutor toolExecutor;
    private final ObjectMapper objectMapper;

    public AiHarness(AiClient aiClient, AiProperties properties, AiToolExecutor toolExecutor,
                     ObjectMapper objectMapper) {
        this.aiClient = aiClient;
        this.properties = properties;
        this.toolExecutor = toolExecutor;
        this.objectMapper = objectMapper;
    }

    /**
     * Trả lời một câu hỏi trong chat.
     *
     * @param context context đã gom
     * @return payload cho message AI
     * @throws AiException khi không gọi được nhà cung cấp (worker sẽ retry)
     */
    public AiChatPayload answer(AiChatContext context) {
        if (!properties.isConfigured()) {
            return failed("Trợ lý AI chưa được cấu hình. Quản trị viên cần đặt OPENROUTER_API_KEY và OPENROUTER_MODEL.");
        }
        List<AiMessage> messages = new ArrayList<>();
        messages.add(AiMessage.system(AiPrompts.SYSTEM));
        if (context.projectPrompt() != null && !context.projectPrompt().isBlank()) {
            messages.add(AiMessage.system("QUY TẮC RIÊNG CỦA DỰ ÁN:\n" + context.projectPrompt()));
        }
        messages.add(AiMessage.user(userContext(context)));
        List<AiTool> tools = AiTools.chatTools();

        AiCompletion last = null;
        for (int round = 0; round < Math.max(1, properties.getMaxToolRounds()); round++) {
            AiCompletion completion = aiClient.chat(messages, tools);
            last = completion;
            if (completion.toolCalls() == null || completion.toolCalls().isEmpty()) {
                return parse(completion.content(), context);
            }
            messages.add(AiMessage.assistant(completion.content(), completion.toolCalls()));
            for (AiToolCall call : completion.toolCalls()) {
                messages.add(AiMessage.tool(call.id(),
                        toolExecutor.execute(call.name(), call.arguments(), context, call.id())));
            }
        }
        return parse(last == null ? null : last.content(), context);
    }

    private String userContext(AiChatContext context) {
        ZoneId zone = ZoneId.of(context.timezone());
        return """
                THỜI ĐIỂM HIỆN TẠI: %s (%s)
                DỰ ÁN: %s
                MÔ TẢ DỰ ÁN: %s
                NGƯỜI HỎI: %s (vai trò: %s)
                CÂU HỎI: %s

                DANH SÁCH CÔNG VIỆC:
                %s

                TÀI LIỆU TRONG CHAT (chỉ metadata; muốn đọc nội dung thì gọi get_chat_document):
                %s

                LỊCH SỬ CHAT 7 NGÀY GẦN NHẤT:
                %s

                HƯỚNG DẪN:
                - Nếu cần dữ liệu cũ hơn 7 ngày, gọi search_chat_messages.
                - Nếu cần đọc tài liệu, gọi get_chat_document với fileId trong danh sách.
                - Nếu người dùng nhờ tạo nhắc lịch, gọi create_chat_reminder; nếu thiếu ngày/giờ hãy hỏi lại.
                - Trả về đúng JSON object theo system prompt.
                """.formatted(
                DATE_TIME.format(context.now().atZone(zone)), context.timezone(),
                context.projectName(), context.projectDescription() == null ? "-" : context.projectDescription(),
                context.actorName(), context.actorRole(), context.question(),
                context.tasks(), context.documents(), context.messages());
    }

    private AiChatPayload parse(String content, AiChatContext context) {
        if (content == null || content.isBlank()) {
            return failed("Trợ lý AI không trả về nội dung. Vui lòng thử lại.");
        }
        String cleaned = content.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            if (firstNewline >= 0) cleaned = cleaned.substring(firstNewline + 1);
            if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
            cleaned = cleaned.trim();
        }
        int start = cleaned.indexOf('{');
        if (start < 0) {
            return new AiChatPayload("READY", cleaned, null, null, properties.getModel(), null);
        }
        String candidate = cleaned.substring(start);
        int end = candidate.lastIndexOf('}');
        if (end > 0) candidate = candidate.substring(0, end + 1);

        JsonNode root = parseJson(candidate);
        if (root == null) {
            String extracted = extractAnswer(candidate);
            if (extracted != null && !extracted.isBlank()) {
                String answer = truncate(unescape(extracted), 4_000);
                return new AiChatPayload("READY", answer, null, extractAnswerLinks(answer),
                        properties.getModel(), null);
            }
            return new AiChatPayload("READY", cleaned, null, null, properties.getModel(), null);
        }
        String answer = root.path("answer").asText("");
        if (answer.isBlank()) answer = "Trợ lý AI đã trả lời.";
        answer = truncate(answer, 4_000);
        AiChatPayload.Table table = parseTable(root.get("table"));
        List<AiChatPayload.Link> links = parseLinks(root.get("links"), context);
        if (links.isEmpty()) links = extractAnswerLinks(answer);
        return new AiChatPayload("READY", answer, table, links, properties.getModel(), null);
    }

    private JsonNode parseJson(String candidate) {
        try {
            return objectMapper.readTree(candidate);
        } catch (Exception ignored) {
            // model đôi khi trả newline chưa escape trong JSON string
        }
        String sanitized = candidate
                .replaceAll("(?<!\\\\)\\n", "\\\\n")
                .replaceAll("(?<!\\\\)\\r", "\\\\r")
                .replaceAll("(?<!\\\\)\\t", "\\\\t");
        try {
            return objectMapper.readTree(sanitized);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String extractAnswer(String candidate) {
        int marker = candidate.indexOf("\"answer\"");
        if (marker < 0) return null;
        int colon = candidate.indexOf(':', marker + 8);
        if (colon < 0) return null;
        int quote = candidate.indexOf('"', colon + 1);
        if (quote < 0) return null;
        String value = candidate.substring(quote + 1);
        if (value.endsWith("\"}")) {
            value = value.substring(0, value.length() - 2);
        } else if (value.endsWith("\"")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private String unescape(String value) {
        return value.replace("\\n", "\n").replace("\\r", "")
                .replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private List<AiChatPayload.Link> extractAnswerLinks(String answer) {
        List<AiChatPayload.Link> links = new ArrayList<>();
        Matcher matcher = Pattern.compile("https://[^\\s\"'<>]+").matcher(answer);
        while (matcher.find() && links.size() < 3) {
            String url = matcher.group().replaceAll("[.,;:)\\]]+$", "");
            links.add(new AiChatPayload.Link(url, url, null, null));
        }
        return links;
    }

    private AiChatPayload.Table parseTable(JsonNode node) {
        if (node == null || !node.isObject()) return null;
        JsonNode columnsNode = node.get("columns");
        JsonNode rowsNode = node.get("rows");
        if (columnsNode == null || !columnsNode.isArray() || rowsNode == null || !rowsNode.isArray()) {
            return null;
        }
        List<String> columns = new ArrayList<>();
        for (JsonNode cell : columnsNode) {
            if (columns.size() >= 8) break;
            columns.add(truncate(cell.asText(""), 200));
        }
        List<List<String>> rows = new ArrayList<>();
        for (JsonNode rowNode : rowsNode) {
            if (rows.size() >= 40 || !rowNode.isArray()) break;
            List<String> row = new ArrayList<>();
            for (JsonNode cell : rowNode) {
                if (row.size() >= columns.size()) break;
                row.add(truncate(cell.asText(""), 200));
            }
            rows.add(row);
        }
        if (columns.isEmpty() || rows.isEmpty()) return null;
        return new AiChatPayload.Table(node.path("title").asText(""), columns, rows);
    }

    private List<AiChatPayload.Link> parseLinks(JsonNode node, AiChatContext context) {
        if (node == null || !node.isArray()) return List.of();
        List<AiChatPayload.Link> links = new ArrayList<>();
        for (JsonNode item : node) {
            if (links.size() >= 8) break;
            UUID fileId = null;
            String rawFileId = item.path("fileId").asText("");
            if (!rawFileId.isBlank()) {
                try {
                    fileId = UUID.fromString(rawFileId);
                } catch (IllegalArgumentException ignored) {
                    fileId = null;
                }
            }
            if (fileId != null) {
                FileResponse file = context.documentsById().get(fileId);
                if (file == null) continue;
                String title = item.path("title").asText(file.name());
                links.add(new AiChatPayload.Link(truncate(title, 200), file.url(), fileId,
                        file.mimeType()));
                continue;
            }
            String url = item.path("url").asText("");
            if (!url.startsWith("https://")) continue;
            String title = item.path("title").asText(url);
            links.add(new AiChatPayload.Link(truncate(title, 200), truncate(url, 2_000), null, null));
        }
        return links;
    }

    private AiChatPayload failed(String message) {
        return new AiChatPayload("FAILED", message, null, null, properties.getModel(), message);
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
