package com.l3water.system.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.system.configstore.ConfigCache;
import com.l3water.system.configstore.ConfigStore;

@RestController
public class ConfigController {

    private static final Logger log = LoggerFactory.getLogger(ConfigController.class);

    private final ConfigStore store;
    private final ConfigCache cache;

    public ConfigController(ConfigStore store, ConfigCache cache) {
        this.store = store;
        this.cache = cache;
    }

    @GetMapping("/system/config/list")
    public List<Map<String, Object>> list() {
        return store.listAll();
    }

    @GetMapping("/system/config/get")
    public Map<String, Object> get(@RequestParam String configKey) {
        String value = cache.get(configKey);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configKey", configKey);
        m.put("configValue", value);
        return m;
    }

    @PostMapping("/system/config/save")
    public Map<String, Object> save(@RequestParam String configKey,
                                    @RequestParam String configValue) {
        try {
            int n = store.updateValue(configKey, configValue, "admin");
            if (n <= 0) {
                return fail("参数不存在或保存失败");
            }
            cache.put(configKey, configValue);
            return success();
        } catch (Exception e) {
            log.warn("config/save 失败：{}", e.getMessage());
            return fail("保存失败！" + e.getMessage());
        }
    }

    private static Map<String, Object> success() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "success");
        return m;
    }

    private static Map<String, Object> fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", message);
        return m;
    }
}
