package com.l3water.connector.mapping;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlMappingLoaderTest {

    private static final String MINIMAL = """
            schemaVersion: "1.0"
            kind: mapping
            id: demo
            version: 1
            source:
              datasource: ds
              table: t
            projection:
              - { field: a, column: A_COL, alias: a }
            """;

    @Test
    @DisplayName("最小可用映射可加载")
    void 最小映射可加载() {
        SqlMapping m = YamlMappingLoader.load(MINIMAL);
        assertEquals("demo", m.id());
        assertEquals("t", m.source().table());
        assertEquals(1, m.projection().size());
        assertTrue(m.filters().isEmpty());
    }

    @Test
    @DisplayName("未知键直接失败，不静默忽略")
    void 未知键失败() {
        String bad = MINIMAL + "projction:\n  - { field: x, column: X, alias: x }\n";
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> YamlMappingLoader.load(bad));
        assertTrue(e.getMessage().contains("projction"), "报错应点出是哪个键写错了");
    }

    @Test
    @DisplayName("缺必填字段失败")
    void 缺必填失败() {
        String noId = MINIMAL.replace("id: demo\n", "");
        assertThrows(IllegalArgumentException.class, () -> YamlMappingLoader.load(noId));
    }

    @Test
    @DisplayName("投影项缺列名失败")
    void 投影缺列名失败() {
        String bad = MINIMAL.replace("{ field: a, column: A_COL, alias: a }",
                "{ field: a, alias: a }");
        assertThrows(IllegalArgumentException.class, () -> YamlMappingLoader.load(bad));
    }

    @Test
    @DisplayName("when 只接受 present/absent")
    void when取值受限() {
        String bad = MINIMAL + """
                filters:
                  - key: keyword
                    when: maybe
                    sql: "X = ?"
                """;
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> YamlMappingLoader.load(bad));
        assertTrue(e.getMessage().contains("present") || e.getMessage().contains("absent"));
    }

    @Test
    @DisplayName("既无投影也无派生列时拒绝（生成不出 select）")
    void 空投影拒绝() {
        String bad = """
                schemaVersion: "1.0"
                id: demo
                version: 1
                source:
                  datasource: ds
                  table: t
                """;
        assertThrows(IllegalArgumentException.class, () -> YamlMappingLoader.load(bad));
    }

    @Test
    @DisplayName("分页绑定记号被解析出来")
    void 分页绑定被解析() {
        String withPaging = MINIMAL + """
                pagination:
                  sql: "limit ? offset ?"
                  bind: [limit, offset]
                """;
        SqlMapping m = YamlMappingLoader.load(withPaging);
        assertEquals("limit ? offset ?", m.paginationSql());
        assertEquals(java.util.List.of("limit", "offset"), m.paginationBind());
    }

    @Test
    @DisplayName("完整嵌套结构、开放名称与标量转换保持兼容")
    void 合法嵌套结构保持兼容() {
        String yaml = """
                schemaVersion: "1.0"
                kind: mapping
                id: strict-demo
                version: 1
                source:
                  datasource: ds
                  table: t
                  idColumn: 7
                domains:
                  customDomain:
                    table: t
                    pk: 12
                    anyVariable: true
                projection:
                  - { field: a, column: 123, alias: 9 }
                derived:
                  - { field: total, alias: 8, sql: "count(*)" }
                filters:
                  - key: keyword
                    when: PRESENT
                    sql: "A = ?"
                    bind: [7]
                    expand: "TRUE"
                orderBy:
                  default: "A desc"
                  customStatus: 456
                pagination:
                  sql: "limit ? offset ?"
                  bind: [limit, 2]
                count:
                  sql: "select count(*) from t"
                detail:
                  extraProjection:
                    - { column: 10, alias: 11 }
                  where: "ID = ?"
                  bind: [id, 3]
                queries:
                  arbitraryName: 123
                  objectForm: { sql: 456 }
                writes:
                  arbitraryWrite: { sql: 789 }
                """;
        SqlMapping m = YamlMappingLoader.load(yaml);
        assertEquals("strict-demo", m.id());
        assertEquals("7", m.source().idColumn());
        assertEquals("123", m.projection().get(0).column());
        assertEquals("9", m.projection().get(0).alias());
        assertEquals("8", m.derived().get(0).alias());
        assertEquals(java.util.List.of("7"), m.filters().get(0).bind());
        assertTrue(m.filters().get(0).expand());
        assertEquals("456", m.orderBy().get(1).sql());
        assertEquals("true", m.domains().get("customDomain").get("anyVariable"));
        assertEquals(java.util.List.of("limit", "2"), m.paginationBind());
        assertEquals("10", m.detail().extraProjection().get(0).column());
        assertEquals(java.util.List.of("id", "3"), m.detail().bind());
        assertEquals("123", m.queries().get("arbitraryName"));
        assertEquals("456", m.queries().get("objectForm"));
        assertEquals("789", m.writes().get("arbitraryWrite"));
    }

    @Test
    @DisplayName("所有固定嵌套字段域拒绝未知键")
    void 嵌套未知键失败() {
        assertUnknown(MINIMAL.replace("table: t", "table: t\n  datasourceTypo: ds"),
                "source", "datasourceTypo");
        assertUnknown(MINIMAL.replace("{ field: a, column: A_COL, alias: a }",
                "{ field: a, column: A_COL, alias: a, colum: X }"), "projection[0]", "colum");
        assertUnknown(MINIMAL + """
                derived:
                  - { field: total, alias: total, sql: "count(*)", feild: total }
                """, "derived[0]", "feild");
        assertUnknown(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", kye: keyword }
                """, "filters[0]", "kye");
        assertUnknown(MINIMAL + """
                pagination:
                  sql: "limit ?"
                  bind: [limit]
                  bin: [limit]
                """, "pagination", "bin");
        assertUnknown(MINIMAL + """
                count:
                  sql: "select count(*) from t"
                  were: "1=1"
                """, "count", "were");
        assertUnknown(MINIMAL + """
                detail:
                  where: "ID = ?"
                  wher: "ID = ?"
                """, "detail", "wher");
        assertUnknown(MINIMAL + """
                detail:
                  where: "ID = ?"
                  extraProjection:
                    - { column: X, alia: x }
                """, "detail.extraProjection[0]", "alia");
        assertUnknown(MINIMAL + """
                queries:
                  lookup: { sql: "select 1", templte: "select 1" }
                """, "queries.lookup", "templte");
        assertUnknown(MINIMAL + """
                writes:
                  update: { sql: "update t set A = ?", squ: "update t set A = ?" }
                """, "writes.update", "squ");
    }

    @Test
    @DisplayName("YAML 任意层级重复键直接失败")
    void 重复键失败() {
        String bad = MINIMAL.replace("datasource: ds", "datasource: ds\n  datasource: other");
        IllegalArgumentException e = assertRejected(bad);
        assertTrue(e.getMessage().contains("重复键"), e.getMessage());
        assertTrue(e.getMessage().contains("datasource"), e.getMessage());
    }

    @Test
    @DisplayName("损坏 YAML 给出明确解析错误")
    void 损坏Yaml失败() {
        IllegalArgumentException e = assertRejected(MINIMAL + "broken: [\n");
        assertTrue(e.getMessage().contains("YAML 解析失败"), e.getMessage());
    }

    @Test
    @DisplayName("bind 必须是标量列表，不能忽略错误容器")
    void 错误绑定容器失败() {
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", bind: keyword }
                """, "filters[0].bind", "必须是 list");
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", bind: { name: keyword } }
                """, "filters[0].bind", "必须是 list");
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", bind: [{ name: keyword }] }
                """, "filters[0].bind[0]", "必须是标量");
        assertTypeError(MINIMAL + """
                pagination:
                  sql: "limit ?"
                  bind: limit
                """, "pagination.bind", "必须是 list");
        assertTypeError(MINIMAL + """
                detail:
                  where: "ID = ?"
                  bind: id
                """, "detail.bind", "必须是 list");
    }

    @Test
    @DisplayName("固定字段拒绝 map/list 标量与非法 expand")
    void 错误标量类型失败() {
        assertTypeError(MINIMAL.replace("datasource: ds", "datasource: [ds]"),
                "source.datasource", "必须是标量");
        assertTypeError(MINIMAL.replace("column: A_COL", "column: [A_COL]"),
                "projection[0].column", "必须是标量");
        assertTypeError(MINIMAL + """
                derived:
                  - { field: total, alias: total, sql: { text: "count(*)" } }
                """, "derived[0].sql", "必须是标量");
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: [PRESENT], sql: "A = ?" }
                """, "filters[0].when", "必须是标量");
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", expand: [true] }
                """, "filters[0].expand", "必须是布尔值");
        assertTypeError(MINIMAL + """
                filters:
                  - { key: keyword, when: PRESENT, sql: "A = ?", expand: maybe }
                """, "filters[0].expand", "必须是布尔值");
        assertTypeError(MINIMAL.replace("version: 1", "version: [1]"), "version", "必须是标量");
    }

    @Test
    @DisplayName("可选段、开放名称映射与命名模板拒绝错误容器")
    void 错误容器类型失败() {
        assertTypeError(MINIMAL + "orderBy: [default]\n", "orderBy", "必须是 map");
        assertTypeError(MINIMAL + "orderBy: { default: [A desc] }\n", "orderBy.default", "必须是标量");
        assertTypeError(MINIMAL + "pagination: []\n", "pagination", "必须是 map");
        assertTypeError(MINIMAL + "count: select\n", "count", "必须是 map");
        assertTypeError(MINIMAL + "detail: []\n", "detail", "必须是 map");
        assertTypeError(MINIMAL + "domains: []\n", "domains", "必须是 map");
        assertTypeError(MINIMAL + "domains: { custom: [] }\n", "domains.custom", "必须是 map");
        assertTypeError(MINIMAL + "domains: { custom: { table: [t] } }\n",
                "domains.custom.table", "必须是标量");
        assertTypeError(MINIMAL + "queries: []\n", "queries", "必须是 map");
        assertTypeError(MINIMAL + "queries: { lookup: [select 1] }\n", "queries.lookup", "必须是标量");
        assertTypeError(MINIMAL + "queries: { lookup: { sql: [select 1] } }\n",
                "queries.lookup.sql", "必须是标量");
        assertTypeError(MINIMAL + "writes: { update: [update t] }\n", "writes.update", "必须是标量");
    }

    private static void assertUnknown(String yaml, String where, String key) {
        IllegalArgumentException e = assertRejected(yaml);
        assertTrue(e.getMessage().contains(where), e.getMessage());
        assertTrue(e.getMessage().contains(key), e.getMessage());
        assertTrue(e.getMessage().contains("未知键"), e.getMessage());
    }

    private static void assertTypeError(String yaml, String where, String expected) {
        IllegalArgumentException e = assertRejected(yaml);
        assertTrue(e.getMessage().contains(where), e.getMessage());
        assertTrue(e.getMessage().contains(expected), e.getMessage());
    }

    private static IllegalArgumentException assertRejected(String yaml) {
        return assertThrows(IllegalArgumentException.class, () -> YamlMappingLoader.load(yaml));
    }

    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path temp;

    @Test
    @DisplayName("loadByLocation：file: 前缀从文件系统读，无前缀从 classpath 读")
    void 按位置加载两种前缀() throws Exception {
        java.nio.file.Path f = temp.resolve("site-mapping.yaml");
        java.nio.file.Files.writeString(f, MINIMAL);

        assertEquals("demo", YamlMappingLoader.loadByLocation("file:" + f).id());

        assertEquals("demo-event",
                YamlMappingLoader.loadByLocation("mappings/demo-event.yaml").id());
        assertThrows(IllegalArgumentException.class,
                () -> YamlMappingLoader.loadByLocation("mappings/不存在的映射.yaml"));
    }

    @Test
    @DisplayName("现场映射文件不存在：明确报错，不回退 demo")
    void 文件缺失明确报错() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> YamlMappingLoader.loadFromFile(temp.resolve("absent.yaml")));
        assertTrue(e.getMessage().contains("不可读"), e.getMessage());
    }
}
