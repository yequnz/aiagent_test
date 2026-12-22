package com.youme.aiagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 前端发来的一次提问。
 * sessionId 用来区分不同会话的记忆；mode 决定走哪种对话（simple / memory / hero）。
 */
public record ChatRequest(
        String sessionId,
        String mode,
        @NotBlank(message = "message 不能为空") String message
) {
    public String sessionOrDefault() {
        return sessionId == null || sessionId.isBlank() ? "default" : sessionId;
    }

    public ChatMode modeOrDefault() {
        return ChatMode.parse(mode);
    }
}
