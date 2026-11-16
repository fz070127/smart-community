package com.community.config;

import com.community.common.BizException;
import com.community.common.HttpJson;
import com.community.common.RequestUtils;
import com.community.service.RateLimitService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.annotation.Resource;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    @Resource
    private RateLimitService rateLimitService;
    @Resource
    private ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path == null || !path.startsWith("/api/") || "/api/health".equals(path)
                || path.startsWith("/api/front/") || "/api/mp/schema".equals(path)
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String ip = RequestUtils.clientIp(request);
        try {
            if (path.endsWith("/login")) {
                rateLimitService.check("login:" + ip, 8, 60);
            } else if (path.endsWith("/register")) {
                rateLimitService.check("register:" + ip, 5, 60);
            } else if (path.endsWith("/forgot/send")) {
                rateLimitService.check("sms:" + ip, 3, 60);
            } else if (path.endsWith("/login-by-code")) {
                rateLimitService.check("login:" + ip, 8, 60);
            } else if (path.contains("/residents") || path.contains("/profile")) {
                rateLimitService.check("pii:" + ip + ":" + path, 30, 60);
            } else {
                rateLimitService.check("api:" + ip, 180, 60);
            }
        } catch (BizException e) {
            HttpJson.write(response, objectMapper, 429, e.getMessage());
            return;
        }
        filterChain.doFilter(request, response);
    }
}
