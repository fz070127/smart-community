package com.community.config;

import com.community.service.QueryLogService;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Component
public class AccessLogInterceptor implements HandlerInterceptor {

    @Resource
    private QueryLogService queryLogService;

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        int status = response.getStatus();
        String detail = ex == null ? "ok" : ex.getMessage();
        queryLogService.recordRequest(request, status, detail);
    }
}
