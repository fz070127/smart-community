package com.community.common;

import lombok.Data;

@Data
public class LoginUser {
    private Long userId;
    private String username;
    private Long roleId;
    private String roleCode;
    private boolean canProcessResident;
    private boolean canEditPage;
    private boolean canCharge;
    private boolean canPublish;
    private boolean canViewResident;
    private boolean canHandleWork;
}
