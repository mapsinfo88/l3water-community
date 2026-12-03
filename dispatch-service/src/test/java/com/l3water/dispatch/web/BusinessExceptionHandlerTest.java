package com.l3water.dispatch.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

class BusinessExceptionHandlerTest {

    private static final String SENSITIVE_MARKER = "SENSITIVE_DB_PASSWORD_9x7";

    @Test
    void dataAccessFailureReturnsFixedMessageWithoutSensitiveDetails() {
        Map<String, String> response = new BusinessExceptionHandler().onDataAccess(
                new DataAccessResourceFailureException(SENSITIVE_MARKER));

        assertThat(response)
                .containsOnly(entry("result", "fail"), entry("message", "业务操作失败！数据写入异常"))
                .doesNotContainValue(SENSITIVE_MARKER);
    }

    @Test
    void runtimeFailureReturnsFixedMessageWithoutSensitiveDetails() {
        Map<String, String> response = new BusinessExceptionHandler().onOther(
                new RuntimeException(SENSITIVE_MARKER));

        assertThat(response)
                .containsOnly(entry("result", "fail"),
                        entry("message", "业务操作失败！请稍后重试或联系管理员"))
                .doesNotContainValue(SENSITIVE_MARKER);
    }

    @Test
    void methodNotAllowedStillReturns405() {
        ResponseEntity<Map<String, String>> response = new BusinessExceptionHandler().onMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("GET"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }
}
