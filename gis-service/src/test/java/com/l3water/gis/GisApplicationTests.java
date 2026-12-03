package com.l3water.gis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.l3water.security.authz.WriteAuthorizer;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=gis-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class GisApplicationTests {

    private static final String SECRET = "gis-test-secret-0123456789abcdef";

    @MockBean
    private WriteAuthorizer writeAuthorizer;

    @BeforeEach
    void allowWritesInTest() {
        WriteAuthorizer.Decision allow = Mockito.mock(WriteAuthorizer.Decision.class);
        Mockito.when(allow.allowed()).thenReturn(true);
        Mockito.when(writeAuthorizer.check(Mockito.anyString(), Mockito.anyString(),
                Mockito.any())).thenReturn(allow);
    }

    @Autowired
    private TestRestTemplate rest;

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-gis\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
                        + ",\"exp\":" + (Instant.now().getEpochSecond() + 600)
                        + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}")
                        .getBytes(StandardCharsets.UTF_8));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal((header + "." + payload).getBytes(StandardCharsets.US_ASCII)));
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ResponseEntity<String> get(String path) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(h), String.class);
    }

    @Test
    void unauthenticatedIs401() {
        assertEquals(401, rest.getForEntity("/gis/pipeLines", String.class).getStatusCode().value());
    }

    @Test
    void routesExpose8() {
        String b = get("/gis/_routes").getBody();
        assertNotNull(b);

        assertTrue(b.contains("\"businessCount\":10"), b);
        assertTrue(b.contains("/gis/valves/{objectid}/state"), b);
        assertTrue(b.contains("/gis/query/byRoad"), b);
        assertTrue(b.contains("/gis/query/byAttribute"), b);
        assertTrue(b.contains("/gis/stats/pipes"), b);
        assertTrue(b.contains("/gis/stats/facets"), b);
        assertTrue(b.contains("/gis/analysis/plans"), b);
        assertTrue(b.contains("/gis/analysis/plans/{name}"), b);
        assertTrue(b.contains("sde"), b);
        assertTrue(b.contains("gis_valve_plan"), b);
    }

    private ResponseEntity<String> postJson(String path, String json) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        h.set("Content-Type", "application/json");
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(json, h), String.class);
    }

    @Test
    void pipeLinesIsBareFeatureCollection() {
        ResponseEntity<String> r = get("/gis/pipeLines");
        String b = r.getBody();
        assertEquals(200, r.getStatusCode().value());
        assertNotNull(b);
        assertTrue(b.startsWith("{\"type\":\"FeatureCollection\",\"features\":["), b);

        assertTrue(!b.contains("\"code\"") && !b.contains("\"result\"") && !b.contains("\"data\""), b);

        assertTrue(b.contains("\"OBJECTID\":1"), b);
        assertTrue(!b.contains("\"OBJECTID\":2"), "坏几何应被跳过：" + b);
        assertEquals("1", r.getHeaders().getFirst("X-L3-Features"));
    }

    @Test
    void pipePointsCarriesLegacyPropertyKeys() {
        String b = get("/gis/pipePoints").getBody();
        assertNotNull(b);
        for (String k : new String[]{"OBJECTID", "SCODE", "FEATURE", "PNO", "MATERIAL", "SPEC",
                "DEEP", "ROAD", "ONOFF", "STAURS", "EXP_NO"}) {
            assertTrue(b.contains("\"" + k + "\""), "缺 key " + k + ": " + b);
        }

        assertTrue(b.contains("\"geometry\":{\"type\":\"Point\",\"coordinates\""), b);
    }

    @Test
    void lineStatusIsRealValueNotOmitted() {
        String b = get("/gis/pipeLines").getBody();
        assertNotNull(b);

        assertTrue(b.contains("\"STATUS\":\"Open\""), b);
    }

    @Test
    void fullLoadIsCachedThenHit() {

        ResponseEntity<String> first = get("/gis/pipePoints");
        ResponseEntity<String> second = get("/gis/pipePoints");
        assertTrue("hit".equals(first.getHeaders().getFirst("X-L3-Cache"))
                || "miss".equals(first.getHeaders().getFirst("X-L3-Cache")),
                String.valueOf(first.getHeaders().getFirst("X-L3-Cache")));
        assertEquals("hit", second.getHeaders().getFirst("X-L3-Cache"));
        assertEquals(first.getBody(), second.getBody());
    }

    @Test
    void bboxBypassesCacheAndAllFourRequired() {
        ResponseEntity<String> withBox = get("/gis/pipePoints?minX=116&minY=39&maxX=117&maxY=40");
        assertEquals("bypass", withBox.getHeaders().getFirst("X-L3-Cache"));

        ResponseEntity<String> partial = get("/gis/pipePoints?minX=116&minY=39&maxX=117");
        assertEquals("hit", partial.getHeaders().getFirst("X-L3-Cache"));

        ResponseEntity<String> bad = get("/gis/pipePoints?minX=abc&minY=39&maxX=117&maxY=40");
        assertEquals("hit", bad.getHeaders().getFirst("X-L3-Cache"));
    }

    @Test
    void postIs405() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        ResponseEntity<String> r = rest.exchange("/gis/pipeLines", HttpMethod.POST,
                new HttpEntity<>(h), String.class);
        assertEquals(405, r.getStatusCode().value());
    }

    @Test
    void dotAndMvcAliasesResolve() {
        assertEquals(get("/gis/pipePoints").getBody(), get("/gis/pipePoints.mvc").getBody());
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private JsonNode byRoad(String road) throws Exception {
        ResponseEntity<String> r = get("/gis/query/byRoad?road=" + road);
        assertEquals(200, r.getStatusCode().value());
        assertNotNull(r.getBody());
        return JSON.readTree(r.getBody());
    }

    @Test
    void byRoadReturnsBothLayersAndSummary() throws Exception {
        JsonNode body = byRoad("学院");
        assertEquals(0, body.path("code").asInt(), body.toString());
        JsonNode data = body.path("data");
        assertEquals("学院", data.path("road").asText());

        assertEquals("address", data.path("extentSource").asText());
        assertEquals(116.1779, data.path("extent").path("minX").asDouble(), 1e-6);
        assertEquals(39.9331, data.path("extent").path("maxY").asDouble(), 1e-6);
        assertEquals("FeatureCollection", data.path("lines").path("type").asText());
        assertEquals("FeatureCollection", data.path("points").path("type").asText());

        assertEquals(1, data.path("lines").path("features").size());
        assertTrue(!data.path("lines").toString().contains("\"OBJECTID\":2"));
        assertEquals(2, data.path("points").path("features").size());

        JsonNode summary = data.path("summary");
        assertEquals(1, summary.path("lineCount").asInt());
        assertEquals(2, summary.path("pointCount").asInt());
        assertEquals(1, summary.path("valveCount").asInt());
        assertEquals(120.5, summary.path("totalLength").asDouble(), 0.001);
        assertEquals(1, summary.path("roadCount").asInt());
        assertEquals("学院路", data.path("roadGroups").path(0).path("road").asText());
        assertEquals(120.5, data.path("roadGroups").path(0).path("length").asDouble(), 0.001);
    }

    @Test
    void byRoadNoMatchIsEmptyResultNotError() throws Exception {
        JsonNode body = byRoad("不存在的路名");
        assertEquals(0, body.path("code").asInt());
        assertEquals(0, body.path("data").path("lines").path("features").size());
        assertEquals(0, body.path("data").path("points").path("features").size());
        assertEquals(0, body.path("data").path("summary").path("totalLength").asDouble(), 0.001);
        assertEquals(0, body.path("data").path("roadGroups").size());
    }

    @Test
    void byRoadRejectsBlankKeyword() throws Exception {

        JsonNode empty = byRoad("   ");
        assertEquals(1, empty.path("code").asInt());
        assertTrue(empty.path("msg").asText().contains("道路名不能为空"));
        assertNotNull(get("/gis/query/byRoad").getBody());
    }

    @Test
    void byRoadValidatesAndEchoesBufferKm() throws Exception {

        for (String bad : new String[] {"abc", "-1", "6", "NaN"}) {
            JsonNode body = JSON.readTree(
                    get("/gis/query/byRoad?road=学院&bufferKm=" + bad).getBody());
            assertEquals(1, body.path("code").asInt(),
                    "bufferKm=" + bad + " 应被拒绝：" + body);
        }
        JsonNode ok = JSON.readTree(
                get("/gis/query/byRoad?road=学院&bufferKm=0.5").getBody());
        assertEquals(0, ok.path("code").asInt(), ok.toString());
        assertEquals(0.5, ok.path("data").path("bufferKm").asDouble(), 1e-9);

        assertEquals("address", ok.path("data").path("extentSource").asText());
        assertEquals(false, ok.path("data").path("bufferApplied").asBoolean());

        assertEquals(0.025,
                byRoad("学院").path("data").path("bufferKm").asDouble(), 1e-9);
    }

    @Test
    void byRoadRequiresBearer() {
        assertEquals(401,
                rest.getForEntity("/gis/query/byRoad?road=x", String.class)
                        .getStatusCode().value());
    }

    @Test
    void byRoadIsGetOnly() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        ResponseEntity<String> r = rest.exchange("/gis/query/byRoad?road=x", HttpMethod.POST,
                new HttpEntity<>(h), String.class);
        assertEquals(405, r.getStatusCode().value());
    }

    @Test
    void byAttributeFiltersByMaterialAndKeepsLayerPropertyKeys() throws Exception {
        JsonNode body = JSON.readTree(postJson("/gis/query/byAttribute",
                "{\"material\":\"PE\"}").getBody());
        assertEquals(0, body.path("code").asInt(), body.toString());
        JsonNode data = body.path("data");
        assertEquals(1, data.path("summary").path("lineCount").asInt());
        assertEquals(1, data.path("summary").path("pointCount").asInt());
        assertEquals(120.5, data.path("summary").path("totalLength").asDouble(), 1e-6);

        String lines = data.path("lines").toString();
        for (String key : new String[] {"OBJECTID", "MATERIAL", "D_S", "LLENGTH", "S_DEEP", "E_H"}) {
            assertTrue(lines.contains("\"" + key + "\""), "缺 key " + key + ": " + lines);
        }
        assertEquals("PE", data.path("applied").path("material").asText());
    }

    @Test
    void byAttributeRejectsEmptyCondition() throws Exception {
        JsonNode body = JSON.readTree(postJson("/gis/query/byAttribute", "{}").getBody());
        assertEquals(1, body.path("code").asInt(), body.toString());
        assertTrue(body.path("msg").asText().contains("至少选择一个条件"), body.toString());
    }

    @Test
    void byAttributeRejectsNaNishBbox() throws Exception {
        JsonNode body = JSON.readTree(postJson("/gis/query/byAttribute",
                "{\"material\":\"PE\",\"bbox\":[116.1,39.9,null,39.95]}").getBody());
        assertEquals(1, body.path("code").asInt(), body.toString());
    }

    @Test
    void statsPipesAggregatesBothLayers() throws Exception {
        JsonNode body = JSON.readTree(postJson("/gis/stats/pipes", "{}").getBody());
        assertEquals(0, body.path("code").asInt(), body.toString());
        JsonNode data = body.path("data");
        assertEquals("all", data.path("scope").asText());
        assertEquals(2, data.path("totals").path("lineCount").asInt());
        assertEquals(208.5, data.path("totals").path("totalLength").asDouble(), 1e-6);
        assertEquals(1, data.path("totals").path("valveCount").asInt());
        assertEquals("PE", data.path("byMaterial").path(0).path("key").asText());

        assertEquals("150", data.path("byDiameter").path(0).path("key").asText());
    }

    @Test
    void statsPipesAcceptsPolygonScope() throws Exception {

        String json = "{\"rings\":[[[116.1785,39.9320],[116.1800,39.9320],[116.1800,39.9330],"
                + "[116.1785,39.9330],[116.1785,39.9320]]]}";
        JsonNode body = JSON.readTree(postJson("/gis/stats/pipes", json).getBody());
        assertEquals(0, body.path("code").asInt(), body.toString());
        JsonNode data = body.path("data");
        assertEquals("polygon", data.path("scope").asText());
        assertEquals(1, data.path("totals").path("lineCount").asInt());
        assertEquals(120.5, data.path("totals").path("totalLength").asDouble(), 1e-6);
    }

    @Test
    void statsPipesRejectsTwoPointPolygon() throws Exception {
        JsonNode body = JSON.readTree(postJson("/gis/stats/pipes",
                "{\"rings\":[[[116.177,39.930],[116.181,39.931]]]}").getBody());
        assertEquals(1, body.path("code").asInt(), body.toString());
    }

    @Test
    void facetsExposeDropdownValues() throws Exception {
        JsonNode body = JSON.readTree(get("/gis/stats/facets").getBody());
        assertEquals(0, body.path("code").asInt(), body.toString());
        JsonNode data = body.path("data");
        assertTrue(data.path("materials").toString().contains("PE"), data.toString());
        assertTrue(data.path("pointTypes").toString().contains("阀门"), data.toString());
        assertTrue(data.path("diameters").toString().contains("200"), data.toString());
        assertTrue(data.path("onoffs").isArray(), data.toString());
    }

    private static String planName(String tag) {
        return "预案-" + tag + "-" + System.nanoTime();
    }

    private static String planBody(String name) {
        return "{\"name\":\"" + name + "\",\"kind\":\"burst\",\"edgeId\":\"13599\","
                + "\"sourceNodeId\":\"JS15661\",\"features\":{\"edgeId\":\"13599\",\"isolatable\":true,"
                + "\"boundaryValves\":[{\"nodeId\":\"JS15661\",\"state\":\"open\",\"actionable\":true}],"
                + "\"stats\":{\"affectedEdges\":2,\"affectedLengthM\":43.2},"
                + "\"warnings\":[\"一次关阀不完整：两端并非都有可依赖的阀门。\"]}}";
    }

    private ResponseEntity<String> call(HttpMethod method, String path, String json) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        if (json != null) {
            h.set("Content-Type", "application/json");
        }
        return rest.exchange(path, method, new HttpEntity<>(json, h), String.class);
    }

    @Test
    void planSaveListReadDelete() throws Exception {
        String name = planName("往返");
        JsonNode saved = JSON.readTree(call(HttpMethod.POST, "/gis/analysis/plans", planBody(name)).getBody());
        assertEquals(0, saved.path("code").asInt(), saved.toString());
        assertEquals(name, saved.path("data").path("name").asText());

        assertTrue(saved.path("data").path("createdAt").asText().matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"),
                saved.toString());

        JsonNode listed = JSON.readTree(call(HttpMethod.GET, "/gis/analysis/plans", null).getBody());
        assertEquals(0, listed.path("code").asInt(), listed.toString());
        JsonNode row = null;
        for (JsonNode candidate : listed.path("data").path("plans")) {
            if (name.equals(candidate.path("name").asText())) {
                row = candidate;
            }
        }
        assertNotNull(row, "列表里没有刚存的预案：" + listed);
        assertEquals("burst", row.path("kind").asText());
        assertEquals("13599", row.path("edgeId").asText());
        assertEquals("JS15661", row.path("sourceNodeId").asText());

        assertEquals("tester", row.path("createdBy").asText());

        assertFalse(listed.path("data").path("plans").toString().contains("boundaryValves"), listed.toString());

        JsonNode read = JSON.readTree(call(HttpMethod.GET, "/gis/analysis/plans/" + name, null).getBody());
        assertEquals(0, read.path("code").asInt(), read.toString());
        JsonNode features = read.path("data").path("features");
        assertEquals(2, features.path("stats").path("affectedEdges").asInt());
        assertEquals(43.2, features.path("stats").path("affectedLengthM").asDouble(), 1e-6);
        assertEquals("JS15661", features.path("boundaryValves").path(0).path("nodeId").asText());
        assertTrue(features.path("warnings").path(0).asText().startsWith("一次关阀不完整"), features.toString());

        JsonNode deleted = JSON.readTree(call(HttpMethod.DELETE, "/gis/analysis/plans/" + name, null).getBody());
        assertEquals(0, deleted.path("code").asInt(), deleted.toString());
        assertEquals(1, deleted.path("data").path("deleted").asInt());

        JsonNode again = JSON.readTree(call(HttpMethod.DELETE, "/gis/analysis/plans/" + name, null).getBody());
        assertEquals(1, again.path("code").asInt(), again.toString());
        assertTrue(again.path("msg").asText().contains("预案不存在"), again.toString());
        assertEquals(1, JSON.readTree(call(HttpMethod.GET, "/gis/analysis/plans/" + name, null).getBody())
                .path("code").asInt());
    }

    @Test
    void planSaveRejectsDuplicateName() throws Exception {
        String name = planName("重名");
        assertEquals(0, JSON.readTree(call(HttpMethod.POST, "/gis/analysis/plans", planBody(name)).getBody())
                .path("code").asInt());
        JsonNode second = JSON.readTree(call(HttpMethod.POST, "/gis/analysis/plans", planBody(name)).getBody());

        assertEquals(1, second.path("code").asInt(), second.toString());
        assertTrue(second.path("msg").asText().contains("预案名称已存在"), second.toString());
        call(HttpMethod.DELETE, "/gis/analysis/plans/" + name, null);
    }

    @Test
    void planSaveIgnoresClientSuppliedTimeAndAuthor() throws Exception {
        String name = planName("伪时间");
        String body = planBody(name).replace("\"kind\":\"burst\"",
                "\"kind\":\"burst\",\"createdAt\":\"1999-01-01 00:00:00\",\"createdBy\":\"root\"");
        JsonNode saved = JSON.readTree(call(HttpMethod.POST, "/gis/analysis/plans", body).getBody());
        assertEquals(0, saved.path("code").asInt(), saved.toString());
        assertFalse(saved.path("data").path("createdAt").asText().startsWith("1999"), saved.toString());
        JsonNode read = JSON.readTree(call(HttpMethod.GET, "/gis/analysis/plans/" + name, null).getBody());

        assertEquals("tester", read.path("data").path("createdBy").asText(), read.toString());
        call(HttpMethod.DELETE, "/gis/analysis/plans/" + name, null);
    }

    @Test
    void planSaveValidatesInputBeforeTouchingStore() throws Exception {

        String slash = planName("斜杠");
        for (String[] bad : new String[][] {
                {"{\"name\":\"   \",\"kind\":\"burst\",\"features\":{}}", "预案名称不能为空"},
                {"{\"name\":\"" + slash + "/a\",\"kind\":\"burst\",\"features\":{}}", "预案名称不能包含 /"},
                {"{\"name\":\"名称超长-" + "长".repeat(60) + "\",\"kind\":\"burst\",\"features\":{}}", "预案名称过长"},
                {"{\"name\":\"x\",\"kind\":\"guanbi\",\"features\":{}}", "预案类型不对"},
                {"{\"name\":\"x\",\"kind\":\"burst\"}", "features 必须是 JSON 对象"},
                {"{\"name\":\"x\",\"kind\":\"burst\",\"features\":[1,2]}", "features 必须是 JSON 对象"},
                {"{\"name\":\"x\",\"kind\":\"burst\",\"features\":{},\"edgeId\":\"" + "1".repeat(33) + "\"}",
                        "爆管管段编号过长"},
        }) {
            JsonNode body = JSON.readTree(call(HttpMethod.POST, "/gis/analysis/plans", bad[0]).getBody());
            assertEquals(1, body.path("code").asInt(), bad[1] + " 应被拒绝：" + body);
            assertTrue(body.path("msg").asText().contains(bad[1]), body.path("msg").asText());
        }
    }

    @Test
    void planEndpointsRequireBearer() throws Exception {
        assertEquals(401, rest.getForEntity("/gis/analysis/plans", String.class).getStatusCode().value());
        assertEquals(401, rest.getForEntity("/gis/analysis/plans/any", String.class).getStatusCode().value());

        java.net.http.HttpRequest post = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(rest.getRootUri() + "/gis/analysis/plans"))
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{\"name\":\"x\"}"))
                .build();
        assertEquals(401, java.net.http.HttpClient.newHttpClient()
                .send(post, java.net.http.HttpResponse.BodyHandlers.ofString())
                .statusCode());

        java.net.http.HttpRequest delete = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(rest.getRootUri() + "/gis/analysis/plans/any"))
                .DELETE()
                .build();
        assertEquals(401, java.net.http.HttpClient.newHttpClient()
                .send(delete, java.net.http.HttpResponse.BodyHandlers.ofString())
                .statusCode());
    }

    @Test
    void planListIsGetOnly() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        ResponseEntity<String> r = rest.exchange("/gis/analysis/plans/{name}", HttpMethod.PUT,
                new HttpEntity<>(h), String.class, "不存在");
        assertEquals(405, r.getStatusCode().value());
    }
}
