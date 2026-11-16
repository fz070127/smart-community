package com.community.config;

import com.community.common.SmsScene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;

/**
 * 启动时校验短信通道配置，把"配置被静默覆盖成演示通道"变成启动即失败。
 *
 * <p>背景：{@code application-local.yml} 这类本地密钥文件通过 {@code spring.config.import}
 * 引入后，优先级高于 {@code application.yml}。线上部署目录里一旦残留该文件，
 * provider 会被静默覆盖为 demo —— 接口照样返回"操作成功"，而验证码根本没有发出，
 * 只能靠翻日志才能发现。这里在启动阶段就把这种情况拦下来。
 *
 * <p>规则：prod profile 下通道解析为 demo 时直接启动失败，除非显式配置
 * {@code SMS_ALLOW_DEMO=true}（用于签名/模板尚未就绪时在服务器上演示）。
 */
@Component
public class SmsChannelStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(SmsChannelStartupCheck.class);

    private final SmsProperties props;
    private final Environment environment;

    public SmsChannelStartupCheck(SmsProperties props, Environment environment) {
        this.props = props;
        this.environment = environment;
    }

    @PostConstruct
    public void check() {
        String channel = props.channel();
        List<String> missing = missingScenes();
        log.info("短信验证码通道={}（provider={}）签名={} 缺失模板的场景={}",
                channel,
                props.getProvider(),
                StringUtils.hasText(props.getSignName()) ? "已配置" : "未配置",
                missing.isEmpty() ? "无" : String.join("/", missing));

        if (!"demo".equals(channel)) {
            if (!missing.isEmpty()) {
                log.warn("以下场景没有配置模板 CODE，调用对应接口时会直接报错：{}", String.join("/", missing));
            }
            return;
        }

        if (isProduction() && !props.isAllowDemo()) {
            throw new IllegalStateException(
                    "生产环境短信通道解析为 demo（provider=" + props.getProvider() + "），验证码不会真正发出。"
                            + "请检查 SMS_PROVIDER / SMS_ACCESS_KEY_ID / SMS_ACCESS_KEY_SECRET / SMS_SIGN_NAME "
                            + "是否被其它配置文件覆盖（例如部署目录里残留的 application-local.yml）；"
                            + "若确实要在生产使用演示通道，请显式设置 SMS_ALLOW_DEMO=true。");
        }
        log.warn("短信通道为 demo：验证码只写日志、不会真实发送{}",
                props.isDemoEchoCode() ? "，并按配置回显给前端" : "");
    }

    private boolean isProduction() {
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equalsIgnoreCase(profile)) {
                return true;
            }
        }
        return false;
    }

    private List<String> missingScenes() {
        List<String> missing = new ArrayList<>();
        for (SmsScene scene : SmsScene.values()) {
            if (props.templateCode(scene) == null) {
                missing.add(scene.name());
            }
        }
        return missing;
    }
}
