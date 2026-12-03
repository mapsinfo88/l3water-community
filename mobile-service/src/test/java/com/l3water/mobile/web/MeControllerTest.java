package com.l3water.mobile.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.l3water.mobile.user.UserProfile;
import com.l3water.mobile.user.UserProfilePort;

class MeControllerTest {

    private static final UserProfile PROFILE = new UserProfile(
            "u-1", "demo", "张三", "巡检一队", "巡检员",
            List.of("巡检员", "值班员"), "13800000000", null, null, "1");

    @Test
    void returnsCurrentUserProfile() throws Exception {
        MockMvc mvc = mvc(new FakePort(PROFILE, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value("u-1"))
                .andExpect(jsonPath("$.data.realName").value("张三"))
                .andExpect(jsonPath("$.data.deptName").value("巡检一队"))
                .andExpect(jsonPath("$.data.roles[0]").value("巡检员"));
    }

    @Test
    void unknownUserIsBusinessFailure() throws Exception {
        MockMvc mvc = mvc(new FakePort(null, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("用户不存在或已停用"));
    }

    @Test
    void disabledUserIsBusinessFailure() throws Exception {
        UserProfile disabled = new UserProfile(
                "u-2", "off", "停用账号", null, null, List.of(), null, null, null, "0");
        MockMvc mvc = mvc(new FakePort(disabled, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @Test
    void noDataSourceIsBusinessFailure() throws Exception {
        MockMvc mvc = mvc(new FakePort(PROFILE, false));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("用户资料暂不可用（无数据源）"));
    }

    @Test
    void missingUserAttributeIsBusinessFailure() throws Exception {
        MockMvc mvc = mvc(new FakePort(PROFILE, true));
        mvc.perform(get("/mobile/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @Test
    void 稽查员只下发稽查上报() throws Exception {
        UserProfile inspector = new UserProfile("u-3", "gaosong", "高嵩", "稽查室", "稽查员",
                List.of(), null, null, null, "1");
        MockMvc mvc = mvc(new FakePort(inspector, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportTypes.length()").value(1))
                .andExpect(jsonPath("$.data.reportTypes[0]").value("inspect"));
    }

    @Test
    void 现场测漏技术班只下发测漏上报() throws Exception {

        UserProfile leaker = new UserProfile("u-5", "zhangpeng", "张鹏", "管网所", "技术班",
                List.of(), null, null, null, "1");
        MockMvc mvc = mvc(new FakePort(leaker, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportTypes.length()").value(1))
                .andExpect(jsonPath("$.data.reportTypes[0]").value("leak"));
    }

    @Test
    void 抢修班不下发任何独立上报类型() throws Exception {

        UserProfile repair = new UserProfile("u-6", "liuaimin", "刘爱民", "管网所", "抢修2班",
                List.of(), null, null, null, "1");
        MockMvc mvc = mvc(new FakePort(repair, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportTypes.length()").value(0));
    }

    @Test
    void 岗位判不出来时下发全部类型() throws Exception {

        UserProfile dev = new UserProfile("u-4", "admin", "admin", null, null,
                List.of("黄海项目经理"), "138", null, null, "1");
        MockMvc mvc = mvc(new FakePort(dev, true));
        mvc.perform(get("/mobile/me").requestAttr(BearerAuthFilter.ATTR_USER, "u-4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportTypes.length()").value(3));
    }

    private static MockMvc mvc(UserProfilePort port) {
        return MockMvcBuilders.standaloneSetup(new MeController(port))
                .setControllerAdvice(new BusinessExceptionHandler())
                .build();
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
