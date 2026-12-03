package com.l3water.dispatch.workquery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.dispatch.work.WorkDomain;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.HexFormat;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.springframework.jdbc.core.JdbcTemplate;

class SwitchableWorkQueryReleaseTest {

    private static final String ID = "demo-work-order";
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path temp;

    private DataSource dataSource;
    private Connection connection;
    private PreparedStatement statement;
    private ResultSet resultSet;
    private ResultSetMetaData metadata;
    private JdbcTemplate jdbcTemplate;
    private JdbcWorkListQuery legacy;
    private SwitchableWorkQuery query;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        statement = mock(PreparedStatement.class);
        resultSet = mock(ResultSet.class);
        metadata = mock(ResultSetMetaData.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        legacy = mock(JdbcWorkListQuery.class);
        when(jdbcTemplate.getDataSource()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(1);
        when(metadata.getColumnLabel(1)).thenReturn("marker");
    }

    @AfterEach
    void tearDown() {
        if (query != null) {
            query.close();
        }
    }

    @Test
    void newPointerSwitchesCompiledMappingAndConsumerHealth() throws Exception {
        String yamlV1 = mapping(1, "work_leak_v1");
        publish(yamlV1, 1, "release-1", "PUBLISH");
        query = newQuery();

        assertEquals("release-1", query.health().releaseId());
        assertNull(query.health().loadError());
        assertTrue(lastSql(query, "id-1").contains("work_leak_v1 t"));
        JsonNode consumer = onlyConsumerHealth();
        assertEquals("dispatch-service", consumer.path("consumerId").asText());
        assertEquals(ID, consumer.path("mappingId").asText());
        assertTrue(consumer.path("instanceId").asText().matches("[0-9a-f-]{36}"));
        assertEquals("release-1", consumer.path("releaseId").asText());
        assertEquals(sha256(yamlV1), consumer.path("sha256").asText());
        assertTrue(consumer.path("loadError").isNull());
        String firstHeartbeat = consumer.path("heartbeatAt").asText();
        query.refresh();
        JsonNode heartbeat = onlyConsumerHealth();
        assertEquals(consumer.path("loadedAt").asText(), heartbeat.path("loadedAt").asText());
        assertNotEquals(firstHeartbeat, heartbeat.path("heartbeatAt").asText());

        String yamlV2 = mapping(2, "work_leak_v2");
        publish(yamlV2, 2, "release-2", "PUBLISH");
        query.refresh();

        assertEquals("release-2", query.health().releaseId());
        assertEquals(sha256(yamlV2), query.health().sha256());
        assertNull(query.health().loadError());
        assertTrue(lastSql(query, "id-2").contains("work_leak_v2 t"));
        assertEquals("release-2", onlyConsumerHealth().path("releaseId").asText());
        assertEquals(Status.UP, healthContributor().health().getStatus());
    }

    @Test
    void corruptPointerKeepsLastGoodMappingAndHealthRecovers() throws Exception {
        String yamlV1 = mapping(1, "work_leak_v1");
        publish(yamlV1, 1, "release-1", "PUBLISH");
        query = newQuery();

        Files.writeString(pointer(), "{\"mappingId\":\"demo-work-order\"",
                StandardCharsets.UTF_8);
        query.refresh();

        assertEquals(SwitchableWorkQuery.LOAD_ERROR, query.health().loadError());
        assertEquals("release-1", query.health().releaseId());
        assertEquals(sha256(yamlV1), query.health().sha256());
        assertTrue(lastSql(query, "still-good").contains("work_leak_v1 t"));
        JsonNode failedConsumer = onlyConsumerHealth();
        assertEquals("release-1", failedConsumer.path("releaseId").asText());
        assertEquals(sha256(yamlV1), failedConsumer.path("sha256").asText());
        assertEquals(SwitchableWorkQuery.LOAD_ERROR, failedConsumer.path("loadError").asText());
        Health down = healthContributor().health();
        assertEquals(Status.DOWN, down.getStatus());
        assertEquals("release-1", down.getDetails().get("releaseId"));
        assertEquals(sha256(yamlV1), down.getDetails().get("sha256"));
        assertEquals(SwitchableWorkQuery.LOAD_ERROR, down.getDetails().get("loadError"));
        assertFalse(down.getDetails().toString().contains("work_leak_v1"));

        String yamlV2 = mapping(2, "work_leak_v2");
        publish(yamlV2, 2, "release-2", "ROLLBACK");
        query.refresh();

        assertNull(query.health().loadError());
        assertEquals("release-2", query.health().releaseId());
        assertTrue(lastSql(query, "recovered").contains("work_leak_v2 t"));
        assertTrue(onlyConsumerHealth().path("loadError").isNull());
        assertEquals(Status.UP, healthContributor().health().getStatus());
    }

    @Test
    void compilationFailureKeepsLastGoodMappingAndRecovers() throws Exception {
        String yamlV1 = mapping(1, "work_leak_v1");
        publish(yamlV1, 1, "release-1", "PUBLISH");
        query = newQuery();

        String unresolved = mapping(2, "work_leak_v2").replace(
                "- { column: \"t.*\" }", "- { column: \"${undeclared}\" }");
        publish(unresolved, 2, "release-2", "PUBLISH");
        query.refresh();

        assertEquals(SwitchableWorkQuery.LOAD_ERROR, query.health().loadError());
        assertEquals("release-1", query.health().releaseId());
        assertTrue(lastSql(query, "still-good").contains("work_leak_v1 t"));
        assertEquals(Status.DOWN, healthContributor().health().getStatus());

        publish(mapping(3, "work_leak_v3"), 3, "release-3", "PUBLISH");
        query.refresh();
        assertNull(query.health().loadError());
        assertEquals("release-3", query.health().releaseId());
        assertTrue(lastSql(query, "recovered").contains("work_leak_v3 t"));
        assertEquals(Status.UP, healthContributor().health().getStatus());
    }

    @Test
    void missingPointerKeepsLastGoodMappingAndHealthRecovers() throws Exception {
        String yamlV1 = mapping(1, "work_leak_v1");
        publish(yamlV1, 1, "release-1", "PUBLISH");
        query = newQuery();

        Files.delete(pointer());
        query.refresh();

        assertEquals(SwitchableWorkQuery.LOAD_ERROR, query.health().loadError());
        assertEquals("release-1", query.health().releaseId());
        assertTrue(lastSql(query, "still-good").contains("work_leak_v1 t"));
        assertEquals(Status.DOWN, healthContributor().health().getStatus());
        assertEquals(SwitchableWorkQuery.LOAD_ERROR, onlyConsumerHealth().path("loadError").asText());

        publish(mapping(2, "work_leak_v2"), 2, "release-2", "ROLLBACK");
        query.refresh();
        assertNull(query.health().loadError());
        assertEquals("release-2", query.health().releaseId());
        assertEquals(Status.UP, healthContributor().health().getStatus());
    }

    @Test
    void consumerHealthWriteFailureDoesNotStopMappingSwitch() throws Exception {
        publish(mapping(1, "work_leak_v1"), 1, "release-1", "PUBLISH");
        Files.writeString(temp.resolve(".consumers"), "not-a-directory", StandardCharsets.UTF_8);
        query = newQuery();

        assertTrue(lastSql(query, "first").contains("work_leak_v1 t"));
        publish(mapping(2, "work_leak_v2"), 2, "release-2", "PUBLISH");
        query.refresh();

        assertEquals("release-2", query.health().releaseId());
        assertNull(query.health().loadError());
        assertEquals("MAPPING_CONSUMER_HEALTH_WRITE_FAILED", query.health().consumerHealthError());
        assertTrue(lastSql(query, "second").contains("work_leak_v2 t"));
        assertEquals(Status.DOWN, healthContributor().health().getStatus());
        assertEquals("MAPPING_CONSUMER_HEALTH_WRITE_FAILED",
                healthContributor().health().getDetails().get("consumerHealthError"));
    }

    @Test
    void healthPathSymlinkCannotWriteOutsideMappingDirectory() throws Exception {
        publish(mapping(1, "work_leak_v1"), 1, "release-1", "PUBLISH");
        Path outside = Files.createDirectory(temp.resolve("outside-consumers"));
        try {
            Files.createSymbolicLink(temp.resolve(".consumers"), outside);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "当前平台不支持创建符号链接");
        }

        query = newQuery();

        assertEquals("MAPPING_CONSUMER_HEALTH_WRITE_FAILED", query.health().consumerHealthError());
        try (var files = Files.list(outside)) {
            assertTrue(files.findAny().isEmpty());
        }
    }

    @Test
    void missingPointerAtStartupFailsClosedWithoutDirectFallback() throws Exception {
        Files.writeString(temp.resolve(ID + ".yaml"), mapping(1, "work_leak_direct"),
                StandardCharsets.UTF_8);

        assertThrows(IllegalStateException.class, this::newQuery);
        JsonNode failed = onlyConsumerHealth();
        assertEquals(SwitchableWorkQuery.LOAD_ERROR, failed.path("loadError").asText());
        assertTrue(failed.path("instanceId").asText().matches("[0-9a-f-]{36}"));
        assertTrue(failed.path("heartbeatAt").asText().contains("T"));
        assertEquals("1970-01-01T00:00:00Z", failed.path("heartbeatAt").asText());
    }

    @Test
    void corruptPointerAtStartupFailsClosedWithoutDirectFallback() throws Exception {
        Files.writeString(temp.resolve(ID + ".yaml"), mapping(1, "work_leak_direct"),
                StandardCharsets.UTF_8);
        Files.createDirectories(pointer().getParent());
        Files.writeString(pointer(), "not-json", StandardCharsets.UTF_8);

        assertThrows(IllegalStateException.class, this::newQuery);
        assertEquals(SwitchableWorkQuery.LOAD_ERROR, onlyConsumerHealth().path("loadError").asText());
    }

    @Test
    void classpathMappingStaysStaticWhenMappingDirConfigured() throws Exception {
        query = new SwitchableWorkQuery(legacy, jdbcTemplate, "connector",
                "mappings/demo-work-order.yaml", temp.toString());

        assertNull(query.health().releaseId());
        query.refresh();
        assertNull(query.health().releaseId());
        assertTrue(Files.notExists(temp.resolve(".consumers")));
    }

    @Test
    void closeRemovesOnlyOwnConsumerHealthFile() throws Exception {
        publish(mapping(1, "work_leak_v1"), 1, "release-1", "PUBLISH");
        Path other = temp.resolve(".consumers").resolve("dispatch-service-other.json");
        Files.createDirectories(other.getParent());
        Files.writeString(other, "{}", StandardCharsets.UTF_8);
        query = newQuery();
        Path own = onlyConsumerHealthPath();

        query.close();
        query = null;

        assertFalse(Files.exists(own));
        assertTrue(Files.exists(other));
    }

    private SwitchableWorkQuery newQuery() {
        return new SwitchableWorkQuery(legacy, jdbcTemplate, "connector",
                "file:" + temp.resolve(ID + ".yaml"), temp.toString());
    }

    private MappingReleaseHealthContributor healthContributor() {
        return new MappingReleaseHealthContributor(query);
    }

    private String lastSql(SwitchableWorkQuery query, String id) throws Exception {
        when(resultSet.next()).thenReturn(false);
        assertNull(query.detail(WorkDomain.LEAK, id));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(connection, org.mockito.Mockito.atLeastOnce())
                .prepareStatement(sql.capture());
        return sql.getValue();
    }

    private JsonNode onlyConsumerHealth() throws IOException {
        return JSON.readTree(Files.readString(onlyConsumerHealthPath(), StandardCharsets.UTF_8));
    }

    private Path onlyConsumerHealthPath() {
        try (var files = Files.list(temp.resolve(".consumers"))) {
            List<Path> healthFiles = files
                    .filter(p -> p.getFileName().toString().startsWith("dispatch-service-"))
                    .filter(p -> !p.getFileName().toString().equals("dispatch-service-other.json"))
                    .toList();
            assertEquals(1, healthFiles.size());
            return healthFiles.get(0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void publish(String yaml, int version, String releaseId, String action) throws Exception {
        Files.writeString(temp.resolve(ID + ".yaml"), yaml, StandardCharsets.UTF_8);
        Files.createDirectories(pointer().getParent());
        Files.writeString(pointer().getParent().resolve(releaseId + ".yaml"), yaml, StandardCharsets.UTF_8);
        Files.writeString(pointer(), """
                {
                  "mappingId": "%s",
                  "version": %d,
                  "sha256": "%s",
                  "releaseId": "%s",
                  "action": "%s",
                  "publishedAt": "2026-11-26T00:00:00Z",
                  "publishedBy": "tester",
                  "expectedActiveVersion": 0,
                  "state": "COMMITTED"
                }
                """.formatted(ID, version, sha256(yaml), releaseId, action), StandardCharsets.UTF_8);
    }

    private Path pointer() {
        return temp.resolve(".releases").resolve(ID).resolve("active.json");
    }

    private static String mapping(int version, String leakTable) {
        return """
                schemaVersion: "1.0"
                kind: mapping
                id: demo-work-order
                version: %d
                source:
                  datasource: demo
                  table: "${table}"
                domains:
                  demo_leak: { table: %s, pk: Demo_Leak_ID }
                  demo_equip: { table: demo_equip, pk: Demo_Equip_ID }
                  demo_repair: { table: demo_repair, pk: Demo_Repair_ID }
                  demo_water: { table: demo_water, pk: Demo_Water_ID }
                  demo_locate: { table: demo_locate, pk: Demo_Loc_ID }
                  demo_supply: { table: demo_supply, pk: Demo_Supply_ID }
                projection:
                  - { column: "t.*" }
                orderBy:
                  default: "${pk} desc"
                pagination:
                  sql: "limit ? offset ?"
                  bind: [limit, offset]
                count:
                  sql: "select count(*) from ${table} where 1=1"
                detail:
                  where: "${pk} = ?"
                  bind: [id]
                """.formatted(version, leakTable);
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
