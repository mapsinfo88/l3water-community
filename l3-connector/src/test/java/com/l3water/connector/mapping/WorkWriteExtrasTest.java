package com.l3water.connector.mapping;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkWriteExtrasTest {

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml");
    }

    private static String w(String name) {
        String sql = mapping.writes().get(name);
        assertNotNull(sql, "缺少 writes." + name);
        return sql.replaceAll("\\s+", " ").trim();
    }

    @Test
    @DisplayName("附件插入：7 个字段、表与列沿用运行时 attachment 契约")
    void 附件插入() {
        assertEquals("insert into attachment"
                        + " (Id, Batch_Num, File_Name, File_Suffixes, Path,"
                        + " From_User, Create_Time) values (?,?,?,?,?,?,?)",
                w("attachmentInsert"));
    }

    @Test
    @DisplayName("事件回写两条：有无发送类型两种形态都覆盖")
    void 事件回写() {
        assertEquals("update demo_event set Demo_Send_Time = ?, Demo_Send_Type = ?, Demo_Is_Reg = 2"
                        + " where Demo_ID = ?",
                w("eventSendWithType"));
        assertEquals("update demo_event set Demo_Send_Time = ?, Demo_Is_Reg = 2 where Demo_ID = ?",
                w("eventSendNoType"));
        assertEquals("update demo_event set Demo_Finish_Time = ? where Demo_ID = ?",
                w("eventFinishTime"));
    }

    @Test
    @DisplayName("停水原因：先清后插的两条语句（不是 upsert）")
    void 停水原因() {
        assertEquals("delete from demo_cut_reason where Demo_Cut_ID = ?", w("cutWaterReasonDelete"));
        assertEquals("insert into demo_cut_reason (Demo_Cut_ID, Demo_Cut_Reason) values (?, ?)",
                w("cutWaterReasonInsert"));
    }

    @Test
    @DisplayName("附件回读：只读语句放在 queries 段")
    void 附件回读() {
        String sql = mapping.queries().get("attachmentNames");
        assertNotNull(sql, "缺少 queries.attachmentNames");
        assertEquals("select File_Name from attachment where Batch_Num = ?"
                        + " order by File_Name",
                sql.replaceAll("\\s+", " ").trim());
    }

    @Test
    @DisplayName("占位符数量与实际传参个数一致（数错就是要运行时才炸）")
    void 占位符数量() {
        assertEquals(7, count(w("attachmentInsert")), "附件 7 个字段");
        assertEquals(3, count(w("eventSendWithType")));
        assertEquals(2, count(w("eventSendNoType")));
        assertEquals(2, count(w("eventFinishTime")));
        assertEquals(1, count(w("cutWaterReasonDelete")));
        assertEquals(2, count(w("cutWaterReasonInsert")));
    }

    @Test
    @DisplayName("linkParent 场景走 update 模板：表名/主键来自调用方")
    void linkParent复用update模板() {
        String generated = WriteSqlCompiler.updateSql(mapping, "demo_work_leak", "Demo_Leak_ID",
                List.of("demo_ref_id"));
        assertEquals("update demo_work_leak set demo_ref_id = ? where Demo_Leak_ID = ?", generated);
    }

    @Test
    @DisplayName("周边写语句不得含未替换的模板变量")
    void 无模板变量() {
        for (String name : List.of("attachmentInsert", "eventSendWithType", "eventSendNoType",
                "eventFinishTime", "cutWaterReasonDelete", "cutWaterReasonInsert")) {
            assertTrue(!w(name).contains("${"), name + " 含未替换变量：" + w(name));
        }
        assertTrue(!mapping.queries().get("attachmentNames").contains("${"));
    }

    @Test
    @DisplayName("写语句清单完整（诊断用：这个服务会写哪些表）")
    void 清单完整() {
        Map<String, String> writes = mapping.writes();
        for (String required : List.of("update", "insert", "attachmentInsert", "eventSendWithType",
                "eventSendNoType", "eventFinishTime", "cutWaterReasonDelete", "cutWaterReasonInsert")) {
            assertTrue(writes.containsKey(required), "缺少 " + required);
        }
    }

    private static long count(String sql) {
        return sql.chars().filter(c -> c == '?').count();
    }
}
