package com.example.remoteapp.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Gọi OpenRouter Chat Completions (OpenAI-compatible) và parse tool_calls.
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 * @reference https://openrouter.ai/docs/guides/features/tool-calling
 */
@Component
public class OpenRouterClient implements AiClient {

    private final RestClient restClient;
    private final AiProperties properties;

    public OpenRouterClient(@Qualifier("openRouterRestClient") RestClient restClient,
                            AiProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public AiCompletion chat(List<AiMessage> messages, List<AiTool> tools) {
        if (!properties.isConfigured()) {
            throw new AiException("Trợ lý AI chưa được cấu hình");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("messages", messages.stream().map(this::messageJson).toList());
        body.put("temperature", properties.getTemperature());
        body.put("max_tokens", properties.getMaxTokens());
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools.stream().map(this::toolJson).toList());
            body.put("tool_choice", "auto");
        }

        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException exception) {
            throw new AiException("OpenRouter HTTP " + exception.getStatusCode().value()
                    + ": " + truncate(exception.getResponseBodyAsString(), 300));
        } catch (RestClientException exception) {
            throw new AiException("Không gọi được OpenRouter: " + exception.getMessage());
        }
        if (response == null) {
            throw new AiException("OpenRouter trả về rỗng");
        }
        JsonNode error = response.path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            throw new AiException("OpenRouter: " + truncate(error.path("message").asText("lỗi"), 300));
        }
        JsonNode choice = response.path("choices").path(0).path("message");
        if (choice.isMissingNode()) {
            throw new AiException("OpenRouter không trả về choices");
        }
        String content = choice.path("content").isNull() ? null : choice.path("content").asText(null);
        List<AiToolCall> calls = new ArrayList<>();
        for (JsonNode call : choice.path("tool_calls")) {
            calls.add(new AiToolCall(call.path("id").asText(), call.path("function").path("name").asText(),
                    call.path("function").path("arguments").asText("{}")));
        }
        if ((content == null || content.isBlank()) && calls.isEmpty()) {
            throw new AiException("OpenRouter trả về nội dung rỗng");
        }
        return new AiCompletion(content, calls);
    }

    private Map<String, Object> messageJson(AiMessage message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("role", message.role());
        if (message.toolCallId() != null) {
            map.put("tool_call_id", message.toolCallId());
        }
        if (message.content() != null) {
            map.put("content", message.content());
        } else if ("assistant".equals(message.role())) {
            map.put("content", null);
        }
        if (message.toolCalls() != null && !message.toolCalls().isEmpty()) {
            map.put("tool_calls", message.toolCalls().stream().map(call -> Map.of(
                    "id", call.id(),
                    "type", "function",
                    "function", Map.of("name", call.name(), "arguments", call.arguments()))).toList());
        }
        return map;
    }

    private Map<String, Object> toolJson(AiTool tool) {
        return Map.of("type", "function", "function", Map.of(
                "name", tool.name(),
                "description", tool.description(),
                "parameters", tool.parameters()));
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
