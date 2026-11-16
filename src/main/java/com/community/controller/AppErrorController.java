package com.community.controller;

import com.community.common.HttpJson;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import javax.annotation.Resource;
import javax.servlet.RequestDispatcher;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Controller
public class AppErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(AppErrorController.class);
    private static final String HANDLED = "community.error.handled";

    @Resource
    private ObjectMapper objectMapper;

    @RequestMapping("/error")
    public String error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object rawUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String uri = rawUri == null ? "" : String.valueOf(rawUri);
        Integer status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = status == null ? 404 : status;
        Object error = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        if (error instanceof Throwable) {
            log.warn("page failed {} status {}", uri, code, (Throwable) error);
        }
        if (uri.startsWith("/api/")) {
            String msg = code == 404 ? "接口不存在" : "请求失败";
            HttpJson.write(response, objectMapper, code, msg);
            return null;
        }
        if (request.getAttribute(HANDLED) != null || response.isCommitted()) {
            writePage(response, code);
            return null;
        }
        request.setAttribute(HANDLED, Boolean.TRUE);
        response.setStatus(HttpServletResponse.SC_OK);
        if (uri.startsWith("/admin")) {
            return "forward:/admin/index.html";
        }
        if (uri.startsWith("/property")) {
            return "forward:/property/index.html";
        }
        if (uri.startsWith("/resident")) {
            return "forward:/resident/index.html";
        }
        if ("/".equals(uri) || "/index.html".equals(uri) || uri.contains(".")) {
            writePage(response, code);
            return null;
        }
        return "forward:/index.html";
    }

    private void writePage(HttpServletResponse response, int code) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.resetBuffer();
        response.setStatus(code);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/html;charset=UTF-8");
        byte[] body = ("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\"><title>智慧社区</title></head><body><p>页面暂时无法打开，请稍后再试。</p></body></html>")
                .getBytes(StandardCharsets.UTF_8);
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}
