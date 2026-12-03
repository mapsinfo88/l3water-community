package com.l3water.mobile.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import com.l3water.mobile.config.MobileRoutesProperties;
import com.l3water.mobile.user.UserProfile;
import com.l3water.mobile.user.UserProfilePort;

class ReportControllerTest {

    private MobileRoutesProperties props() {
        MobileRoutesProperties p = new MobileRoutesProperties();
        p.setUpstream(Map.of("dispatch", "http://localhost:8187/vdms/"));
        return p;
    }

    private static Map<String, Object> body(Map<String, Object> resp) {
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resp.get("data");
        return data;
    }

    @Test
    void 测漏上报转发到dispatch并映射来源2与紧急程度() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("sourceId=2")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("fileNames=a.jpg")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("userId=u1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("eventReason=")))
                .andRespond(withSuccess("{\"result\":\"success\",\"message\":\"事件上报成功\"}",
                        MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), noProfile());
        Map<String, Object> resp = controller.submit("u1", null,
                new ReportController.ReportRequest("leak", "DN200 漏水", "金顶山路 12 号",
                        116.1, 39.9, "R20261119093000", "a.jpg"));

        assertEquals(0, resp.get("code"), resp.toString());
        Map<String, Object> data = body(resp);
        assertEquals("leak", data.get("reportType"));
        assertEquals(false, data.get("duplicate"));
        server.verify();
    }

    @Test
    void 视频随事件信息与坐标一次转发到dispatch() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("videoFileNames=V1795360325762.mp4")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("fileNames=a.jpg")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("eventAddrX=116.1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("eventAddrY=39.9")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("sourceId=4")))
                .andRespond(withSuccess("{\"result\":\"success\"}", MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), noProfile());
        Map<String, Object> resp = controller.submit("u1", null,
                new ReportController.ReportRequest("inspect", "违规取水", "金顶山路",
                        116.1, 39.9, "R20261122233000", "a.jpg", "V1795360325762.mp4"));

        assertEquals(0, resp.get("code"), resp.toString());
        server.verify();
    }

    @Test
    void 只拍视频也能上报且缺两者仍被拦截() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("videoFileNames=V1.mp4")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("fileNames="))))
                .andRespond(withSuccess("{\"result\":\"success\"}", MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), noProfile());
        Map<String, Object> videoOnly = controller.submit("u1", null,
                new ReportController.ReportRequest("inspect", "只有视频", null, null, null,
                        "R20261122233001", null, "V1.mp4"));
        assertEquals(0, videoOnly.get("code"), videoOnly.toString());

        Map<String, Object> empty = controller.submit("u1", null,
                new ReportController.ReportRequest("inspect", "什么都没有", null, null, null,
                        "R20261122233002", " ", " "));
        assertEquals(1, empty.get("code"));
        assertTrue(String.valueOf(empty.get("msg")).contains("照片"), empty.toString());
        server.verify();
    }

    @Test
    void 同一批次重复提交不再次转发() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andRespond(withSuccess("{\"result\":\"success\"}", MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), noProfile());
        ReportController.ReportRequest req = new ReportController.ReportRequest(
                "maintain", "井盖破损", null, null, null, "R20261119093001", "b.jpg");

        assertEquals(0, controller.submit("u1", null, req).get("code"));
        Map<String, Object> second = controller.submit("u1", null, req);

        assertEquals(0, second.get("code"));
        assertEquals(true, body(second).get("duplicate"));
        server.verify();
    }

    @Test
    void 非法类型与缺照片在本地就被拦截() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        ReportController controller = new ReportController(rest, props(), noProfile());

        Map<String, Object> badType = controller.submit("u1", null,
                new ReportController.ReportRequest("unknown", "x", null, null, null,
                        "R20261119093002", "a.jpg"));
        assertEquals(1, badType.get("code"));
        assertTrue(String.valueOf(badType.get("msg")).contains("reportType"));

        Map<String, Object> noPhoto = controller.submit("u1", null,
                new ReportController.ReportRequest("inspect", "x", null, null, null,
                        "R20261119093003", " "));
        assertEquals(1, noPhoto.get("code"));
        assertTrue(String.valueOf(noPhoto.get("msg")).contains("照片"));

        server.verify();
    }

    @Test
    void 未登录直接拒绝() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        ReportController controller = new ReportController(rest, props(), noProfile());

        Map<String, Object> resp = controller.submit(null, null,
                new ReportController.ReportRequest("leak", "x", null, null, null,
                        "R20261119093004", "a.jpg"));

        assertEquals(1, resp.get("code"));
        assertNotNull(resp.get("msg"));
        server.verify();
    }

    @Test
    void 稽查员上报测漏与养护被拒绝且不转发() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        ReportController controller = new ReportController(rest, props(), portOf("稽查员", "稽查室"));

        for (String type : new String[] {"leak", "maintain"}) {
            Map<String, Object> resp = controller.submit("u2", null,
                    new ReportController.ReportRequest(type, "越权上报", null, null, null,
                            "R2026112210" + type, "a.jpg"));
            assertEquals(1, resp.get("code"), type + " 应被拒绝：" + resp);
            assertTrue(String.valueOf(resp.get("msg")).contains("稽查员"), resp.toString());
        }
        server.verify();
    }

    @Test
    void 现场测漏技术班上报养护与稽查被拒绝且不转发() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();

        ReportController controller = new ReportController(rest, props(), portOf("技术班", "管网所"));

        for (String type : new String[] {"inspect", "maintain"}) {
            Map<String, Object> resp = controller.submit("u2", null,
                    new ReportController.ReportRequest(type, "越权上报", null, null, null,
                            "R2026112414" + type, "a.jpg"));
            assertEquals(1, resp.get("code"), type + " 应被拒绝：" + resp);
            assertTrue(String.valueOf(resp.get("msg")).contains("只能上报测漏上报"), resp.toString());
        }
        server.verify();
    }

    @Test
    void 抢修班三类独立上报全部被拒绝且不转发() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        ReportController controller = new ReportController(rest, props(), portOf("抢修2班", "管网所"));

        for (String type : new String[] {"inspect", "leak", "maintain"}) {
            Map<String, Object> resp = controller.submit("u2", null,
                    new ReportController.ReportRequest(type, "越权上报", null, null, null,
                            "R2026112415" + type, "a.jpg"));
            assertEquals(1, resp.get("code"), type + " 应被拒绝：" + resp);
            assertTrue(String.valueOf(resp.get("msg")).contains("未开放现场事件上报"), resp.toString());
        }
        server.verify();
    }

    @Test
    void 稽查员可上报稽查问题() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("sourceId=4")))
                .andRespond(withSuccess("{\"result\":\"success\"}", MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), portOf("稽查员", "稽查室"));
        Map<String, Object> resp = controller.submit("u2", null,
                new ReportController.ReportRequest("inspect", "违规用水", null, null, null,
                        "R20261122100001", "a.jpg"));

        assertEquals(0, resp.get("code"), resp.toString());
        assertEquals("inspect", body(resp).get("reportType"));
        server.verify();
    }

    @Test
    void 岗位判不出来时不限制上报类型() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(requestTo("http://localhost:8187/vdms/event/reportEvent"))
                .andRespond(withSuccess("{\"result\":\"success\"}", MediaType.APPLICATION_JSON));

        ReportController controller = new ReportController(rest, props(), portOf(null, null));
        Map<String, Object> resp = controller.submit("u3", null,
                new ReportController.ReportRequest("leak", "联调", null, null, null,
                        "R20261122100002", "a.jpg"));

        assertEquals(0, resp.get("code"), resp.toString());
        server.verify();
    }

    private static UserProfilePort noProfile() {
        return new FakePort(null, false);
    }

    private static UserProfilePort portOf(String postName, String deptName) {
        return new FakePort(new UserProfile("u2", "gaosong", "高嵩", deptName, postName,
                List.of(), null, null, null, "1"), true);
    }

    private static final class FakePort implements UserProfilePort {

        private final UserProfile profile;
        private final boolean available;

        private FakePort(UserProfile profile, boolean available) {
            this.profile = profile;
            this.available = available;
        }

        @Override
        public Optional<UserProfile> find(String userId) {
            return Optional.ofNullable(profile);
        }

        @Override
        public boolean available() {
            return available;
        }
    }
}
