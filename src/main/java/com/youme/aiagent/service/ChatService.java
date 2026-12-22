package com.youme.aiagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.youme.aiagent.config.ArkProperties;
import com.youme.aiagent.dto.ChatMessage;
import com.youme.aiagent.dto.ChatMode;
import com.youme.aiagent.dto.ChatResponse;
import com.youme.aiagent.dto.ToolCall;
import com.youme.aiagent.dto.ToolFunction;
import com.youme.aiagent.dto.ToolTrace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 对话主流程，按 {@link ChatMode} 分三条路：
 *
 *  simple —— 一次请求就结束：只有 system + 当前这句，没有历史、没有工具
 *  memory —— 加上记忆：system 里注入长期事实，messages 里带最近几轮对话，仍然不查资料
 *  hero   —— 完整 Agent 循环：
 *              1) 带上 tools 请求模型
 *              2) 模型返回 tool_calls 就执行，把结果以 role=tool 塞回 messages
 *              3) 重复，直到模型不再调用工具，或达到轮数上限
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    /** 简单对话用的系统提示：明确告诉模型它看不到历史，避免它硬编上下文 */
    private static final String SIMPLE_PROMPT =
            "你是一个乐于助人的中文助手，用简洁、准确的语言回答。"
            + "你看不到之前的对话：每次提问都是一次全新的、独立的请求。"
            + "如果用户提到「刚才」「之前」「我告诉过你」之类，就坦率说明你不记得。";

    /** 带记忆对话用的系统提示：记忆怎么用说清楚，但别让模型把记忆当台词背出来 */
    private static final String MEMORY_PROMPT =
            "你是一个乐于助人的中文助手，用简洁、准确的语言回答。"
            + "你能看到最近几轮对话，系统提示里也可能带着关于用户的长期记忆——"
            + "那是跨对话共享的用户档案（称呼、所在地、喜好等），即使在别的对话里说过也算数，要自然地用上；"
            + "用户问到这些内容就直接按记忆回答，不要说「我不知道」「你没告诉过我」。不要逐条复述记忆条目。";

    private final ArkClient ark;
    private final ToolRegistry tools;
    private final MemoryService memoryService;
    private final ArkProperties props;

    public ChatService(ArkClient ark, ToolRegistry tools, MemoryService memoryService, ArkProperties props) {
        this.ark = ark;
        this.tools = tools;
        this.memoryService = memoryService;
        this.props = props;
    }

    public ChatResponse chat(String sessionId, ChatMode mode, String userText) {
        return switch (mode) {
            case SIMPLE -> simpleChat(sessionId, userText);
            case MEMORY -> memoryChat(sessionId, userText);
            case HERO -> heroChat(sessionId, userText);
        };
    }

    // ---------------------------------------------------------------- 简单对话

    /** 无记忆、无工具：请求里只有一句 system + 当前提问 */
    private ChatResponse simpleChat(String sessionId, String userText) {
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(SIMPLE_PROMPT));
        messages.add(ChatMessage.user(userText));

        JsonNode response = ark.chat(messages, null, 0.7);
        String reply = contentOf(response);
        return new ChatResponse(reply, List.of(), Map.of(), sessionId, ChatMode.SIMPLE.key());
    }

    // ---------------------------------------------------------------- 带记忆对话

    /** 有记忆、无工具：历史 + 长期事实都进上下文，回答完写回一轮 */
    private ChatResponse memoryChat(String sessionId, String userText) {
        Memory memory = memoryService.get(sessionId);
        List<ChatMessage> messages = memoryService.context(memory, MEMORY_PROMPT);
        messages.add(ChatMessage.user(userText));

        JsonNode response = ark.chat(messages, null, 0.7);
        String reply = contentOf(response);

        memoryService.appendTurn(sessionId, userText, reply);
        return new ChatResponse(reply, List.of(), memoryService.facts(sessionId), sessionId, ChatMode.MEMORY.key());
    }

    // ---------------------------------------------------------------- 英雄助手（工具 + 记忆）

    private ChatResponse heroChat(String sessionId, String userText) {
        Memory memory = memoryService.get(sessionId);
        List<ChatMessage> messages = memoryService.context(memory, props.getSystemPrompt());
        messages.add(ChatMessage.user(userText));

        List<Map<String, Object>> toolDefs = tools.definitions();
        List<ToolTrace> traces = new ArrayList<>();
        String reply = "";

        for (int step = 0; step < props.getMaxToolSteps(); step++) {
            JsonNode response = ark.chat(messages, toolDefs, 0.3);
            JsonNode message = response.path("choices").path(0).path("message");
            reply = message.path("content").asText("").trim();
            List<ToolCall> calls = parseToolCalls(message.path("tool_calls"));

            if (calls.isEmpty()) {
                break;
            }

            // 这条 assistant 消息要把 tool_calls 原样带上，否则下一轮协议对不上
            messages.add(ChatMessage.assistantWithTools(reply, calls));
            for (ToolCall call : calls) {
                ToolRegistry.ToolResult result = tools.execute(call.toolName(), call.arguments());
                traces.add(new ToolTrace(call.toolName(), result.args(), preview(result.json()), result.count()));
                messages.add(ChatMessage.tool(call.getId(), result.json()));
            }
            reply = ""; // 这一轮只是“决定查什么”，真正的回答在下一轮
        }

        if (reply.isBlank()) {
            reply = "（工具调用轮数超过上限，先把问题拆小一点再问效果更好）";
            log.warn("达到工具调用上限 {} 轮", props.getMaxToolSteps());
        }

        memoryService.appendTurn(sessionId, userText, reply);
        return new ChatResponse(reply, traces, memoryService.facts(sessionId), sessionId, ChatMode.HERO.key());
    }

    // ---------------------------------------------------------------- 杂项

    /**
     * 从模型响应中提取第一条回复内容。
     *
     * <p>读取 {@code choices[0].message.content} 并去除首尾空白；
     * 若模型未返回内容（为空或仅空白），则返回兜底提示文案。</p>
     *
     * @param response 模型返回的 JSON 响应节点
     * @return 模型回复文本；无内容时返回默认提示文案
     */
    private String contentOf(JsonNode response) {
        String reply = response.path("choices").path(0).path("message").path("content").asText("").trim();
        return reply.isBlank() ? "（模型没有返回内容，可以再问一次）" : reply;
    }

    /**
     * 解析模型响应中的工具调用列表。
     *
     * <p>遍历传入的 JSON 数组，逐项提取 {@code id} 与 {@code function.name}、
     * {@code function.arguments} 组装为 {@link ToolCall}；若节点为空或不是数组，
     * 则返回空列表。</p>
     *
     * @param node 模型返回的 {@code tool_calls} 字段对应的 JSON 节点
     * @return 解析得到的工具调用列表，解析不到时为空列表
     */
    private List<ToolCall> parseToolCalls(JsonNode node) {
        List<ToolCall> calls = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return calls;
        }
        for (JsonNode item : node) {
            String id = item.path("id").asText("");
            JsonNode function = item.path("function");
            String name = function.path("name").asText("");
            String arguments = function.path("arguments").asText("{}");
            calls.add(new ToolCall(id, new ToolFunction(name, arguments)));
        }
        return calls;
    }

    private String preview(String json) {
        if (json == null) {
            return "";
        }
        return json.length() <= 160 ? json : json.substring(0, 160) + "…";
    }
}
