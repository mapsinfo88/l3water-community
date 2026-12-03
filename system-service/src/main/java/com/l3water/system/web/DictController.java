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

import com.l3water.system.dict.DictStore;

@RestController
public class DictController {

    private static final Logger log = LoggerFactory.getLogger(DictController.class);

    private final DictStore store;

    public DictController(DictStore store) {
        this.store = store;
    }

    @GetMapping("/system/dict/types")
    public List<Map<String, Object>> types() {
        return store.listTypes();
    }

    @GetMapping("/system/dict/items")
    public List<Map<String, Object>> items(@RequestParam String paramType) {
        return store.listItems(paramType);
    }

    @GetMapping("/system/dict/options")
    public Map<String, String> options(@RequestParam String paramType) {
        return store.options(paramType);
    }

    @PostMapping("/system/dict/save")
    public Map<String, Object> save(@RequestParam String paramType,
                                    @RequestParam String paramCode,
                                    @RequestParam String value,
                                    @RequestParam(required = false) String paramDesc) {
        try {
            if (store.exists(paramType, paramCode)) {
                return fail("字典编码已存在：" + paramCode);
            }
            return store.insert(paramType, paramCode, value, paramDesc) > 0
                    ? success() : fail("新增失败！");
        } catch (Exception e) {
            log.warn("dict/save 失败：{}", e.getMessage());
            return fail("新增失败！" + e.getMessage());
        }
    }

    @PostMapping("/system/dict/update")
    public Map<String, Object> update(@RequestParam String paramType,
                                      @RequestParam String oldCode,
                                      @RequestParam String newCode,
                                      @RequestParam String value,
                                      @RequestParam(required = false) String paramDesc) {
        try {
            if (!oldCode.equals(newCode) && store.exists(paramType, newCode)) {
                return fail("字典编码已存在：" + newCode);
            }
            return store.update(paramType, oldCode, newCode, value, paramDesc) > 0
                    ? success() : fail("修改失败！");
        } catch (Exception e) {
            log.warn("dict/update 失败：{}", e.getMessage());
            return fail("修改失败！" + e.getMessage());
        }
    }

    @PostMapping("/system/dict/delete")
    public Map<String, Object> delete(@RequestParam String paramType,
                                      @RequestParam String paramCode) {
        try {
            return store.delete(paramType, paramCode) > 0 ? success() : fail("删除失败！");
        } catch (Exception e) {
            log.warn("dict/delete 失败：{}", e.getMessage());
            return fail("删除失败！" + e.getMessage());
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
