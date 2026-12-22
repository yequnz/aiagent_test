package com.youme.aiagent.dto;

import java.util.Map;

/** 工具调用轨迹，前端用它在气泡上方显示“查了什么数据”。 */
public record ToolTrace(
        String name,
        Map<String, Object> args,
        String preview,
        int resultCount
) {
}
