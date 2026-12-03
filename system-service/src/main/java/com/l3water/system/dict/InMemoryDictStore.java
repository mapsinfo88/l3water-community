package com.l3water.system.dict;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

@Component
public class InMemoryDictStore implements DictStore {

    private final Map<String, LinkedHashMap<String, String[]>> data = new LinkedHashMap<>();

    public InMemoryDictStore() {
        add("TASKSTATUS", new String[][]{
                {"-4", "未完成", "手机端没有100%完成任务"},
                {"-1", "已拒单", "已拒单"},
                {"0", "未分配", "生成任务单，还没有分配"},
                {"1", "未执行", "已经派单，但没有接单"},
                {"2", "已接单", "派发到手机终端"},
                {"3", "已执行", "已经在执行任务"},
                {"4", "已完成", "手机端完成任务后给平台信息、平台显示完成"},
                {"5", "已确认", "平台点击结单后显示已经确认"}
        });
        add("EVENTLEVEL", new String[][]{
                {"1", "普通", "事件等级"}, {"2", "急", "事件等级"}, {"3", "紧急", "事件等级"}
        });
        add("EVENTSOURCE", new String[][]{
                {"1", "设备报警", "设备报警"}, {"2", "漏控信息", "漏控信息"},
                {"3", "客服系统", "客服系统"}, {"4", "巡检数据上报", "巡检数据上报"}
        });
        add("ROUTING_TYPE", new String[][]{
                {"R_3", "3天计划", "巡检计划类型"}, {"R_7", "周计划", "巡检计划类型"}
        });
    }

    private void add(String type, String[][] rows) {
        LinkedHashMap<String, String[]> m = new LinkedHashMap<>();
        for (String[] r : rows) {
            m.put(r[0], new String[]{r[1], r[2]});
        }
        data.put(type, m);
    }

    @Override
    public List<Map<String, Object>> listTypes() {
        List<Map<String, Object>> out = new ArrayList<>();
        String[] names = {"TASKSTATUS", "EVENTLEVEL", "EVENTSOURCE", "ROUTING_TYPE"};
        String[] labels = {"任务状态", "事件等级", "事件来源", "巡检计划类型"};
        for (int i = 0; i < names.length; i++) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("paramType", names[i]);
            m.put("typeName", labels[i]);
            m.put("itemCount", data.get(names[i]).size());
            out.add(m);
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> listItems(String paramType) {
        List<Map<String, Object>> out = new ArrayList<>();
        LinkedHashMap<String, String[]> m = data.get(paramType);
        if (m == null) {
            return out;
        }
        for (Map.Entry<String, String[]> e : m.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("paramType", paramType);
            row.put("paramCode", e.getKey());
            row.put("value", e.getValue()[0]);
            row.put("paramDesc", e.getValue()[1]);
            out.add(row);
        }
        return out;
    }

    @Override
    public Map<String, String> options(String paramType) {
        Map<String, String> out = new LinkedHashMap<>();
        LinkedHashMap<String, String[]> m = data.get(paramType);
        if (m != null) {
            m.forEach((k, v) -> out.put(k, v[0]));
        }
        return out;
    }

    @Override
    public int insert(String paramType, String paramCode, String value, String paramDesc) {
        requireActive(paramType);
        LinkedHashMap<String, String[]> m = data.get(paramType);
        if (m.containsKey(paramCode)) {
            return 0;
        }
        m.put(paramCode, new String[]{value, paramDesc});
        return 1;
    }

    @Override
    public int update(String paramType, String oldCode, String newCode, String value, String paramDesc) {
        requireActive(paramType);
        LinkedHashMap<String, String[]> m = data.get(paramType);
        String[] old = m.remove(oldCode);
        if (old == null) {
            return 0;
        }
        String desc = (paramDesc == null || paramDesc.isBlank()) ? old[1] : paramDesc;
        m.put(newCode, new String[]{value, desc});
        return 1;
    }

    @Override
    public int delete(String paramType, String paramCode) {
        requireActive(paramType);
        return data.get(paramType).remove(paramCode) == null ? 0 : 1;
    }

    @Override
    public boolean exists(String paramType, String paramCode) {
        LinkedHashMap<String, String[]> m = data.get(paramType);
        return m != null && m.containsKey(paramCode);
    }

    private void requireActive(String paramType) {
        if (paramType == null || !data.containsKey(paramType)) {
            throw new IllegalArgumentException("非可管理的字典类型：" + paramType);
        }
    }
}
