package com.youme.aiagent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 方舟相关配置，对应 application.yml 的 ark.*，值可以用环境变量或 .env 覆盖。 */
@ConfigurationProperties(prefix = "ark")
public class ArkProperties {

    /** 方舟 API Key，ark- 开头 */
    private String apiKey = "";

    /** OpenAI 兼容接口地址 */
    private String baseUrl = "https://ark.cn-beijing.volces.com/api/v3";

    /** 模型 ID 或推理接入点 ep-xxx，必须是控制台已开通的 */
    private String model = "doubao-seed-2-1-pro-260628";

    /** 系统提示词（正式内容在 application.yml，这里只作兜底） */
    private String systemPrompt =
            "你是一个乐于助人的智能助手，请用简洁、准确的中文回答。"
            + "你有一个查询英雄联盟英雄资料的工具 query_lol_hero；"
            + "只要用户问到具体英雄、位置、类型、上手难度，就必须先调用工具拿数据再回答，不要凭记忆编造。"
            + "资料库只有名字、称号、别名、位置、类型、难度、一句话简介这些字段；"
            + "问到技能、符文、出装、数值这类库里没有的内容，先说「资料库里没有这部分，以下是通用的理解」，"
            + "再凭知识保守回答，拿不准就说拿不准，不要编造技能名、装备名和数值。";

    /** 一次提问里最多允许连续调用几轮工具，防止死循环 */
    private int maxToolSteps = 4;

    /** 短期记忆保留的对话轮数 */
    private int memoryRounds = 10;

    /** 记忆落盘目录 */
    private String memoryDir = "data/memory";

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public int getMaxToolSteps() {
        return maxToolSteps;
    }

    public void setMaxToolSteps(int maxToolSteps) {
        this.maxToolSteps = maxToolSteps;
    }

    public int getMemoryRounds() {
        return memoryRounds;
    }

    public void setMemoryRounds(int memoryRounds) {
        this.memoryRounds = memoryRounds;
    }

    public String getMemoryDir() {
        return memoryDir;
    }

    public void setMemoryDir(String memoryDir) {
        this.memoryDir = memoryDir;
    }
}
