package com.l3water.system.configstore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

@Component
public class InMemoryConfigStore implements ConfigStore {

    private final Map<String, String[]> data = new LinkedHashMap<>();

    public InMemoryConfigStore() {
        add("auth.jwt.ttl-seconds", "43200", "登录令牌有效期(秒)", "auth", 0);
        add("authz.cache.ttl-ms", "60000", "授权缓存TTL(毫秒)", "auth", 1);
        add("auth.login.max-failures", "5", "登录失败锁定阈值(次)", "auth", 1);
        add("auth.login.lock-minutes", "15", "登录失败锁定时长(分钟)", "auth", 1);
        add("auth.password.min-length", "8", "密码最小长度", "auth", 1);
        add("auth.password.expire-days", "0", "密码有效期(天),0=永不过期", "auth", 1);
        add("file.upload.max-file-size-mb", "200", "单文件上传上限(MB)", "file", 0);
        add("file.upload.max-request-size-mb", "220", "multipart整包上限(MB)", "file", 0);
        add("bpm.overdue.days", "2", "BPM环节超时催办天数(默认)", "bpm", 1);
        add("gis.compliance.clearance-horizontal-m", "1", "管线水平净距合规限值(米)", "gis", 1);
        add("gis.compliance.clearance-vertical-m", "0.15", "管线垂直净距合规限值(米)", "gis", 1);
        add("dispatch.work.page-size-limit", "200", "工单列表单页最大条数", "dispatch", 1);
    }

    private void add(String key, String value, String desc, String module, int hot) {
        data.put(key, new String[]{value, desc, module, String.valueOf(hot)});
    }

    @Override
    public List<Map<String, Object>> listAll() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, String[]> e : data.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            String[] v = e.getValue();
            m.put("configKey", e.getKey());
            m.put("configValue", v[0]);
            m.put("configDesc", v[1]);
            m.put("module", v[2]);
            m.put("valueType", detectType(v[0]));
            m.put("hot", Integer.parseInt(v[3]));
            out.add(m);
        }
        return out;
    }

    @Override
    public String getValue(String configKey) {
        String[] v = data.get(configKey);
        return v == null ? null : v[0];
    }

    @Override
    public int updateValue(String configKey, String configValue, String updatedBy) {
        String[] v = data.get(configKey);
        if (v == null) return 0;
        v[0] = configValue;
        return 1;
    }

    private static String detectType(String value) {
        if (value == null) return "string";
        if (value.equals("true") || value.equals("false")) return "bool";
        try {
            Double.parseDouble(value);
            return "int";
        } catch (NumberFormatException e) {
            return "string";
        }
    }
}
