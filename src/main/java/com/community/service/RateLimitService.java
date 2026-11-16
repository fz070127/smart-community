package com.community.service;

import com.community.common.BizException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private static final int FAIL_LIMIT = 5;
    private static final long LOCK_MS = 15 * 60 * 1000L;
    /** 本类可能出现的最大限流窗口（24 小时），cleanup 据此裁剪历史计数。 */
    private static final long MAX_WINDOW_MS = 24 * 60 * 60 * 1000L;

    private final ConcurrentHashMap<String, Deque<Long>> windows = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, FailState> fails = new ConcurrentHashMap<>();

    public void check(String key, int max, int windowSeconds) {
        long now = System.currentTimeMillis();
        long from = now - windowSeconds * 1000L;
        Deque<Long> q = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst() < from) {
                q.pollFirst();
            }
            if (q.size() >= max) {
                throw new BizException(429, "请求过于频繁，请稍后再试");
            }
            q.addLast(now);
        }
    }

    public void assertLoginAllowed(String username) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        FailState state = fails.get(username.toLowerCase());
        if (state == null) {
            return;
        }
        synchronized (state) {
            if (state.lockedUntil > System.currentTimeMillis()) {
                throw new BizException(429, "登录失败次数过多，请15分钟后再试");
            }
        }
    }

    public void recordLoginFail(String username) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        String key = username.toLowerCase();
        FailState state = fails.computeIfAbsent(key, k -> new FailState());
        synchronized (state) {
            long now = System.currentTimeMillis();
            if (now - state.firstFailAt > LOCK_MS) {
                state.count = 0;
                state.firstFailAt = now;
            }
            state.count++;
            if (state.count >= FAIL_LIMIT) {
                state.lockedUntil = now + LOCK_MS;
            }
        }
    }

    public void clearLoginFail(String username) {
        if (StringUtils.hasText(username)) {
            fails.remove(username.toLowerCase());
        }
    }

    @Scheduled(fixedDelay = 300000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        // 只按"本类可能用到的最大窗口"做裁剪。原先固定裁 120 秒，
        // 会让任何超过 120 秒的窗口（例如每日发送上限）在中途被清空而失效。
        long oldest = now - MAX_WINDOW_MS;
        windows.entrySet().removeIf(e -> {
            Deque<Long> q = e.getValue();
            synchronized (q) {
                while (!q.isEmpty() && q.peekFirst() < oldest) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
        fails.entrySet().removeIf(e -> {
            FailState state = e.getValue();
            synchronized (state) {
                return state.lockedUntil < now && now - state.firstFailAt > LOCK_MS;
            }
        });
    }

    private static class FailState {
        int count;
        long firstFailAt;
        long lockedUntil;
    }
}
