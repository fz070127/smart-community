package com.community.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.BizException;
import com.community.common.Ds;
import com.community.common.PrivacyUtils;
import com.community.common.RequestUtils;
import com.community.common.SmsScene;
import com.community.config.SmsProperties;
import com.community.entity.ResidentProfile;
import com.community.mapper.ResidentProfileMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 短信验证码的统一入口：限流 → 生成 → 发送 → 审计。所有业务场景复用同一套规则，
 * 校验逻辑集中在 {@link VerifyCodeService}，调用方只需声明自己的场景。
 */
@Service
@DS("resident")
public class SmsCodeService {

    @Resource
    private VerifyCodeService verifyCodeService;
    @Resource
    private SmsService smsService;
    @Resource
    private SmsProperties props;
    @Resource
    private RateLimitService rateLimitService;
    @Resource
    private QueryLogService queryLogService;
    @Resource
    private ResidentProfileMapper residentProfileMapper;

    /**
     * 发送验证码。同一手机号、同一 IP 都受频率与每日上限约束；
     * 返回结构里只有掩码手机号与有效期，演示通道按开关回显验证码。
     */
    public Map<String, Object> send(SmsScene scene, String phone, Long userId, HttpServletRequest request) {
        String ip = RequestUtils.clientIp(request);
        rateLimitService.check("sms:ip:minute:" + ip, props.getIpMinuteLimit(), 60);
        rateLimitService.check("sms:ip:hour:" + ip, props.getIpHourlyLimit(), 3600);
        rateLimitService.check("sms:phone:hour:" + phone, props.getPhoneHourlyLimit(), 3600);
        rateLimitService.check("sms:phone:day:" + phone, props.getPhoneDailyLimit(), 86400);

        String code = verifyCodeService.issue(scene, phone, userId, ip);
        boolean sent = smsService.sendCode(scene, phone, code);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scene", scene.name());
        data.put("maskedPhone", PrivacyUtils.maskPhone(phone));
        data.put("expireSeconds", props.getExpireSeconds());
        // 真实通道直接回显通道名（pnvs / dysms），演示通道回显 demo，便于联调时一眼看出走的哪条路
        data.put("channel", sent ? props.channel() : "demo");
        if (!sent && props.isDemoEchoCode()) {
            data.put("demoCode", code);
        }
        queryLogService.recordEvent(request, scene.label() + "验证码", true, 200, PrivacyUtils.maskPhone(phone));
        return data;
    }

    /**
     * 场景要求验证码时必须校验；场景未要求但调用方传了验证码，同样会校验，
     * 不存在"传了却被忽略"的情况。
     */
    public void verifyRequired(SmsScene scene, String phone, String code) {
        if (props.requiresScene(scene) || StringUtils.hasText(code)) {
            verifyCodeService.consume(scene, phone, code);
        }
    }

    /** 强制校验，用于验证码本身就是凭证的场景（找回密码、验证码登录）。 */
    public Long verifyAlways(SmsScene scene, String phone, String code) {
        return verifyCodeService.consume(scene, phone, code);
    }

    /**
     * 住户本人操作（如改密）按场景校验其账号绑定手机号的验证码。
     * 场景未要求且未携带验证码时直接放行，也不会去查账号，保持最小改动。
     */
    public void verifyRequiredForUser(SmsScene scene, Long userId, String code) {
        if (!props.requiresScene(scene) && !StringUtils.hasText(code)) {
            return;
        }
        String phone = Ds.use(Ds.RESIDENT, () -> {
            ResidentProfile profile = residentProfileMapper.selectByUserId(userId);
            return profile == null ? null : profile.getPhone();
        });
        if (!StringUtils.hasText(phone)) {
            throw new BizException("该账号未绑定手机号，无法完成短信校验");
        }
        verifyCodeService.consume(scene, phone, code);
    }

    public int expireSeconds() {
        return props.getExpireSeconds();
    }

    public int codeLength() {
        return props.getCodeLength();
    }
}
