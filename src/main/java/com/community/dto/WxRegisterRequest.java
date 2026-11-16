package com.community.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class WxRegisterRequest extends RegisterRequest {
    private String sessionId;
}
