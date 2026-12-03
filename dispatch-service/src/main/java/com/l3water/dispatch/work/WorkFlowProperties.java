package com.l3water.dispatch.work;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "l3.flow")
public class WorkFlowProperties {

    private Map<String, String> work = new HashMap<>();

    public Map<String, String> getWork() {
        return work;
    }

    public void setWork(Map<String, String> work) {
        this.work = work == null ? new HashMap<>() : work;
    }

    public String versionOf(WorkDomain d) {
        String key = d.name().toLowerCase().replace('_', '-');
        String v = work.get(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("缺少配置 l3.flow.work." + key + "（" + d.label + "的流程定义 versionId）");
        }
        return v.trim();
    }
}
