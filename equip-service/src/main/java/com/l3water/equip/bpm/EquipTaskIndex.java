package com.l3water.equip.bpm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class EquipTaskIndex {

    private final BpmClient bpm;

    public EquipTaskIndex(BpmClient bpm) {
        this.bpm = bpm;
    }

    public List<Map<String, Object>> todo() {
        Map<String, Object> r = bpm.runtimeTasks("todo", 200);
        Object data = r.get("data");
        if (!(data instanceof Map<?, ?> d)) {
            return List.of();
        }
        Object list = d.get("dataList");
        if (!(list instanceof List<?> l)) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m)) {
                continue;
            }
            Object name = m.get("processName");
            if (name == null || !String.valueOf(name).contains("设施维护")) {
                continue;
            }
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("taskId", m.get("taskId"));
            t.put("businessKey", m.get("businessKey"));
            t.put("taskDefKey", m.get("taskDefKey"));
            t.put("taskName", m.get("taskName"));
            t.put("createTime", m.get("createTime"));
            out.add(t);
        }
        return out;
    }

    public String resolve(String businessKey, String... taskDefKeys) {
        if (businessKey == null) {
            return null;
        }
        for (Map<String, Object> t : todo()) {
            if (!businessKey.equals(String.valueOf(t.get("businessKey")))) {
                continue;
            }
            String key = String.valueOf(t.get("taskDefKey"));
            for (String expected : taskDefKeys) {
                if (expected.equals(key)) {
                    return String.valueOf(t.get("taskId"));
                }
            }
        }
        return null;
    }

    public String firstTodo(String businessKey) {
        if (businessKey == null) {
            return null;
        }
        for (Map<String, Object> t : todo()) {
            if (businessKey.equals(String.valueOf(t.get("businessKey")))) {
                return String.valueOf(t.get("taskId"));
            }
        }
        return null;
    }
}
