package com.community;

import com.community.common.BizException;
import com.community.service.RateLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Deque;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 限流窗口语义。重点覆盖一个既有缺陷：cleanup() 原先固定只保留 120 秒内的计数，
 * 会让任何超过 120 秒的窗口（如短信每日上限）在运行中被悄悄清空而失效。
 */
class RateLimitServiceTest {

    private RateLimitService service;

    @BeforeEach
    void setUp() {
        service = new RateLimitService();
    }

    @Test
    void blocksOnceWindowIsFull() {
        service.check("phone:138", 2, 60);
        service.check("phone:138", 2, 60);
        BizException e = assertThrows(BizException.class, () -> service.check("phone:138", 2, 60));
        assertEquals(429, e.getCode());
    }

    @Test
    void keysAreIndependent() {
        service.check("phone:a", 1, 60);
        assertThrows(BizException.class, () -> service.check("phone:a", 1, 60));
        assertDoesNotThrow(() -> service.check("phone:b", 1, 60));
    }

    @Test
    @SuppressWarnings("unchecked")
    void longWindowCountsSurviveCleanup() {
        String key = "sms:phone:day:138";
        service.check(key, 2, 86400);
        service.check(key, 2, 86400);

        // 把这两次计数改写成 5 分钟前，模拟"跨过一次 cleanup"的每日窗口
        Map<String, Deque<Long>> windows = (Map<String, Deque<Long>>) ReflectionTestUtils.getField(service, "windows");
        Deque<Long> window = windows.get(key);
        long old = System.currentTimeMillis() - 5 * 60 * 1000L;
        window.clear();
        window.add(old);
        window.add(old);

        service.cleanup();

        // 每日上限仍需生效：第 3 次必须被拒绝
        BizException e = assertThrows(BizException.class, () -> service.check(key, 2, 86400));
        assertEquals(429, e.getCode());
    }

    @Test
    void loginFailuresLockTheAccountTemporarily() {        for (int i = 0; i < 5; i++) {
            service.recordLoginFail("Resident1");
        }
        assertThrows(BizException.class, () -> service.assertLoginAllowed("Resident1"));
        // 用户名大小写不敏感，成功后立即解锁
        service.clearLoginFail("resident1");
        assertDoesNotThrow(() -> service.assertLoginAllowed("Resident1"));
    }
}
