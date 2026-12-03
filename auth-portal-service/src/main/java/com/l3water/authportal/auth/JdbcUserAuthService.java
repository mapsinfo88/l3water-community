package com.l3water.authportal.auth;

import com.l3water.security.pwd.PasswordHasher;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@Conditional(com.l3water.authportal.config.AuthDbUrlPresentCondition.class)
public class JdbcUserAuthService implements UserAuthService {

    private final JdbcTemplate jdbc;

    private final int expireDays;

    public JdbcUserAuthService(JdbcTemplate jdbc,
                              @org.springframework.beans.factory.annotation.Value("${auth.password.expire-days:0}")
                              int expireDays) {
        this.jdbc = jdbc;
        this.expireDays = expireDays;
    }

    @Override
    public Map<String, String> verify(String username, String password) {
        UserAuthService.LoginResult r = authenticate(username, password);
        return r.ok() ? r.user() : null;
    }

    @Override
    public UserAuthService.LoginResult authenticate(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return UserAuthService.LoginResult.fail("用户名或口令为空", false);
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ID, USERNAME, REALNAME, PASSWORD, STATUS, PWD_UPDATED_AT FROM sys_user WHERE USERNAME = ?",
                username);

        boolean disabled = false;
        for (Map<String, Object> su : rows) {
            Object status = su.get("STATUS");
            if (status != null && !"1".equals(String.valueOf(status))) {
                disabled = true;
                continue;
            }
            String stored = su.get("PASSWORD") == null ? null : String.valueOf(su.get("PASSWORD"));
            if (!PasswordHasher.verify(password, stored)) {
                continue;
            }
            String id = String.valueOf(su.get("ID"));

            if (expireDays > 0 && su.get("PWD_UPDATED_AT") != null) {
                Long age = jdbc.queryForObject(
                        "SELECT DATEDIFF(NOW(), ?)", Long.class, su.get("PWD_UPDATED_AT"));
                if (age != null && age >= expireDays) {
                    return UserAuthService.LoginResult.fail(
                            "口令已过期（" + age + " 天未修改）", true);
                }
            }

            if (PasswordHasher.needsUpgrade(stored)) {
                try {
                    jdbc.update("UPDATE sys_user SET PASSWORD = ?, PWD_UPDATED_AT = NOW() WHERE ID = ?",
                            PasswordHasher.hash(password), id);
                } catch (RuntimeException ignored) {

                }
            }
            Map<String, String> user = new LinkedHashMap<>();
            user.put("id", id);
            user.put("userName", String.valueOf(su.get("USERNAME")));
            Object realName = su.get("REALNAME");
            user.put("realName", realName == null ? null : String.valueOf(realName));
            return UserAuthService.LoginResult.success(user);
        }
        if (rows.isEmpty()) {
            return UserAuthService.LoginResult.fail("用户不存在", false);
        }
        if (disabled) {
            return UserAuthService.LoginResult.fail("账号已停用", true);
        }
        return UserAuthService.LoginResult.fail("口令错误", true);
    }
}
