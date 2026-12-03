package com.l3water.system.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.l3water.metadata.form.YamlFieldSchemaProvider;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaFormControllerTest {

    private MetaFormController controller;

    @BeforeEach
    void setUp() {
        controller = new MetaFormController(new YamlFieldSchemaProvider());
    }

    @Test
    @DisplayName("清单：返回 12 个 formId")
    void 清单() {
        List<String> ids = controller.formIds();
        assertEquals(12, ids.size());
        assertTrue(ids.contains("work_repair"));
    }

    @Test
    @DisplayName("取表单：200 + 裸对象（不套包络）")
    void 取表单() {
        var resp = controller.form("work_repair");
        assertEquals(200, resp.getStatusCode().value());
        FormView body = resp.getBody();
        assertNotNull(body);
        assertEquals("work_repair", body.formId());
        assertEquals("抢修处理", body.title());
        assertEquals(6, body.fields().size());
    }

    @Test
    @DisplayName("未知 formId：404（而不是空对象）")
    void 未知表单() {
        var resp = controller.form("no_such_form");
        assertEquals(404, resp.getStatusCode().value());
        assertNull(resp.getBody());
    }

    @Test
    @DisplayName("下发 JSON 形状：键顺序稳定、值为字符串码、不含 null 键")
    void 下发JSON() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper json =
                new com.fasterxml.jackson.databind.ObjectMapper();
        String body = json.writeValueAsString(controller.form("work_repair").getBody());

        assertTrue(body.startsWith("{\"formId\":\"work_repair\",\"title\":\"抢修处理\",\"fields\":["),
                "实际开头: " + body.substring(0, Math.min(80, body.length())));

        assertTrue(body.contains("{\"key\":\"remark\",\"type\":\"text\",\"label\":\"处理说明\""),
                "字段键顺序应为 key/type/label");

        assertTrue(body.contains("{\"value\":\"CI\",\"label\":\"铸铁\"}"), "选项形状不对");

        assertFalse(body.contains("null"), "下发 JSON 不应包含 null");
    }
}
