package com.l3water.authportal.auth;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(com.l3water.authportal.config.InMemoryAuthCondition.class)
public class InMemoryUserAuthService implements UserAuthService {

    private final Map<String, String> users = new HashMap<>();

    public InMemoryUserAuthService(@Value("${auth.users:}") String usersProp) {
        if (usersProp != null && !usersProp.isBlank()) {
            for (String pair : usersProp.split(",")) {
                int idx = pair.indexOf(':');
                if (idx > 0) {
                    users.put(pair.substring(0, idx), pair.substring(idx + 1));
                }
            }
        }
    }

    @Override
    public Map<String, String> verify(String username, String password) {
        if (users.isEmpty() || !password.equals(users.get(username))) {
            return null;
        }
        Map<String, String> user = new LinkedHashMap<>();
        user.put("id", username);
        user.put("userName", username);
        user.put("realName", null);
        return user;
    }

    @Override
    public LoginResult authenticate(String username, String password) {
        if (users.isEmpty()) {
            return LoginResult.fail("用户不存在", false);
        }
        String stored = users.get(username);
        if (stored == null) {
            return LoginResult.fail("用户不存在", false);
        }
        if (!com.l3water.security.pwd.PasswordHasher.verify(password, stored)) {
            return LoginResult.fail("口令错误", true);
        }
        Map<String, String> user = new LinkedHashMap<>();
        user.put("id", username);
        user.put("userName", username);
        user.put("realName", null);
        return LoginResult.success(user);
    }
}
