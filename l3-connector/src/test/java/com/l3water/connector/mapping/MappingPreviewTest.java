package com.l3water.connector.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.l3water.connector.EventQuery;
import com.l3water.connector.WorkListQuery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MappingPreviewTest {

    private static final SqlMapping EVENT = YamlMappingLoader.loadFromClasspath("mappings/demo-event.yaml");
    private static final SqlMapping WORK = YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml");
    private static final SqlMapping TRACE = YamlMappingLoader.loadFromClasspath("mappings/bpm-trace.yaml");

    @Test
    void eventListPreviewMatchesCompilerExactly() {
        EventQuery q = EventQuery.of("漏", 1, null, 0, 20);

        MappingPreview.Result r = MappingPreview.list(EVENT, q);

        SqlMappingCompiler.CompiledSql direct = SqlMappingCompiler.listQuery(EVENT, q);
        assertThat(r.sql()).isEqualTo(direct.sql());
        assertThat(r.args()).isEqualTo(direct.args());
        assertThat(r.kind()).isEqualTo(MappingPreview.Kind.LIST);

        assertThat(r.argsMatchPlaceholders()).isTrue();
    }

    @Test
    void workListPreviewMatchesCompilerExactlyForAllSixDomains() {
        WorkListQuery q = WorkListQuery.of(List.of("1", "2"), "2026-01-01", "2026-12-31", "管", null, 2, 20);

        for (String domain : WORK.domains().keySet()) {
            MappingPreview.Result r = MappingPreview.workList(WORK, domain, q);
            SqlMappingCompiler.CompiledSql direct = WorkListSqlCompiler.listQuery(WORK, domain, q);

            assertThat(r.sql()).withFailMessage("域 %s 的预览 SQL 与编译器不一致", domain).isEqualTo(direct.sql());
            assertThat(r.args()).isEqualTo(direct.args());
            assertThat(r.domain()).isEqualTo(domain);
            assertThat(r.argsMatchPlaceholders()).isTrue();
        }
    }

    @Test
    void detailPreviewUsesSameCompiler() {
        MappingPreview.Result r = MappingPreview.detail(WORK, "demo_leak", "DEMO-1");

        SqlMappingCompiler.CompiledSql direct = WorkListSqlCompiler.detailQuery(WORK, "demo_leak", "DEMO-1");
        assertThat(r.sql()).isEqualTo(direct.sql());
        assertThat(r.args()).isEqualTo(direct.args());
        assertThat(r.kind()).isEqualTo(MappingPreview.Kind.DETAIL);
    }

    @Test
    void namedQueryPreviewRendersTemplate() {
        MappingPreview.Result r = MappingPreview.named(TRACE, "instance", Map.of(), "PI-1");

        assertThat(r.sql()).doesNotContain("${");
        assertThat(r.args()).containsExactly("PI-1");
        assertThat(r.kind()).isEqualTo(MappingPreview.Kind.NAMED);
    }

    @Test
    void unknownNamedQueryFailsLoudly() {
        assertThatThrownBy(() -> MappingPreview.named(TRACE, "不存在的模板", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("没有命名查询");
    }

    @Test
    void blankFormValueDoesNotBecomeNullArgument() {

        EventQuery q = MappingPreview.eventQuery("  ", null, null, null, 20);

        MappingPreview.Result r = MappingPreview.list(EVENT, q);

        assertThat(q.keyword()).isNull();
        assertThat(r.args()).doesNotContainNull();
        assertThat(r.warnings()).isEmpty();
        assertThat(r.argsMatchPlaceholders()).isTrue();
    }

    @Test
    void suggestKindFollowsStructureNotId() {
        assertThat(MappingPreview.suggestKind(WORK)).isEqualTo(MappingPreview.Kind.WORK_LIST);
        assertThat(MappingPreview.suggestKind(EVENT)).isEqualTo(MappingPreview.Kind.LIST);
        assertThat(MappingPreview.suggestKind(TRACE)).isEqualTo(MappingPreview.Kind.NAMED);
    }

    @Test
    void eventQueryFromFormParams() {
        EventQuery q = MappingPreview.eventQuery("漏", 1, null, null, 50);

        assertThat(q.keyword()).isEqualTo("漏");
        assertThat(q.limit()).isEqualTo(50);
        assertThat(q.offset()).isZero();
    }

    @Test
    void workListQueryFromFormParamsParsesLists() {
        WorkListQuery q = MappingPreview.workListQuery(List.of("1", "2"), null, null, null, null, 3, 10);

        assertThat(q.statusList()).containsExactly("1", "2");
        assertThat(q.pageNo()).isEqualTo(3);
        assertThat(q.pageSize()).isEqualTo(10);
    }

    @Test
    void invalidIsRegIsRejectedAtPreviewTime() {

        assertThatThrownBy(() -> MappingPreview.eventQuery(null, 3, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("regState");
    }

    @Test
    void blankFormValueTreatedAsAbsent() {
        EventQuery q = MappingPreview.eventQuery("   ", null, "  ", null, 20);

        assertThat(q.keyword()).isNull();
        assertThat(q.sourceId()).isNull();
    }
}
