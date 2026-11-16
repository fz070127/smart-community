package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.community.common.LoginUser;
import com.community.common.RequestUtils;
import com.community.common.UserContext;
import com.community.entity.QueryLog;
import com.community.mapper.QueryLogMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Set;

@Service
@DS("admin")
public class QueryLogService {

    private static final Set<String> SKIP = Set.of(
            "/api/admin/site",
            "/api/property/site",
            "/api/resident/site",
            "/api/admin/query-logs",
            "/api/health"
    );

    @Resource
    private QueryLogMapper queryLogMapper;

    public void record(QueryLog log) {
        if (log == null) {
            return;
        }
        try {
            if (log.getCreateTime() == null) {
                log.setCreateTime(LocalDateTime.now());
            }
            queryLogMapper.insert(log);
        } catch (Exception ignored) {
        }
    }

    public void recordRequest(HttpServletRequest request, int status, String detail) {
        if (request == null) {
            return;
        }
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/") || SKIP.contains(path)
                || path.startsWith("/api/front/") || path.startsWith("/api/mp/wx/")
                || "/api/mp/schema".equals(path)
                || path.endsWith("/login") || path.endsWith("/register")
                || path.endsWith("/login-by-code") || path.startsWith("/api/resident/sms-code")
                || path.contains("/forgot/")) {
            return;
        }
        QueryLog log = baseFrom(request);
        log.setStatus(status);
        log.setDetail(RequestUtils.truncate(detail, 200));
        fillAction(log, path, request.getMethod());
        record(log);
    }

    public void recordEvent(HttpServletRequest request, String action, boolean sensitive, int status, String detail) {
        QueryLog log = baseFrom(request);
        log.setAction(action);
        log.setModule(moduleOf(log.getPath()));
        log.setIsSensitive(sensitive ? 1 : 0);
        log.setStatus(status);
        log.setDetail(RequestUtils.truncate(detail, 200));
        record(log);
    }

    public Page<QueryLog> page(int page, int size, String username, String path, Integer sensitive) {
        Page<QueryLog> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        LambdaQueryWrapper<QueryLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(username)) {
            wrapper.like(QueryLog::getUsername, username);
        }
        if (StringUtils.hasText(path)) {
            wrapper.like(QueryLog::getPath, path);
        }
        if (sensitive != null) {
            wrapper.eq(QueryLog::getIsSensitive, sensitive);
        }
        wrapper.orderByDesc(QueryLog::getCreateTime);
        return queryLogMapper.selectPage(p, wrapper);
    }

    private QueryLog baseFrom(HttpServletRequest request) {
        QueryLog log = new QueryLog();
        LoginUser user = UserContext.get();
        if (user != null) {
            log.setUserId(user.getUserId());
            log.setUsername(user.getUsername());
            log.setRoleCode(user.getRoleCode());
        }
        if (request != null) {
            log.setIp(RequestUtils.clientIp(request));
            log.setMethod(request.getMethod());
            log.setPath(request.getRequestURI());
            log.setQueryString(RequestUtils.truncate(request.getQueryString(), 300));
            log.setUserAgent(RequestUtils.truncate(request.getHeader("User-Agent"), 300));
        }
        return log;
    }

    private void fillAction(QueryLog log, String path, String method) {
        log.setModule(moduleOf(path));
        boolean sensitive = path.contains("/residents")
                || path.contains("/profile")
                || path.contains("/property-users")
                || path.contains("/grants");
        log.setIsSensitive(sensitive ? 1 : 0);
        if (path.contains("/residents")) {
            log.setAction("GET".equals(method) ? "查询住户信息" : "变更住户信息");
        } else if (path.contains("/profile")) {
            log.setAction("查询个人资料");
        } else if (path.startsWith("/api/admin")) {
            log.setAction("管理操作");
        } else {
            log.setAction(method + " " + path);
        }
    }

    private String moduleOf(String path) {
        if (path == null) {
            return "unknown";
        }
        if (path.startsWith("/api/admin")) {
            return "admin";
        }
        if (path.startsWith("/api/property")) {
            return "property";
        }
        if (path.startsWith("/api/resident")) {
            return "resident";
        }
        return "api";
    }
}
