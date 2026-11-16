package com.community;

import com.community.common.SmsScene;
import com.community.config.SmsProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 短信通道识别与就绪判定。
 *
 * <p>关键保证：凭证缺失时一定退回演示通道（绝不误发真实短信）；
 * 有凭证时按模板 CODE 格式识别——{@code SMS_} 开头走短信服务，纯数字走号码认证服务。
 */
class SmsChannelTest {

    private SmsProperties props;

    @BeforeEach
    void setUp() {
        props = new SmsProperties();
    }

    private void withCredentials() {
        props.setAccessKeyId("LTAI-test");
        props.setAccessKeySecret("secret-test");
    }

    private void withTemplate(String code) {
        Map<String, String> templates = new LinkedHashMap<>();
        templates.put(SmsScene.REGISTER.name(), code);
        props.setTemplates(templates);
    }

    @Test
    void fallsBackToDemoWithoutCredentials() {
        withTemplate("100001");
        assertEquals("demo", props.channel());
        assertFalse(props.ready(SmsScene.REGISTER));
    }

    @Test
    void explicitDemoWinsEvenWithCredentials() {
        withCredentials();
        withTemplate("100001");
        props.setProvider("demo");
        assertEquals("demo", props.channel());
    }

    @Test
    void autoDetectsPnvsForNumericTemplate() {
        withCredentials();
        withTemplate("100001");
        assertEquals("pnvs", props.channel());
    }

    @Test
    void autoDetectsDysmsForSmsPrefixedTemplate() {
        withCredentials();
        withTemplate("SMS_154950909");
        assertEquals("dysms", props.channel());
    }

    @Test
    void explicitProviderOverridesDetection() {
        withCredentials();
        withTemplate("SMS_154950909");
        props.setProvider("pnvs");
        assertEquals("pnvs", props.channel());
    }

    @Test
    void readyNeedsSignAndSceneTemplate() {
        withCredentials();
        withTemplate("100001");
        assertFalse(props.ready(SmsScene.REGISTER), "缺少签名时不应视为就绪");
        props.setSignName("恒创联众");
        assertTrue(props.ready(SmsScene.REGISTER));
        // 该场景没有模板时应明确不就绪，而不是静默降级
        assertFalse(props.ready(SmsScene.LOGIN));
    }

    @Test
    void validMinutesMatchesConfiguredExpiry() {
        props.setExpireSeconds(300);
        assertEquals(5, props.validMinutes());
        props.setExpireSeconds(90);
        assertEquals(1, props.validMinutes());
        props.setExpireSeconds(30);
        assertEquals(1, props.validMinutes());
        props.setExpireSeconds(600);
        assertEquals(10, props.validMinutes());
    }
}
