package com.seu.tap.common;

import lombok.Data;

/**
 * 通用 REST 响应。
 */
@Data
public class Result<T> {
    private int code;
    private String message;
    private T data;

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.code = 0; r.message = "ok"; r.data = data;
        return r;
    }
    public static <T> Result<T> ok() { return ok(null); }
    public static <T> Result<T> fail(String msg) {
        Result<T> r = new Result<>();
        r.code = -1; r.message = msg;
        return r;
    }
}
