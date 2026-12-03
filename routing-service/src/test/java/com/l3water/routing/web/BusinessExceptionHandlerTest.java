package com.l3water.routing.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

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
    void methodNotAllowedStillReturns405() throws Exception {
        BusinessExceptionHandler handler = new BusinessExceptionHandler();
        HttpRequestMethodNotSupportedException exception = new HttpRequestMethodNotSupportedException("GET");
        var method = new ExceptionHandlerMethodResolver(BusinessExceptionHandler.class).resolveMethod(exception);

        Object response = method.invoke(handler, exception);

        assertThat(response).isInstanceOf(ResponseEntity.class);
        assertThat(((ResponseEntity<?>) response).getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }
}
