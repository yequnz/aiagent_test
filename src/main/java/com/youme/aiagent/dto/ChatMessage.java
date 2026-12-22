package com.youme.aiagent.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 一条发给模型的消息。字段名要和 OpenAI 兼容协议对齐：
 * tool_calls 只在 assistant 消息里出现，tool_call_id 只在 tool 消息里出现。
 *
 * NON_NULL 很关键：null 字段不会序列化出去，否则接口可能因为空 tool_calls 报错。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessage {

    private String role;
    private String content;

    @JsonProperty("tool_calls")
    private List<ToolCall> toolCalls;

    @JsonProperty("tool_call_id")
    private String toolCallId;

    public ChatMessage() {
    }

    private ChatMessage(String role, String content, List<ToolCall> toolCalls, String toolCallId) {
        this.role = role;
        this.content = content;
        this.toolCalls = toolCalls;
        this.toolCallId = toolCallId;
    }

    /**
     * 创建一条 system 角色的消息，用于向模型提供系统指令或上下文设定。
     *
     * @param content 消息内容，即系统提示词
     * @return 内容为指定提示词的 system 消息实例
     */
    public static ChatMessage system(String content) {
        return new ChatMessage("system", content, null, null);
    }

    /**
     * 创建一条 user 角色的消息，用于向模型传递用户输入。
     *
     * @param content 消息内容，即用户发送的文本
     * @return 内容为指定文本的 user 消息实例
     */
    public static ChatMessage user(String content) {
        return new ChatMessage("user", content, null, null);
    }

    /**
     * 创建一条 assistant 角色的消息，用于向模型传递助手回复。
     *
     * @param content 消息内容，即助手生成的文本
     * @return 内容为指定文本的 assistant 消息实例
     */
    public static ChatMessage assistant(String content) {
        return new ChatMessage("assistant", content, null, null);
    }

    /** assistant 请求调用工具时的那条消息 */
    public static ChatMessage assistantWithTools(String content, List<ToolCall> calls) {
        return new ChatMessage("assistant", content, calls, null);
    }

    /** 工具执行结果，回填给模型 */
    public static ChatMessage tool(String toolCallId, String content) {
        return new ChatMessage("tool", content, null, toolCallId);
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public List<ToolCall> getToolCalls() {
        return toolCalls;
    }

    public void setToolCalls(List<ToolCall> toolCalls) {
        this.toolCalls = toolCalls;
    }

    public String getToolCallId() {
        return toolCallId;
    }

    public void setToolCallId(String toolCallId) {
        this.toolCallId = toolCallId;
    }
}
