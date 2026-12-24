package com.zxcampus.insight.adapter;

/**
 * 讯飞语音转写调用失败。errNo 为讯飞错误码（无明确错误码时为 null），message 为可读原因。
 */
public class LfasrException extends RuntimeException {

    private final Integer errNo;

    public LfasrException(Integer errNo, String message) {
        super(message);
        this.errNo = errNo;
    }

    public Integer errNo() {
        return errNo;
    }
}
