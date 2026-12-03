package com.l3water.dispatch.workquery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.connector.WorkListQuery;
import com.l3water.connector.mapping.MappingPreview;
import com.l3water.connector.mapping.MappingValidator;
import com.l3water.connector.mapping.SqlMapping;
import com.l3water.connector.mapping.YamlMappingLoader;
import com.l3water.dispatch.work.WorkDomain;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ReferenceMappingClosureTest {

    private static final String MAPPING_ID = "orchard-work-order";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void validatesPreviewsExecutesActivatesQueriesAndRollsBack() throws Exception {
        Path fixture = fixtureRoot();
        String yamlV1 = Files.readString(fixture.resolve("mapping-v1.yaml"), StandardCharsets.UTF_8);
        String yamlV2 = Files.readString(fixture.resolve("mapping-v2.yaml"), StandardCharsets.UTF_8);
        SqlMapping mappingV1 = YamlMappingLoader.load(yamlV1);
        SqlMapping mappingV2 = YamlMappingLoader.load(yamlV2);

        assertFalse(MappingValidator.validate(mappingV1).hasErrors());
        assertFalse(MappingValidator.validate(mappingV2).hasErrors());
        assertRejected(fixture.resolve("invalid/unknown-field.yaml"));
        assertRejected(fixture.resolve("invalid/type-error.yaml"));
        assertRejected(fixture.resolve("invalid/corrupt.yaml"));

        WorkListQuery workQuery = WorkListQuery.of(null, null, null, null, null, 1, 20);
        MappingPreview.Result listPreview = MappingPreview.workList(mappingV1, "demo_leak", workQuery);
        MappingPreview.Result countPreview = MappingPreview.workCount(mappingV1, "demo_leak", workQuery);
        MappingPreview.Result detailPreview = MappingPreview.detail(mappingV1, "demo_leak", "ORCH-1001");
        assertTrue(listPreview.sql().contains("from orchard_task t"));
        assertTrue(countPreview.sql().contains("from orchard_task"));
        assertTrue(detailPreview.sql().contains("where task_key = ?"));
        assertTrue(listPreview.argsMatchPlaceholders());
        assertTrue(countPreview.argsMatchPlaceholders());
        assertTrue(detailPreview.argsMatchPlaceholders());

        DataSource dataSource = dataSource();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        executeScript(jdbc, fixture.resolve("schema.sql"));
        executeScript(jdbc, fixture.resolve("seed.sql"));

        Path mappingDir = Files.createTempDirectory("l3-reference-mapping-");
        SwitchableWorkQuery query = null;
        try {
            publish(mappingDir, yamlV1, 1, "release-1", "PUBLISH", 0);
            query = new SwitchableWorkQuery(null, jdbc, "connector",
                    "file:" + mappingDir.resolve(MAPPING_ID + ".yaml"), mappingDir.toString());

            assertEquals("release-1", query.health().releaseId());
            assertNull(query.health().loadError());
            assertPage(query, mappingV1, fixture.resolve("expected-v1.json"));
            assertDetail(query, mappingV1, fixture.resolve("expected-v1.json"));
            assertFiltersAndPagination(query);
            for (WorkDomain domain : WorkDomain.values()) {
                assertEquals(3L, query.list(domain, null, 1, 20).total());
            }

            publish(mappingDir, yamlV2, 2, "release-2", "PUBLISH", 1);
            query.refresh();
            assertEquals("release-2", query.health().releaseId());
            assertNull(query.health().loadError());
            assertPage(query, mappingV2, fixture.resolve("expected-v2.json"));

            writePointer(mappingDir, 1, "release-1", "ROLLBACK", 2);
            query.refresh();
            assertEquals("release-1", query.health().releaseId());
            assertNull(query.health().loadError());
            assertPage(query, mappingV1, fixture.resolve("expected-v1.json"));

            Files.writeString(mappingDir.resolve(".releases").resolve(MAPPING_ID).resolve("active.json"),
                    "{\"mappingId\":\"orchard-work-order\"", StandardCharsets.UTF_8);
            query.refresh();
            assertEquals(SwitchableWorkQuery.LOAD_ERROR, query.health().loadError());
            assertEquals("release-1", query.health().releaseId());
            assertPage(query, mappingV1, fixture.resolve("expected-v1.json"));

            writePointer(mappingDir, 2, "release-2", "PUBLISH", 1);
            query.refresh();
            assertNull(query.health().loadError());
            assertEquals("release-2", query.health().releaseId());
            assertPage(query, mappingV2, fixture.resolve("expected-v2.json"));
        } finally {
            if (query != null) {
                query.close();
            }
            deleteTree(mappingDir);
            if (!mysqlMode()) {
                jdbc.execute("shutdown");
            }
        }
    }

    private static void assertPage(SwitchableWorkQuery query, SqlMapping mapping, Path expectedFile)
            throws Exception {
        JsonNode expected = JSON.readTree(Files.readString(expectedFile, StandardCharsets.UTF_8));
        WorkQueryPort.Page page = query.list(WorkDomain.LEAK, null, 1, 20);
        Map<String, Object> expectedPage = JSON.convertValue(expected,
                new TypeReference<Map<String, Object>>() { });
        expectedPage.put("total", ((Number) expectedPage.get("total")).longValue());
        Map<String, Object> actualPage = new LinkedHashMap<>();
        actualPage.put("mappingId", mapping.id());
        actualPage.put("version", mapping.version());
        actualPage.put("pageNo", page.pageNo());
        actualPage.put("pageSize", page.pageSize());
        actualPage.put("total", page.total());
        actualPage.put("pages", page.pages());
        actualPage.put("dataList", normalize(page.dataList()));
        assertEquals(expectedPage, actualPage);
    }

    private static void assertDetail(SwitchableWorkQuery query, SqlMapping mapping, Path expectedFile)
            throws Exception {
        JsonNode expected = JSON.readTree(Files.readString(expectedFile, StandardCharsets.UTF_8));
        Map<String, Object> expectedDetail = JSON.convertValue(expected.path("dataList").get(1),
                new TypeReference<Map<String, Object>>() { });
        expectedDetail.put("batch_num", null);
        assertEquals(expectedDetail, normalize(query.detail(WorkDomain.LEAK, "ORCH-1001")));
        assertNull(query.detail(WorkDomain.LEAK, "missing"));
        assertEquals(6, mapping.domains().size());
    }

    private static void assertFiltersAndPagination(SwitchableWorkQuery query) {
        WorkQueryPort.Page first = query.list(WorkDomain.LEAK, null, 1, 2);
        assertEquals(3L, first.total());
        assertEquals(2, first.pages());
        assertEquals(List.of("ORCH-1003", "ORCH-1001"), first.dataList().stream()
                .map(row -> row.get("task_key")).toList());

        WorkQueryPort.Page second = query.list(WorkDomain.LEAK, null, 2, 2);
        assertEquals(List.of("ORCH-1002"), second.dataList().stream()
                .map(row -> row.get("task_key")).toList());
        assertNull(second.dataList().get(0).get("operatorName"));
        assertNull(second.dataList().get(0).get("task_state"));

        WorkQueryPort.Filters status = new WorkQueryPort.Filters(
                Set.of("2"), null, null, null, null);
        assertEquals(1L, query.list(WorkDomain.LEAK, status, 1, 20).total());

        WorkQueryPort.Filters keyword = new WorkQueryPort.Filters(
                null, null, null, "South", null);
        assertEquals("ORCH-1002", query.list(WorkDomain.LEAK, keyword, 1, 20)
                .dataList().get(0).get("task_key"));

        WorkQueryPort.Filters time = new WorkQueryPort.Filters(
                null, "2026-01-03", null, null, null);
        assertEquals("ORCH-1003", query.list(WorkDomain.LEAK, time, 1, 20)
                .dataList().get(0).get("task_key"));
    }

    private static void assertRejected(Path file) throws Exception {
        String yaml = Files.readString(file, StandardCharsets.UTF_8);
        MappingValidator.Report report = MappingValidator.validateText(yaml);
        assertTrue(report.hasErrors(), file.getFileName().toString());
        assertEquals("LOAD_FAILED", report.errors().get(0).code());
    }

    private static DataSource dataSource() throws ClassNotFoundException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        String mysqlUrl = System.getenv("L3_REFERENCE_DB_URL");
        if (mysqlMode()) {
            Class.forName("com.mysql.cj.jdbc.Driver");
            dataSource.setUrl(mysqlUrl);
            dataSource.setUsername(System.getenv().getOrDefault("L3_REFERENCE_DB_USER", ""));
            dataSource.setPassword(System.getenv().getOrDefault("L3_REFERENCE_DB_PWD", ""));
        } else {
            Class.forName("org.h2.Driver");
            dataSource.setUrl("jdbc:h2:mem:orchard-reference;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1");
            dataSource.setUsername("sa");
            dataSource.setPassword("");
        }
        return dataSource;
    }

    private static boolean mysqlMode() {
        String url = System.getenv("L3_REFERENCE_DB_URL");
        return url != null && !url.isBlank();
    }

    private static void executeScript(JdbcTemplate jdbc, Path script) throws Exception {
        for (String statement : Files.readString(script, StandardCharsets.UTF_8).split(";")) {
            if (!statement.isBlank()) {
                jdbc.execute(statement.trim());
            }
        }
    }

    private static void publish(Path mappingDir, String yaml, int version, String releaseId,
                                String action, int expectedActiveVersion) throws Exception {
        Path releaseDir = mappingDir.resolve(".releases").resolve(MAPPING_ID);
        Files.createDirectories(releaseDir);
        Files.writeString(releaseDir.resolve(releaseId + ".yaml"), yaml, StandardCharsets.UTF_8);
        writePointer(mappingDir, version, releaseId, action, expectedActiveVersion);
    }

    private static void writePointer(Path mappingDir, int version, String releaseId,
                                     String action, int expectedActiveVersion) throws Exception {
        String yaml = Files.readString(
                mappingDir.resolve(".releases").resolve(MAPPING_ID).resolve(releaseId + ".yaml"),
                StandardCharsets.UTF_8);
        String pointer = """
                {
                  "mappingId": "%s",
                  "version": %d,
                  "sha256": "%s",
                  "releaseId": "%s",
                  "action": "%s",
                  "publishedAt": "2026-11-26T00:00:00Z",
                  "publishedBy": "reference-test",
                  "expectedActiveVersion": %d,
                  "state": "COMMITTED"
                }
                """.formatted(MAPPING_ID, version, sha256(yaml), releaseId, action,
                expectedActiveVersion);
        Files.writeString(mappingDir.resolve(".releases").resolve(MAPPING_ID).resolve("active.json"),
                pointer, StandardCharsets.UTF_8);
    }

    private static Object normalize(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toString();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toString();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((key, item) -> out.put(String.valueOf(key), normalize(item)));
            return out;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(ReferenceMappingClosureTest::normalize).toList();
        }
        return value;
    }

    private static Path fixtureRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("examples/reference-mapping/schema.sql");
            if (Files.isRegularFile(candidate)) {
                return candidate.getParent();
            }
            current = current.getParent();
        }
        throw new IllegalStateException("找不到 examples/reference-mapping/schema.sql");
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static void deleteTree(Path root) throws Exception {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
