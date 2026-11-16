package com.community.dto;

import lombok.Data;

@Data
public class ForgotResetRequest {
    private String phone;
    private String code;
    private String password;
}
