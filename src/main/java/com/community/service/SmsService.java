package com.community.service;

import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeRequest;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponse;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponseBody;
import com.aliyun.teaopenapi.models.Config;
import com.community.common.BizException;
import com.community.common.PrivacyUtils;
import com.community.common.SmsScene;
import com.community.config.SmsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;

/**
 * 短信发送封装，支持两个阿里云通道（详见 {@link SmsProperties#channel()}）：
 *
 * <ul>
 *   <li><b>dysms</b>：短信服务 SendSms，模板 CODE 形如 {@code SMS_123456789}；</li>
 *   <li><b>pnvs</b>：号码认证服务 SendSmsVerifyCode，使用控制台赠送的签名与模板，
 *       个人认证账号走这条。验证码由本项目自己生成，通过 {@code {"code":"123456","min":"5"}}
 *       直接下发（而不是用 {@code ##code##} 占位符交给阿里云生成），
 *       因此校验、场景隔离、一次性消费、限流仍然全部由本项目掌控。</li>
 * </ul>
 *
 * <p>凭证、签名、模板全部来自配置/环境变量，代码中不出现明文；未配置凭证时走演示通道，
 * 只打印日志不发起真实请求。配置了凭证但缺少签名或场景模板时直接报错，
 * 不会静默退回演示通道，避免上线后验证码悄悄发不出去。
 */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);

    @Resource
    private SmsProperties props;

    private volatile com.aliyun.dysmsapi20170525.Client dysmsClient;
    private volatile com.aliyun.dypnsapi20170525.Client pnvsClient;

    /**
     * 发送验证码。
     *
     * @return true 表示已通过阿里云真实发送；false 表示当前为演示通道（未配置凭证）
     */
    public boolean sendCode(SmsScene scene, String phone, String code) {
        String channel = props.channel();
        if ("demo".equals(channel)) {
            if (props.isDemoEchoCode()) {
                log.warn("演示短信通道（未配置阿里云凭证）：场景={} 手机号={} 验证码={}",
                        scene.name(), PrivacyUtils.maskPhone(phone), code);
            } else {
                log.error("短信服务未配置，验证码未能发出：场景={} 手机号={}，请配置 SMS_ACCESS_KEY_ID/SMS_ACCESS_KEY_SECRET/SMS_SIGN_NAME 与场景模板",
                        scene.name(), PrivacyUtils.maskPhone(phone));
            }
            return false;
        }
        String template = props.templateCode(scene);
        if (!StringUtils.hasText(props.getSignName()) || template == null) {
            throw new BizException("短信服务配置不完整：缺少签名或场景 " + scene.name() + " 的模板 CODE");
        }
        return "pnvs".equals(channel)
                ? sendByPnvs(scene, phone, code, template)
                : sendByDysms(scene, phone, code, template);
    }

    /** 短信服务（Dysmsapi）：自定义签名 + SMS_ 模板。 */
    private boolean sendByDysms(SmsScene scene, String phone, String code, String template) {
        try {
            SendSmsRequest request = new SendSmsRequest()
                    .setPhoneNumbers(phone)
                    .setSignName(props.getSignName())
                    .setTemplateCode(template)
                    .setTemplateParam("{\"code\":\"" + code + "\"}");
            SendSmsResponse response = dysmsClient().sendSms(request);
            String resultCode = response.getBody() == null ? null : response.getBody().getCode();
            if (!"OK".equals(resultCode)) {
                String message = response.getBody() == null ? null : response.getBody().getMessage();
                log.error("短信服务发送失败：场景={} 手机号={} code={} message={}",
                        scene.name(), PrivacyUtils.maskPhone(phone), resultCode, message);
                throw new BizException(failureMessage(resultCode, message));
            }
            log.info("已向 {} 发送{}验证码（短信服务）", PrivacyUtils.maskPhone(phone), scene.label());
            return true;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("短信服务调用异常：场景={} 手机号={} error={}",
                    scene.name(), PrivacyUtils.maskPhone(phone), e.getMessage());
            throw new BizException(callFailureMessage(e));
        }
    }

    /** 号码认证服务（Dypnsapi）短信认证：赠送签名 + 赠送模板（数字 CODE）。 */
    private boolean sendByPnvs(SmsScene scene, String phone, String code, String template) {
        try {
            String templateParam = "{\"code\":\"" + code + "\",\"min\":\"" + props.validMinutes() + "\"}";
            SendSmsVerifyCodeRequest request = new SendSmsVerifyCodeRequest()
                    .setPhoneNumber(phone)
                    .setSignName(props.getSignName())
                    .setTemplateCode(template)
                    .setTemplateParam(templateParam);
            if (StringUtils.hasText(props.getSchemeName())) {
                request.setSchemeName(props.getSchemeName());
            }
            SendSmsVerifyCodeResponse response = pnvsClient().sendSmsVerifyCode(request);
            SendSmsVerifyCodeResponseBody body = response.getBody();
            String resultCode = body == null ? null : body.getCode();
            if (!"OK".equals(resultCode)) {
                String message = body == null ? null : body.getMessage();
                log.error("号码认证服务发送失败：场景={} 手机号={} code={} message={}",
                        scene.name(), PrivacyUtils.maskPhone(phone), resultCode, message);
                throw new BizException(failureMessage(resultCode, message));
            }
            log.info("已向 {} 发送{}验证码（号码认证服务）", PrivacyUtils.maskPhone(phone), scene.label());
            return true;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("号码认证服务调用异常：场景={} 手机号={} error={}",
                    scene.name(), PrivacyUtils.maskPhone(phone), e.getMessage());
            throw new BizException(callFailureMessage(e));
        }
    }

    /** 懒加载并复用客户端；Client 是线程安全的，无需每次创建。 */
    private com.aliyun.dysmsapi20170525.Client dysmsClient() throws Exception {
        com.aliyun.dysmsapi20170525.Client local = dysmsClient;
        if (local == null) {
            synchronized (this) {
                local = dysmsClient;
                if (local == null) {
                    local = new com.aliyun.dysmsapi20170525.Client(config(props.getEndpoint()));
                    dysmsClient = local;
                }
            }
        }
        return local;
    }

    private com.aliyun.dypnsapi20170525.Client pnvsClient() throws Exception {
        com.aliyun.dypnsapi20170525.Client local = pnvsClient;
        if (local == null) {
            synchronized (this) {
                local = pnvsClient;
                if (local == null) {
                    local = new com.aliyun.dypnsapi20170525.Client(config(props.getPnvsEndpoint()));
                    pnvsClient = local;
                }
            }
        }
        return local;
    }

    private Config config(String endpoint) {
        return new Config()
                .setAccessKeyId(props.getAccessKeyId())
                .setAccessKeySecret(props.getAccessKeySecret())
                .setRegionId(props.getRegionId())
                .setEndpoint(endpoint)
                .setConnectTimeout(props.getConnectTimeoutMs())
                .setReadTimeout(props.getReadTimeoutMs());
    }

    /** 把阿里云业务错误码翻译成可读提示，细节只留在日志里。 */
    private String failureMessage(String resultCode, String rawMessage) {
        if (resultCode == null) {
            return "验证码发送失败，请稍后再试";
        }
        switch (resultCode) {
            case "isv.BUSINESS_LIMIT_CONTROL":
            case "isv.DAY_LIMIT_CONTROL":
            case "BUSINESS_LIMIT_CONTROL":
            case "FREQUENCY_FAIL":
                return "该号码发送次数已达上限，请稍后再试";
            case "isv.SMS_SIGNATURE_ILLEGAL":
            case "isv.SIGN_NAME_ILLEGAL":
                return "短信签名未通过审核，请联系管理员";
            case "isv.SMS_TEMPLATE_ILLEGAL":
            case "isv.TEMPLATE_MISSING_PARAMETERS":
                return "短信模板不可用，请联系管理员";
            case "isv.AMOUNT_NOT_ENOUGH":
            case "isv.ACCOUNT_NOT_ENOUGH":
                return "短信账户余额不足，请联系管理员";
            case "isv.MOBILE_NUMBER_ILLEGAL":
            case "MOBILE_NUMBER_ILLEGAL":
                return "手机号格式不正确";
            case "INVALID_PARAMETERS":
                return "短信参数不合法，请联系管理员";
            case "FUNCTION_NOT_OPENED":
                return "号码认证服务未开通，请联系管理员";
            case "Forbidden":
            case "NoPermission":
                return "短信服务未授权，请联系管理员检查 AccessKey 权限";
            default:
                log.error("未识别的短信错误码：code={} message={}", resultCode, rawMessage);
                return "验证码发送失败，请稍后再试";
        }
    }

    /**
     * 调用层面抛出的异常（含 HTTP 403 这类网关拒绝）单独给出可定位的提示，
     * 否则运维只能看到"请稍后再试"而无法判断是权限问题。
     */
    private String callFailureMessage(Exception e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("403") || message.contains("not authorized")) {
            return "短信服务未授权，请联系管理员检查 AccessKey 是否具备 dypns/dysms 权限";
        }
        return "验证码发送失败，请稍后再试";
    }
}
