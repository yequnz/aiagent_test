package com.youme.aiagent.dto;

/**
 * 三种对话模式，前端用 mode 参数区分，后端按模式决定「给不给工具」「读不读记忆」。
 *
 *  SIMPLE —— 只有大模型本身：不带历史、不查资料，每轮都是独立请求（用来对比记忆的价值）
 *  MEMORY —— 带记忆：最近几轮对话 + 长期事实注入系统提示，但仍然不查资料
 *  HERO   —— 完整版：工具调用 + 记忆，也就是原来那个英雄助手
 */
public enum ChatMode {

    SIMPLE("simple", false, false),
    MEMORY("memory", true, false),
    HERO("hero", true, true);

    private final String key;
    private final boolean memory;
    private final boolean tools;

    ChatMode(String key, boolean memory, boolean tools) {
        this.key = key;
        this.memory = memory;
        this.tools = tools;
    }

    public String key() {
        return key;
    }

    /** 是否读写记忆 */
    public boolean usesMemory() {
        return memory;
    }

    /** 是否把英雄查询工具交给模型 */
    public boolean usesTools() {
        return tools;
    }

    /** 前端传什么都不会炸：认不出来就当 HERO，保持老调用方 /api/chat 的行为不变 */
    public static ChatMode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return HERO;
        }
        return switch (raw.trim().toLowerCase()) {
            case "simple" -> SIMPLE;
            case "memory" -> MEMORY;
            case "hero" -> HERO;
            default -> HERO;
        };
    }
}
