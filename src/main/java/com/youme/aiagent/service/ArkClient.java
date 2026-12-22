package com.youme.aiagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youme.aiagent.config.ArkProperties;
import com.youme.aiagent.dto.ChatMessage;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 方舟 OpenAI 兼容接口的最小封装，只用 JDK 自带的 HttpClient，不引额外 SDK。
 *
 * 这里刻意用非流式：工具调用要拿到完整的 tool_calls 才能判断下一步，
 * 流式分片解析会把这部分代码撑大一倍，等你熟悉了再换成 SSE 更划算。
 */
@Service
public class ArkClient {

    private final ArkProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public ArkClient(ArkProperties props) {
        this.props = props;
    }

    /** 对话请求，可带工具定义 */
    public JsonNode chat(List<ChatMessage> messages, List<Map<String, Object>> tools, double temperature) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.getModel());
        body.put("messages", messages);
        body.put("temperature", temperature);
        body.put("stream", false);
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools);
        }
        return post("/chat/completions", body);
    }

    /** 列出平台模型目录，用于自检 Key 是否有效 */
    public JsonNode listModels() {
        HttpRequest request = baseRequest("/models").GET().build();
        return send(request);
    }

    private JsonNode post(String path, Object body) {
        try {
            String json = mapper.writeValueAsString(body);
            HttpRequest request = baseRequest(path)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            return send(request);
        } catch (IOException e) {
            throw new ArkException("请求体序列化失败：" + e.getMessage());
        }
    }

    private HttpRequest.Builder baseRequest(String path) {
        return HttpRequest.newBuilder(URI.create(props.getBaseUrl() + path))
                .timeout(Duration.ofSeconds(120))
                .header("Authorization", "Bearer " + props.getApiKey());
    }

    private JsonNode send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ArkException(response.statusCode(), response.body(),
                        ArkException.explain(response.statusCode(), response.body()));
            }
            return mapper.readTree(response.body());
        } catch (IOException e) {
            throw new ArkException("网络异常：" + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ArkException("请求被中断：" + e.getMessage());
        }
    }
}
