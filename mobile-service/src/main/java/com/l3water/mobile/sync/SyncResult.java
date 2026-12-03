package com.l3water.mobile.sync;

public record SyncResult(
        String taskId,
        String action,
        boolean ok,
        String code,
        String msg,
        String reason
) {
    public static SyncResult ok(String taskId, String action) {
        return new SyncResult(taskId, action, true, "0", "", "");
    }

    public static SyncResult fail(String taskId, String action, String code, String msg, String reason) {
        return new SyncResult(taskId, action, false, code, msg, reason);
    }
}
