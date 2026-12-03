package com.l3water.mobile.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.mobile.report.ReportPolicy;
import com.l3water.mobile.report.ReportType;
import com.l3water.mobile.user.UserProfile;
import com.l3water.mobile.user.UserProfilePort;

@RestController
public class MeController {

    private final UserProfilePort profiles;

    public MeController(UserProfilePort profiles) {
        this.profiles = profiles;
    }

    @GetMapping({"/mobile/me", "/mobile/me.do", "/mobile/me.mvc"})
    public Map<String, Object> me(
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId) {

        if (userId == null || userId.isBlank()) {

            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }
        if (!profiles.available()) {
            return CodeEnvelope.failed("用户资料暂不可用（无数据源）").toMap();
        }
        return profiles.find(userId)
                .filter(p -> !"0".equals(p.status()))
                .map(MeController::payload)
                .orElseGet(() -> CodeEnvelope.failed("用户不存在或已停用").toMap());
    }

    private static Map<String, Object> payload(UserProfile p) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", p.userId());
        data.put("userName", p.userName());
        data.put("realName", p.realName());
        data.put("deptName", p.deptName());
        data.put("postName", p.postName());
        data.put("roles", p.roles());
        data.put("mobile", p.mobile());
        data.put("phone", p.phone());
        data.put("email", p.email());
        data.put("status", p.status());
        List<ReportType> allowed = ReportPolicy.allowedFor(p.postName(), p.deptName(), p.roles());
        data.put("reportTypes", allowed.stream().map(ReportType::code).toList());
        return CodeEnvelope.success(data).toMap();
    }
}
