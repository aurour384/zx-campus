package com.zxcampus.insight.adapter;

/** 通义千问调用异常：code 用于调用记录中的 errorCode，message 供人工查看。 */
public class DashScopeException extends RuntimeException {

    private final String code;

    public DashScopeException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
