package com.l3water.security.authz;

import java.util.Map;

public final class AuthzGuard {

    private AuthzGuard() {}

    public static String messageOf(WriteAuthorizer.Decision decision) {
        if (decision == null || decision.allowed()) {
            return "";
        }
        String unit = decision.unit == null ? "" : "（" + decision.unit + "）";
        return "当前账号未被授权该模块" + unit + "，无法执行该操作。如需办理请联系管理员分配组权限。";
    }

    public static String userIdOf(Map<String, Object> claims) {
        Object sub = claims == null ? null : claims.get("sub");
        return sub == null ? null : String.valueOf(sub);
    }

    public static boolean hasWildcardPermission(Map<String, Object> claims) {
        Object raw = claims == null ? null : claims.get("perms");
        if (!(raw instanceof String value)) {
            return false;
        }
        for (String permission : value.split(",")) {
            if ("*:*:*".equals(permission.trim())) {
                return true;
            }
        }
        return false;
    }
}
