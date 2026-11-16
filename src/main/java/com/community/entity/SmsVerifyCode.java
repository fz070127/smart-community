package com.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 短信验证码。以「手机号 + 场景」唯一，校验成功后立即删除，保证一次性使用。
 * 表中只保存验证码摘要，不保存明文。
 */
@Data
@TableName("sms_verify_code")
public class SmsVerifyCode {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String phone;
    private String scene;
    private String codeHash;
    private Integer tries;
    private LocalDateTime expireAt;
    private LocalDateTime sentAt;
    private String requestIp;
    /** 找回密码等场景在发送时就绑定账号；注册等无账号场景为空。 */
    private Long userId;
}
