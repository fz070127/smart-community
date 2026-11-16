package com.community.dto;

import lombok.Data;

@Data
public class WxBindRequest {
    private String sessionId;
    private String username;
    private String password;
}
