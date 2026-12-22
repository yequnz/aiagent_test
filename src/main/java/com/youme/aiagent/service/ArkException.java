package com.youme.aiagent.service;

/**
 * 调用方舟接口失败时抛这个异常，并把错误码翻译成一句能直接动手的提示，
 * 前端直接展示 message 就有可读的排查方向。
 */
public class ArkException extends RuntimeException {

    private final int status;
    private final String detail;
    private final String hint;

    public ArkException(int status, String detail, String hint) {
        super(build(status, detail, hint));
        this.status = status;
        this.detail = detail;
        this.hint = hint;
    }

    public ArkException(String message) {
        super(message);
        this.status = 0;
        this.detail = message;
        this.hint = "";
    }

    private static String build(int status, String detail, String hint) {
        String head = status > 0 ? "HTTP " + status : "调用失败";
        if (detail != null && detail.length() > 400) {
            detail = detail.substring(0, 400) + "…";
        }
        return hint == null || hint.isBlank()
                ? head + "\n" + detail
                : head + "\n" + detail + "\n提示：" + hint;
    }

    public int getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }

    public String getHint() {
        return hint;
    }

    /** 把方舟常见错误码翻译成人话，和 Python 版 explain_http_error 保持一致。 */
    public static String explain(int status, String detail) {
        String text = detail == null ? "" : detail;
        if (text.contains("ModelNotOpen")) {
            return "模型未在该账号下开通。打开方舟控制台 → 左侧「开通管理」，找到这个模型点「开通」，开通后无需改代码。";
        }
        if (text.contains("InvalidEndpointOrModel")) {
            return "模型 ID 不存在或写错了。请到控制台「开通管理」复制完整 Model ID，或用接入点 ID（ep-xxxxxxxx）。";
        }
        if (status == 401 || text.contains("AuthenticationError") || text.toLowerCase().contains("invalid api key")) {
            return "API Key 无效。要用方舟的 API Key（ark- 开头），不是账号的 AccessKey/SecretKey。";
        }
        if (status == 403) {
            return "没有权限。请确认 Key 所属项目已开通该模型，或换成主账号 Key。";
        }
        if (status == 429) {
            return "触发限流或额度不足。稍后重试，或在控制台查看免费额度/余额。";
        }
        return "";
    }
}
