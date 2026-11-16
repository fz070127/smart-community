package com.community.config;

import com.community.common.SmsScene;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产环境短信通道的启动校验。
 *
 * <p>关键保证：prod 下通道退化成 demo（凭证被覆盖/缺失）必须启动失败，
 * 而不是让"验证码发不出去"静默上线；显式承认演示通道时才放行。
 */
class SmsChannelStartupCheckTest {

    private SmsProperties props;

    @BeforeEach
    void setUp() {
        props = new SmsProperties();
    }

    private SmsChannelStartupCheck guard(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return new SmsChannelStartupCheck(props, environment);
    }

    /** 配好一个完整的 pnvs 通道：凭证 + 赠送签名 + 各场景模板。 */
    private void pnvsFullyConfigured() {
        props.setProvider("pnvs");
        props.setAccessKeyId("LTAI-test");
        props.setAccessKeySecret("secret-test");
        props.setSignName("恒创联众");
        Map<String, String> templates = new LinkedHashMap<>();
        for (SmsScene scene : SmsScene.values()) {
            templates.put(scene.name(), "100001");
        }
        props.setTemplates(templates);
    }

    @Test
    void prodFailsFastWhenCredentialsMissing() {
        // 凭证缺失 -> channel()=demo -> 生产环境必须启动失败（本次线上事故的场景）
        IllegalStateException error =
                assertThrows(IllegalStateException.class, () -> guard("prod").check());
        assertTrue(error.getMessage().contains("demo"), error.getMessage());
        assertTrue(error.getMessage().contains("SMS_ALLOW_DEMO"), error.getMessage());
    }

    @Test
    void prodFailsFastWhenProviderOverriddenToDemo() {
        // application-local.yml 覆盖成 demo 的场景：即使凭证齐全也不许静默上线
        props.setProvider("demo");
        props.setAccessKeyId("LTAI-test");
        props.setAccessKeySecret("secret-test");
        assertThrows(IllegalStateException.class, () -> guard("prod").check());
    }

    @Test
    void prodStartsWhenDemoExplicitlyAllowed() {
        props.setProvider("demo");
        props.setAllowDemo(true);
        assertDoesNotThrow(() -> guard("prod").check());
    }

    @Test
    void devStartsWithDemoChannel() {
        assertDoesNotThrow(() -> guard("dev").check());
        assertDoesNotThrow(() -> guard().check());
    }

    @Test
    void prodStartsWhenPnvsFullyConfigured() {
        pnvsFullyConfigured();
        assertDoesNotThrow(() -> guard("prod").check());
    }

    @Test
    void prodToleratesMissingSceneTemplatesButWarns() {
        // 只配了 REGISTER 的场景：通道可用，其它场景调用时才报错，不阻塞启动
        pnvsFullyConfigured();
        Map<String, String> templates = new LinkedHashMap<>();
        templates.put(SmsScene.REGISTER.name(), "100001");
        props.setTemplates(templates);
        assertDoesNotThrow(() -> guard("prod").check());
    }
}
