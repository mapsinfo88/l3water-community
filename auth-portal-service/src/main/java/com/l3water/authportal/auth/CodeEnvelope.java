package com.l3water.authportal.auth;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CodeEnvelope {

    public static final int SUCCESS = 0;
    public static final int FAILED = 1;

    private final int code;
    private final String msg;
    private final Object data;

    private CodeEnvelope(int code, String msg, Object data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static CodeEnvelope success(Object data) {
        return new CodeEnvelope(SUCCESS, "", data);
    }

    public static CodeEnvelope failed(String msg) {
        return new CodeEnvelope(FAILED, msg, null);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> jo = new LinkedHashMap<>();
        jo.put("code", code);
        jo.put("msg", msg);
        jo.put("data", data);
        return jo;
    }

    public int getCode() {
        return code;
    }
}
