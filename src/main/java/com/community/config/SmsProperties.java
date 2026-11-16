package com.community.config;

import com.community.common.SmsScene;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 短信验证码配置。所有参数均可通过配置或环境变量覆盖，代码里不出现任何凭证。
 *
 * <p>支持两种阿里云通道，验证码的生成、存储、一次性校验始终由本项目自己完成，
 * 切换通道只影响"发送"这一步：
 * <ul>
 *   <li><b>dysms</b>：短信服务（Dysmsapi），模板 CODE 形如 {@code SMS_123456789}，
 *       需要企业认证账号自行申请签名与模板；</li>
 *   <li><b>pnvs</b>：号码认证服务（Dypnsapi）短信认证，使用控制台赠送的签名与模板
 *       （CODE 为纯数字，如 {@code 100001}），个人认证账号走这条。</li>
 * </ul>
 * provider 留 {@code auto} 时按模板 CODE 的格式自动识别：以 {@code SMS_} 开头走 dysms，
 * 纯数字走 pnvs；凭证缺失时一律退回演示通道。
 */
@Data
@Component
@ConfigurationProperties(prefix = "community.sms")
public class SmsProperties {

    /** auto（按模板格式识别）| dysms | pnvs | demo（只打印日志）。 */
    private String provider = "auto";

    private String accessKeyId;
    private String accessKeySecret;
    private String regionId = "cn-hangzhou";
    /** 短信服务（Dysmsapi）端点。 */
    private String endpoint = "dysmsapi.aliyuncs.com";
    /** 号码认证服务（Dypnsapi）端点。 */
    private String pnvsEndpoint = "dypnsapi.aliyuncs.com";

    /** 短信签名：dysms 用自己申请的签名；pnvs 必须用控制台的"赠送签名"。 */
    private String signName;

    /** pnvs 专用：方案名称，留空则使用"默认方案"。 */
    private String schemeName;

    /** 场景 -> 模板 CODE。dysms 填 SMS_xxx；pnvs 填赠送模板的数字 CODE。 */
    private Map<String, String> templates = new LinkedHashMap<>();

    /** 验证码位数。 */
    private int codeLength = 6;
    /** 有效期（秒）。会同时作为短信正文里"N 分钟有效"的取值。 */
    private int expireSeconds = 300;
    /** 同一手机号同一场景的最小重发间隔（秒）。 */
    private int resendSeconds = 60;
    /** 单个验证码允许的最大校验失败次数。 */
    private int maxTries = 5;

    /** 同一手机号每小时、每日发送上限。 */
    private int phoneHourlyLimit = 5;
    private int phoneDailyLimit = 10;
    /** 同一来源 IP 每分钟、每小时发送上限。 */
    private int ipMinuteLimit = 6;
    private int ipHourlyLimit = 20;

    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 8000;

    /**
     * 演示通道下是否把验证码回显给前端（仅用于本地演示，生产必须关闭）。
     * 配置了真实短信后该开关不起作用，验证码永不回显。
     */
    private boolean demoEchoCode = true;

    /**
     * 是否允许在生产环境（prod profile）使用演示通道。默认禁止：
     * 配置被覆盖成 demo 时宁可启动失败，也不能让"验证码发不出去"静默上线。
     */
    private boolean allowDemo = false;

    /**
     * 必须携带验证码才能完成的场景。未列出的场景不强制携带，
     * 但前端一旦传了验证码就一定会被校验，不存在"传了却忽略"的情况。
     */
    private List<String> requiredScenes = new ArrayList<>(List.of("REGISTER", "BIND_PHONE", "PASSWORD_CHANGE"));

    /** 验证码入库前的加盐值，生产建议用环境变量提供。 */
    private String hashPepper = "";

    /** 当前生效的发送通道：demo / dysms / pnvs。 */
    public String channel() {
        String name = provider == null ? "auto" : provider.trim().toLowerCase(Locale.ROOT);
        if ("demo".equals(name)) {
            return "demo";
        }
        if (!StringUtils.hasText(accessKeyId) || !StringUtils.hasText(accessKeySecret)) {
            return "demo";
        }
        if ("dysms".equals(name) || "aliyun".equals(name)) {
            return "dysms";
        }
        if ("pnvs".equals(name) || "dypns".equals(name)) {
            return "pnvs";
        }
        // auto：按模板 CODE 的格式识别
        String template = firstTemplate();
        return template != null && template.toUpperCase(Locale.ROOT).startsWith("SMS_") ? "dysms" : "pnvs";
    }

    /** 短信正文里"N 分钟有效"的取值，与本地有效期保持一致（不足 1 分钟按 1 分钟）。 */
    public int validMinutes() {
        int minutes = expireSeconds / 60;
        return minutes < 1 ? 1 : minutes;
    }

    public String templateCode(SmsScene scene) {
        if (templates == null) {
            return null;
        }
        String code = templates.get(scene.name());
        return StringUtils.hasText(code) ? code.trim() : null;
    }

    /**
     * 当前通道是否已具备真实发送条件：通道非演示、凭证齐全、有签名，
     * 且该场景有模板 CODE。不满足时由调用方明确报错，不会静默退回演示通道。
     */
    public boolean ready(SmsScene scene) {
        return !"demo".equals(channel())
                && StringUtils.hasText(signName)
                && templateCode(scene) != null;
    }

    public boolean requiresScene(SmsScene scene) {
        return requiredScenes != null && requiredScenes.stream()
                .filter(StringUtils::hasText)
                .anyMatch(name -> name.trim().equalsIgnoreCase(scene.name()));
    }

    private String firstTemplate() {
        if (templates == null) {
            return null;
        }
        for (String value : templates.values()) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }
}
