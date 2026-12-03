package com.l3water.mobile.web;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class BusinessExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(BusinessExceptionHandler.class);

    @ExceptionHandler(DataAccessException.class)
    public Map<String, Object> onDataAccess(DataAccessException e) {
        log.warn("移动端读库失败：{}", e.getMostSpecificCause().getMessage());
        return CodeEnvelope.failed("数据查询异常，请稍后重试").toMap();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Map<String, Object> onBadArgument(IllegalArgumentException e) {
        log.warn("参数不合法：{}", e.getMessage());
        return CodeEnvelope.failed(e.getMessage() == null ? "参数不合法" : e.getMessage()).toMap();
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> onMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        log.warn("方法不允许：{}（支持：{}）", e.getMethod(), e.getSupportedHttpMethods());
        String supported = e.getSupportedHttpMethods() == null ? "GET/POST" : e.getSupportedHttpMethods().toString();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(CodeEnvelope.failed("接口只接受 " + supported + " 请求").toMap());
    }

    @ExceptionHandler(Exception.class)
    public Map<String, Object> onOther(Exception e) {
        log.warn("移动端业务异常：{}", e.getMessage());
        return CodeEnvelope.failed("业务操作失败！请稍后重试或联系管理员").toMap();
    }
}
