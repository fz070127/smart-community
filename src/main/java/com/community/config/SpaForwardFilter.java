package com.community.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 40)
public class SpaForwardFilter extends OncePerRequestFilter {

    private static final Set<String> APPS = Set.of("admin", "property", "resident");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!"GET".equalsIgnoreCase(request.getMethod())
                || request.getAttribute(RequestDispatcher.FORWARD_REQUEST_URI) != null) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        String app = firstSegment(path);
        if (app != null && APPS.contains(app) && !isFile(path) && !path.endsWith("/index.html")) {
            request.getRequestDispatcher("/" + app + "/index.html").forward(request, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String firstSegment(String path) {
        if (path == null || path.length() < 2 || path.charAt(0) != '/') {
            return null;
        }
        int next = path.indexOf('/', 1);
        return next < 0 ? path.substring(1) : path.substring(1, next);
    }

    private boolean isFile(String path) {
        int slash = path.lastIndexOf('/');
        String last = slash >= 0 ? path.substring(slash + 1) : path;
        return last.contains(".");
    }
}
