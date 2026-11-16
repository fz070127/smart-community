package com.community.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class RegisterRequest {
    private Long houseId;
    private String relation = "OWNER";
    private String username;
    private String password;
    private String buildingOwner;
    private String buildingNo;
    private String unit;
    private String roomNum;
    private String phone;
    private String emergencyPhone;
    private String email;
    private LocalDate checkInTime;
    private BigDecimal area;
    private String ownerName;
    private String idCard;
    /** 短信验证码：注册场景必需；字段可空只是为了让老客户端仍能反序列化。 */
    private String code;
}
