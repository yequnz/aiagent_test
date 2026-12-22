package com.youme.aiagent.dto;

/** 模型请求调用的一次工具，对应协议里的 tool_calls[i]。 */
public class ToolCall {

    private String id;
    private String type = "function";
    private ToolFunction function;

    public ToolCall() {
    }

    public ToolCall(String id, ToolFunction function) {
        this.id = id;
        this.function = function;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public ToolFunction getFunction() {
        return function;
    }

    public void setFunction(ToolFunction function) {
        this.function = function;
    }

    /** 工具名，取不到时返回空串，避免上层到处判空 */
    public String toolName() {
        return function == null || function.getName() == null ? "" : function.getName();
    }

    /** 参数是模型给的 JSON 字符串，可能为空 */
    public String arguments() {
        return function == null || function.getArguments() == null ? "{}" : function.getArguments();
    }
}
