package com.l3water.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.l3water.security.authz.WriteAuthorizer;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=file-test-secret-0123456789abcdef",
                "l3.file.upload.dir=target/fileUpload-test"})
@ActiveProfiles("test")
class AttachmentControllerTests {

    private static final String SECRET = "file-test-secret-0123456789abcdef";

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
        return token("GIS分析");
    }

    private String token(String permissions) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-att\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
                        + ",\"exp\":" + (Instant.now().getEpochSecond() + 600)
                        + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\",\"perms\":\""
                        + permissions + "\"}")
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

    private HttpHeaders auth() {
        return auth("GIS分析");
    }

    private HttpHeaders auth(String permissions) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token(permissions));
        return h;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> envelope(String body) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readValue(body, Map.class);
    }

    private HttpEntity<MultiValueMap<String, Object>> multipart(String fileField, String filename, byte[] content,
            Map<String, String> fields) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add(fileField, new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        fields.forEach(body::add);
        HttpHeaders h = auth();
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        return new HttpEntity<>(body, h);
    }

    @Test
    void unauthenticatedIs401() {
        assertEquals(401, rest.getForEntity(
                "/attachment/selectByObjectidAndLayerName?objectid=1&layerName=x", String.class)
                .getStatusCode().value());
    }

    @Test
    void baiduUploadMultiFeatureThenSelect() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        ResponseEntity<String> up = rest.exchange("/attachment/baiduUpload", HttpMethod.POST,
                multipart("file", "照片.png", png, Map.of("FID", "9001,9002", "layerName", "JSPOINT")),
                String.class);
        Map<String, Object> env = envelope(up.getBody());
        assertEquals(0, env.get("code"), up.getBody());

        ResponseEntity<String> sel = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=9001&layerName=JSPOINT",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        env = envelope(sel.getBody());
        assertEquals(0, env.get("code"), sel.getBody());
        List<Map<String, Object>> data = (List<Map<String, Object>>) env.get("data");
        assertEquals(1, data.size());
        Map<String, Object> row = data.get(0);

        for (String k : new String[]{"id", "objectid", "layerName", "fname", "types",
                "stortPath", "extension", "uploaddate"}) {
            assertTrue(row.containsKey(k), "缺 key " + k + ": " + row);
        }
        assertEquals("照片.png", row.get("fname"));
        assertEquals("png", row.get("extension"));
        assertTrue(row.containsKey("types") && row.get("types") == null, "types 应为 null 键: " + row);
        assertTrue(row.get("uploaddate") instanceof Number, "uploaddate 应是毫秒时间戳数字: " + row);
        String stortPath = (String) row.get("stortPath");
        assertTrue(stortPath.startsWith("/fileUpload/") && stortPath.endsWith(".png"), stortPath);

        ResponseEntity<String> sel2 = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=9002&layerName=JSPOINT",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        assertEquals(1, ((List<?>) envelope(sel2.getBody()).get("data")).size());
    }

    @Test
    void uploadWritesBatchNumIntoLayerNameAndSkipsExtension() throws Exception {
        ResponseEntity<String> up = rest.exchange("/attachment/upload", HttpMethod.POST,
                multipart("excelFile", "台账.xls", "xls-data".getBytes(),
                        Map.of("FID", "31", "batchNum", "L3WORK-BATCH")),
                String.class);
        assertEquals(0, envelope(up.getBody()).get("code"), up.getBody());

        ResponseEntity<String> sel = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=31&layerName=L3WORK-BATCH",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        Map<String, Object> env = envelope(sel.getBody());
        List<Map<String, Object>> data = (List<Map<String, Object>>) env.get("data");
        assertEquals(1, data.size());
        Map<String, Object> row = data.get(0);
        assertEquals("台账.xls", row.get("fname"));

        assertNull(row.get("extension"), "extension 应为空（老代码漏写，照抄）");
        assertNull(row.get("uploaddate"), "uploaddate 应为空（老代码漏写，照抄）");
    }

    @Test
    void missingFidIsBusinessFailNot500() throws Exception {
        ResponseEntity<String> up = rest.exchange("/attachment/baiduUpload", HttpMethod.POST,
                multipart("file", "a.png", new byte[]{1}, Map.of("layerName", "JSPOINT")),
                String.class);
        assertEquals(200, up.getStatusCode().value());
        assertEquals(1, envelope(up.getBody()).get("code"), up.getBody());
        assertTrue(!up.getBody().contains("result"), "不能混 dispatch 信封: " + up.getBody());
    }

    @Test
    void deleteRemovesRowAndPhysicalFile() throws Exception {

        byte[] content = "dat-file-body".getBytes(StandardCharsets.UTF_8);
        ResponseEntity<String> up = rest.exchange("/attachment/baiduUpload", HttpMethod.POST,
                multipart("file", "probe.dat", content, Map.of("FID", "777001", "layerName", "L3ATT-DEL")),
                String.class);
        assertEquals(0, envelope(up.getBody()).get("code"));

        ResponseEntity<String> sel = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=777001&layerName=L3ATT-DEL",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        Map<String, Object> row = ((List<Map<String, Object>>) envelope(sel.getBody()).get("data")).get(0);
        String stortPath = (String) row.get("stortPath");

        ResponseEntity<byte[]> dl = rest.exchange("/attachment/download?path=" + stortPath,
                HttpMethod.GET, new HttpEntity<>(auth()), byte[].class);
        assertEquals(200, dl.getStatusCode().value());
        org.junit.jupiter.api.Assertions.assertArrayEquals(content, dl.getBody());

        ResponseEntity<String> del = rest.exchange(
                "/attachment/deleteByPrimaryKey?id=" + row.get("id") + "&fileGUIDName=" + stortPath,
                HttpMethod.POST, new HttpEntity<>(auth()), String.class);
        assertEquals(0, envelope(del.getBody()).get("code"), del.getBody());
        ResponseEntity<String> sel2 = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=777001&layerName=L3ATT-DEL",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        assertEquals(0, ((List<?>) envelope(sel2.getBody()).get("data")).size());
        assertEquals(404, rest.exchange("/attachment/download?path=" + stortPath,
                HttpMethod.GET, new HttpEntity<>(auth()), byte[].class).getStatusCode().value());
    }

    @Test
    void deleteCannotUseAnotherRowsPath() throws Exception {
        uploadForDelete("cross-a.txt", 778001, "cross-a");
        uploadForDelete("cross-b.txt", 778002, "cross-b");
        Map<String, Object> a = selectForDelete(778001, "cross-a").get(0);
        Map<String, Object> b = selectForDelete(778002, "cross-b").get(0);
        String aPath = (String) a.get("stortPath");
        String bPath = (String) b.get("stortPath");

        ResponseEntity<String> del = rest.exchange(
                "/attachment/deleteByPrimaryKey?id=" + a.get("id") + "&fileGUIDName=" + bPath,
                HttpMethod.POST, new HttpEntity<>(auth()), String.class);
        assertEquals(0, envelope(del.getBody()).get("code"), del.getBody());
        assertTrue(selectForDelete(778001, "cross-a").isEmpty(), "A 行应按 id 删除");
        assertTrue(!selectForDelete(778002, "cross-b").isEmpty(), "B 行不能受影响");
        assertTrue(Files.notExists(storedPath(aPath)), "只删除 A 自己的文件");
        assertTrue(Files.exists(storedPath(bPath)), "B 的文件必须保留");
        rest.exchange("/attachment/deleteByPrimaryKey?id=" + b.get("id"),
                HttpMethod.POST, new HttpEntity<>(auth()), String.class);
    }

    @Test
    void clientPathTraversalIsIgnored() throws Exception {
        Path outside = Files.createTempFile("l3-att-outside", ".txt");
        try {
            uploadForDelete("safe.txt", 778003, "safe-delete");
            Map<String, Object> row = selectForDelete(778003, "safe-delete").get(0);
            String evil = "/fileUpload/../../" + outside.getFileName();
            ResponseEntity<String> del = rest.exchange(
                    "/attachment/deleteByPrimaryKey?id=" + row.get("id") + "&fileGUIDName=" + evil,
                    HttpMethod.POST, new HttpEntity<>(auth()), String.class);
            assertEquals(0, envelope(del.getBody()).get("code"), del.getBody());
            assertTrue(Files.exists(outside), "目录外的文件绝不能被删掉");
            assertTrue(selectForDelete(778003, "safe-delete").isEmpty());
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    private void uploadForDelete(String filename, int objectid, String layer) throws Exception {
        ResponseEntity<String> up = rest.exchange("/attachment/baiduUpload", HttpMethod.POST,
                multipart("file", filename, ("body-" + objectid).getBytes(StandardCharsets.UTF_8),
                        Map.of("FID", String.valueOf(objectid), "layerName", layer)), String.class);
        assertEquals(0, envelope(up.getBody()).get("code"), up.getBody());
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> selectForDelete(int objectid, String layer) throws Exception {
        ResponseEntity<String> sel = rest.exchange(
                "/attachment/selectByObjectidAndLayerName?objectid=" + objectid + "&layerName=" + layer,
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        return (List<Map<String, Object>>) envelope(sel.getBody()).get("data");
    }

    private Path storedPath(String relativePath) {
        return Path.of("target/fileUpload-test").resolve(relativePath.substring("/fileUpload/".length()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void mobileUploadStoresBytesWithoutFid() throws Exception {
        String batch = "R20261119093000";
        HttpEntity<MultiValueMap<String, Object>> entity = multipart(
                "file", "现场照片.jpg", "fake-jpeg".getBytes(StandardCharsets.UTF_8),
                Map.of("batchNum", batch));

        ResponseEntity<String> resp = rest.exchange(
                "/attachment/mobileUpload", HttpMethod.POST, entity, String.class);
        assertEquals(200, resp.getStatusCode().value(), resp.getBody());
        Map<String, Object> body = envelope(resp.getBody());
        assertEquals(0, body.get("code"), resp.getBody());

        Map<String, Object> data = (Map<String, Object>) body.get("data");
        assertEquals(batch, data.get("batchNum"));
        String fileName = String.valueOf(data.get("fileName"));
        assertTrue(fileName.endsWith(".jpg"), fileName);
        String path = String.valueOf(data.get("path"));
        assertTrue(path.startsWith("/fileUpload/"), path);
        assertTrue(path.contains("/" + batch + "/"), path);

        Path stored = Path.of("target/fileUpload-test")
                .resolve(path.substring("/fileUpload/".length()));
        assertTrue(Files.exists(stored), "文件应真实落盘：" + stored);
        Files.deleteIfExists(stored);

        MultiValueMap<String, Object> empty = new LinkedMultiValueMap<>();
        empty.add("batchNum", batch);
        HttpHeaders h = auth();
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        ResponseEntity<String> bad = rest.exchange("/attachment/mobileUpload", HttpMethod.POST,
                new HttpEntity<>(empty, h), String.class);
        assertEquals(1, envelope(bad.getBody()).get("code"), bad.getBody());
    }

    @Test
    void downloadRequiresPermissionForRegisteredAttachment() throws Exception {
        uploadForDelete("private.png", 778010, "private-download");
        Map<String, Object> row = selectForDelete(778010, "private-download").get(0);
        String path = (String) row.get("stortPath");

        ResponseEntity<byte[]> denied = rest.exchange("/attachment/download?path=" + path,
                HttpMethod.GET, new HttpEntity<>(auth("")), byte[].class);
        assertEquals(403, denied.getStatusCode().value());

        rest.exchange("/attachment/deleteByPrimaryKey?id=" + row.get("id"),
                HttpMethod.POST, new HttpEntity<>(auth()), String.class);
    }

    @Test
    void downloadRejectsUnregisteredPhysicalFile() throws Exception {
        Path dir = Path.of("target/fileUpload-test/unregistered");
        Files.createDirectories(dir);
        Path file = dir.resolve("secret.txt");
        Files.writeString(file, "must-not-be-served");
        try {
            ResponseEntity<byte[]> response = rest.exchange(
                    "/attachment/download?path=/fileUpload/unregistered/secret.txt",
                    HttpMethod.GET, new HttpEntity<>(auth()), byte[].class);
            assertEquals(404, response.getStatusCode().value());
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    void postOnlyForWrites() {
        ResponseEntity<String> g = rest.exchange("/attachment/baiduUpload", HttpMethod.GET,
                new HttpEntity<>(auth()), String.class);
        assertEquals(405, g.getStatusCode().value());
    }

    @Test
    @SuppressWarnings("unchecked")
    void existsTellsMissingFileFromExistingOne() throws Exception {
        Path dir = Path.of("target/fileUpload-test/2026/11/22/LEGACYNULL");
        Files.createDirectories(dir);
        Files.write(dir.resolve("a.jpg"), new byte[]{1, 2, 3});

        String ok = "/fileUpload/2026/11/22/LEGACYNULL/a.jpg";
        String gone = "/fileUpload/2026/11/22/LEGACYNULL/b.jpg";
        String evil = "/fileUpload/../../outside.txt";

        String query = java.net.URLEncoder.encode(ok + "|" + gone + "|" + evil,
                StandardCharsets.UTF_8);
        java.net.URI uri = java.net.URI.create(
                rest.getRootUri() + "/attachment/exists?paths=" + query);
        ResponseEntity<String> resp = rest.exchange(uri, HttpMethod.GET,
                new HttpEntity<>(auth()), String.class);

        assertEquals(200, resp.getStatusCode().value(), resp.getBody());
        Map<String, Object> body = envelope(resp.getBody());
        assertEquals(0, body.get("code"), resp.getBody());
        Map<String, Object> data = (Map<String, Object>) body.get("data");
        assertEquals(Boolean.TRUE, data.get(ok), "真实存在的文件应回 true");
        assertEquals(Boolean.FALSE, data.get(gone), "只有行、没有文件必须回 false");
        assertEquals(Boolean.FALSE, data.get(evil), "路径越界按不可预览处理");

        ResponseEntity<String> empty = rest.exchange("/attachment/exists", HttpMethod.GET,
                new HttpEntity<>(auth()), String.class);
        assertEquals(0, envelope(empty.getBody()).get("code"), empty.getBody());
        assertTrue(((Map<String, Object>) envelope(empty.getBody()).get("data")).isEmpty());

        Files.deleteIfExists(dir.resolve("a.jpg"));
        Files.deleteIfExists(dir);
    }

    private static void assertNull(Object o, String msg) {
        org.junit.jupiter.api.Assertions.assertNull(o, msg);
    }
}
