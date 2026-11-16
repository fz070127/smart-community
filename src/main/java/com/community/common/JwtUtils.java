package com.community.common;

import cn.hutool.core.date.DateUtil;
import cn.hutool.jwt.JWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtils {

    @Value("${community.jwt.secret}")
    private String secret;

    @Value("${community.jwt.expire-hours:24}")
    private int expireHours;

    public String createToken(Long userId, String roleCode) { return createToken(userId,roleCode,0); }

    public String createToken(Long userId, String roleCode, Integer version) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        return JWT.create()
                .setPayload("uid", userId)
                .setPayload("role", roleCode)
                .setPayload("version", version == null ? 0 : version)
                .setExpiresAt(DateUtil.offsetHour(new Date(), expireHours))
                .setKey(key)
                .sign();
    }

    public JWT parse(String token) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        JWT jwt = JWT.of(token).setKey(key);
        if (!jwt.validate(0)) {
            throw BizException.unauthorized("登录已过期，请重新登录");
        }
        return jwt;
    }

    public Long userId(JWT jwt) {
        return Long.valueOf(String.valueOf(jwt.getPayload("uid")));
    }

    public String roleCode(JWT jwt) {
        return String.valueOf(jwt.getPayload("role"));
    }
}
