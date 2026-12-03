package com.l3water.system.web;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CodeEnvelope {

    private final int code;
    private final String msg;
    private final Object data;

    private CodeEnvelope(int code, String msg, Object data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static CodeEnvelope success(Object data) {
        return new CodeEnvelope(0, "", data);
    }

    public static CodeEnvelope success(String msg, Object data) {
        return new CodeEnvelope(0, msg, data);
    }

    public static CodeEnvelope failed(String msg) {
        return new CodeEnvelope(1, msg, null);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("msg", msg);
        m.put("data", data);
        return m;
    }
}
