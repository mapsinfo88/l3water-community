package com.l3water.dispatch.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;

@RestControllerAdvice
public class BusinessExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(BusinessExceptionHandler.class);

    @ExceptionHandler(DataAccessException.class)
    public Map<String, String> onDataAccess(DataAccessException e) {
        log.warn("业务写库失败：{}", e.getMostSpecificCause().getMessage());
        return fail("业务操作失败！数据写入异常");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> onMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        log.warn("方法不允许：{}（支持：{}）", e.getMethod(), e.getSupportedHttpMethods());
        Map<String, String> m = fail("接口只接受 "
                + (e.getSupportedHttpMethods() == null ? "POST" : e.getSupportedHttpMethods()) + " 请求");
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(m);
    }

    @ExceptionHandler(Exception.class)
    public Map<String, String> onOther(Exception e) {
        log.warn("业务处理异常：{}", e.getMessage());
        return fail("业务操作失败！请稍后重试或联系管理员");
    }

    private static Map<String, String> fail(String message) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", message);
        return m;
    }
}
