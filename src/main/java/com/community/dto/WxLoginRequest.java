package com.community.dto;

import lombok.Data;

@Data
public class WxLoginRequest {
    private String code;
    /** 仅 community.wechat.dev-login=true 时有效，方便本地联调 */
    private String openid;
}
