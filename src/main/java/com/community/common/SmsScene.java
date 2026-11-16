package com.community.common;

import java.util.Locale;

/**
 * 短信验证码业务场景。
 *
 * <p>不同场景的验证码相互隔离：发送与校验都以「手机号 + 场景」为键，
 * 注册场景拿到的验证码不能用于找回密码，反之亦然。
 */
public enum SmsScene {

    REGISTER("住户注册"),
    LOGIN("验证码登录"),
    RESET_PASSWORD("找回密码"),
    BIND_PHONE("换绑手机号"),
    PASSWORD_CHANGE("修改密码");

    private final String label;

    SmsScene(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 解析前端传入的场景名，大小写与连字符均兼容；非法值直接拒绝，避免落到错误场景。 */
    public static SmsScene of(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BizException("请指定验证码场景");
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (SmsScene scene : values()) {
            if (scene.name().equals(key)) {
                return scene;
            }
        }
        throw new BizException("不支持的验证码场景");
    }
}
