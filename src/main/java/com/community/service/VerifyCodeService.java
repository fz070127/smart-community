package com.community.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.BizException;
import com.community.common.SmsScene;
import com.community.config.SmsProperties;
import com.community.entity.SmsVerifyCode;
import com.community.mapper.SmsVerifyCodeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 短信验证码的生成、存储与消费。
 *
 * <p>要点：以「手机号 + 场景」为键实现场景隔离；参数全部走 {@link SmsProperties} 配置；
 * 校验成功后删除记录，保证一次性；摘要入库，不保存明文。
 */
@Service
@DS("resident")
public class VerifyCodeService {

    private static final Logger log = LoggerFactory.getLogger(VerifyCodeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private SmsVerifyCodeMapper mapper;
    @Resource
    private SmsProperties props;

    /** 生成验证码并落库，返回明文交给短信通道发送。同一手机号同一场景重发会覆盖旧验证码。 */
    public String issue(SmsScene scene, String phone, Long userId, String requestIp) {
        SmsVerifyCode exist = mapper.selectByPhoneAndScene(phone, scene.name());
        if (exist != null && exist.getSentAt() != null
                && exist.getSentAt().plusSeconds(props.getResendSeconds()).isAfter(LocalDateTime.now())) {
            throw new BizException("验证码已发送，请稍后再试");
        }
        String code = randomCode(props.getCodeLength());
        SmsVerifyCode row = new SmsVerifyCode();
        row.setPhone(phone);
        row.setScene(scene.name());
        row.setCodeHash(hash(phone, scene, code));
        row.setExpireAt(LocalDateTime.now().plusSeconds(props.getExpireSeconds()));
        row.setRequestIp(requestIp);
        row.setUserId(userId);
        mapper.upsert(row);
        return code;
    }

    /** 校验并消费验证码：成功即删除，失败累计次数，超时或超次直接作废。 */
    public Long consume(SmsScene scene, String phone, String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BizException("请输入验证码");
        }
        SmsVerifyCode row = mapper.selectByPhoneAndScene(phone, scene.name());
        if (row == null) {
            throw new BizException("请先获取验证码");
        }
        if (row.getExpireAt() == null || row.getExpireAt().isBefore(LocalDateTime.now())) {
            mapper.deleteById(row.getId());
            throw new BizException("验证码已过期，请重新获取");
        }
        int tries = row.getTries() == null ? 0 : row.getTries();
        if (tries >= props.getMaxTries()) {
            mapper.deleteById(row.getId());
            throw new BizException("验证失败次数过多，请重新获取验证码");
        }
        String expected = hash(phone, scene, code.trim());
        if (row.getCodeHash() == null || !row.getCodeHash().equals(expected)) {
            mapper.bumpTries(row.getId());
            throw new BizException("验证码不正确");
        }
        // 条件删除是唯一的一次性判定：并发请求里只有一个能删成功。
        if (mapper.consumeOnce(phone, scene.name(), expected) != 1) {
            throw new BizException("验证码不正确");
        }
        return row.getUserId();
    }

    @Scheduled(fixedDelay = 300000, initialDelay = 60000)
    public void cleanup() {
        try {
            int removed = mapper.purgeExpired();
            if (removed > 0) {
                log.debug("已清理 {} 条过期验证码", removed);
            }
        } catch (Exception e) {
            log.warn("清理过期验证码失败：{}", e.getMessage());
        }
    }

    private String randomCode(int length) {
        int len = length < 4 ? 4 : Math.min(length, 8);
        StringBuilder code = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            code.append(RANDOM.nextInt(10));
        }
        return code.toString();
    }

    /** 摘要 = SHA-256(手机号:场景:验证码:加盐值)。 */
    private String hash(String phone, SmsScene scene, String code) {
        String raw = phone + ":" + scene.name() + ":" + code + ":" + props.getHashPepper();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format(Locale.ROOT, "%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new BizException("验证码处理失败，请稍后再试");
        }
    }
}
