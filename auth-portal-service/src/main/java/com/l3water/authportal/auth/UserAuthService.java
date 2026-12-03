package com.l3water.authportal.auth;

import java.util.Map;

public interface UserAuthService {

    Map<String, String> verify(String username, String password);

    default LoginResult authenticate(String username, String password) {
        Map<String, String> user = verify(username, password);
        return user == null ? LoginResult.fail("用户名或口令错误") : LoginResult.success(user);
    }

    record LoginResult(boolean ok, Map<String, String> user, String reason, boolean userExists) {
        public static LoginResult success(Map<String, String> user) {
            return new LoginResult(true, user, null, true);
        }

        public static LoginResult fail(String reason, boolean userExists) {
            return new LoginResult(false, null, reason, userExists);
        }

        public static LoginResult fail(String reason) {
            return fail(reason, true);
        }
    }
}
