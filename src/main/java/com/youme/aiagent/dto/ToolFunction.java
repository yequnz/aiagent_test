package com.youme.aiagent.dto;

/** 工具调用的函数部分：名字 + 参数（JSON 字符串，由模型生成）。 */
public class ToolFunction {

    private String name;
    private String arguments;

    public ToolFunction() {
    }

    public ToolFunction(String name, String arguments) {
        this.name = name;
        this.arguments = arguments;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getArguments() {
        return arguments;
    }

    public void setArguments(String arguments) {
        this.arguments = arguments;
    }
}
