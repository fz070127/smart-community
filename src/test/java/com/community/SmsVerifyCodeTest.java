package com.community;

import com.community.common.BizException;
import com.community.common.SmsScene;
import com.community.config.SmsProperties;
import com.community.entity.SmsVerifyCode;
import com.community.mapper.SmsVerifyCodeMapper;
import com.community.service.VerifyCodeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证码生命周期：一次性、场景隔离、过期、失败次数、重发间隔与摘要存储。
 * 用内存里的一条记录模拟数据库唯一键（手机号 + 场景）。
 */
class SmsVerifyCodeTest {

    private static final String PHONE = "13800001111";

    private SmsVerifyCodeMapper mapper;
    private VerifyCodeService service;
    private SmsProperties props;
    private final AtomicReference<SmsVerifyCode> stored = new AtomicReference<>();
    private final java.util.concurrent.atomic.AtomicLong nextId = new java.util.concurrent.atomic.AtomicLong(1);

    @BeforeEach
    void setUp() {
        mapper = mock(SmsVerifyCodeMapper.class);
        props = new SmsProperties();
        props.setHashPepper("test-pepper");
        service = new VerifyCodeService();
        ReflectionTestUtils.setField(service, "mapper", mapper);
        ReflectionTestUtils.setField(service, "props", props);

        stored.set(null);
        when(mapper.upsert(any(SmsVerifyCode.class))).thenAnswer(invocation -> {
            SmsVerifyCode row = invocation.getArgument(0);
            // 模拟数据库：自增主键、tries 默认 0、sent_at 取 now()
            row.setId(nextId.getAndIncrement());
            row.setTries(0);
            if (row.getSentAt() == null) {
                row.setSentAt(LocalDateTime.now());
            }
            stored.set(row);
            return 1;
        });
        when(mapper.selectByPhoneAndScene(anyString(), anyString())).thenAnswer(invocation -> {
            SmsVerifyCode row = stored.get();
            String phone = invocation.getArgument(0);
            String scene = invocation.getArgument(1);
            if (row != null && scene.equals(row.getScene()) && phone.equals(row.getPhone())) {
                return row;
            }
            return null;
        });
        when(mapper.consumeOnce(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            SmsVerifyCode row = stored.get();
            if (row != null && row.getCodeHash().equals(invocation.getArgument(2))) {
                stored.set(null);
                return 1;
            }
            return 0;
        });
    }

    @Test
    void storesOnlyDigestNotPlaintextCode() {
        String code = service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        assertEquals(6, code.length());
        SmsVerifyCode row = stored.get();
        assertEquals(64, row.getCodeHash().length());
        assertNotEquals(code, row.getCodeHash());
        assertTrue(row.getCodeHash().matches("^[0-9a-f]{64}$"));
    }

    @Test
    void codeCanBeConsumedOnlyOnce() {
        String code = service.issue(SmsScene.RESET_PASSWORD, PHONE, 42L, "127.0.0.1");
        assertEquals(42L, service.consume(SmsScene.RESET_PASSWORD, PHONE, code));
        // 第二次使用同一验证码必须失败：记录已被删除
        BizException again = assertThrows(BizException.class,
                () -> service.consume(SmsScene.RESET_PASSWORD, PHONE, code));
        assertEquals("请先获取验证码", again.getMessage());
    }

    @Test
    void concurrentReuseLosesTheRaceAndIsRejected() {
        String code = service.issue(SmsScene.LOGIN, PHONE, null, "127.0.0.1");
        // 模拟另一个请求抢先消费：条件删除返回 0
        when(mapper.consumeOnce(anyString(), anyString(), anyString())).thenReturn(0);
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.LOGIN, PHONE, code));
        assertEquals("验证码不正确", e.getMessage());
    }

    @Test
    void codesAreIsolatedBetweenScenes() {
        String registerCode = service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        // 注册场景拿到的验证码不能用于登录场景
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.LOGIN, PHONE, registerCode));
        assertEquals("请先获取验证码", e.getMessage());
        // 原场景仍然可用
        assertEquals(null, service.consume(SmsScene.REGISTER, PHONE, registerCode));
    }

    @Test
    void wrongCodeIncrementsTries() {
        service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.REGISTER, PHONE, "000000"));
        assertEquals("验证码不正确", e.getMessage());
        verify(mapper).bumpTries(any());
    }

    @Test
    void expiredCodeIsRemovedAndRejected() {
        String code = service.issue(SmsScene.RESET_PASSWORD, PHONE, 7L, "127.0.0.1");
        stored.get().setExpireAt(LocalDateTime.now().minusSeconds(1));
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.RESET_PASSWORD, PHONE, code));
        assertEquals("验证码已过期，请重新获取", e.getMessage());
        verify(mapper).deleteById(any(java.io.Serializable.class));
    }

    @Test
    void tooManyTriesInvalidatesCode() {
        String code = service.issue(SmsScene.RESET_PASSWORD, PHONE, 7L, "127.0.0.1");
        stored.get().setTries(props.getMaxTries());
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.RESET_PASSWORD, PHONE, code));
        assertEquals("验证失败次数过多，请重新获取验证码", e.getMessage());
        verify(mapper).deleteById(any(java.io.Serializable.class));
    }

    @Test
    void resendWithinWindowIsRejected() {
        service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        BizException e = assertThrows(BizException.class,
                () -> service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1"));
        assertEquals("验证码已发送，请稍后再试", e.getMessage());
    }

    @Test
    void resendAfterWindowReplacesOldCode() {
        String first = service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        stored.get().setSentAt(LocalDateTime.now().minusSeconds(props.getResendSeconds() + 1));
        String second = service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        // 旧验证码立刻失效，只有新的可用
        BizException e = assertThrows(BizException.class,
                () -> service.consume(SmsScene.REGISTER, PHONE, first));
        assertEquals("验证码不正确", e.getMessage());
        assertEquals(null, service.consume(SmsScene.REGISTER, PHONE, second));
    }

    @Test
    void digitsOnlyAndConfigurableLength() {
        props.setCodeLength(4);
        String code = service.issue(SmsScene.REGISTER, PHONE, null, "127.0.0.1");
        assertEquals(4, code.length());
        assertTrue(code.matches("^\\d{4}$"));
    }
}
