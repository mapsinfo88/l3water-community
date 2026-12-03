package com.l3water.security.authz;

import java.util.Set;

public final class WriteAuthorizer {

    public enum Verdict {

        ALLOW,

        SKIP,

        DENY
    }

    public static final class Decision {
        public final Verdict verdict;
        public final String unit;
        public final String reason;

        Decision(Verdict verdict, String unit, String reason) {
            this.verdict = verdict;
            this.unit = unit;
            this.reason = reason;
        }

        public boolean allowed() {
            return verdict != Verdict.DENY;
        }

        @Override
        public String toString() {
            return verdict + (unit == null ? "" : "/" + unit) + " " + reason;
        }
    }

    private final ModuleAccessStore store;

    public WriteAuthorizer(ModuleAccessStore store) {
        if (store == null) {
            throw new IllegalArgumentException("store 为空");
        }
        this.store = store;
    }

    public Decision check(String method, String rawPath, String userId) {
        String path = AuthzRules.normalize(rawPath);
        if (AuthzRules.isReadOnlyMethod(method)) {
            return new Decision(Verdict.ALLOW, null, "读放行");
        }
        if (AuthzRules.READ_POST_PATHS.contains(path)) {
            return new Decision(Verdict.ALLOW, null, "POST 即读");
        }
        if (AuthzRules.isMetaPath(path)) {
            return new Decision(Verdict.SKIP, AuthzRules.SKIP, "自省口（末段下划线前缀）");
        }
        String unit = AuthzRules.unitOf(path);
        if (unit == null) {
            return new Decision(Verdict.DENY, null, "写路径未登记归属单元，按 fail-closed 拒");
        }
        if (AuthzRules.SKIP.equals(unit)) {
            return new Decision(Verdict.SKIP, unit, "免校验前缀");
        }
        Set<String> accepted = AuthzRules.topNamesOf(unit);
        if (accepted.isEmpty()) {
            return new Decision(Verdict.DENY, unit, "单元未配置顶层名，按 fail-closed 拒");
        }
        if (userId == null || userId.isBlank()) {
            return new Decision(Verdict.DENY, unit, "无身份");
        }
        Set<String> authorized;
        try {
            authorized = store.authorizedTopNames(userId);
        } catch (Exception e) {

            return new Decision(Verdict.DENY, unit, "授权查询失败：" + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " " + e.getMessage()));
        }
        if (authorized == null) {
            return new Decision(Verdict.DENY, unit, "授权集合为 null");
        }
        for (String name : accepted) {
            if (authorized.contains(name)) {
                return new Decision(Verdict.ALLOW, unit, "命中顶层「" + name + "」");
            }
        }
        return new Decision(Verdict.DENY, unit,
                "组未授权顶层 " + accepted + "，实授 " + authorized);
    }
}
