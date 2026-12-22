package com.youme.aiagent.dto;

import java.util.List;
import java.util.Map;

/** 一次提问的完整结果：回答 + 工具调用轨迹 + 当前记忆 + 生效的模式。 */
public record ChatResponse(
        String reply,
        List<ToolTrace> tools,
        Map<String, String> facts,
        String sessionId,
        String mode
) {
}
