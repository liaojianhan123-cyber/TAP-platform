package com.seu.tap.common.exception;

public class RuleConvertException extends RuntimeException {
    public RuleConvertException(String msg) { super(msg); }
    public RuleConvertException(String msg, Throwable cause) { super(msg, cause); }
}
