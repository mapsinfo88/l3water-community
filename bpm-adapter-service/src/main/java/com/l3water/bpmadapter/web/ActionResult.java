package com.l3water.bpmadapter.web;

public record ActionResult(
        boolean success,
        String message
) {
    public static ActionResult ok() {
        return new ActionResult(true, null);
    }

    public static ActionResult fail(String message) {
        return new ActionResult(false, message);
    }
}
