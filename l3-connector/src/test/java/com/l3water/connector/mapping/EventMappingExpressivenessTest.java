package com.l3water.connector.mapping;

import com.l3water.connector.EventQuery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventMappingExpressivenessTest {

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/demo-event.yaml");
    }

    private static EventQuery q(String keyword, Integer isReg, String sourceId, int offset, int limit) {
        return EventQuery.of(keyword, isReg, sourceId, offset, limit);
    }

    @Test
    @DisplayName("映射文件本身可加载，且带出关联子查询")
    void 映射可加载且含派生列() {
        assertEquals("demo-event", mapping.id());
        assertEquals("demo_pipe", mapping.source().datasource());
        assertEquals(17, mapping.projection().size(), "投影应有 17 列（与列表视图一致）");
        assertEquals(1, mapping.derived().size(), "派生列应只有 reporter 一条");
        assertTrue(mapping.derived().get(0).sql().contains("demo_event_ref"),
                "派生列必须表达 demo_event_ref 关联子查询");
        assertTrue(mapping.derived().get(0).sql().contains("sys_user"),
                "关联子查询要能 join sys_user 取姓名");
    }

    @Test
    @DisplayName("默认视图（未指定状态）：ABSENT 分支生效，默认只看在办件")
    void 默认视图() {
        var c = SqlMappingCompiler.listQuery(mapping, q(null, null, null, 0, 20));
        assertTrue(c.sql().contains("Demo_Is_Reg in (1,2)"), () -> c.sql());

        assertEquals(List.of(20, 0), c.args(), "ABSENT 分支无绑定：" + c.args());
    }

    @Test
    @DisplayName("待立案视图：排序键切到 Demo_Create_Time")
    void 待立案视图排序() {
        var c = SqlMappingCompiler.listQuery(mapping, q(null, 0, null, 0, 20));
        assertTrue(c.sql().contains("order by Demo_Create_Time desc"), () -> c.sql());
        assertTrue(c.args().contains(0), "isReg=0 应作为绑定参数：" + c.args());
    }

    @Test
    @DisplayName("已派单视图：排序键切到 Demo_Send_Time")
    void 已派单视图排序() {
        var c = SqlMappingCompiler.listQuery(mapping, q(null, 2, null, 0, 20));
        assertTrue(c.sql().contains("order by Demo_Send_Time desc"), () -> c.sql());
    }

    @Test
    @DisplayName("不予立案 + 关键词 + 来源：三条件叠加，绑定顺序正确")
    void 多条件叠加() {
        var c = SqlMappingCompiler.listQuery(mapping, q("abc", -1, "4", 20, 10));

        assertTrue(c.sql().contains("Demo_Is_Reg = ?"), () -> c.sql());
        assertTrue(c.sql().contains("(Demo_ID like ? or Demo_Des like ?)"), () -> c.sql());
        assertTrue(c.sql().contains("Demo_Source = ?"), () -> c.sql());
        assertEquals(List.of(-1, "%abc%", "%abc%", "4", 10, 20), c.args(),
                "绑定顺序必须与过滤声明顺序一致：" + c.args());
    }

    @Test
    @DisplayName("派生列（关联子查询）原样进入投影尾部")
    void 派生列进入投影() {
        var c = SqlMappingCompiler.listQuery(mapping, q(null, null, null, 0, 20));

        String sub = "select u.REALNAME from demo_event_ref r join sys_user u"
                + " on u.ID = r.Demo_User_ID where r.Demo_Ref_ID = demo_event.Demo_ID"
                + " and r.Demo_User_ID is not null limit 1";
        assertTrue(c.sql().contains(sub), () -> "SQL 应含完整子查询：" + c.sql());
        assertTrue(c.sql().contains(") reporter from demo_event"), () -> c.sql());
    }

    @Test
    @DisplayName("分页与次级键：末尾统一 Demo_ID desc 防同毫秒翻页重复")
    void 分页与次级键() {
        var c = SqlMappingCompiler.listQuery(mapping, q(null, null, null, 40, 20));
        assertTrue(c.sql().contains("Demo_Reg_Time desc, Demo_ID desc"), () -> c.sql());
        assertTrue(c.sql().endsWith("limit ? offset ?"), () -> c.sql());
        assertEquals(List.of(20, 40), c.args(), "分页参数顺序 = limit, offset");
    }

    @Test
    @DisplayName("占位符与绑定参数个数恒一致（执行期不出参数错）")
    void 占位符核对() {
        for (EventQuery qq : List.of(
                q(null, null, null, 0, 20), q("abc", 1, null, 0, 20),
                q(null, 2, "4", 20, 10), q("xyz", -1, null, 0, 5))) {
            var c = SqlMappingCompiler.listQuery(mapping, qq);
            long marks = c.sql().chars().filter(ch -> ch == '?').count();
            assertEquals(marks, c.args().size(), "query=" + qq + " sql=" + c.sql());
        }
    }
}
