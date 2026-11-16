package com.community.dto;

import lombok.Data;

/** 验证码登录请求（住户端）。 */
@Data
public class PhoneLoginRequest {
    private String phone;
    private String code;
}
