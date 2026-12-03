package com.l3water.connector.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MappingValidatorTest {

    @Test
    void realMappingsAreClean() {

        for (String f : List.of("mappings/demo-event.yaml", "mappings/demo-work-order.yaml",
                "mappings/bpm-trace.yaml")) {
            MappingValidator.Report r = MappingValidator.validate(YamlMappingLoader.loadFromClasspath(f));
            assertThat(r.issues())
                    .withFailMessage("%s 有问题：%s", f, r.issues())
                    .isEmpty();
        }
    }

    @Test
    void realMappingsAreLoadedAsExpected() {

        assertThat(MappingValidator.validate(YamlMappingLoader.loadFromClasspath("mappings/demo-event.yaml")).mappingId())
                .isEqualTo("demo-event");
        assertThat(MappingValidator.validate(YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml")).mappingId())
                .isEqualTo("demo-work-order");
    }

    @Test
    void duplicatedFilterKeyWithSameWhenIsError() {
        SqlMapping m = base().filters(List.of(
                filter("regState", SqlMapping.Condition.PRESENT, "Demo_Is_Reg = ?", List.of("regState")),
                filter("regState", SqlMapping.Condition.PRESENT, "Demo_Is_Reg = ?", List.of("regState")))).build();

        assertThat(codes(MappingValidator.validate(m))).contains("FILTER_DUP");
    }

    @Test
    void sameKeyWithDifferentWhenIsAllowed() {

        SqlMapping m = base().filters(List.of(
                filter("regState", SqlMapping.Condition.ABSENT, "Demo_Is_Reg in (1,2)", List.of()),
                filter("regState", SqlMapping.Condition.PRESENT, "Demo_Is_Reg = ?", List.of("regState")))).build();

        assertThat(codes(MappingValidator.validate(m))).doesNotContain("FILTER_DUP");
    }

    @Test
    void filterPlaceholderCountMismatchIsError() {
        SqlMapping m = base().filters(List.of(
                filter("keyword", SqlMapping.Condition.PRESENT,
                        "(Demo_ID like ? or Demo_Des like ?)", List.of("keywordLike")))).build();

        assertThat(codes(MappingValidator.validate(m))).contains("FILTER_BIND_MISMATCH");
    }

    @Test
    void missingOrderByDefaultIsError() {
        SqlMapping m = base().orderBy(List.of(
                new SqlMapping.OrderByRule("WAIT_REG", "Demo_Create_Time desc"))).build();

        MappingValidator.Report r = MappingValidator.validate(m);
        assertThat(codes(r)).contains("ORDER_BY_NO_DEFAULT");

        assertThat(r.errors()).anyMatch(i -> i.message().contains("翻页"));
    }

    @Test
    void paginationBindMismatchIsError() {
        SqlMapping m = base().paginationSql("limit ? offset ?").paginationBind(List.of("limit")).build();

        assertThat(codes(MappingValidator.validate(m))).contains("PAGINATION_BIND_MISMATCH");
    }

    @Test
    void detailBindMismatchIsError() {
        SqlMapping m = base()
                .detail(new SqlMapping.Detail(List.of(), "${pk} = ? and 1=1", List.of()))
                .build();

        assertThat(codes(MappingValidator.validate(m))).contains("DETAIL_BIND_MISMATCH");
    }

    @Test
    void duplicatedProjectionFieldIsError() {
        SqlMapping m = base().projection(List.of(
                new SqlMapping.Projection("eventId", "Demo_ID", "eventId"),
                new SqlMapping.Projection("eventId", "Demo_ID2", "eventId2"))).build();

        assertThat(codes(MappingValidator.validate(m))).contains("PROJECTION_FIELD_DUP");
    }

    @Test
    void duplicatedAliasBetweenProjectionAndDerivedIsError() {
        SqlMapping m = base()
                .projection(List.of(new SqlMapping.Projection("eventId", "Demo_ID", "eventId")))
                .derived(List.of(new SqlMapping.Derived("reporter", "eventId", "(select 1)")))
                .build();

        assertThat(codes(MappingValidator.validate(m))).contains("ALIAS_DUP");
    }

    @Test
    void domainMissingVariableIsErrorButUnresolvedPlaceholderIsOnlyWarn() {
        Map<String, Map<String, String>> domains = new LinkedHashMap<>();
        domains.put("demo_leak", Map.of("table", "demo_work_leak", "pk", "Demo_Leak_ID"));
        domains.put("demo_equip", Map.of("table", "demo_work_equip"));
        SqlMapping m = base()
                .source(new SqlMapping.Source("demo_pipe", "${table}", null))
                .orderBy(List.of(new SqlMapping.OrderByRule("default", "${pk} desc")))
                .domains(domains)
                .build();

        MappingValidator.Report r = MappingValidator.validate(m);

        assertThat(r.errors()).anyMatch(i -> "DOMAIN_VAR_MISSING".equals(i.code())
                && i.location().contains("demo_equip"));

        assertThat(r.errors()).noneMatch(i -> "VAR_UNRESOLVED".equals(i.code()));
    }

    @Test
    void domainVariableUsedOnlyInAliasIsStillChecked() {

        Map<String, Map<String, String>> domains = new LinkedHashMap<>();
        domains.put("demo_leak", Map.of("table", "demo_work_leak", "pk", "Demo_Leak_ID",
                "pkKey", "Leak_ID"));
        domains.put("demo_equip", Map.of("table", "demo_work_equip", "pk", "Demo_Form_ID"));
        SqlMapping m = base()
                .source(new SqlMapping.Source("demo_pipe", "${table}", null))
                .projection(List.of(new SqlMapping.Projection(null, "t.${pk}", "${pkKey}")))
                .domains(domains)
                .build();

        MappingValidator.Report r = MappingValidator.validate(m);

        assertThat(r.errors()).anyMatch(i -> "DOMAIN_VAR_MISSING".equals(i.code())
                && i.location().contains("demo_equip") && i.message().contains("pkKey"));
    }

    @Test
    void domainVariableUsedInDetailExtraProjectionIsStillChecked() {

        Map<String, Map<String, String>> domains = new LinkedHashMap<>();
        domains.put("demo_leak", Map.of("table", "demo_work_leak", "pk", "Demo_Leak_ID",
                "processKey", "Process_ID"));
        SqlMapping m = base()
                .source(new SqlMapping.Source("demo_pipe", "${table}", null))
                .domains(domains)
                .detail(new SqlMapping.Detail(
                        List.of(new SqlMapping.Projection(null, "NULL", "${processKey}")),
                        "${pk} = ?", List.of("id")))
                .build();

        assertThat(codes(MappingValidator.validate(m))).doesNotContain("DOMAIN_VAR_MISSING", "VAR_UNRESOLVED");
    }

    @Test
    void runtimePlaceholderOnlyWarns() {
        SqlMapping m = base()

                .writes(Map.of("update", "update ${table} set ${assignments} where ${pk} = ?"))
                .orderBy(List.of(new SqlMapping.OrderByRule("default", "1 desc")))
                .build();
        assertThat(MappingValidator.validate(m).hasErrors()).isFalse();

        SqlMapping typo = base()
                .writes(Map.of("update", "update ${tabel} set a = ?"))
                .orderBy(List.of(new SqlMapping.OrderByRule("default", "1 desc")))
                .build();
        MappingValidator.Report r = MappingValidator.validate(typo);
        assertThat(r.hasErrors()).isFalse();
        assertThat(codes(r)).contains("VAR_UNRESOLVED");
        assertThat(r.issues()).allMatch(i -> i.severity() == MappingValidator.Severity.WARN);
    }

    @Test
    void brokenYamlIsReportedNotThrown() {
        MappingValidator.Report r = MappingValidator.validateText("这不是 yaml: [");

        assertThat(r.hasErrors()).isTrue();
        assertThat(codes(r)).contains("LOAD_FAILED");
        assertThat(r.mappingId()).isNull();
    }

    @Test
    void summaryIsHumanReadable() {
        SqlMapping ok = base().build();
        assertThat(MappingValidator.validate(ok).summary()).startsWith("通过");

        SqlMapping bad = base().orderBy(List.of(new SqlMapping.OrderByRule("X", "1"))).build();
        assertThat(MappingValidator.validate(bad).summary()).startsWith("失败");
    }

    @Test
    void blankIdAndNonPositiveVersionAreErrors() {
        SqlMapping m = base().id(" ").version(0).build();

        assertThat(codes(MappingValidator.validate(m))).contains("ID_BLANK", "VERSION_INVALID");
    }

    private static List<String> codes(MappingValidator.Report r) {
        return r.issues().stream().map(MappingValidator.Issue::code).toList();
    }

    private static SqlMapping.Filter filter(String key, SqlMapping.Condition when, String sql, List<String> bind) {
        return new SqlMapping.Filter(key, when, sql, bind, false);
    }

    private static Builder base() {
        return new Builder();
    }

    private static final class Builder {
        private String id = "test-mapping";
        private int version = 1;
        private SqlMapping.Source source = new SqlMapping.Source("demo_pipe", "demo_table", "Demo_ID");
        private List<SqlMapping.Projection> projection =
                List.of(new SqlMapping.Projection("eventId", "Demo_ID", "eventId"));
        private List<SqlMapping.Derived> derived = List.of();
        private List<SqlMapping.Filter> filters = List.of();
        private List<SqlMapping.OrderByRule> orderBy =
                List.of(new SqlMapping.OrderByRule("default", "Demo_Reg_Time desc"));
        private String paginationSql;
        private List<String> paginationBind = List.of();
        private String countSql;
        private Map<String, Map<String, String>> domains = Map.of();
        private SqlMapping.Detail detail;
        private Map<String, String> queries = Map.of();
        private Map<String, String> writes = Map.of();

        Builder id(String v) { this.id = v; return this; }
        Builder version(int v) { this.version = v; return this; }
        Builder source(SqlMapping.Source v) { this.source = v; return this; }
        Builder projection(List<SqlMapping.Projection> v) { this.projection = v; return this; }
        Builder derived(List<SqlMapping.Derived> v) { this.derived = v; return this; }
        Builder filters(List<SqlMapping.Filter> v) { this.filters = v; return this; }
        Builder orderBy(List<SqlMapping.OrderByRule> v) { this.orderBy = v; return this; }
        Builder paginationSql(String v) { this.paginationSql = v; return this; }
        Builder paginationBind(List<String> v) { this.paginationBind = v; return this; }
        Builder detail(SqlMapping.Detail v) { this.detail = v; return this; }
        Builder domains(Map<String, Map<String, String>> v) { this.domains = v; return this; }
        Builder writes(Map<String, String> v) { this.writes = v; return this; }

        SqlMapping build() {
            return new SqlMapping("1.0", id, version, source, projection, derived, filters, orderBy,
                    paginationSql, paginationBind, countSql, domains, detail, queries, writes);
        }
    }
}
