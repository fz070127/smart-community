package com.community.dto;

import lombok.Data;

/** 发送短信验证码请求。scene 取值见 SmsScene：REGISTER、LOGIN、BIND_PHONE、PASSWORD_CHANGE。 */
@Data
public class SmsCodeSendRequest {
    private String phone;
    private String scene;
}
