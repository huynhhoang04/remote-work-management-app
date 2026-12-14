package com.example.remoteapp.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.remoteapp.chat.dto.AiChatPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AiHarnessTest {

    @Mock private AiClient aiClient;
    @Mock private AiToolExecutor toolExecutor;

    private AiProperties properties;
    private AiHarness harness;

    @BeforeEach
    void setUp() {
        properties = new AiProperties();
        properties.setApiKey("test-key");
        properties.setModel("test-model");
        harness = new AiHarness(aiClient, properties, toolExecutor, new ObjectMapper());
    }

    @Test
    void parsesAnswerTableAndLinks() {
        String json = """
                {"answer":"Có 2 việc","table":{"title":"Tiến độ","columns":["Việc","Trạng thái"],"rows":[["A","TODO"],["B","DONE"]]},"links":[]}
                """;
        when(aiClient.chat(anyList(), anyList())).thenReturn(new AiCompletion(json, List.of()));

        AiChatPayload payload = harness.answer(context());

        assertThat(payload.status()).isEqualTo("READY");
        assertThat(payload.answer()).isEqualTo("Có 2 việc");
        assertThat(payload.table()).isNotNull();
        assertThat(payload.table().columns()).containsExactly("Việc", "Trạng thái");
        assertThat(payload.table().rows()).hasSize(2);
    }

    @Test
    void runsToolThenReturnsFinalAnswer() {
        String json = "{\"answer\":\"Đã tìm thấy\",\"table\":null,\"links\":[]}";
        when(aiClient.chat(anyList(), anyList())).thenReturn(
                new AiCompletion(null, List.of(new AiToolCall("call-1", "search_chat_messages", "{}"))),
                new AiCompletion(json, List.of()));
        when(toolExecutor.execute(eq("search_chat_messages"), anyString(), any(AiChatContext.class),
                eq("call-1"))).thenReturn("[{\"content\":\"old\"}]");

        AiChatPayload payload = harness.answer(context());

        assertThat(payload.answer()).isEqualTo("Đã tìm thấy");
        verify(toolExecutor).execute(eq("search_chat_messages"), anyString(),
                any(AiChatContext.class), eq("call-1"));
    }

    @Test
    void recoversTruncatedJsonAnswerAndLink() {
        when(aiClient.chat(anyList(), anyList())).thenReturn(new AiCompletion(
                "{\"answer\":\"Link tham khảo: https://openrouter.ai/docs", List.of()));

        AiChatPayload payload = harness.answer(context());

        assertThat(payload.status()).isEqualTo("READY");
        assertThat(payload.answer()).contains("https://openrouter.ai/docs");
        assertThat(payload.links()).isNotEmpty();
        assertThat(payload.links().get(0).url()).isEqualTo("https://openrouter.ai/docs");
    }

    @Test
    void parsesJsonWithRawNewline() {
        when(aiClient.chat(anyList(), anyList())).thenReturn(new AiCompletion(
                "{\"answer\":\"Dòng 1\nDòng 2\",\"table\":null,\"links\":[]}", List.of()));

        AiChatPayload payload = harness.answer(context());

        assertThat(payload.status()).isEqualTo("READY");
        assertThat(payload.answer()).isEqualTo("Dòng 1\nDòng 2");
    }

    @Test
    void failsWithoutConfiguration() {
        properties.setApiKey("");

        AiChatPayload payload = harness.answer(context());

        assertThat(payload.status()).isEqualTo("FAILED");
        verifyNoInteractions(aiClient);
    }

    private AiChatContext context() {
        return new AiChatContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Dự án", "Mô tả", "Trả lời ngắn", "An", "MEMBER", "- Việc A", "- Tài liệu",
                "- Tin nhắn", "Tiến độ?", Instant.now(), "Asia/Ho_Chi_Minh", Map.of());
    }
}
