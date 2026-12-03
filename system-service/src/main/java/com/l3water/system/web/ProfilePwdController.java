package com.l3water.system.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class ProfilePwdController {

    private final JdbcTemplate jdbc;
    private final int passwordMinLength;

    public ProfilePwdController(JdbcTemplate systemJdbcTemplate,
                                @org.springframework.beans.factory.annotation.Value("${auth.password.min-length:8}")
                                int passwordMinLength) {
        this.jdbc = systemJdbcTemplate;
        this.passwordMinLength = passwordMinLength;
    }

    @PostMapping("/system/profile/changePwd")
    public ResponseEntity<Map<String, Object>> changePwd(@RequestBody Map<String, String> body,
                                                         HttpServletRequest req) {
        String oldPwd = body == null ? null : body.get("userpwdOld");
        String newPwd = body == null ? null : body.get("userpwdNew");
        String realPwd = body == null ? null : body.get("userpwdReal");

        if (isBlank(oldPwd)) return ResponseEntity.ok(CodeEnvelope.failed("旧密码不能为空!").toMap());
        if (isBlank(newPwd)) return ResponseEntity.ok(CodeEnvelope.failed("新密码不能为空!").toMap());
        if (isBlank(realPwd)) return ResponseEntity.ok(CodeEnvelope.failed("确认密码不能为空!").toMap());

        Object sub = req.getAttribute("l3.user");
        if (sub == null) return ResponseEntity.ok(CodeEnvelope.failed("未登录或会话已失效").toMap());

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT USERNAME, PASSWORD FROM sys_user WHERE ID = ?", String.valueOf(sub));
        if (rows.isEmpty()) {
            return ResponseEntity.ok(CodeEnvelope.failed("用户不存在!").toMap());
        }
        Object storedObj = rows.get(0).get("PASSWORD");
        String stored = storedObj == null ? null : String.valueOf(storedObj);
        if (!com.l3water.security.pwd.PasswordHasher.verify(oldPwd, stored)) {
            return ResponseEntity.ok(CodeEnvelope.failed("旧密码不正确!").toMap());
        }

        if (!newPwd.equals(realPwd)) {
            return ResponseEntity.ok(CodeEnvelope.failed("新密码 和确认密码不一致!").toMap());
        }

        Object nameObj = rows.get(0).get("USERNAME");
        try {
            com.l3water.security.pwd.PasswordHasher.validate(
                    newPwd, passwordMinLength, nameObj == null ? null : String.valueOf(nameObj));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(CodeEnvelope.failed(e.getMessage()).toMap());
        }

        int num = jdbc.update("UPDATE sys_user SET PASSWORD = ?, PWD_UPDATED_AT = NOW() WHERE ID = ?",
                com.l3water.security.pwd.PasswordHasher.hash(newPwd), String.valueOf(sub));
        if (num > 0) {
            return ResponseEntity.ok(CodeEnvelope.success("密码修改成功!", null).toMap());
        }
        return ResponseEntity.ok(CodeEnvelope.failed("密码修改失败!").toMap());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
