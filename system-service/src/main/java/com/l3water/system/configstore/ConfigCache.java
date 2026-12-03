package com.l3water.system.configstore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ConfigCache {

    private static final Logger log = LoggerFactory.getLogger(ConfigCache.class);

    private final ConfigStore store;
    private final ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();

    public ConfigCache(ConfigStore store) {
        this.store = store;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStart() {
        refresh();
        log.info("系统参数缓存已加载，共 {} 项", cache.size());
    }

    @Scheduled(fixedDelayString = "60000", initialDelayString = "60000")
    public void refresh() {
        try {
            for (Map<String, Object> row : store.listAll()) {
                Object k = row.get("configKey");
                Object v = row.get("configValue");
                if (k != null && v != null) {
                    cache.put(k.toString(), v.toString());
                }
            }
        } catch (Exception e) {
            log.warn("系统参数缓存刷新失败，保留旧值：{}", e.getMessage());
        }
    }

    public String get(String key) {
        String v = cache.get(key);
        if (v != null) return v;
        String fresh = store.getValue(key);
        if (fresh != null) cache.put(key, fresh);
        return fresh;
    }

    public void put(String key, String value) {
        cache.put(key, value);
    }
}
