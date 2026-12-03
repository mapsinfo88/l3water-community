package com.l3water.mobile.web;

import static org.assertj.core.api.Assertions.assertThat;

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
        Map<String, Object> response = new BusinessExceptionHandler().onDataAccess(
                new DataAccessResourceFailureException(SENSITIVE_MARKER));

        assertThat(response)
                .containsEntry("code", 1)
                .containsEntry("msg", "数据查询异常，请稍后重试")
                .doesNotContainValue(SENSITIVE_MARKER);
    }

    @Test
    void runtimeFailureReturnsFixedMessageWithoutSensitiveDetails() {
        Map<String, Object> response = new BusinessExceptionHandler().onOther(
                new RuntimeException(SENSITIVE_MARKER));

        assertThat(response)
                .containsEntry("code", 1)
                .containsEntry("msg", "业务操作失败！请稍后重试或联系管理员")
                .doesNotContainValue(SENSITIVE_MARKER);
    }

    @Test
    void methodNotAllowedStillReturns405() {
        ResponseEntity<Map<String, Object>> response = new BusinessExceptionHandler().onMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("GET"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }
}
